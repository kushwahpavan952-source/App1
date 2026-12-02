package com.personal.geminiagent.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.personal.geminiagent.R
import com.personal.geminiagent.agent.AgentController

class AgentForegroundService : Service() {

    private var overlay: FloatingStopOverlay? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                AgentController.stop("नोटिफ़िकेशन STOP बटन दबाया गया")
                cleanupAndStop()
                return START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                val status = intent.getStringExtra(EXTRA_STATUS) ?: "एजेंट काम कर रहा है..."
                overlay?.updateStatus(status)
                updateNotification(status)
                return START_NOT_STICKY
            }
            else -> {
                val goal = intent?.getStringExtra(EXTRA_GOAL).orEmpty()
                createNotificationChannel()
                startForeground(NOTIFICATION_ID, buildNotification("शुरू हो रहा है: ${goal.take(40)}"))
                overlay = FloatingStopOverlay(this).also {
                    it.show("एजेंट शुरू हो रहा है...")
                }
                AgentController.runTask(
                    context = applicationContext,
                    goal = goal,
                    onStatusChanged = { status ->
                        overlay?.updateStatus(status)
                        updateNotification(status)
                    },
                    onFinished = {
                        cleanupAndStop()
                    }
                )
            }
        }
        return START_NOT_STICKY
    }

    private fun cleanupAndStop() {
        overlay?.hide()
        overlay = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        overlay?.hide()
        overlay = null
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Gemini Phone Agent",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val stopIntent = Intent(this, AgentForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            101,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Gemini Phone Agent सक्रिय है")
            .setContentText(statusText)
            .setOngoing(true)
            .addAction(0, "STOP AGENT", stopPendingIntent)
            .build()
    }

    private fun updateNotification(statusText: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(statusText))
    }

    companion object {
        private const val CHANNEL_ID = "gemini_agent_channel"
        private const val NOTIFICATION_ID = 7001
        const val ACTION_START = "com.personal.geminiagent.ACTION_START"
        const val ACTION_STOP = "com.personal.geminiagent.ACTION_STOP"
        const val ACTION_UPDATE = "com.personal.geminiagent.ACTION_UPDATE"
        const val EXTRA_GOAL = "extra_goal"
        const val EXTRA_STATUS = "extra_status"

        fun start(context: Context, goal: String) {
            val intent = Intent(context, AgentForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_GOAL, goal)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun requestStop(context: Context) {
            val intent = Intent(context, AgentForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
