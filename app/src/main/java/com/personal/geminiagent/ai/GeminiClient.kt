package com.personal.geminiagent.ai

import com.personal.geminiagent.data.AgentDecision
import com.personal.geminiagent.data.ScreenSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class GeminiClient {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun decideNextAction(
        apiKey: String,
        modelName: String,
        userGoal: String,
        stepNumber: Int,
        maxSteps: Int,
        snapshot: ScreenSnapshot,
        history: List<String>
    ): AgentDecision = withContext(Dispatchers.IO) {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent"

        val systemInstruction = """
            You are an autonomous Android phone-control AI agent for personal use.
            Your job is to complete the user's Hindi, Hinglish, or English command step-by-step by observing the current Android screen UI tree and returning ONE exact JSON action at a time.

            Allowed actions:
            - "open_app": Launch an app by common name (set appName, e.g. "YouTube", "Chrome", "Settings", "WhatsApp").
            - "click_node": Click a UI element by its integer nodeId from the screen list.
            - "tap": Tap exact pixel coordinates (set x and y). Use only if click_node is unavailable.
            - "scroll": Swipe screen (set direction to "down", "up", "left", or "right"). "down" scrolls further down a feed.
            - "type_text": Type text into an editable field (set nodeId and text).
            - "back": Press Android Back button.
            - "home": Go to Android Home screen.
            - "wait": Wait 1-3 seconds for content to load (set seconds).
            - "done": Return this ONLY when the user's goal / stop condition is fully satisfied, or impossible.

            Rules:
            1. Keep working step-by-step until the exact user condition is met.
            2. Do NOT repeat the exact same failed click more than twice—try scrolling or back instead.
            3. Always provide a short Hindi/Hinglish statusText (under 40 chars) describing what you are doing right now.
            4. Never enter passwords or confirm financial payments; return "done" and explain in statusText if a payment/PIN screen appears.
        """.trimIndent()

        val uiSummary = buildString {
            appendLine("Current App Package: ${snapshot.packageName}")
            appendLine("Screen Size: ${snapshot.screenWidth}x${snapshot.screenHeight}")
            appendLine("Step: $stepNumber / $maxSteps")
            appendLine("User Goal: $userGoal")
            if (history.isNotEmpty()) {
                appendLine("Recent Actions:")
                history.takeLast(8).forEach { appendLine("- $it") }
            }
            appendLine("Visible UI Nodes:")
            if (snapshot.nodes.isEmpty()) {
                appendLine("(No readable nodes on screen; consider wait, home, or open_app)")
            } else {
                snapshot.nodes.forEach { n ->
                    val flags = buildList {
                        if (n.clickable) add("click")
                        if (n.scrollable) add("scroll")
                        if (n.editable) add("edit")
                    }.joinToString(",")
                    val label = listOf(n.text, n.contentDesc).filter { it.isNotBlank() }.joinToString(" | ")
                    appendLine("[${n.id}] ($flags) @(${n.centerX},${n.centerY}) ${n.className}: $label")
                }
            }
        }

        val responseSchema = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("thought", JSONObject().put("type", "STRING"))
                put("action", JSONObject().apply {
                    put("type", "STRING")
                    put("enum", JSONArray(listOf(
                        "open_app", "click_node", "tap", "scroll",
                        "type_text", "back", "home", "wait", "done"
                    )))
                })
                put("nodeId", JSONObject().put("type", "INTEGER"))
                put("x", JSONObject().put("type", "INTEGER"))
                put("y", JSONObject().put("type", "INTEGER"))
                put("text", JSONObject().put("type", "STRING"))
                put("direction", JSONObject().put("type", "STRING"))
                put("appName", JSONObject().put("type", "STRING"))
                put("seconds", JSONObject().put("type", "INTEGER"))
                put("statusText", JSONObject().put("type", "STRING"))
            })
            put("required", JSONArray(listOf("thought", "action", "statusText")))
        }

        val bodyJson = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", uiSummary)))
            }))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.2)
                put("responseMimeType", "application/json")
                put("responseSchema", responseSchema)
            })
        }

        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Gemini API error (${response.code}): ${raw.take(280)}")
            }
            val root = JSONObject(raw)
            val candidates = root.optJSONArray("candidates")
                ?: throw IOException("Gemini ne koi candidate response nahi diya.")
            val text = candidates.getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")

            parseDecision(text)
        }
    }

    private fun parseDecision(jsonText: String): AgentDecision {
        val cleaned = jsonText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val obj = JSONObject(cleaned)
        return AgentDecision(
            thought = obj.optString("thought", ""),
            action = obj.optString("action", "done"),
            nodeId = if (obj.has("nodeId") && !obj.isNull("nodeId")) obj.optInt("nodeId") else null,
            x = if (obj.has("x") && !obj.isNull("x")) obj.optInt("x") else null,
            y = if (obj.has("y") && !obj.isNull("y")) obj.optInt("y") else null,
            text = obj.optString("text", "").takeIf { it.isNotEmpty() },
            direction = obj.optString("direction", "").takeIf { it.isNotEmpty() },
            appName = obj.optString("appName", "").takeIf { it.isNotEmpty() },
            seconds = if (obj.has("seconds") && !obj.isNull("seconds")) obj.optInt("seconds") else null,
            statusText = obj.optString("statusText", "Kaam chal raha hai...")
        )
    }
}
