package com.rota.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePick(initial: Long?, onDismiss: () -> Unit, onPick: (Long?) -> Unit) {
    val st = rememberDatePickerState(initialSelectedDateMillis = (initial ?: today()) * 86_400_000L)
    DatePickerDialog(onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(st.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() }); onDismiss() }) { Text("Tamam") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } }) {
        DatePicker(st, showModeToggle = true)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePick(initial: Int?, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val i = initial ?: (java.time.LocalTime.now().hour + 1).coerceAtMost(23) * 60
    val st = rememberTimePickerState(i / 60, i % 60, is24Hour = true)
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Saat seç") }, text = { TimePicker(st) },
        confirmButton = { TextButton(onClick = { onPick(st.hour * 60 + st.minute); onDismiss() }) { Text("Tamam") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } })
}

/** Dokunulabilir seçim satırı: "Tarih Seç · 25 Kasım 2026 ›" */
@Composable
fun PickRow(icon: ImageVector, title: String, value: String?, onClear: (() -> Unit)? = null, onClick: () -> Unit) {
    RCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), pad = 0.dp, onClick = onClick) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Muted)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(value ?: "Seçilmedi", color = if (value == null) Muted else Ink, fontSize = 14.sp)
            }
            if (value != null && onClear != null) IconButton(onClick = onClear) { Icon(Icons.Rounded.Close, "Temizle", tint = Muted) }
        }
    }
}

/** Virgülle etiket girişi + mevcut etiketlerden seçim. */
@Composable
fun TagEditor(tags: List<String>, onChange: (List<String>) -> Unit) {
    var input by remember { mutableStateOf("") }
    val all = remember { Store.allTags() }
    Column {
        Text("Etiketler", style = Label, color = Muted, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (tags + all.filter { it !in tags }.take(12)).forEach { t -> Pill("#$t", t in tags) { onChange(if (t in tags) tags - t else tags + t) } }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Field(input, { input = it }, "Yeni etiket", Modifier.weight(1f))
            TextButton(onClick = {
                val n = input.trim().removePrefix("#").replace(" ", "-")
                if (n.isNotBlank() && n !in tags) onChange(tags + n); input = ""
            }) { Text("Ekle") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlowRow(modifier: Modifier = Modifier, horizontalArrangement: Arrangement.Horizontal = Arrangement.Start, verticalArrangement: Arrangement.Vertical = Arrangement.Top, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.FlowRow(modifier, horizontalArrangement = horizontalArrangement, verticalArrangement = verticalArrangement) { content() }
}

fun dayLabel(d: Long?): String? = d?.let { Fmt.day(it) + " · " + Fmt.dow(LocalDate.ofEpochDay(it)) }

@Composable
fun SmallLabel(text: String) = Text(text, style = Label, color = Muted, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))

@Composable
fun MenuItem(text: String, icon: ImageVector, onClick: () -> Unit) =
    DropdownMenuItem(text = { Text(text) }, leadingIcon = { Icon(icon, null) }, onClick = onClick)

@Composable
fun Chipish(text: String, onClick: () -> Unit) {
    Text(text, fontSize = 12.sp, color = RC.Blue, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp))
}
