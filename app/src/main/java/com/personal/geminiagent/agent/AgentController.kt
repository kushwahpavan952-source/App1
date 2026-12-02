package com.personal.geminiagent.agent

import android.content.Context
import android.speech.tts.TextToSpeech
import com.personal.geminiagent.ai.GeminiClient
import com.personal.geminiagent.data.AgentLogEntry
import com.personal.geminiagent.data.AgentPreferences
import com.personal.geminiagent.service.AgentAccessibilityService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

object AgentController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val geminiClient = GeminiClient()
    private val stopRequested = AtomicBoolean(false)
    private var activeJob: Job? = null
    private var tts: TextToSpeech? = null

    private val sensitivePackages = setOf(
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app",                        // PhonePe
        "net.one97.paytm",                        // Paytm
        "in.org.npci.upiapp"                      // BHIM UPI
    )

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _status = MutableStateFlow("तैयार है — कोई कमांड दें")
    val status: StateFlow<String> = _status.asStateFlow()

    private val _logs = MutableStateFlow<List<AgentLogEntry>>(emptyList())
    val logs: StateFlow<List<AgentLogEntry>> = _logs.asStateFlow()

    fun runTask(
        context: Context,
        goal: String,
        onStatusChanged: (String) -> Unit,
        onFinished: () -> Unit
    ) {
        if (goal.isBlank()) {
            onFinished()
            return
        }

        stop("नया कमांड शुरू हो रहा है")
        stopRequested.set(false)
        _isRunning.value = true
        _logs.value = emptyList()

        val prefs = AgentPreferences(context)
        val apiKey = prefs.apiKey
        val model = prefs.modelName
        val maxSteps = prefs.maxSteps
        val blockSensitive = prefs.blockSensitiveApps
        val shouldSpeak = prefs.speakStatus

        if (shouldSpeak && tts == null) {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale("hi", "IN")
                }
            }
        }

        activeJob = scope.launch {
            val actionHistory = mutableListOf<String>()
            try {
                if (apiKey.isBlank()) {
                    failAndLog(0, "Settings में पहले Gemini API Key सेव करें।", onStatusChanged)
                    return@launch
                }

                val service = AgentAccessibilityService.instance
                if (service == null) {
                    failAndLog(0, "Accessibility Service चालू नहीं है। पहले ON करें।", onStatusChanged)
                    return@launch
                }

                updateStatus("कमांड शुरू: ${goal.take(32)}", onStatusChanged)
                // Brief pause so user sees overlay before leaving app
                delay(500)

                for (step in 1..maxSteps) {
                    if (stopRequested.get()) {
                        addLog(step, "STOP", "यूज़र द्वारा बीच में रोका गया")
                        break
                    }

                    val currentService = AgentAccessibilityService.instance
                        ?: throw IllegalStateException("Accessibility Service बंद हो गई।")

                    val snapshot = currentService.captureScreenSnapshot()

                    if (blockSensitive && snapshot.packageName in sensitivePackages) {
                        val msg = "सेफ़्टी लॉक: बैंकिंग/UPI ऐप (${snapshot.packageName}) पर ऑटोमेशन रोका गया।"
                        addLog(step, "SAFETY_STOP", msg, isError = true)
                        updateStatus(msg, onStatusChanged)
                        if (shouldSpeak) speak("बैंकिंग ऐप होने के कारण एजेंट रोक दिया गया है।")
                        break
                    }

                    updateStatus("Step $step: स्क्रीन समझ रहा हूँ...", onStatusChanged)
                    val decision = geminiClient.decideNextAction(
                        apiKey = apiKey,
                        modelName = model,
                        userGoal = goal,
                        stepNumber = step,
                        maxSteps = maxSteps,
                        snapshot = snapshot,
                        history = actionHistory
                    )

                    if (stopRequested.get()) {
                        addLog(step, "STOP", "API जवाब के बाद रोका गया")
                        break
                    }

                    val label = decision.statusText.ifBlank { decision.action }
                    updateStatus("Step $step: $label", onStatusChanged)
                    addLog(step, decision.action.uppercase(), "$label — ${decision.thought}")

                    if (decision.action == "done") {
                        updateStatus("पूरा हुआ: $label", onStatusChanged)
                        if (shouldSpeak) speak(label)
                        break
                    }

                    val executed = executeAction(currentService, decision)
                    actionHistory.add("Step $step: ${decision.action} (${decision.appName ?: decision.nodeId ?: decision.direction ?: decision.text ?: ""}) -> ok=$executed")

                    // Wait for UI transition while respecting immediate stop
                    val waitMs = if (decision.action == "wait") {
                        (decision.seconds ?: 2).coerceIn(1, 5) * 1000L
                    } else if (decision.action == "open_app") {
                        1600L
                    } else {
                        900L
                    }
                    delayWithStopCheck(waitMs)
                }
            } catch (_: CancellationException) {
                addLog(0, "STOP", "टास्क तुरंत रद्द किया गया")
            } catch (e: Exception) {
                failAndLog(0, e.message ?: "अज्ञात त्रुटि आई", onStatusChanged)
            } finally {
                _isRunning.value = false
                onFinished()
            }
        }
    }

    private suspend fun delayWithStopCheck(totalMs: Long) {
        var remaining = totalMs
        while (remaining > 0 && !stopRequested.get()) {
            val chunk = minOf(150L, remaining)
            delay(chunk)
            remaining -= chunk
        }
    }

    private fun executeAction(
        service: AgentAccessibilityService,
        decision: com.personal.geminiagent.data.AgentDecision
    ): Boolean {
        return when (decision.action) {
            "open_app" -> service.openAppByName(decision.appName.orEmpty())
            "click_node" -> decision.nodeId?.let { service.clickNode(it) } ?: false
            "tap" -> if (decision.x != null && decision.y != null) {
                service.tap(decision.x.toFloat(), decision.y.toFloat())
            } else false
            "scroll" -> service.scroll(decision.direction ?: "down")
            "type_text" -> if (decision.nodeId != null && !decision.text.isNullOrEmpty()) {
                service.typeText(decision.nodeId, decision.text)
            } else false
            "back" -> service.pressBack()
            "home" -> service.pressHome()
            "wait" -> true
            else -> false
        }
    }

    fun stop(reason: String = "रोका गया") {
        stopRequested.set(true)
        activeJob?.cancel()
        activeJob = null
        _isRunning.value = false
        _status.value = "रोका गया: $reason"
    }

    private fun updateStatus(text: String, onStatusChanged: (String) -> Unit) {
        _status.value = text
        onStatusChanged(text)
    }

    private fun failAndLog(step: Int, message: String, onStatusChanged: (String) -> Unit) {
        addLog(step, "ERROR", message, isError = true)
        updateStatus("त्रुटि: $message", onStatusChanged)
    }

    private fun addLog(step: Int, action: String, detail: String, isError: Boolean = false) {
        _logs.value = _logs.value + AgentLogEntry(step, action, detail, isError)
    }

    private fun speak(text: String) {
        try {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "agent_tts")
        } catch (_: Exception) {
        }
    }
}
