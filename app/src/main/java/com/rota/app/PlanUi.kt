package com.rota.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import java.time.LocalDate
import kotlin.math.roundToInt

object PlanState { var day by mutableLongStateOf(today()); var week by mutableStateOf(false) }

// ============================ 02 Takvim — akıllı zaman bloklama ============================
@Composable
fun PlanScreen() {
    val d = Store.data; val s = d.settings
    val day = PlanState.day
    val ld = LocalDate.ofEpochDay(day)
    val p = LocalPal.current
    val dens = LocalDensity.current
    val hourDp = 64.dp
    val pxPerMin = with(dens) { hourDp.toPx() } / 60f
    val startH = (s.dayStart / 60).coerceIn(0, 12); val endH = ((s.dayEnd + 59) / 60).coerceIn(startH + 4, 24)
    val scroll = rememberScrollState()
    var gridTop by remember { mutableFloatStateOf(0f) }
    var gridLeft by remember { mutableFloatStateOf(0f) }
    var drag by remember { mutableStateOf<Task?>(null) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }
    var edit by remember { mutableStateOf<TimeBlock?>(null) }
    val items = dayItems(day, d)
    val unplanned = AutoPlan.candidates(day, d)
    val lanes = Planner.lanes(items, { it.start }, { it.end })
    val conflicts = lanes.filter { it.third > 1 }.map { it.first }.toSet()

    fun dropAt(t: Task, y: Float) {
        val min = ((y - gridTop + scroll.value) / pxPerMin).toInt() + startH * 60
        val st = ((min / 15) * 15).coerceIn(startH * 60, endH * 60 - 15)
        Store.saveTask(t.copy(date = day, time = st, updated = now()))
        Snack.show("${t.title} · ${Fmt.time(st)}") { Store.saveTask(t) }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 8.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Cap("Takvim", RC.Blue)
                    Text("${Fmt.dow(ld)} ${ld.dayOfMonth}", fontFamily = InterDisplay, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
                }
                IconButton(onClick = { PlanState.day = day - if (PlanState.week) 7 else 1 }) { Icon(Icons.Rounded.ChevronLeft, "Önceki") }
                if (day != today()) TextButton(onClick = { PlanState.day = today() }) { Text("Bugün", color = RC.Blue) }
                IconButton(onClick = { PlanState.day = day + if (PlanState.week) 7 else 1 }) { Icon(Icons.Rounded.ChevronRight, "Sonraki") }
            }
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill("Gün", !PlanState.week) { PlanState.week = false }
                Pill("Hafta", PlanState.week) { PlanState.week = true }
                Pill("Ay", false) { Nav.go(Route.MonthCal) }
                Spacer(Modifier.weight(1f))
                if (!PlanState.week) Pill("Yerleştir", false, icon = Icons.Rounded.AutoAwesome) {
                    val n = AutoPlan.run(day)
                    if (n == 0) Snack.show(if (unplanned.isEmpty()) "Yerleştirilecek görev yok" else "Boş zaman bulunamadı")
                }
            }
            if (AutoPlan.last.isNotEmpty() && AutoPlan.lastDay == day && !PlanState.week) {
                Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(RC.Blue.copy(alpha = 0.14f)).border(1.dp, RC.Blue.copy(alpha = 0.4f), RoundedCornerShape(14.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = RC.Blue)
                    Column(Modifier.padding(start = 10.dp).weight(1f)) {
                        Text("Otomatik yerleştirildi", fontWeight = FontWeight.Bold)
                        Text("${AutoPlan.last.size} görev boş zamanlara, öncelik ve süreye göre", color = Muted, fontSize = 12.sp)
                    }
                    TextButton(onClick = { AutoPlan.undo() }) { Text("Geri al", color = RC.Blue, fontWeight = FontWeight.Bold) }
                }
            }
            if (PlanState.week) { WeekView(day); return@Column }
            // Saat ızgarası
            Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { val r = it.boundsInRoot(); gridTop = r.top; gridLeft = r.left }.verticalScroll(scroll)) {
                Box(Modifier.fillMaxWidth().height(hourDp * (endH - startH)).padding(start = 8.dp, end = 12.dp)) {
                    for (h in startH until endH) {
                        Row(Modifier.offset(y = hourDp * (h - startH)).fillMaxWidth().height(hourDp)) {
                            Text("%02d".format(h), color = Muted, fontSize = 11.sp, modifier = Modifier.width(34.dp))
                            Box(Modifier.weight(1f).height(1.dp).background(p.line))
                        }
                    }
                    // bloklar (çakışanlar yan yana)
                    BoxWithConstraints(Modifier.fillMaxSize().padding(start = 40.dp)) {
                        val w = maxWidth
                        lanes.forEach { (it, lane, n) ->
                            val top = hourDp * ((it.start - startH * 60) / 60f); val hgt = hourDp * ((it.end - it.start) / 60f)
                            val c = when { it in conflicts -> RC.Red; it.task?.auto == true -> RC.Blue; it.block != null -> if (it.block.color != 0) RC.tag(it.block.color) else RC.Amber; else -> RC.BookBlue }
                            val done = it.task?.status == TaskStatus.DONE
                            Column(Modifier.offset(x = w / n * lane, y = top).width(w / n - 3.dp).height(hgt.coerceAtLeast(26.dp))
                                .clip(RoundedCornerShape(10.dp)).background(c.copy(alpha = if (done) 0.10f else 0.20f)).border(if (it in conflicts) 1.5.dp else 1.dp, c.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                                .clickable { if (it.block != null) edit = it.block else it.task?.let { t -> Nav.go(Route.TaskDetail(t.id)) } }.padding(horizontal = 8.dp, vertical = 4.dp)) {
                                Text(it.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (done) Muted else Ink)
                                if (hgt > 36.dp) Text("${Fmt.time(it.start)}${if (it in conflicts) "  ⚠ Çakışma" else ""}", fontSize = 11.sp, color = if (it in conflicts) RC.Red else Muted)
                            }
                        }
                    }
                    // şimdiki zaman çizgisi
                    if (day == today()) {
                        val nm = nowMin()
                        if (nm in startH * 60 until endH * 60) Row(Modifier.offset(y = hourDp * ((nm - startH * 60) / 60f) - 4.dp).fillMaxWidth().padding(start = 30.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(9.dp).clip(RoundedCornerShape(50)).background(RC.Blue)); Box(Modifier.weight(1f).height(2.dp).background(RC.Blue))
                        }
                    }
                }
            }
            // Planlanmamış tepsisi
            Column(Modifier.fillMaxWidth().background(p.surface).border(1.dp, p.line).padding(top = 10.dp, bottom = 12.dp)) {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cap("Planlanmamış · sürükle bırak", modifier = Modifier.weight(1f))
                    IconButton(onClick = { edit = TimeBlock(title = "", day = day, start = ((nowMin() / 30 + 1) * 30).coerceAtMost(22 * 60), end = ((nowMin() / 30 + 3) * 30).coerceAtMost(23 * 60)) }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.Add, "Blok ekle", tint = RC.Blue) }
                }
                if (unplanned.isEmpty()) Text("Tüm görevler takvimde ✓", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    unplanned.forEach { t ->
                        var origin by remember(t.id) { mutableStateOf(Offset.Zero) }
                        Text("${t.title.take(22)} · ${Fmt.dur(Planner.dur(t))}", fontSize = 13.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.onGloballyPositioned { origin = it.boundsInRoot().topLeft }.clip(RoundedCornerShape(8.dp)).background(if (drag?.id == t.id) RC.Blue.copy(alpha = 0.3f) else p.surface2)
                                .border(1.dp, p.line, RoundedCornerShape(8.dp))
                                .pointerInput(t.id) {
                                    detectDragGestures(onDragStart = { o -> drag = t; dragPos = origin + o }, onDragEnd = { drag?.let { dropAt(it, dragPos.y) }; drag = null },
                                        onDragCancel = { drag = null }) { ch, dd -> ch.consume(); dragPos += dd }
                                }
                                .clickable {
                                    val busy = dayItems(day).map { Slot(it.start, it.end) }
                                    val g = Planner.gaps(busy, if (day == today()) maxOf(s.dayStart, (nowMin() / 15 + 1) * 15) else s.dayStart, s.dayEnd).firstOrNull { it.end - it.start >= Planner.dur(t) }
                                    if (g == null) Snack.show("Boş zaman yok") else { Store.saveTask(t.copy(date = day, time = g.start, updated = now())); Snack.show("${t.title} · ${Fmt.time(g.start)}") { Store.saveTask(t) } }
                                }.padding(horizontal = 10.dp, vertical = 8.dp))
                    }
                }
            }
        }
        drag?.let { t ->
            Text(t.title.take(24), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = RC.OnAccent,
                modifier = Modifier.zIndex(5f).offset { IntOffset(dragPos.x.roundToInt() - 40, dragPos.y.roundToInt() - 60) }.clip(RoundedCornerShape(8.dp)).background(RC.Blue).padding(horizontal = 10.dp, vertical = 8.dp))
        }
    }
    edit?.let { b -> BlockEditDialog(b) { edit = null } }
}

@Composable
private fun WeekView(day: Long) {
    val ws = Fmt.weekStart(day); val d = Store.data
    val zones = remember { DropZones<Long>() }
    var dragDay by remember { mutableStateOf<Long?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState(), enabled = dragDay == null).padding(horizontal = 16.dp)) {
        Text("Görevi başka güne taşımak için uzun bas ve o günün üstüne bırak.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 4.dp))
        for (x in ws until ws + 7) {
            val ld = LocalDate.ofEpochDay(x)
            val its = dayItems(x, d).sortedBy { it.start }
            val untimed = d.tasks.filter { it.status == TaskStatus.OPEN && it.date == x && it.time == null }
            val load = (its.sumOf { it.end - it.start } + untimed.sumOf { Planner.dur(it) })
            RCard(Modifier.zIndex(if (dragDay == x) 10f else 0f).fillMaxWidth().padding(vertical = 5.dp).onGloballyPositioned { zones.rects[x] = it.boundsInRoot() },
                accent = if (x == today()) RC.Blue else null, onClick = { PlanState.day = x; PlanState.week = false }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${Fmt.dow(ld, true)} ${ld.dayOfMonth}", fontWeight = FontWeight.Bold, modifier = Modifier.width(70.dp))
                    Bar((load / 600f).coerceAtMost(1f), if (load > 540) RC.Red else RC.Blue, Modifier.weight(1f), 6.dp)
                    Text("  ${Fmt.dur(load)}", color = Muted, fontSize = 12.sp)
                }
                fun move(t: Task, to: Long) {
                    if (to == t.date) return
                    Store.saveTask(t.copy(date = to, updated = now()))
                    Snack.show("${t.title} → ${Nlp.dayName(to)}") { Store.saveTask(t) }
                }
                its.filter { it.task == null }.take(3).forEach { Text("${Fmt.time(it.start)}  ${it.title}", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp)) }
                (its.mapNotNull { it.task } + untimed).forEach { t ->
                    DragCard(t, zones, { to -> move(t, to) }, sub = (t.time?.let { Fmt.time(it) + " · " } ?: "") + Fmt.dur(Planner.dur(t)),
                        onDragging = { dragDay = if (it) x else null })
                }
            }
        }
    }
}

@Composable
fun BlockEditDialog(b0: TimeBlock, dismiss: () -> Unit) {
    var title by remember { mutableStateOf(b0.title) }
    var start by remember { mutableIntStateOf(b0.start) }
    var end by remember { mutableIntStateOf(b0.end) }
    val isNew = Store.data.blocks.none { it.id == b0.id }
    AlertDialog(onDismissRequest = dismiss, title = { Text(if (isNew) "Zaman bloğu" else "Bloğu düzenle") },
        text = { Column {
            Field(title, { title = it }, "Başlık")
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Başla ${Fmt.time(start)}", modifier = Modifier.weight(1f))
                TextButton(onClick = { start = (start - 15).coerceAtLeast(0); if (end <= start) end = start + 15 }) { Text("−15") }
                TextButton(onClick = { start = (start + 15).coerceAtMost(23 * 60 + 30); if (end <= start) end = start + 15 }) { Text("+15") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Bitir ${Fmt.time(end)}", modifier = Modifier.weight(1f))
                TextButton(onClick = { end = (end - 15).coerceAtLeast(start + 15) }) { Text("−15") }
                TextButton(onClick = { end = (end + 15).coerceAtMost(24 * 60) }) { Text("+15") }
            }
            val c = Store.conflicts(b0.day, start, end - start, b0.taskId)
            if (c.isNotEmpty()) Text("⚠ Çakışma: ${c.joinToString()}", color = RC.Red, fontSize = 12.sp)
        } },
        confirmButton = { TextButton(enabled = title.isNotBlank(), onClick = { Store.saveBlock(b0.copy(title = title.trim(), start = start, end = end)); dismiss() }) { Text("Kaydet", color = RC.Blue) } },
        dismissButton = { Row {
            if (!isNew) TextButton(onClick = { Store.deleteBlock(b0.id); dismiss() }) { Text("Sil", color = RC.Red) }
            TextButton(onClick = dismiss) { Text("Vazgeç") }
        } })
}
