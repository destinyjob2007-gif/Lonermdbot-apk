package com.loner.userapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.loner.common.*
import kotlinx.coroutines.delay

/** Big round power button: pulses when the bot runs, spins while it starts. */
@Composable
fun PowerButton(status: String, enabled: Boolean, onClick: () -> Unit) {
    val color = when (status) {
        "running" -> Brand.Green
        "starting", "pairing" -> Brand.Amber
        "error" -> Brand.Red
        else -> Brand.Muted
    }
    val inf = rememberInfiniteTransition(label = "pulse")
    val pulse by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "p")
    val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "s")
    Box(Modifier.size(210.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height / 2)
            if (status == "running") {
                val r = size.minDimension / 2 * (0.66f + 0.34f * pulse)
                drawCircle(color.copy(alpha = 0.22f * (1f - pulse)), radius = r, center = c)
            }
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.30f), color.copy(alpha = 0.06f)), center = c, radius = size.minDimension / 2), radius = size.minDimension * 0.33f, center = c)
            drawCircle(color.copy(alpha = 0.55f), radius = size.minDimension * 0.33f, center = c, style = Stroke(width = 3.dp.toPx()))
            if (status == "starting") {
                val rr = size.minDimension * 0.40f
                drawArc(color, startAngle = spin, sweepAngle = 80f, useCenter = false, topLeft = Offset(c.x - rr, c.y - rr), size = Size(rr * 2, rr * 2), style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round))
            }
            // power symbol
            val pr = size.minDimension * 0.11f
            drawArc(color, startAngle = -60f, sweepAngle = 300f, useCenter = false, topLeft = Offset(c.x - pr, c.y - pr + 4.dp.toPx()), size = Size(pr * 2, pr * 2), style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round))
            drawLine(color, Offset(c.x, c.y - pr - 6.dp.toPx()), Offset(c.x, c.y + 2.dp.toPx()), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun Step(n: Int, text: String, done: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 5.dp)) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(if (done) Brand.Green else Brand.Card2), contentAlignment = Alignment.Center) {
            Text(if (done) "✓" else "$n", color = if (done) Color.Black else Brand.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Text(text, color = if (done) Brand.Muted else Brand.Text, fontSize = 14.sp)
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
    var up by remember { mutableStateOf(0L) }
    var confirmStop by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { number = Prefs.number; battery = batteryOk(ctx); up = BotRuntime.uptimeSeconds(); delay(1000) } }

    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { sendToService(ctx, BotService.ACTION_START) }
    fun start() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        else sendToService(ctx, BotService.ACTION_START)
    }

    val (label, color) = when (status) {
        "running" -> "Bot is online" to Brand.Green
        "pairing" -> "Waiting for your code" to Brand.Amber
        "starting" -> "Starting up" to Brand.Amber
        "error" -> "Needs attention" to Brand.Red
        else -> "Bot is off" to Brand.Muted
    }
    val active = status in listOf("running", "starting", "pairing")

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("LONER MD", color = Brand.Red, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                Text("Runs on this phone", color = Brand.Muted, fontSize = 13.sp)
            }
            Pill(if (status == "running") "Online" else "Offline", color)
        }

        if (blocked) LCard { Text("This device has been blocked by the owner.", color = Brand.Red, fontWeight = FontWeight.SemiBold) }
        if (announcement.isNotBlank()) LCard {
            Text("ANNOUNCEMENT", color = Brand.Amber, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(4.dp)); Text(announcement, color = Brand.Text, fontSize = 14.sp)
        }
        if (update.isNotBlank()) LCard { Text(update, color = Brand.Blue, fontSize = 14.sp) }

        // hero
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Brush.verticalGradient(listOf(color.copy(alpha = 0.10f), Brand.Card))).padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            PowerButton(status, enabled = !blocked && number.isNotBlank() || active) {
                if (active) confirmStop = true else start()
            }
            Text(label, color = Brand.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(
                when {
                    status == "running" -> "Up for ${formatUptime(up)}"
                    number.isBlank() -> "Link your number first"
                    active -> "Please wait..."
                    else -> "Tap the button to start"
                }, color = Brand.Muted, fontSize = 14.sp, textAlign = TextAlign.Center
            )
            if (active) {
                Spacer(Modifier.height(12.dp))
                SoftButton("Restart", { sendToService(ctx, BotService.ACTION_RESTART) }, Modifier.width(150.dp))
            }
        }

        // stats
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Number", if (number.isBlank()) "None" else "••" + number.takeLast(4), Modifier.weight(1f))
            StatTile("Uptime", if (status == "running") formatUptime(up) else "-", Modifier.weight(1f), accent = if (status == "running") Brand.Green else Brand.Text)
        }

        if (number.isBlank()) LCard {
            Text("Get started", color = Brand.Text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(8.dp))
            Step(1, "Link your WhatsApp number", false)
            Step(2, "Enter the code in WhatsApp", false)
            Step(3, "Tap the power button", false)
            Spacer(Modifier.height(10.dp))
            BigButton("Link my number", { go("link") }, Modifier.fillMaxWidth())
        }

        if (!battery) LCard {
            Text("KEEP THE BOT ALIVE", color = Brand.Amber, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(6.dp))
            Text("Phones often stop background apps to save battery. Allow LONER MD to run in the background so the bot does not go offline.", color = Brand.Text, fontSize = 14.sp)
            Spacer(Modifier.height(12.dp))
            SoftButton("Allow background running", {
                ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
            }, Modifier.fillMaxWidth())
        }
        Text("Version ${BuildConfig.VERSION_NAME}", color = Brand.Muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(4.dp))
    }

    if (confirmStop) AlertDialog(
        onDismissRequest = { confirmStop = false },
        title = { Text("Turn the bot off?") },
        text = { Text("Your bot will stop replying until you turn it on again.") },
        confirmButton = { TextButton(onClick = { confirmStop = false; sendToService(ctx, BotService.ACTION_STOP) }) { Text("Turn off", color = Brand.Red) } },
        dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("Keep running") } }
    )
}
