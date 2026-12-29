package com.rota.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ============================ Renkler ============================
object RC {
    val Oled = Color(0xFF05060A)
    val Night = Color(0xFF121416)
    val Default = Color(0xFFD69A83)
    /** 2.0: gün doğumu turuncusu (ana vurgu); Kasa ekosistem teması değiştirebilir. */
    var accent by androidx.compose.runtime.mutableStateOf(Default)
    val Blue: Color get() = accent
    val BlueSoft = Color(0xFFDFAA96)
    val Orange = Color(0xFFCDB07A)
    val BookBlue = Color(0xFF9DB3D6)
    val Purple = Color(0xFFBBA9CF)
    val Pink = Color(0xFFCBA0B4)
    val Green = Color(0xFF94BFAB)
    val Red = Color(0xFFE08A80)
    val Yellow = Color(0xFFCDB07A)
    val Amber = Color(0xFFCDB07A)
    val OnAccent = Color(0xFF0A0C11)
    val palette = listOf(Blue, Orange, BookBlue, Purple, Pink, Green, Red, Yellow, Color(0xFF8FB9B6), Color(0xFFA9BAC4))
    fun tag(i: Int) = palette[((i % palette.size) + palette.size) % palette.size]
}

data class Pal(val bg: Color, val surface: Color, val surface2: Color, val line: Color, val ink: Color, val muted: Color, val dark: Boolean)

val LocalPal = staticCompositionLocalOf { Pal(RC.Night, Color(0xFF1D2023), Color(0xFF24282B), Color(0xFF2C3034), Color(0xFFE6E8E9), Color(0xFF9BA1A5), true) }

@Composable
fun RotaTheme(mode: ThemeMode, fontScale: Float, content: @Composable () -> Unit) {
    val sysDark = isSystemInDarkTheme()
    val pal = when {
        mode == ThemeMode.OLED -> Pal(RC.Oled, Color(0xFF0E1118), Color(0xFF151923), Color(0xFF20252F), Color(0xFFEEF2FF), Color(0xFF858DA2), true)
        mode != ThemeMode.LIGHT -> Pal(RC.Night, Color(0xFF1D2023), Color(0xFF24282B), Color(0xFF2C3034), Color(0xFFE6E8E9), Color(0xFF9BA1A5), true)
        else -> Pal(Color(0xFFF6F4F1), Color.White, Color(0xFFF0ECE6), Color(0xFFE2DCD3), Color(0xFF0A0C11), Color(0xFF5F6474), false)
    }
    val scheme = if (pal.dark) darkColorScheme(primary = RC.Blue, onPrimary = RC.OnAccent, background = pal.bg, surface = pal.surface, onSurface = pal.ink, onBackground = pal.ink,
        surfaceVariant = pal.surface2, onSurfaceVariant = pal.muted, outline = pal.line, error = RC.Red, surfaceContainerHigh = pal.surface2, surfaceContainer = pal.surface, surfaceContainerLow = pal.surface)
    else lightColorScheme(primary = RC.Blue, onPrimary = RC.OnAccent, background = pal.bg, surface = pal.surface, onSurface = pal.ink, onBackground = pal.ink,
        surfaceVariant = pal.surface2, onSurfaceVariant = pal.muted, outline = pal.line, error = RC.Red, surfaceContainerHigh = pal.surface2, surfaceContainer = pal.surface, surfaceContainerLow = pal.surface)
    val d = LocalDensity.current
    CompositionLocalProvider(LocalPal provides pal, LocalDensity provides Density(d.density, d.fontScale * fontScale)) {
        MaterialTheme(colorScheme = scheme, typography = RotaType) { CompositionLocalProvider(LocalContentColor provides pal.ink, content = content) }
    }
}

val Ink @Composable get() = LocalPal.current.ink
val Muted @Composable get() = LocalPal.current.muted

// ============================ Bileşenler ============================
@Composable
fun RCard(modifier: Modifier = Modifier, accent: Color? = null, onClick: (() -> Unit)? = null, pad: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.clip(shape).background(p.surface)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(pad), content = content)
}

@Composable
fun SectionHead(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) Text("$action ›", color = Muted, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onAction).padding(6.dp))
    }
}

@Composable
fun ScreenHeader(title: String, back: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (back != null) IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Geri") } else Spacer(Modifier.width(12.dp))
        Text(title, fontWeight = FontWeight.Bold, fontSize = if (back == null) 28.sp else 20.sp, fontFamily = InterDisplay, letterSpacing = if (back == null) (-0.5).sp else 0.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }
}

@Composable
fun Pill(text: String, selected: Boolean, @Suppress("UNUSED_PARAMETER") color: Color = RC.Blue, icon: ImageVector? = null, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.clip(CircleShape).background(if (selected) p.ink else p.surface)
        .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, Modifier.size(16.dp), tint = if (selected) p.bg else p.muted); Spacer(Modifier.width(6.dp)) }
        Text(text, color = if (selected) p.bg else p.ink, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }
}

@Composable
fun <T> PillRow(options: List<T>, selected: T, label: (T) -> String, color: Color = RC.Blue, onSelect: (T) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
        items(options) { o -> Pill(label(o), o == selected, color) { onSelect(o) } }
    }
}

@Composable
fun Ring(progress: Float, size: Dp, stroke: Dp = 10.dp, color: Color = RC.Blue, color2: Color = RC.Green, content: @Composable () -> Unit = {}) {
    val p = LocalPal.current
    val a by animateFloatAsState(progress.coerceIn(0f, 1f), tween(700), label = "ring")
    Box(Modifier.size(size).semantics { contentDescription = "İlerleme yüzde ${(progress * 100).toInt()}" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            drawArc(p.line, 0f, 360f, false, topLeft = Offset(s / 2, s / 2), size = androidx.compose.ui.geometry.Size(this.size.width - s, this.size.height - s), style = Stroke(s))
            drawArc(Brush.sweepGradient(listOf(color, color2, color)), -90f, 360f * a, false, topLeft = Offset(s / 2, s / 2),
                size = androidx.compose.ui.geometry.Size(this.size.width - s, this.size.height - s), style = Stroke(s, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun Bar(progress: Float, color: Color = RC.Blue, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    val p = LocalPal.current
    val a by animateFloatAsState(progress.coerceIn(0f, 1f), tween(500), label = "bar")
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(p.line)) {
        Box(Modifier.fillMaxWidth(a).fillMaxHeight().clip(CircleShape).background(color))
    }
}

@Composable
fun IconTile(icon: ImageVector, color: Color, size: Dp = 42.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = color, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
fun Empty(icon: ImageVector, title: String, sub: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        IconTile(icon, RC.Blue, 64.dp)
        Spacer(Modifier.height(14.dp))
        Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text(sub, color = Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (action != null && onAction != null) { Spacer(Modifier.height(14.dp)); PrimaryButton(action, onClick = onAction) }
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, color: Color = RC.Blue, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 50.dp), shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = RC.OnAccent)) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, color: Color = RC.Blue, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.heightIn(min = 46.dp), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, color.copy(alpha = 0.6f))) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = color); Spacer(Modifier.width(8.dp)) }
        Text(text, color = color, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, singleLine: Boolean = true, minLines: Int = 1, number: Boolean = false, placeholder: String? = null) {
    OutlinedTextField(value, onChange, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = singleLine, minLines = minLines,
        placeholder = placeholder?.let { { Text(it, color = Muted) } }, shape = RoundedCornerShape(14.dp),
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default)
}

@Composable
fun Stars(value: Int, size: Dp = 26.dp, onChange: ((Int) -> Unit)? = null) {
    Row {
        for (i in 1..5) {
            Icon(if (i <= value) Icons.Rounded.Star else Icons.Rounded.StarBorder, "$i yıldız", tint = if (i <= value) RC.Yellow else Muted,
                modifier = Modifier.size(size).then(if (onChange != null) Modifier.clip(CircleShape).clickable { onChange(if (value == i) 0 else i) } else Modifier))
        }
    }
}

@Composable
fun Row2(icon: ImageVector, title: String, sub: String? = null, tint: Color = RC.Blue, trailing: @Composable (() -> Unit)? = null, onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, tint, 36.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (!sub.isNullOrBlank()) Text(sub, color = Muted, fontSize = 13.sp)
        }
        trailing?.invoke()
    }
}

@Composable
fun Confirm(title: String, text: String, confirm: String = "Sil", danger: Boolean = true, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(text) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm, color = if (danger) RC.Red else RC.Blue) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } })
}

@Composable
fun StatTile(value: String, label: String, icon: ImageVector, color: Color, modifier: Modifier = Modifier) {
    RCard(modifier, pad = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = color, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(8.dp))
            Text(value, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        }
        Text(label, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun BarChart(values: List<Pair<String, Int>>, color: Color = RC.Blue, height: Dp = 120.dp) {
    val max = (values.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
        values.forEach { (l, v) ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                if (v > 0) Text("$v", fontSize = 10.sp, color = Muted)
                Box(Modifier.fillMaxWidth(0.7f).fillMaxHeight((v.toFloat() / max * 0.8f).coerceAtLeast(0.02f)).clip(RoundedCornerShape(6.dp))
                    .background(Brush.verticalGradient(listOf(color, color.copy(alpha = 0.4f)))))
                Text(l, fontSize = 10.sp, color = Muted, maxLines = 1)
            }
        }
    }
}

val Label = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)

// ============================ 2.0 yazı tipleri ============================
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun hanken(k: Int, w: FontWeight) = androidx.compose.ui.text.font.Font(k, w)
val Inter = androidx.compose.ui.text.font.FontFamily(hanken(R.font.hanken_light, FontWeight.Light), hanken(R.font.hanken_regular, FontWeight.Normal), hanken(R.font.hanken_medium, FontWeight.Medium), hanken(R.font.hanken_semibold, FontWeight.SemiBold), hanken(R.font.hanken_bold, FontWeight.Bold))
val InterDisplay = Inter
val RotaType: Typography get() = Typography().let { t -> Typography(
    displayLarge = t.displayLarge.copy(fontFamily = InterDisplay), displayMedium = t.displayMedium.copy(fontFamily = InterDisplay), displaySmall = t.displaySmall.copy(fontFamily = InterDisplay),
    headlineLarge = t.headlineLarge.copy(fontFamily = InterDisplay), headlineMedium = t.headlineMedium.copy(fontFamily = InterDisplay), headlineSmall = t.headlineSmall.copy(fontFamily = InterDisplay),
    titleLarge = t.titleLarge.copy(fontFamily = InterDisplay), titleMedium = t.titleMedium.copy(letterSpacing = 0.sp, fontFamily = Inter), titleSmall = t.titleSmall.copy(letterSpacing = 0.sp, fontFamily = Inter),
    bodyLarge = t.bodyLarge.copy(letterSpacing = 0.sp, fontFamily = Inter), bodyMedium = t.bodyMedium.copy(letterSpacing = 0.sp, fontFamily = Inter), bodySmall = t.bodySmall.copy(letterSpacing = 0.sp, fontFamily = Inter),
    labelLarge = t.labelLarge.copy(letterSpacing = 0.sp, fontFamily = Inter), labelMedium = t.labelMedium.copy(letterSpacing = 0.sp, fontFamily = Inter), labelSmall = t.labelSmall.copy(letterSpacing = 0.sp, fontFamily = Inter)) }

/** Etiket stili: 7.5 pt BÜYÜK HARF karşılığı. */
@Composable
fun Cap(text: String, color: Color = Muted, modifier: Modifier = Modifier) = Text(text.uppercase(TR), color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, fontFamily = Inter, modifier = modifier)
