package com.loner.userapp

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loner.common.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PairScreen() {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val status by BotRuntime.status.collectAsState()
    val code by BotRuntime.pairingCode.collectAsState()
    var input by remember { mutableStateOf("") }
    var number by remember { mutableStateOf(Prefs.number) }
    var confirmUnlink by remember { mutableStateOf(false) }
    var waiting by remember { mutableStateOf(false) }
    LaunchedEffect(code) { if (code != null) waiting = false }
    LaunchedEffect(status) { if (status == "error") waiting = false }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Title("WhatsApp number", "One number per device")
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (number.isNotBlank()) {
                LCard {
                    Text("LINKED NUMBER", color = Brand.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Spacer(Modifier.height(4.dp))
                    Text("+$number", color = Brand.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    SoftButton("Unlink this number", { confirmUnlink = true })
                }
                Text("To use a different number, unlink this one first.", color = Brand.Muted, fontSize = 13.sp)
            } else {
                LCard {
                    Text("Enter your number with the country code, digits only.", color = Brand.Text, fontSize = 14.sp)
                    Spacer(Modifier.height(10.dp))
                    Field(input, { input = it.filter(Char::isDigit).take(16) }, "e.g. 2348012345678")
                    Spacer(Modifier.height(12.dp))
                    BigButton(if (waiting) "Getting your code..." else "Get pairing code", {
                        if (input.length >= 8) {
                            Prefs.number = input; number = input; waiting = true
                            BotRuntime.pairingCode.value = null
                            if (status == "stopped" || status == "error") sendToService(ctx, BotService.ACTION_START)
                            Engines.current.requestPairing(ctx, input)
                        }
                    }, Modifier.fillMaxWidth(), enabled = input.length >= 8 && !waiting)
                }
            }
            code?.let {
                LCard {
                    Text("YOUR PAIRING CODE", color = Brand.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = Brand.Green, fontSize = 38.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                    Spacer(Modifier.height(10.dp))
                    SoftButton("Copy code", { clip.setText(AnnotatedString(it.replace("-", ""))) })
                    Spacer(Modifier.height(12.dp))
                    Text("Open WhatsApp > Settings > Linked devices > Link a device > Link with phone number instead, then type this code. It expires in about 2 minutes.", color = Brand.Text, fontSize = 14.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
    if (confirmUnlink) AlertDialog(
        onDismissRequest = { confirmUnlink = false },
        title = { Text("Unlink this number?") },
        text = { Text("The bot will stop and its login on this phone is deleted. You can link a number again afterwards.") },
        confirmButton = { TextButton(onClick = {
            sendToService(ctx, BotService.ACTION_STOP); Engines.current.unlink(ctx); Prefs.number = ""; number = ""; BotRuntime.pairingCode.value = null; confirmUnlink = false
        }) { Text("Unlink", color = Brand.Red) } },
        dismissButton = { TextButton(onClick = { confirmUnlink = false }) { Text("Cancel") } }
    )
}

@Composable
fun LogsScreen() {
    val logs by BotRuntime.logs.collectAsState()
    val clip = LocalClipboardManager.current
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Title("Logs", "Latest activity")
            TextButton(onClick = { clip.setText(AnnotatedString(logs.joinToString("\n"))) }) { Text("Copy", color = Brand.Blue) }
        }
        if (logs.isEmpty()) Text("Nothing yet. Turn the bot on and activity shows up here.", color = Brand.Muted, modifier = Modifier.padding(20.dp))
        LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp)) {
            items(logs.reversed()) { Text(it, color = Brand.Text, fontFamily = FontFamily.Monospace, fontSize = 12.sp, modifier = Modifier.padding(vertical = 3.dp)) }
        }
    }
}

@Composable
fun ReportScreen() {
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

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Title("Report a bug", "Goes straight to the owner")
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
