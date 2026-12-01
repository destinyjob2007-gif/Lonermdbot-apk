package com.loner.userapp

import android.content.Context
import android.content.Intent
import android.content.ComponentName
import android.content.ServiceConnection
import android.os.IBinder
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.security.SecureRandom

/**
 * Main-process side of the bot engine. Starts NodeService (the ":engine" process), then watches it through a
 * small HTTP bridge on 127.0.0.1 (random port + random key, so other apps cannot use it).
 */
class NodeEngine : BotEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    @Volatile private var port = 0
    @Volatile private var key = ""
    @Volatile private var pendingPair: String? = null
    private var conn: ServiceConnection? = null
    private var restarts = 0

    override fun start(ctx: Context) {
        val app = ctx.applicationContext
        job?.cancel()
        job = scope.launch { try { run(app) } catch (e: CancellationException) { throw e } catch (e: Throwable) { fail("Engine error: ${e.message}") } }
    }

    override fun stop() {
        job?.cancel(); job = null
        val app = appCtx ?: return
        val quit = post("/quit", "{}", 800)
        if (!quit) try { app.startService(Intent(app, NodeService::class.java).setAction(NodeService.ACTION_QUIT)) } catch (_: Throwable) {}
        unbind(app)
        pendingPair = null
    }

    override fun requestPairing(ctx: Context, number: String) {
        pendingPair = number
        if (job?.isActive != true) start(ctx)
    }

    override fun unlink(ctx: Context) {
        val app = ctx.applicationContext
        stop()
        scope.launch {
            delay(2500)
            val dir = BundleInstaller.botDir(app)
            File(dir, "session").deleteRecursively()
            File(dir, "userdata").deleteRecursively()
            BotRuntime.log("Number removed from this device.")
        }
    }

    // ---------------------------------------------------------------------------------------------
    @Volatile private var appCtx: Context? = null

    private suspend fun run(app: Context) {
        appCtx = app
        BotRuntime.status.value = "starting"
        awaitOldProcessGone()
        val dir = try { BundleInstaller.ensure(app) } catch (e: Throwable) { fail(e.message ?: "Could not prepare the bot files."); return }

        port = ServerSocket(0).use { it.localPort }
        key = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        BotRuntime.log("Starting the engine...")
        val intent = Intent(app, NodeService::class.java).putExtra("dir", dir.absolutePath).putExtra("port", port.toString()).putExtra("key", key)
        app.startService(intent)
        bind(app)

        var since = 0L
        var seenUp = false
        var wasReady = false
        var fails = 0
        val t0 = System.currentTimeMillis()
        while (currentCoroutineContext().isActive) {
            val st = get("/state?since=$since")
            if (st == null) {
                fails++
                val lost = (seenUp && fails >= 4) || (!seenUp && System.currentTimeMillis() - t0 > 120_000)
                if (lost) { crashed(app, seenUp); return }
            } else {
                fails = 0
                if (!seenUp) { seenUp = true; BotRuntime.log("Engine is up, loading the bot...") }
                val logs = st.optJSONArray("logs")
                if (logs != null) for (i in 0 until logs.length()) {
                    val o = logs.getJSONObject(i); since = maxOf(since, o.optLong("s")); BotRuntime.log(o.optString("t"))
                }
                val ready = st.optBoolean("ready"); val connected = st.optBoolean("connected")
                val code = st.optString("code", "")
                BotRuntime.status.value = when {
                    !ready -> "starting"
                    code.isNotEmpty() && !connected -> "pairing"
                    else -> "running"
                }
                BotRuntime.pairingCode.value = if (code.isNotEmpty() && !connected) code else null
                if (ready && !wasReady) { wasReady = true; BotRuntime.startedAtMs = System.currentTimeMillis() }
                if (ready) restarts = 0
                val err = st.optString("error", "")
                if (err.isNotEmpty() && BotRuntime.status.value != "error" && !connected) BotRuntime.log("Problem: $err")
                if (ready) pendingPair?.let { n -> if (post("/pair", JSONObject().put("number", n).toString(), 4000)) { pendingPair = null; BotRuntime.log("Asked WhatsApp for a pairing code...") } }
            }
            delay(1500)
        }
    }

    private suspend fun awaitOldProcessGone() {
        if (port == 0) return
        repeat(10) { if (get("/state?since=0", 700) == null) return; delay(600) }
    }

    private suspend fun crashed(app: Context, wasUp: Boolean) {
        unbind(app)
        try { app.startService(Intent(app, NodeService::class.java).setAction(NodeService.ACTION_QUIT)) } catch (_: Throwable) {}
        val tail = try { File(app.filesDir, "engine.log").readLines().takeLast(12) } catch (_: Throwable) { emptyList() }
        tail.forEach { BotRuntime.log("engine: " + it.take(200)) }
        if (Prefs.wantRunning && restarts < 3) {
            restarts++
            BotRuntime.log(if (wasUp) "The engine stopped. Restarting ($restarts/3)..." else "The engine did not start. Trying again ($restarts/3)...")
            BotRuntime.status.value = "starting"
            delay(4000)
            run(app)
        } else fail("The engine keeps stopping. Press Report to send the logs to the owner.")
    }

    private fun fail(msg: String) { BotRuntime.log(msg); BotRuntime.status.value = "error" }

    private fun bind(app: Context) {
        if (conn != null) return
        val c = object : ServiceConnection {
            override fun onServiceConnected(n: ComponentName?, s: IBinder?) {}
            override fun onServiceDisconnected(n: ComponentName?) {}
        }
        conn = c
        try { app.bindService(Intent(app, NodeService::class.java), c, Context.BIND_AUTO_CREATE or Context.BIND_IMPORTANT) } catch (_: Throwable) {}
    }
    private fun unbind(app: Context) { conn?.let { try { app.unbindService(it) } catch (_: Throwable) {} }; conn = null }

    private fun get(path: String, timeoutMs: Int = 2500): JSONObject? = call("GET", path, null, timeoutMs)?.let { runCatching { JSONObject(it) }.getOrNull() }
    private fun post(path: String, body: String, timeoutMs: Int): Boolean = call("POST", path, body, timeoutMs) != null

    private fun call(method: String, path: String, body: String?, timeoutMs: Int): String? {
        if (port == 0) return null
        return try {
            val c = URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection
            c.requestMethod = method; c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs
            c.setRequestProperty("X-Key", key)
            if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(body.toByteArray()) } }
            if (c.responseCode in 200..299) c.inputStream.bufferedReader().use { it.readText() } else null
        } catch (_: Throwable) { null }
    }
}
