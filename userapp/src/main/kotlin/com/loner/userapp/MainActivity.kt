package com.loner.userapp

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.loner.common.*
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        setContent { LonerTheme { Root() } }
    }
}

fun batteryOk(ctx: Context) =
    (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)

fun sendToService(ctx: Context, action: String) {
    ContextCompat.startForegroundService(ctx, Intent(ctx, BotService::class.java).setAction(action))
}

@Composable
fun Root() {
    var consent by remember { mutableStateOf(Prefs.consent) }
    var tab by remember { mutableStateOf("home") }
    val ctx = LocalContext.current

    // Tell the server this app is open (also fetches the announcement). The service does the same while the bot runs.
    LaunchedEffect(consent) {
        if (consent) while (true) {
            try { Hub.heartbeat(batteryOk(ctx)) } catch (_: Throwable) {}
            delay(60_000)
        }
    }
    // Come back after the phone killed the app: resume if the user had the bot on.
    LaunchedEffect(consent) {
        if (consent && Prefs.wantRunning && BotRuntime.status.value == "stopped") sendToService(ctx, BotService.ACTION_START)
    }

    if (!consent) { Consent { Prefs.consent = true; consent = true }; return }
    BackHandler(enabled = tab != "home") { tab = "home" }

    Surface(color = Brand.Bg, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Box(Modifier.weight(1f)) {
                when (tab) {
                    "link" -> PairScreen()
                    "logs" -> LogsScreen()
                    "report" -> ReportScreen()
                    else -> HomeScreen { tab = it }
                }
            }
            NavigationBar(containerColor = Brand.Card, tonalElevation = 0.dp) {
                val items = listOf(
                    Triple("home", "Home", Icons.Filled.Home),
                    Triple("link", "Number", Icons.Filled.Phone),
                    Triple("logs", "Logs", Icons.Filled.List),
                    Triple("report", "Report", Icons.Filled.Warning)
                )
                for ((id, label, icon) in items) NavigationBarItem(
                    selected = tab == id, onClick = { tab = id },
                    icon = { Icon(icon, contentDescription = label) },
                    label = { Text(label, fontSize = 11.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color.White, selectedTextColor = Brand.Red,
                        indicatorColor = Brand.Red, unselectedIconColor = Brand.Muted, unselectedTextColor = Brand.Muted
                    )
                )
            }
        }
    }
}

@Composable
fun Consent(onAccept: () -> Unit) {
    Screen {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(22.dp)) {
            Spacer(Modifier.height(28.dp))
            Text("LONER MD", color = Brand.Red, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            Text("Your own WhatsApp bot, running on this phone.", color = Brand.Muted, fontSize = 15.sp)
            Spacer(Modifier.height(26.dp))
            LCard {
                Text("What the app shares", color = Brand.Text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.height(10.dp))
                for (t in listOf("Your phone model and Android version", "The app version", "The WhatsApp number you link", "Whether the bot is running, and for how long", "A bug report, only when you press Send"))
                    Text("•  $t", color = Brand.Text, fontSize = 14.sp, modifier = Modifier.padding(vertical = 2.dp))
                Spacer(Modifier.height(10.dp))
                Text("Your chats are never sent anywhere. The bot runs on your phone only.", color = Brand.Muted, fontSize = 13.sp)
            }
            Spacer(Modifier.height(14.dp))
            LCard {
                Text("Good to know", color = Brand.Text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.height(8.dp))
                Text("WhatsApp does not officially allow bots on personal numbers, so there is a small risk of a number being restricted. You use the bot at your own risk.", color = Brand.Muted, fontSize = 14.sp)
            }
        }
        BigButton("I understand, continue", onAccept, Modifier.fillMaxWidth().padding(20.dp))
    }
}
