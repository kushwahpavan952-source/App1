package com.personal.geminiagent.data

import android.content.Context

class AgentPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "gemini_phone_agent_prefs",
        Context.MODE_PRIVATE
    )

    var apiKey: String
        get() = prefs.getString(KEY_API_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_API_KEY, value.trim()).apply()

    var modelName: String
        get() = prefs.getString(KEY_MODEL_NAME, DEFAULT_MODEL) ?: DEFAULT_MODEL
        set(value) = prefs.edit().putString(KEY_MODEL_NAME, value.trim().ifEmpty { DEFAULT_MODEL }).apply()

    var maxSteps: Int
        get() = prefs.getInt(KEY_MAX_STEPS, 25).coerceIn(5, 100)
        set(value) = prefs.edit().putInt(KEY_MAX_STEPS, value.coerceIn(5, 100)).apply()

    var blockSensitiveApps: Boolean
        get() = prefs.getBoolean(KEY_BLOCK_SENSITIVE, true)
        set(value) = prefs.edit().putBoolean(KEY_BLOCK_SENSITIVE, value).apply()

    var speakStatus: Boolean
        get() = prefs.getBoolean(KEY_SPEAK_STATUS, true)
        set(value) = prefs.edit().putBoolean(KEY_SPEAK_STATUS, value).apply()

    companion object {
        const val DEFAULT_MODEL = "gemini-4-hydrogen"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_MODEL_NAME = "model_name"
        private const val KEY_MAX_STEPS = "max_steps"
        private const val KEY_BLOCK_SENSITIVE = "block_sensitive"
        private const val KEY_SPEAK_STATUS = "speak_status"
    }
}
