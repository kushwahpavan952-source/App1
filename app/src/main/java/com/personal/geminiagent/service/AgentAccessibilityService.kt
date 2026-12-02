package com.personal.geminiagent.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.personal.geminiagent.agent.AgentController
import com.personal.geminiagent.data.ScreenSnapshot
import com.personal.geminiagent.data.UiNodeInfo
import java.util.concurrent.ConcurrentHashMap

class AgentAccessibilityService : AccessibilityService() {

    private val nodeMap = ConcurrentHashMap<Int, AccessibilityNodeInfo>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Screen snapshots are pulled on demand by AgentController
    }

    override fun onInterrupt() {
        AgentController.stop("Accessibility service interrupt hui")
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        // Hardware Emergency Kill Switch: pressing Volume Down stops the agent immediately
        if (event != null &&
            event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN &&
            event.action == KeyEvent.ACTION_DOWN &&
            AgentController.isRunning.value
        ) {
            AgentController.stop("Volume Down बटन से तुरंत रोका गया")
            return true
        }
        return super.onKeyEvent(event)
    }

    override fun onDestroy() {
        super.onDestroy()
        clearNodeMap()
        if (instance === this) {
            instance = null
        }
    }

    private fun clearNodeMap() {
        nodeMap.clear()
    }

    fun captureScreenSnapshot(): ScreenSnapshot {
        clearNodeMap()
        val dm = resources.displayMetrics
        val root = rootInActiveWindow ?: return ScreenSnapshot(
            packageName = "unknown",
            screenWidth = dm.widthPixels,
            screenHeight = dm.heightPixels,
            nodes = emptyList()
        )

        val pkg = root.packageName?.toString() ?: "unknown"
        val collected = mutableListOf<UiNodeInfo>()
        var nextId = 1

        fun traverse(node: AccessibilityNodeInfo?) {
            if (node == null || collected.size >= 85) return
            if (!node.isVisibleToUser) return

            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val interesting = node.isClickable || node.isEditable || node.isScrollable ||
                text.isNotEmpty() || desc.isNotEmpty()

            if (interesting) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (rect.width() > 6 && rect.height() > 6) {
                    val id = nextId++
                    nodeMap[id] = node
                    collected.add(
                        UiNodeInfo(
                            id = id,
                            text = text.take(80),
                            contentDesc = desc.take(80),
                            className = node.className?.toString()?.substringAfterLast('.') ?: "View",
                            clickable = node.isClickable,
                            scrollable = node.isScrollable,
                            editable = node.isEditable,
                            centerX = rect.centerX(),
                            centerY = rect.centerY()
                        )
                    )
                }
            }

            for (i in 0 until node.childCount) {
                traverse(node.getChild(i))
            }
        }

        traverse(root)
        return ScreenSnapshot(
            packageName = pkg,
            screenWidth = dm.widthPixels,
            screenHeight = dm.heightPixels,
            nodes = collected
        )
    }

    fun clickNode(nodeId: Int): Boolean {
        val node = nodeMap[nodeId] ?: return false
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            if (current.isClickable) {
                if (current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
            }
            current = current.parent
        }
        val rect = Rect()
        node.getBoundsInScreen(rect)
        return tap(rect.centerX().toFloat(), rect.centerY().toFloat())
    }

    fun typeText(nodeId: Int, text: String): Boolean {
        val node = nodeMap[nodeId] ?: return false
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun tap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 90L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun scroll(direction: String): Boolean {
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()

        val (startX, startY, endX, endY) = when (direction.lowercase()) {
            "up" -> listOf(w * 0.5f, h * 0.28f, w * 0.5f, h * 0.78f)
            "left" -> listOf(w * 0.82f, h * 0.5f, w * 0.18f, h * 0.5f)
            "right" -> listOf(w * 0.18f, h * 0.5f, w * 0.82f, h * 0.5f)
            else -> listOf(w * 0.5f, h * 0.78f, w * 0.5f, h * 0.24f) // "down"
        }

        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 380L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun openAppByName(appName: String): Boolean {
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = pm.queryIntentActivities(mainIntent, 0)
        val target = appName.trim().lowercase()

        val matched = apps.firstOrNull {
            it.loadLabel(pm).toString().lowercase() == target
        } ?: apps.firstOrNull {
            it.loadLabel(pm).toString().lowercase().contains(target) ||
                it.activityInfo.packageName.lowercase().contains(target)
        } ?: return false

        val launchIntent = pm.getLaunchIntentForPackage(matched.activityInfo.packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(launchIntent)
        return true
    }

    fun pressBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun pressHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    companion object {
        @Volatile
        var instance: AgentAccessibilityService? = null
            private set
    }
}
