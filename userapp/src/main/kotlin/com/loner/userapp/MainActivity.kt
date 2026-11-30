package com.loner.userapp

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.loner.common.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        setContent { LonerTheme { Root() } }
    }
}

private fun batteryOk(ctx: Context) =
    (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)

private fun sendToService(ctx: Context, action: String) {
    ContextCompat.startForegroundService(ctx, Intent(ctx, BotService::class.java).setAction(action))
}

@Composable
fun Root() {
    var consent by remember { mutableStateOf(Prefs.consent) }
    var screen by remember { mutableStateOf("home") }
    val ctx = LocalContext.current

    // tell the server this app is open (also fills the announcement)
    LaunchedEffect(consent) {
        if (consent) while (true) {
            try { Hub.heartbeat(batteryOk(ctx)) } catch (_: Throwable) {}
            delay(60_000)
        }
    }

    if (!consent) { Consent { Prefs.consent = true; consent = true }; return }
    BackHandler(enabled = screen != "home") { screen = "home" }
    when (screen) {
        "pair" -> PairScreen { screen = "home" }
        "report" -> ReportScreen { screen = "home" }
        "logs" -> LogsScreen { screen = "home" }
        else -> HomeScreen { screen = it }
    }
}

@Composable
fun Consent(onAccept: () -> Unit) {
    Screen {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp)) {
            Spacer(Modifier.height(24.dp))
            Text("LONER MD", color = Brand.Red, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
            Text("Your own WhatsApp bot, running on this phone.", color = Brand.Muted, fontSize = 15.sp)
            Spacer(Modifier.height(24.dp))
            LCard {
                Text("Before you start", color = Brand.Text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.height(10.dp))
                Text("To keep the service running, the app sends this to the LONER server:", color = Brand.Muted, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                for (t in listOf("Your phone model and Android version", "The app version", "The WhatsApp number you link", "Whether the bot is running, and for how long", "A bug report, only when you press Send")) {
                    Text("•  $t", color = Brand.Text, fontSize = 14.sp, modifier = Modifier.padding(vertical = 2.dp))
                }
                Spacer(Modifier.height(10.dp))
                Text("Your messages and chats are never sent to the server. The bot runs on your phone only.", color = Brand.Muted, fontSize = 13.sp)
            }
            Spacer(Modifier.height(14.dp))
            LCard {
                Text("Good to know", color = Brand.Text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.height(8.dp))
                Text("WhatsApp does not officially allow bots on personal numbers, so there is a small risk of the number being restricted. Use it at your own risk.", color = Brand.Muted, fontSize = 14.sp)
            }
        }
        BigButton("I understand, continue", onAccept, Modifier.fillMaxWidth().padding(20.dp))
    }
}

@Composable
fun HomeScreen(go: (String) -> Unit) {
    val ctx = LocalContext.current
    val status by BotRuntime.status.collectAsState()
    val announcement by BotRuntime.announcement.collectAsState()
    val update by BotRuntime.updateNote.collectAsState()
    val blocked by BotRuntime.blocked.collectAsState()
    var number by remember { mutableStateOf(Prefs.number) }
    var battery by remember { mutableStateOf(batteryOk(ctx)) }
    var tick by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++; number = Prefs.number; battery = batteryOk(ctx) } }

    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { sendToService(ctx, BotService.ACTION_START) }
    fun start() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        else sendToService(ctx, BotService.ACTION_START)
    }

    val (label, color) = when (status) {
        "running" -> "Running" to Brand.Green
        "pairing" -> "Waiting for you to link" to Brand.Amber
        "starting" -> "Starting..." to Brand.Amber
        "error" -> "Needs attention" to Brand.Red
        else -> "Stopped" to Brand.Muted
    }
    val active = status in listOf("running", "starting", "pairing")

    Screen {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column {
                Text("LONER MD", color = Brand.Red, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                Text("Your bot, on your phone", color = Brand.Muted, fontSize = 14.sp)
            }
            if (blocked) LCard { Text("This device has been blocked by the owner.", color = Brand.Red, fontWeight = FontWeight.SemiBold) }
            if (announcement.isNotBlank()) LCard { Text("Announcement", color = Brand.Amber, fontSize = 12.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.height(4.dp)); Text(announcement, color = Brand.Text, fontSize = 14.sp) }
            if (update.isNotBlank()) LCard { Text(update, color = Brand.Blue, fontSize = 14.sp) }

            LCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(color))
                    Spacer(Modifier.width(10.dp))
                    Text(label, color = Brand.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                if (status == "running") { Spacer(Modifier.height(4.dp)); Text("Up for ${formatUptime(BotRuntime.uptimeSeconds())}", color = Brand.Muted, fontSize = 13.sp) }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton("Start", { start() }, Modifier.weight(1f), enabled = !active && !blocked, color = Brand.Green)
                    BigButton("Restart", { sendToService(ctx, BotService.ACTION_RESTART) }, Modifier.weight(1f), enabled = active, color = Brand.Blue)
                    BigButton("Stop", { sendToService(ctx, BotService.ACTION_STOP) }, Modifier.weight(1f), enabled = active)
                }
            }

            LCard {
                Text("WhatsApp number", color = Brand.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                if (number.isBlank()) {
                    Text("No number linked yet. One number per device.", color = Brand.Text, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    BigButton("Link my number", { go("pair") }, Modifier.fillMaxWidth())
                } else {
                    Text("+$number", color = Brand.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    SoftButton("Manage", { go("pair") })
                }
            }

            if (!battery) LCard {
                Text("Keep the bot alive", color = Brand.Amber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("Phones often stop background apps to save battery. Allow LONER MD to run in the background so the bot does not stop.", color = Brand.Text, fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                SoftButton("Allow background running", {
                    ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
                })
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftButton("View logs", { go("logs") }, Modifier.weight(1f))
                SoftButton("Report a bug", { go("report") }, Modifier.weight(1f))
            }
            Text("Version ${BuildConfig.VERSION_NAME}", color = Brand.Muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

@Composable
fun PairScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val status by BotRuntime.status.collectAsState()
    val code by BotRuntime.pairingCode.collectAsState()
    var input by remember { mutableStateOf("") }
    var number by remember { mutableStateOf(Prefs.number) }
    var confirmUnlink by remember { mutableStateOf(false) }

    Screen {
        Row(Modifier.padding(start = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = back) { Text("< Back", color = Brand.Muted) }
        }
        Title("WhatsApp number", "One number per device")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (number.isNotBlank()) {
                LCard {
                    Text("Linked number", color = Brand.Muted, fontSize = 12.sp)
                    Text("+$number", color = Brand.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    SoftButton("Unlink this number", { confirmUnlink = true })
                }
                Text("To use a different number, unlink this one first.", color = Brand.Muted, fontSize = 13.sp)
            } else {
                LCard {
                    Text("Enter your number with the country code, digits only.", color = Brand.Text, fontSize = 14.sp)
                    Spacer(Modifier.height(10.dp))
                    Field(input, { input = it.filter(Char::isDigit).take(16) }, "Number, e.g. 2348012345678")
                    Spacer(Modifier.height(12.dp))
                    BigButton("Get pairing code", {
                        if (input.length >= 8) {
                            Prefs.number = input; number = input
                            BotRuntime.pairingCode.value = null
                            if (status == "stopped") sendToService(ctx, BotService.ACTION_START)
                            Engines.current.requestPairing(ctx, input)
                        }
                    }, Modifier.fillMaxWidth(), enabled = input.length >= 8)
                }
            }
            code?.let {
                LCard {
                    Text("Your pairing code", color = Brand.Muted, fontSize = 12.sp)
                    Text(it, color = Brand.Green, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                    Spacer(Modifier.height(8.dp))
                    Text("Open WhatsApp > Settings > Linked devices > Link a device > Link with phone number instead, then type this code.", color = Brand.Text, fontSize = 14.sp)
                }
            }
        }
    }
    if (confirmUnlink) AlertDialog(
        onDismissRequest = { confirmUnlink = false },
        title = { Text("Unlink this number?") },
        text = { Text("The bot will stop and its login on this phone is deleted. You can link a number again afterwards.") },
        confirmButton = { TextButton(onClick = {
            sendToService(ctx, BotService.ACTION_STOP); Engines.current.unlink(ctx); Prefs.number = ""; number = ""; confirmUnlink = false
        }) { Text("Unlink", color = Brand.Red) } },
        dismissButton = { TextButton(onClick = { confirmUnlink = false }) { Text("Cancel") } }
    )
}

@Composable
fun LogsScreen(back: () -> Unit) {
    val logs by BotRuntime.logs.collectAsState()
    val clip = LocalClipboardManager.current
    Screen {
        Row(Modifier.padding(start = 8.dp, top = 8.dp, end = 8.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = back) { Text("< Back", color = Brand.Muted) }
            TextButton(onClick = { clip.setText(AnnotatedString(logs.joinToString("\n"))) }) { Text("Copy", color = Brand.Blue) }
        }
        Title("Logs", "Latest activity")
        if (logs.isEmpty()) Text("Nothing yet.", color = Brand.Muted, modifier = Modifier.padding(20.dp))
        LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp)) {
            items(logs.reversed()) { Text(it, color = Brand.Text, fontFamily = FontFamily.Monospace, fontSize = 12.sp, modifier = Modifier.padding(vertical = 3.dp)) }
        }
    }
}

@Composable
fun ReportScreen(back: () -> Unit) {
    val scope = rememberCoroutineScope()
    val logs by BotRuntime.logs.collectAsState()
    var message by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var withLogs by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf("") }
    var mine by remember { mutableStateOf<List<Hub.MyReport>>(emptyList()) }

    fun load() { scope.launch { try { mine = Hub.myReports() } catch (_: Throwable) {} } }
    LaunchedEffect(Unit) { load() }

    Screen {
        Row(Modifier.padding(start = 8.dp, top = 8.dp)) { TextButton(onClick = back) { Text("< Back", color = Brand.Muted) } }
        Title("Report a bug", "Tell the owner what went wrong")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!Hub.configured) LCard { Text("Reports are not set up in this build.", color = Brand.Amber) }
            Field(message, { message = it.take(4000) }, "What happened?", minLines = 5)
            Field(contact, { contact = it.take(120) }, "How can the owner reach you? (optional)")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(withLogs, { withLogs = it }, colors = CheckboxDefaults.colors(checkedColor = Brand.Red))
                Text("Include the latest log lines", color = Brand.Text, fontSize = 14.sp)
            }
            BigButton(if (busy) "Sending..." else "Send report", {
                busy = true; info = ""
                scope.launch {
                    try {
                        Hub.sendReport(message.trim(), contact.trim(), if (withLogs) logs.takeLast(60).joinToString("\n") else "")
                        message = ""; info = "Sent. Thank you!"; load()
                    } catch (e: Throwable) { info = friendlyError(e) }
                    busy = false
                }
            }, Modifier.fillMaxWidth(), enabled = !busy && message.trim().length >= 5 && Hub.configured)
            if (info.isNotBlank()) Text(info, color = if (info.startsWith("Sent")) Brand.Green else Brand.Amber, fontSize = 14.sp)

            if (mine.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text("Your reports", color = Brand.Text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                for (r in mine) LCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("#${r.id}", color = Brand.Muted, fontSize = 12.sp)
                        Pill(r.status, when (r.status) { "fixed" -> Brand.Green; "seen" -> Brand.Blue; "wontfix" -> Brand.Muted; else -> Brand.Amber })
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(r.message, color = Brand.Text, fontSize = 14.sp, maxLines = 4)
                    if (r.reply.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text("Owner: ${r.reply}", color = Brand.Green, fontSize = 14.sp) }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
