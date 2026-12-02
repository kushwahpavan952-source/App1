package com.personal.geminiagent.data

data class UiNodeInfo(
    val id: Int,
    val text: String,
    val contentDesc: String,
    val className: String,
    val clickable: Boolean,
    val scrollable: Boolean,
    val editable: Boolean,
    val centerX: Int,
    val centerY: Int
)

data class ScreenSnapshot(
    val packageName: String,
    val screenWidth: Int,
    val screenHeight: Int,
    val nodes: List<UiNodeInfo>
)

data class AgentDecision(
    val thought: String,
    val action: String,
    val nodeId: Int? = null,
    val x: Int? = null,
    val y: Int? = null,
    val text: String? = null,
    val direction: String? = null,
    val appName: String? = null,
    val seconds: Int? = null,
    val statusText: String = ""
)

data class AgentLogEntry(
    val step: Int,
    val action: String,
    val detail: String,
    val isError: Boolean = false
)
