package com.loner.userapp

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.os.Process
import android.system.Os
import java.io.File

object NodeBridge {
    init { System.loadLibrary("node"); System.loadLibrary("lonernode") }
    external fun startNode(args: Array<String>, logPath: String): Int
}

/**
 * Runs in its own process (":engine", see the manifest). Node starts once per process, so
 * "stop" and "restart" simply end this process and a fresh one is created for the next start.
 */
class NodeService : Service() {
    private var started = false

    override fun onBind(i: Intent?): IBinder = Binder()   // BotService binds to us so this process keeps its priority

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_QUIT) { Process.killProcess(Process.myPid()); return START_NOT_STICKY }
        if (!started && intent != null) { started = true; run(intent) }
        return START_NOT_STICKY
    }

    private fun run(i: Intent) {
        val dir = i.getStringExtra("dir") ?: return
        val port = i.getStringExtra("port") ?: return
        val key = i.getStringExtra("key") ?: return
        val tmp = File(cacheDir, "tmp").apply { mkdirs() }
        Os.setenv("HOME", dir, true)
        Os.setenv("TMPDIR", tmp.absolutePath, true)
        Os.setenv("NODE_ENV", "production", true)
        Thread(null, {
            val code = try {
                NodeBridge.startNode(arrayOf("node", "$dir/app-entry.js", port, key), File(filesDir, "engine.log").absolutePath)
            } catch (t: Throwable) { -1 }
            // when Node ends for any reason, end the process too so the app notices and can start a fresh one
            Process.killProcess(Process.myPid())
        }, "node", 8L * 1024 * 1024).start()
    }

    companion object { const val ACTION_QUIT = "QUIT" }
}
