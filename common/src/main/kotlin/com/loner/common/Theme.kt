package com.loner.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Brand {
    val Bg = Color(0xFF0D1015)
    val Card = Color(0xFF171B22)
    val Card2 = Color(0xFF1F2530)
    val Line = Color(0xFF2A3140)
    val Text = Color(0xFFF2F4F8)
    val Muted = Color(0xFF8E98AB)
    val Red = Color(0xFFE5383B)
    val Green = Color(0xFF2ECC71)
    val Amber = Color(0xFFF5B83D)
    val Blue = Color(0xFF4C8DFF)
}

@Composable
fun LonerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Brand.Red, onPrimary = Color.White,
            secondary = Brand.Green, background = Brand.Bg, onBackground = Brand.Text,
            surface = Brand.Card, onSurface = Brand.Text,
            surfaceVariant = Brand.Card2, onSurfaceVariant = Brand.Muted,
            outline = Brand.Line, error = Brand.Red
        ),
        typography = Typography(),
        content = content
    )
}

@Composable
fun Screen(content: @Composable ColumnScope.() -> Unit) {
    Surface(color = Brand.Bg, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), content = content)
    }
}

@Composable
fun LCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Brand.Card),
        border = BorderStroke(1.dp, Brand.Line)
    ) { Column(Modifier.padding(16.dp), content = content) }
}

@Composable
fun Pill(text: String, color: Color) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, accent: Color = Brand.Text) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Brand.Card),
        border = BorderStroke(1.dp, Brand.Line)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(value, color = accent, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(label, color = Brand.Muted, fontSize = 13.sp)
        }
    }
}

@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = Brand.Red) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White, disabledContainerColor = Brand.Card2, disabledContentColor = Brand.Muted)
    ) { Text(text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp) }
}

@Composable
fun SoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick, enabled = enabled, modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Brand.Line),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Brand.Text)
    ) { Text(text, fontSize = 14.sp) }
}

@Composable
fun Title(text: String, sub: String? = null) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
        Text(text, color = Brand.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        if (sub != null) Text(sub, color = Brand.Muted, fontSize = 14.sp)
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, minLines: Int = 1, password: Boolean = false, enabled: Boolean = true) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, modifier = modifier.fillMaxWidth(),
        minLines = minLines, enabled = enabled, shape = RoundedCornerShape(14.dp),
        visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Brand.Red, unfocusedBorderColor = Brand.Line,
            focusedLabelColor = Brand.Red, cursorColor = Brand.Red
        )
    )
}

fun ago(epochSeconds: Long): String {
    if (epochSeconds <= 0) return "never"
    val d = System.currentTimeMillis() / 1000 - epochSeconds
    return when {
        d < 60 -> "just now"
        d < 3600 -> "${d / 60} min ago"
        d < 86400 -> "${d / 3600} h ago"
        else -> "${d / 86400} d ago"
    }
}

fun formatUptime(sec: Long): String {
    if (sec <= 0) return "-"
    val h = sec / 3600; val m = (sec % 3600) / 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}
