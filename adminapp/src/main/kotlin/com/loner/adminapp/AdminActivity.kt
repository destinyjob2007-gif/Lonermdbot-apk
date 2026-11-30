package com.loner.adminapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loner.common.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class AdminActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Session.init(this)
        setContent { LonerTheme { AdminRoot() } }
    }
}

@Composable
fun AdminRoot() {
    var loggedIn by remember { mutableStateOf(Session.loggedIn) }
    if (!loggedIn) Login { loggedIn = true } else AdminHome { Session.logout(); loggedIn = false }
}

@Composable
fun Login(onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var hub by remember { mutableStateOf("https://") }
    var token by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    Screen {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Spacer(Modifier.height(30.dp))
            Text("LONER ADMIN", color = Brand.Red, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
            Text("Sign in to your LONER HUB server", color = Brand.Muted, fontSize = 15.sp)
            Spacer(Modifier.height(10.dp))
            Field(hub, { hub = it }, "Server address (https://...)")
            Field(token, { token = it }, "Admin token", password = true)
            if (err.isNotBlank()) Text(err, color = Brand.Amber, fontSize = 14.sp)
            BigButton(if (busy) "Connecting..." else "Connect", {
                busy = true; err = ""
                scope.launch {
                    try { AdminApi.login(hub.trim(), token.trim()); onDone() } catch (e: Throwable) { err = friendlyError(e) }
                    busy = false
                }
            }, Modifier.fillMaxWidth(), enabled = !busy && hub.startsWith("https://") && hub.length > 12 && token.length >= 8)
            Text("The token is the ADMIN_TOKEN you set on the server. It is saved only on this phone.", color = Brand.Muted, fontSize = 13.sp)
        }
    }
}

private data class Tab(val name: String, val icon: ImageVector)

@Composable
fun AdminHome(logout: () -> Unit) {
    val tabs = listOf(Tab("Overview", Icons.Filled.Home), Tab("Users", Icons.Filled.Person), Tab("Reports", Icons.Filled.Warning), Tab("Settings", Icons.Filled.Settings))
    var tab by remember { mutableStateOf(0) }
    Scaffold(
        containerColor = Brand.Bg,
        bottomBar = {
            NavigationBar(containerColor = Brand.Card) {
                tabs.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i, onClick = { tab = i },
                        icon = { Icon(t.icon, contentDescription = t.name) }, label = { Text(t.name, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = Color.White, selectedTextColor = Brand.Red, indicatorColor = Brand.Red, unselectedIconColor = Brand.Muted, unselectedTextColor = Brand.Muted)
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).statusBarsPadding().fillMaxSize()) {
            when (tab) {
                0 -> Overview()
                1 -> UsersTab()
                2 -> ReportsTab()
                else -> SettingsTab(logout)
            }
        }
    }
}

@Composable
fun Overview() {
    var s by remember { mutableStateOf<Stats?>(null) }
    var err by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { while (true) { try { s = AdminApi.stats(); err = "" } catch (e: Throwable) { err = friendlyError(e) }; delay(20_000) } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Title("Overview", "Updates every 20 seconds")
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (err.isNotBlank()) LCard { Text(err, color = Brand.Amber) }
            val st = s
            if (st != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile("Active now", st.active.toString(), Modifier.weight(1f), Brand.Green)
                    StatTile("Bots running", st.running.toString(), Modifier.weight(1f), Brand.Green)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile("Total devices", st.total.toString(), Modifier.weight(1f))
                    StatTile("Numbers linked", st.paired.toString(), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile("New today", st.newToday.toString(), Modifier.weight(1f), Brand.Blue)
                    StatTile("New reports", st.newReports.toString(), Modifier.weight(1f), if (st.newReports > 0) Brand.Amber else Brand.Text)
                }
                if (st.blocked > 0) Text("${st.blocked} blocked device(s)", color = Brand.Muted, fontSize = 13.sp)
            } else if (err.isBlank()) Text("Loading...", color = Brand.Muted)
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
fun UsersTab() {
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf("") }
    var q by remember { mutableStateOf("") }
    var list by remember { mutableStateOf<List<Dev>>(emptyList()) }
    var err by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<Dev?>(null) }
    var refresh by remember { mutableStateOf(0) }
    LaunchedEffect(filter, q, refresh) { delay(250); try { list = AdminApi.devices(filter, q); err = "" } catch (e: Throwable) { err = friendlyError(e) } }
    LaunchedEffect(Unit) { while (true) { delay(30_000); refresh++ } }

    val d = open
    if (d != null) { BackHandler { open = null }; DeviceDetail(d, onBack = { open = null; refresh++ }); return }

    Column(Modifier.fillMaxSize()) {
        Title("Users", "${list.size} shown")
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(q, { q = it }, "Search number, model or id")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((label, f) in listOf("All" to "", "Active" to "active", "Blocked" to "blocked"))
                    FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Brand.Red, selectedLabelColor = Color.White))
            }
            if (err.isNotBlank()) Text(err, color = Brand.Amber, fontSize = 13.sp)
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, key = { it.id }) { x ->
                LCard(Modifier.clickable { open = x }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(if (x.number.isBlank()) "No number yet" else "+${x.number}", color = Brand.Text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        when {
                            x.blocked -> Pill("blocked", Brand.Red)
                            x.active && x.status == "running" -> Pill("running", Brand.Green)
                            x.active -> Pill(x.status, Brand.Amber)
                            else -> Pill("offline", Brand.Muted)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("${x.model}  -  Android ${x.android}", color = Brand.Muted, fontSize = 13.sp)
                    Text("Seen ${ago(x.lastSeen)}  -  app ${x.appVersion}", color = Brand.Muted, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun DeviceDetail(d: Dev, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var blocked by remember { mutableStateOf(d.blocked) }
    var note by remember { mutableStateOf(d.note) }
    var info by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack) { Text("< Back", color = Brand.Muted) }
        Text(if (d.number.isBlank()) "No number yet" else "+${d.number}", color = Brand.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        LCard {
            InfoRow("Model", d.model); InfoRow("Android", d.android); InfoRow("App version", d.appVersion)
            InfoRow("Bot status", if (d.active) d.status else "offline"); InfoRow("Bot uptime", formatUptime(d.uptime))
            InfoRow("Background allowed", when (d.batteryOk) { true -> "yes"; false -> "no"; null -> "unknown" })
            InfoRow("First seen", ago(d.firstSeen)); InfoRow("Last seen", ago(d.lastSeen)); InfoRow("Device id", d.id.take(13) + "...")
        }
        Field(note, { note = it.take(500) }, "Your private note", minLines = 2)
        SoftButton("Save note", { scope.launch { try { AdminApi.setNote(d.id, note); info = "Note saved" } catch (e: Throwable) { info = friendlyError(e) } } })
        BigButton(if (blocked) "Unblock this device" else "Block this device", {
            scope.launch { try { AdminApi.setBlocked(d.id, !blocked); blocked = !blocked; info = if (blocked) "Blocked. Its bot stops at the next check-in." else "Unblocked" } catch (e: Throwable) { info = friendlyError(e) } }
        }, Modifier.fillMaxWidth(), color = if (blocked) Brand.Green else Brand.Red)
        if (info.isNotBlank()) Text(info, color = Brand.Amber, fontSize = 14.sp)
    }
}

@Composable
private fun InfoRow(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(k, color = Brand.Muted, fontSize = 14.sp)
        Text(v.ifBlank { "-" }, color = Brand.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun ReportsTab() {
    var filter by remember { mutableStateOf("new") }
    var list by remember { mutableStateOf<List<Rep>>(emptyList()) }
    var err by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<Rep?>(null) }
    var refresh by remember { mutableStateOf(0) }
    LaunchedEffect(filter, refresh) { try { list = AdminApi.reports(filter); err = "" } catch (e: Throwable) { err = friendlyError(e) } }

    val r = open
    if (r != null) { BackHandler { open = null }; ReportDetail(r, onBack = { open = null; refresh++ }); return }

    Column(Modifier.fillMaxSize()) {
        Title("Reports", "${list.size} shown")
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((label, f) in listOf("New" to "new", "Seen" to "seen", "Fixed" to "fixed", "All" to ""))
                FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Brand.Red, selectedLabelColor = Color.White))
        }
        if (err.isNotBlank()) Text(err, color = Brand.Amber, fontSize = 13.sp, modifier = Modifier.padding(20.dp))
        if (list.isEmpty() && err.isBlank()) Text("No reports here.", color = Brand.Muted, modifier = Modifier.padding(20.dp))
        LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, key = { it.id }) { x ->
                LCard(Modifier.clickable { open = x }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("#${x.id}  ${if (x.number.isBlank()) "unknown number" else "+${x.number}"}", color = Brand.Text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Pill(x.status, when (x.status) { "fixed" -> Brand.Green; "seen" -> Brand.Blue; "wontfix" -> Brand.Muted; else -> Brand.Amber })
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(x.message, color = Brand.Text, fontSize = 14.sp, maxLines = 3)
                    Spacer(Modifier.height(4.dp))
                    Text(ago(x.created), color = Brand.Muted, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun ReportDetail(r: Rep, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var reply by remember { mutableStateOf(r.reply) }
    var status by remember { mutableStateOf(r.status) }
    var info by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    // opening a new report marks it as seen
    LaunchedEffect(Unit) { if (r.status == "new") try { AdminApi.updateReport(r.id, "seen", null); status = "seen" } catch (_: Throwable) {} }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack) { Text("< Back", color = Brand.Muted) }
        Text("Report #${r.id}", color = Brand.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        LCard {
            InfoRow("Number", if (r.number.isBlank()) "" else "+${r.number}"); InfoRow("Contact", r.contact); InfoRow("App version", r.version); InfoRow("Sent", ago(r.created)); InfoRow("Status", status)
        }
        LCard { Text("Message", color = Brand.Muted, fontSize = 12.sp); Spacer(Modifier.height(4.dp)); Text(r.message, color = Brand.Text, fontSize = 15.sp) }
        if (r.log.isNotBlank()) LCard {
            Text("Log lines", color = Brand.Muted, fontSize = 12.sp); Spacer(Modifier.height(4.dp))
            Text(r.log, color = Brand.Text, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
        Field(reply, { reply = it.take(2000) }, "Your reply (the user sees it in their app)", minLines = 3)
        BigButton("Send reply", { scope.launch { try { AdminApi.updateReport(r.id, null, reply); info = "Reply saved" } catch (e: Throwable) { info = friendlyError(e) } } }, Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((label, st) in listOf("Seen" to "seen", "Fixed" to "fixed", "Won't fix" to "wontfix"))
                SoftButton(label, { scope.launch { try { AdminApi.updateReport(r.id, st, null); status = st; info = "Marked $label" } catch (e: Throwable) { info = friendlyError(e) } } }, Modifier.weight(1f))
        }
        SoftButton("Delete this report", { confirmDelete = true })
        if (info.isNotBlank()) Text(info, color = Brand.Amber, fontSize = 14.sp)
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete this report?") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; scope.launch { try { AdminApi.deleteReport(r.id); onBack() } catch (e: Throwable) { info = friendlyError(e) } } }) { Text("Delete", color = Brand.Red) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
    )
}

@Composable
fun SettingsTab(logout: () -> Unit) {
    val scope = rememberCoroutineScope()
    var vals by remember { mutableStateOf(mapOf("announcement" to "", "latestVersion" to "", "minVersion" to "", "updateUrl" to "")) }
    var info by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { try { vals = AdminApi.settings() } catch (e: Throwable) { info = friendlyError(e) } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Title("Settings", Session.hubUrl)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(vals["announcement"] ?: "", { vals = vals + ("announcement" to it) }, "Announcement shown in every user's app", minLines = 3)
            Field(vals["latestVersion"] ?: "", { vals = vals + ("latestVersion" to it) }, "Latest app version (e.g. 1.0.1)")
            Field(vals["updateUrl"] ?: "", { vals = vals + ("updateUrl" to it) }, "Download link for the new version")
            BigButton("Save", { scope.launch { try { AdminApi.saveSettings(vals); info = "Saved" } catch (e: Throwable) { info = friendlyError(e) } } }, Modifier.fillMaxWidth())
            if (info.isNotBlank()) Text(info, color = Brand.Amber, fontSize = 14.sp)
            Spacer(Modifier.height(16.dp))
            SoftButton("Log out", logout)
            Spacer(Modifier.height(20.dp))
        }
    }
}
