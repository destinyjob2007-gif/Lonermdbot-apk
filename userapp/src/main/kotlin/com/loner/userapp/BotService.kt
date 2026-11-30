package com.loner.userapp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*

/**
 * Keeps the bot alive: a foreground service (permanent notification) plus a partial wake lock.
 * Actions: START, STOP, RESTART.
 */
class BotService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var wake: PowerManager.WakeLock? = null
    private var beat: Job? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Prefs.init(this)
        // Android requires startForeground() soon after startForegroundService(), whatever the action is
        startForeground(NOTE_ID, notification("Working..."))
        when (intent?.action) {
            ACTION_STOP -> { stopBot(); return START_NOT_STICKY }
            ACTION_RESTART -> { stopEngine(); startBot() }
            else -> startBot()
        }
        return START_STICKY
    }

    private fun startBot() {
        startForeground(NOTE_ID, notification("Starting..."))
        if (wake?.isHeld != true) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "loner:bot").apply { setReferenceCounted(false); acquire() }
        }
        Prefs.wantRunning = true
        BotRuntime.startedAtMs = System.currentTimeMillis()
        BotRuntime.status.value = "starting"
        BotRuntime.log("Starting the bot...")
        try { Engines.current.start(this) } catch (e: Throwable) {
            BotRuntime.status.value = "error"; BotRuntime.log("Could not start: ${e.message}")
        }
        updateNote()
        beat?.cancel()
        beat = scope.launch {
            while (isActive) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                try { Hub.heartbeat(pm.isIgnoringBatteryOptimizations(packageName)) } catch (e: Throwable) { BotRuntime.log("Hub: ${e.message}") }
                if (BotRuntime.blocked.value) { BotRuntime.log("This device was blocked by the owner."); stopBot(); return@launch }
                updateNote()
                delay(60_000)
            }
        }
    }

    private fun stopEngine() { try { Engines.current.stop() } catch (_: Throwable) {} }

    private fun stopBot() {
        Prefs.wantRunning = false
        beat?.cancel()
        stopEngine()
        BotRuntime.status.value = "stopped"
        if (wake?.isHeld == true) wake?.release()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun updateNote() {
        val text = when (BotRuntime.status.value) {
            "running" -> "Bot is running"
            "pairing" -> "Waiting for you to link your number"
            "starting" -> "Starting..."
            "error" -> "Bot needs attention"
            else -> "Stopped"
        }
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(NOTE_ID, notification(text))
    }

    private fun notification(text: String): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Bot status", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setContentTitle("LONER MD")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setOngoing(true)
            .setContentIntent(open)
            .build()
    }

    override fun onDestroy() { scope.cancel(); if (wake?.isHeld == true) wake?.release(); super.onDestroy() }

    companion object {
        const val ACTION_START = "START"
        const val ACTION_STOP = "STOP"
        const val ACTION_RESTART = "RESTART"
        private const val CHANNEL = "bot"
        private const val NOTE_ID = 7
    }
}
