package com.loner.userapp

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Shared state the screens watch. The service and the engine write to it. */
object BotRuntime {
    /** stopped | starting | running | pairing | error */
    val status = MutableStateFlow("stopped")
    val logs = MutableStateFlow<List<String>>(emptyList())
    val pairingCode = MutableStateFlow<String?>(null)
    val announcement = MutableStateFlow("")
    val updateNote = MutableStateFlow("")
    val blocked = MutableStateFlow(false)
    @Volatile var startedAtMs: Long = 0L

    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    fun log(line: String) {
        logs.value = (logs.value + "${fmt.format(Date())}  $line").takeLast(300)
    }
    fun uptimeSeconds(): Long = if (startedAtMs > 0 && status.value in listOf("running", "pairing")) (System.currentTimeMillis() - startedAtMs) / 1000 else 0
}

/** What runs the bot. Stage 1 ships a placeholder; stage 2 plugs in Node (nodejs-mobile) behind this same interface. */
interface BotEngine {
    fun start(ctx: Context)
    fun stop()
    /** Ask WhatsApp for a pairing code for this number (digits with country code). The result goes to BotRuntime.pairingCode. */
    fun requestPairing(ctx: Context, number: String)
    /** Forget the linked number (delete the session). */
    fun unlink(ctx: Context)
}

object Engines {
    var current: BotEngine = PlaceholderEngine()
}

class PlaceholderEngine : BotEngine {
    override fun start(ctx: Context) {
        BotRuntime.log("The bot engine is not included in this build yet.")
        BotRuntime.status.value = "error"
    }
    override fun stop() {
        BotRuntime.status.value = "stopped"
        BotRuntime.log("Stopped.")
    }
    override fun requestPairing(ctx: Context, number: String) {
        BotRuntime.log("Pairing needs the bot engine, which is not included in this build yet.")
        BotRuntime.pairingCode.value = null
    }
    override fun unlink(ctx: Context) { BotRuntime.log("Number removed from this device.") }
}
