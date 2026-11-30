package com.rota.app

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.drawText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Sürükle-bırak: uzun bas → hedef alanın üstüne bırak. */
class DropZones<K> { val rects = mutableStateMapOf<K, Rect>(); fun hit(p: Offset) = rects.entries.firstOrNull { it.value.contains(p) }?.key }

@Composable
internal fun <K> DragCard(t: Task, zones: DropZones<K>, onDrop: (K) -> Unit, sub: String? = null, onDragging: (Boolean) -> Unit = {}) {
    var off by remember(t.id) { mutableStateOf(Offset.Zero) }
    var origin by remember(t.id) { mutableStateOf(Offset.Zero) }
    var dragging by remember(t.id) { mutableStateOf(false) }
    val p = LocalPal.current
    Column(Modifier.zIndex(if (dragging) 10f else 0f).offset { IntOffset(off.x.roundToInt(), off.y.roundToInt()) }.fillMaxWidth().padding(vertical = 3.dp)
        .onGloballyPositioned { if (!dragging) origin = it.boundsInRoot().center }
        .clip(RoundedCornerShape(12.dp)).background(if (dragging) p.surface2 else p.surface).border(1.dp, if (dragging) RC.Blue else p.line, RoundedCornerShape(12.dp))
        .pointerInput(t.id) {
            detectDragGesturesAfterLongPress(onDragStart = { dragging = true; onDragging(true) }, onDragEnd = { zones.hit(origin + off)?.let(onDrop); off = Offset.Zero; dragging = false; onDragging(false) },
                onDragCancel = { off = Offset.Zero; dragging = false; onDragging(false) }) { ch, d -> ch.consume(); off += d }
        }.clickable { Nav.go(Route.TaskDetail(t.id)) }.padding(10.dp)) {
        Text(t.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = if (t.status == TaskStatus.DONE) Muted else Ink)
        val line = sub ?: listOfNotNull(t.tags.firstOrNull()?.let { "#$it" }, t.date?.let { Fmt.day(it) }, if (t.estMin > 0) Fmt.dur(t.estMin) else null).joinToString(" · ")
        if (line.isNotBlank()) Text(line, color = Muted, fontSize = 12.sp)
    }
}

// ============================ Kanban panosu ============================
@Composable
fun KanbanScreen(project0: String?) {
    val d = Store.data
    var project by remember { mutableStateOf(project0) }
    val names = (d.projects.filter { !it.archived }.map { it.name } + d.tasks.map { it.project }).filter { it.isNotBlank() }.distinct()
    val tasks = d.tasks.filter { it.status != TaskStatus.ARCHIVED && (project == null || it.project == project) && (it.status == TaskStatus.OPEN || (it.doneAt ?: 0) > now() - 14 * 86_400_000L) }
    val zones = remember { DropZones<String>() }
    val cols = listOf("todo" to "Yapılacak", "doing" to "Sürüyor", "done" to "Bitti")
    fun move(t: Task, col: String) {
        when (col) {
            "done" -> if (t.status != TaskStatus.DONE) Store.toggleDone(t.id)
            else -> { if (t.status == TaskStatus.DONE) Store.toggleDone(t.id); Store.task(t.id)?.let { Store.saveTask(it.copy(kanban = col)) } }
        }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Kanban", back = { Nav.back() }) { IconButton(onClick = { Nav.go(Route.Projects) }) { Icon(Icons.Rounded.FolderOpen, "Projeler") } }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Tümü", project == null) { project = null }
            names.forEach { n -> Pill(n, project == n) { project = n } }
        }
        Text("Kartı uzun basıp başka sütuna sürükle.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            cols.forEach { (k, l) ->
                val list = tasks.filter { t -> when (k) { "done" -> t.status == TaskStatus.DONE; "doing" -> t.status == TaskStatus.OPEN && t.kanban == "doing"; else -> t.status == TaskStatus.OPEN && t.kanban != "doing" } }
                val c = when (k) { "done" -> RC.Green; "doing" -> RC.Amber; else -> RC.Blue }
                Column(Modifier.width(250.dp).fillMaxHeight().onGloballyPositioned { zones.rects[k] = it.boundsInRoot() }.clip(RoundedCornerShape(14.dp)).background(LocalPal.current.surface2.copy(alpha = 0.5f)).padding(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) { Box(Modifier.size(8.dp).clip(CircleShape).background(c)); Cap("  $l", modifier = Modifier.weight(1f)); Text("${list.size}", color = Muted, fontSize = 12.sp) }
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        list.forEach { t -> DragCard(t, zones, { col -> move(t, col) }) }
                        if (k == "todo") TextButton(onClick = { Nav.go(Route.TaskEdit(date = today())) }) { Text("+ Görev", color = RC.Blue) }
                    }
                }
            }
        }
    }
}

// ============================ Eisenhower matrisi ============================
@Composable
fun EisenScreen() {
    val d = Store.data
    val zones = remember { DropZones<Quad>() }
    val open = d.tasks.filter { it.status == TaskStatus.OPEN }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Eisenhower", back = { Nav.back() })
        Text("Acil–önemli dörtlüsü. Kartı uzun basıp başka bölgeye sürükle.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))
        Column(Modifier.weight(1f).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(listOf(Quad.DO, Quad.PLAN), listOf(Quad.DELEGATE, Quad.DROP)).forEach { row ->
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { q ->
                        val c = when (q) { Quad.DO -> RC.Red; Quad.PLAN -> RC.Blue; Quad.DELEGATE -> RC.Amber; Quad.DROP -> Muted }
                        val list = open.filter { Eisen.quad(it) == q }
                        Column(Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { zones.rects[q] = it.boundsInRoot() }.clip(RoundedCornerShape(14.dp)).background(c.copy(alpha = 0.08f)).border(1.dp, c.copy(alpha = 0.4f), RoundedCornerShape(14.dp)).padding(8.dp)) {
                            Text(q.label, fontWeight = FontWeight.Bold, color = c, fontSize = 14.sp); Text("${q.sub} · ${list.size}", color = Muted, fontSize = 11.sp)
                            Column(Modifier.verticalScroll(rememberScrollState()).padding(top = 4.dp)) {
                                list.forEach { t -> DragCard(t, zones, { nq -> val (u, i) = Eisen.flags(nq); Store.saveTask(t.copy(urgent = u, important = i, priority = if (i && t.priority == Priority.LOW) Priority.MID else t.priority)) }, t.date?.let { Fmt.day(it) } ?: "tarihsiz") }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================ Projeler ve mini Gantt ============================
@Composable
fun ProjectsScreen() {
    val d = Store.data
    var add by remember { mutableStateOf(false) }
    val fromTasks = d.tasks.map { it.project }.filter { it.isNotBlank() && d.projects.none { p -> p.name == it } }.distinct()
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Projeler", back = { Nav.back() }) { IconButton(onClick = { add = true }) { Icon(Icons.Rounded.Add, "Proje ekle") } }
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            if (d.projects.isEmpty() && fromTasks.isEmpty()) item { Empty(Icons.Rounded.FolderOpen, "Proje yok", "Bir proje oluştur ya da görevlerde @proje yaz.", "Proje ekle") { add = true } }
            items(d.projects.filter { !it.archived } + fromTasks.map { Project(id = "t:$it", name = it) }, key = { it.id }) { p ->
                val ts = d.tasks.filter { it.project == p.name && it.status != TaskStatus.ARCHIVED }
                val pr = if (ts.isEmpty()) 0f else ts.count { it.status == TaskStatus.DONE }.toFloat() / ts.size
                RCard(Modifier.fillMaxWidth().padding(vertical = 5.dp), onClick = {
                    val real = d.projects.firstOrNull { it.name == p.name } ?: Project(name = p.name, start = ts.mapNotNull { it.date }.minOrNull() ?: today()).also { np -> Store.update { dd -> dd.copy(projects = dd.projects + np) } }
                    Nav.go(Route.ProjectDetail(real.id))
                }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(RC.tag(p.color))); Text("  ${p.name}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); Text("%${(pr * 100).toInt()}", fontWeight = FontWeight.Bold)
                    }
                    Bar(pr, RC.tag(p.color), Modifier.padding(top = 8.dp))
                    Text("${ts.count { it.status == TaskStatus.DONE }}/${ts.size} görev · ${p.milestones.count { it.done }}/${p.milestones.size} kilometre taşı", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
    if (add) {
        var n by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { add = false }, title = { Text("Yeni proje") }, text = { Field(n, { n = it }, "Proje adı") },
            confirmButton = { TextButton(enabled = n.isNotBlank(), onClick = { Store.update { dd -> dd.copy(projects = dd.projects + Project(name = n.trim(), color = dd.projects.size)) }; add = false }) { Text("Oluştur", color = RC.Blue) } },
            dismissButton = { TextButton(onClick = { add = false }) { Text("Vazgeç") } })
    }
}

@Composable
fun ProjectDetailScreen(id: String) {
    val d = Store.data
    val p = d.projects.firstOrNull { it.id == id } ?: return Missing("Proje")
    val ts = d.tasks.filter { it.project == p.name && it.status != TaskStatus.ARCHIVED }
    val pr = if (ts.isEmpty() && p.milestones.isEmpty()) 0f else (ts.count { it.status == TaskStatus.DONE } + p.milestones.count { it.done }).toFloat() / (ts.size + p.milestones.size)
    var ms by remember { mutableStateOf(false) }
    fun save(np: Project) = Store.update { dd -> dd.copy(projects = dd.projects.map { if (it.id == np.id) np else it }) }
    val c = RC.tag(p.color)
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(p.name, back = { Nav.back() }) {
            IconButton(onClick = { Nav.go(Route.Kanban(p.name)) }) { Icon(Icons.Rounded.ViewKanban, "Kanban") }
            IconButton(onClick = { save(p.copy(archived = true)); Nav.back() }) { Icon(Icons.Rounded.Archive, "Arşivle") }
        }
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring(pr, 92.dp, 9.dp, c, RC.Amber) { Text("%${(pr * 100).toInt()}", fontWeight = FontWeight.Black, fontSize = 20.sp) }
                    Column(Modifier.padding(start = 16.dp)) {
                        Text("${ts.count { it.status == TaskStatus.DONE }}/${ts.size} görev", fontWeight = FontWeight.Bold)
                        Text("${Fmt.day(p.start)} → ${p.end?.let { Fmt.day(it) } ?: "bitiş yok"}", color = Muted, fontSize = 13.sp)
                        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Pill("Bitiş −7", false) { save(p.copy(end = (p.end ?: today()) - 7)) }
                            Pill("Bitiş +7", false) { save(p.copy(end = (p.end ?: today()) + 7)) }
                        }
                    }
                }
                SectionHead("Zaman şeridi")
                Gantt(p, ts, c)
                SectionHead("Kilometre taşları", "Ekle") { ms = true }
                if (p.milestones.isEmpty()) Text("Henüz kilometre taşı yok.", color = Muted, fontSize = 13.sp)
                p.milestones.sortedBy { it.day }.forEach { m ->
                    Row(Modifier.fillMaxWidth().clickable { save(p.copy(milestones = p.milestones.map { if (it.id == m.id) it.copy(done = !it.done) else it })) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("◆", color = if (m.done) RC.Green else RC.Amber, fontSize = 16.sp)
                        Text("  ${m.title}", Modifier.weight(1f), color = if (m.done) Muted else Ink)
                        Text(Fmt.day(m.day), color = Muted, fontSize = 12.sp)
                    }
                }
                SectionHead("Görevler", "Kanban") { Nav.go(Route.Kanban(p.name)) }
            }
            items(ts.sortedWith(compareBy<Task> { it.status == TaskStatus.DONE }.thenBy { it.date ?: Long.MAX_VALUE }), key = { it.id }) { TaskRow(it, compact = true) { Nav.go(Route.TaskDetail(it.id)) } }
        }
    }
    if (ms) {
        var n by remember { mutableStateOf("") }; var dd by remember { mutableIntStateOf(7) }
        AlertDialog(onDismissRequest = { ms = false }, title = { Text("Kilometre taşı") }, text = { Column {
            Field(n, { n = it }, "Başlık")
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) { Text("${Fmt.day(today() + dd)}", Modifier.weight(1f)); TextButton(onClick = { dd = (dd - 1).coerceAtLeast(0) }) { Text("−1") }; TextButton(onClick = { dd += 1 }) { Text("+1") }; TextButton(onClick = { dd += 7 }) { Text("+7") } }
        } }, confirmButton = { TextButton(enabled = n.isNotBlank(), onClick = { save(p.copy(milestones = p.milestones + ProjectMilestone(title = n.trim(), day = today() + dd))); ms = false }) { Text("Ekle", color = RC.Blue) } },
            dismissButton = { TextButton(onClick = { ms = false }) { Text("Vazgeç") } })
    }
}

/** Mini Gantt: başlangıçtan bitişe gün şeridi; görevler çubuk, kilometre taşları elmas, bugün çizgi. */
@Composable
private fun Gantt(p: Project, ts: List<Task>, c: Color) {
    val dates = ts.mapNotNull { it.date } + p.milestones.map { it.day } + listOfNotNull(p.end) + p.start + today()
    val a = dates.min(); val b = (dates.max()).coerceAtLeast(a + 7)
    val span = (b - a + 1).toFloat()
    val pal = LocalPal.current
    val rows = ts.filter { it.date != null }.take(10)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(pal.surface).border(1.dp, pal.line, RoundedCornerShape(14.dp)).padding(12.dp)) {
        Row { Text(Fmt.day(a), color = Muted, fontSize = 11.sp, modifier = Modifier.weight(1f)); Text(Fmt.day(b), color = Muted, fontSize = 11.sp) }
        Canvas(Modifier.fillMaxWidth().height((24 + rows.size * 18).dp)) {
            val w = size.width
            fun x(day: Long) = (day - a) / span * w
            drawRect(pal.line, Offset(0f, 8f), androidx.compose.ui.geometry.Size(w, 4f))
            drawRect(c, Offset(x(p.start), 8f), androidx.compose.ui.geometry.Size((x(p.end ?: b) - x(p.start)).coerceAtLeast(4f), 4f))
            p.milestones.forEach { m -> val mx = x(m.day); val path = Path().apply { moveTo(mx, 2f); lineTo(mx + 7f, 10f); lineTo(mx, 18f); lineTo(mx - 7f, 10f); close() }; drawPath(path, if (m.done) RC.Green else RC.Amber) }
            rows.forEachIndexed { i, t ->
                val y = 26f + i * 18.dp.toPx()
                val len = (Planner.dur(t) / 480f).coerceIn(0.6f, 3f) / span * w
                drawRoundRect(if (t.status == TaskStatus.DONE) c.copy(alpha = 0.35f) else c, Offset(x(t.date!!), y), androidx.compose.ui.geometry.Size(len.coerceAtLeast(10f), 10.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(6f))
            }
            drawLine(RC.Blue, Offset(x(today()), 0f), Offset(x(today()), size.height), 2f)
        }
        rows.forEach { Text("· ${it.title}", fontSize = 11.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

// ============================ Hedef ağacı ============================
@Composable
fun GoalTreeScreen() {
    val d = Store.data
    var addTo by remember { mutableStateOf<Goal?>(null) }
    var addRoot by remember { mutableStateOf(false) }
    val roots = d.goals.filter { g -> g.parentId == null || d.goals.none { it.id == g.parentId } }.sortedBy { it.level.ordinal }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Hedef ağacı", back = { Nav.back() }) { IconButton(onClick = { addRoot = true }) { Icon(Icons.Rounded.Add, "Yıllık hedef ekle") } }
        Text("Yıllık → çeyrek → aylık. Her düğümün yüzdesi alt hedeflerden, kilometre taşlarından ve bağlı görevlerden hesaplanır.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            if (roots.isEmpty()) item { Empty(Icons.Rounded.AccountTree, "Hedef yok", "Bir yıllık hedefle başla.", "Yıllık hedef ekle") { addRoot = true } }
            roots.forEach { r -> item(key = r.id) { GoalNode(r, 0, d) { addTo = it } } }
        }
    }
    val parent = addTo
    if (parent != null || addRoot) {
        var n by remember { mutableStateOf("") }
        val lvl = when (parent?.level) { null -> GoalLevel.YEAR; GoalLevel.YEAR -> GoalLevel.QUARTER; GoalLevel.QUARTER -> GoalLevel.MONTH; else -> GoalLevel.FREE }
        AlertDialog(onDismissRequest = { addTo = null; addRoot = false }, title = { Text("${lvl.label} hedef" + (parent?.let { " · ${it.title}" } ?: "")) }, text = { Field(n, { n = it }, "Hedef") },
            confirmButton = { TextButton(enabled = n.isNotBlank(), onClick = {
                val end = when (lvl) { GoalLevel.YEAR -> LocalDate.now().withDayOfYear(LocalDate.now().lengthOfYear()).toEpochDay(); GoalLevel.QUARTER -> today() + 90; GoalLevel.MONTH -> LocalDate.now().withDayOfMonth(LocalDate.now().lengthOfMonth()).toEpochDay(); else -> null }
                Store.saveGoal(Goal(title = n.trim(), parentId = parent?.id, level = lvl, end = end, area = parent?.area ?: ""))
                addTo = null; addRoot = false
            }) { Text("Ekle", color = RC.Blue) } }, dismissButton = { TextButton(onClick = { addTo = null; addRoot = false }) { Text("Vazgeç") } })
    }
}

@Composable
private fun GoalNode(g: Goal, depth: Int, d: RotaData, add: (Goal) -> Unit) {
    val pr = GoalTree.progress(g, d)
    val kids = GoalTree.children(g, d.goals)
    Column(Modifier.padding(start = (depth * 18).dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(LocalPal.current.surface).border(1.dp, if (depth == 0) RC.Blue.copy(alpha = 0.5f) else LocalPal.current.line, RoundedCornerShape(12.dp))
            .clickable { Nav.go(Route.GoalDetail(g.id)) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Ring(pr, 38.dp, 4.dp, RC.Blue, RC.Amber) { Text("${(pr * 100).toInt()}", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                Text(g.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${g.level.label} · ${GoalTree.linkedTasks(g, d)} görev · ${kids.size} alt hedef", color = Muted, fontSize = 12.sp)
            }
            if (g.level != GoalLevel.MONTH && g.level != GoalLevel.FREE || kids.isNotEmpty()) IconButton(onClick = { add(g) }, Modifier.size(32.dp)) { Icon(Icons.Rounded.Add, "Alt hedef", tint = RC.Blue) }
        }
        kids.forEach { GoalNode(it, depth + 1, d, add) }
    }
}

// ============================ 03 Alışkanlıklar, hedefler, yaşam dengesi ============================
@Composable
fun GrowthScreen() {
    val d = Store.data
    val habits = d.habits.filter { !it.archived }
    val m = Balance.minutes(d)
    val lag = Balance.lagging(m)
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("İlerleme", back = { Nav.back() })
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp)) {
            item { Cap("Alışkanlıklar ve hedefler", RC.Blue) }
            items(habits, key = { it.id }) { h ->
                val si = Habits.streak(h, d.habitLogs)
                RCard(Modifier.fillMaxWidth().padding(vertical = 5.dp), onClick = { Nav.go(Route.HabitDetail(h.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(h.emoji.ifBlank { "•" }, fontSize = 20.sp)
                        Column(Modifier.padding(start = 10.dp).weight(1f)) {
                            Text(h.name, fontWeight = FontWeight.Bold)
                            Text(if (h.freq == HabitFreq.WEEKLY) "Haftada ${h.perWeek} gün" else "Her gün" + if (h.target > 1) " · ${fmtNum(h.target)} ${h.unit}" else "", color = Muted, fontSize = 12.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${si.value}", fontFamily = InterDisplay, fontWeight = FontWeight.Black, fontSize = 22.sp, color = RC.Blue)
                            Text("en iyi ${si.best}", color = Muted, fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.height(8.dp)); HeatMap(h, RC.tag(h.color).takeIf { h.color != 0 } ?: RC.Blue)
                    if (h.freq == HabitFreq.DAILY && si.freezesUsed > 0) Text("❄ ${si.freezesUsed} gün dondurmayla korundu · ${si.freezesLeft} hak kaldı", color = RC.BookBlue, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
            if (habits.isEmpty()) item { Empty(Icons.Rounded.Repeat, "Alışkanlık yok", "İlk alışkanlığını ekle.", "Ekle") { Nav.go(Route.HabitEdit()) } }
            item {
                val goals = d.goals.filter { !it.done && (it.parentId == null) }.take(3)
                if (goals.isNotEmpty()) {
                    SectionHead("Hedefler", "Ağaç") { Nav.go(Route.GoalTree) }
                    goals.forEach { g ->
                        val pr = GoalTree.progress(g, d)
                        RCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), onClick = { Nav.go(Route.GoalDetail(g.id)) }) {
                            Row { Text(g.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); Text("%${(pr * 100).toInt()}", fontWeight = FontWeight.Bold, color = RC.Blue) }
                            Text("Bağlı: ${GoalTree.linkedTasks(g, d)} görev · ${d.habits.count { it.goalId == g.id }} alışkanlık", color = Muted, fontSize = 12.sp)
                            GoalTree.children(g, d.goals).take(4).forEach { k -> Text("  └ ${k.title} · %${(GoalTree.progress(k, d) * 100).toInt()}", fontSize = 13.sp, color = Muted) }
                            Bar(pr, RC.Blue, Modifier.padding(top = 8.dp))
                        }
                    }
                }
                SectionHead("Yaşam dengesi")
                RCard(Modifier.fillMaxWidth()) {
                    Radar(m, Modifier.fillMaxWidth().height(230.dp))
                    Text("Son 30 gün · takvim blokları, odak ve tamamlanan görevler", color = Muted, fontSize = 11.sp)
                    if (lag != null) {
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(RC.Amber.copy(alpha = 0.12f)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Bu ay \"$lag\" geride kaldı.", fontWeight = FontWeight.SemiBold)
                                Text("Hafta sonuna bir $lag bloğu ekleyelim mi?", color = Muted, fontSize = 13.sp)
                            }
                            PrimaryButton("Blok ekle", color = RC.Amber) {
                                val day = Fmt.weekendDay()
                                Store.saveBlock(TimeBlock(title = lag, day = day, start = 15 * 60, end = 16 * 60 + 30, color = 7))
                                Snack.show("${Fmt.day(day)} 15:00 · $lag bloğu eklendi")
                            }
                        }
                    }
                }
            }
        }
    }
}

/** GitHub tarzı ısı haritası (20 hafta × 7 gün). */
@Composable
fun HeatMap(h: Habit, c: Color) {
    val grid = remember(Store.data.habitLogs, h.id) { Habits.heat(h, Store.data.habitLogs) }
    val line = LocalPal.current.line
    Canvas(Modifier.fillMaxWidth().height(86.dp)) {
        val cols = grid.size; val gap = 3f
        val cell = minOf((size.width - gap * (cols - 1)) / cols, (size.height - gap * 6) / 7)
        grid.forEachIndexed { w, col -> col.forEachIndexed { dIdx, v ->
            if (v < 0) return@forEachIndexed
            drawRoundRect(if (v == 0f) line else c.copy(alpha = 0.25f + 0.75f * v), Offset(w * (cell + gap), dIdx * (cell + gap)), androidx.compose.ui.geometry.Size(cell, cell), androidx.compose.ui.geometry.CornerRadius(cell / 4))
        } }
    }
}

@Composable
private fun Radar(m: Map<String, Int>, modifier: Modifier) {
    val keys = m.keys.toList().ifEmpty { Store.s.areas }
    val mx = (m.values.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()
    val line = LocalPal.current.line; val muted = Muted
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    Canvas(modifier) {
        val cx = size.width / 2; val cy = size.height / 2; val r = minOf(cx, cy) * 0.72f
        val n = keys.size.coerceAtLeast(3)
        fun pt(i: Int, f: Float) = Offset(cx + r * f * cos(-Math.PI / 2 + 2 * Math.PI * i / n).toFloat(), cy + r * f * sin(-Math.PI / 2 + 2 * Math.PI * i / n).toFloat())
        for (ring in 1..4) { val p = Path(); for (i in 0 until n) { val q = pt(i, ring / 4f); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close(); drawPath(p, line, style = Stroke(1.5f)) }
        val poly = Path(); keys.forEachIndexed { i, k -> val q = pt(i, ((m[k] ?: 0) / mx).coerceAtLeast(0.04f)); if (i == 0) poly.moveTo(q.x, q.y) else poly.lineTo(q.x, q.y) }; poly.close()
        drawPath(poly, RC.Blue.copy(alpha = 0.25f)); drawPath(poly, RC.Blue, style = Stroke(4f))
        keys.forEachIndexed { i, k ->
            val q = pt(i, 1.2f)
            val tl = measurer.measure(k, androidx.compose.ui.text.TextStyle(fontSize = 11.sp, color = muted))
            drawText(tl, topLeft = Offset(q.x - tl.size.width / 2, q.y - tl.size.height / 2))
        }
    }
}

// ============================ Haftalık inceleme sihirbazı ============================
@Composable
fun WeekReviewScreen() {
    val d = Store.data
    val ws = Fmt.weekStart() - if (LocalDate.now().dayOfWeek.value <= 2) 7 else 0
    val we = ws + 6
    var step by remember { mutableIntStateOf(0) }
    var wins by remember { mutableStateOf("") }; var lessons by remember { mutableStateOf("") }
    var score by remember { mutableIntStateOf(0) }
    val focus = remember { mutableStateListOf<String>() }
    val done = d.tasks.filter { it.doneAt?.let { x -> Fmt.dayOf(x) in ws..we } == true }
    val late = d.tasks.filter { it.status == TaskStatus.OPEN && it.date != null && it.date < today() }
    val focusMin = d.focus.filter { it.kind == "focus" && Fmt.dayOf(it.start) in ws..we }.sumOf { it.minutes }
    val habitDays = d.habitLogs.count { it.day in ws..we && it.mark != HabitMark.SKIPPED }
    val pages = d.sessions.filter { Fmt.dayOf(it.start) in ws..we }.sumOf { it.pages }
    val titles = listOf("Geçen hafta", "Geciken görevler", "Kazanımlar ve dersler", "Gelecek hafta", "Puan")
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Haftalık inceleme", back = { Nav.back() }) { Text("${step + 1}/5", color = Muted, modifier = Modifier.padding(end = 12.dp)) }
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { repeat(5) { i -> Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(if (i <= step) RC.Blue else LocalPal.current.line)) } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp)) {
            Text(titles[step], fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 24.sp)
            Text("${Fmt.day(ws)} – ${Fmt.day(we)}", color = Muted, modifier = Modifier.padding(bottom = 14.dp))
            when (step) {
                0 -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile("${done.size}", "Görev bitti", Icons.Rounded.TaskAlt, RC.Blue, Modifier.weight(1f))
                        StatTile(Fmt.dur(focusMin), "Odak", Icons.Rounded.Timer, RC.Amber, Modifier.weight(1f))
                    }
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile("$habitDays", "Alışkanlık günü", Icons.Rounded.Repeat, RC.Green, Modifier.weight(1f))
                        StatTile("$pages", "Sayfa", Icons.AutoMirrored_MenuBook, RC.BookBlue, Modifier.weight(1f))
                    }
                    done.take(12).forEach { Text("✓ ${it.title}", modifier = Modifier.padding(top = 6.dp)) }
                }
                1 -> {
                    if (late.isEmpty()) Text("Geciken görev yok 🎉", color = Muted)
                    late.forEach { t ->
                        RCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), pad = 12.dp) {
                            Text(t.title, fontWeight = FontWeight.SemiBold); Text("${Fmt.day(t.date!!)} · ${t.postponed} kez ertelendi", color = Muted, fontSize = 12.sp)
                            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Pill("Yarın", false) { Store.postpone(t.id, today() + 1) }
                                Pill("Gelecek hafta", false) { Store.postpone(t.id, Fmt.weekStart() + 7) }
                                Pill("Tamam", false) { Store.toggleDone(t.id) }
                                Pill("Arşiv", false) { Store.archiveTask(t.id) }
                            }
                        }
                    }
                }
                2 -> {
                    Field(wins, { wins = it }, "Bu hafta neler iyi gitti?", singleLine = false, minLines = 3)
                    Spacer(Modifier.height(10.dp))
                    Field(lessons, { lessons = it }, "Neyi farklı yaparsın?", singleLine = false, minLines = 3)
                }
                3 -> {
                    Text("Gelecek haftanın odağı: en fazla 3 görev ya da hedef seç.", color = Muted, modifier = Modifier.padding(bottom = 8.dp))
                    val opts = d.goals.filter { !it.done }.map { "g:${it.id}" to "🎯 ${it.title}" } + Planner.suggest(d.tasks.filter { it.status == TaskStatus.OPEN }, Fmt.weekStart() + 7, 2).take(10).map { "t:${it.id}" to it.title }
                    opts.forEach { (k, l) ->
                        val sel = k in focus
                        Row(Modifier.fillMaxWidth().clickable { if (sel) focus.remove(k) else if (focus.size < 3) focus.add(k) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (sel) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, tint = if (sel) RC.Blue else Muted); Text("  $l")
                        }
                    }
                }
                else -> {
                    Text("Haftana kaç puan verirsin?", color = Muted)
                    Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (1..5).forEach { i -> Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(if (score == i) RC.Blue else LocalPal.current.surface2).clickable { score = i }, contentAlignment = Alignment.Center) {
                            Text("$i", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = if (score == i) RC.OnAccent else Ink) } }
                    }
                    val prev = d.weekReviews.sortedByDescending { it.week }.firstOrNull { it.week < ws }
                    if (prev != null) Text("Geçen inceleme: ${prev.score}/5 · ${prev.wins.take(80)}", color = Muted, fontSize = 13.sp)
                }
            }
        }
        Row(Modifier.padding(16.dp).navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (step > 0) GhostButton("Geri", Modifier.weight(1f)) { step-- }
            PrimaryButton(if (step < 4) "İleri" else "İncelemeyi kaydet", Modifier.weight(2f)) {
                if (step < 4) step++ else {
                    Store.update { dd -> dd.copy(weekReviews = dd.weekReviews.filter { it.week != ws } + WeekReview(ws, wins.trim(), lessons.trim(), focus.toList(), score)) }
                    focus.filter { it.startsWith("t:") }.mapNotNull { Store.task(it.removePrefix("t:")) }.forEach { Store.saveTask(it.copy(priority = Priority.HIGH, date = it.date ?: (Fmt.weekStart() + 7))) }
                    Snack.show("Haftalık inceleme kaydedildi"); Nav.back()
                }
            }
        }
    }
}

// ============================ Alıntı duvarı ============================
@Composable
fun QuotesScreen() {
    val d = Store.data
    val quotes = d.bookNotes.filter { it.quote }.sortedByDescending { it.at }
    val daily = quotes.takeIf { it.isNotEmpty() }?.let { it[(today() % it.size).toInt()] }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Alıntı duvarı", back = { Nav.back() })
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            if (daily != null) item {
                RCard(Modifier.fillMaxWidth(), accent = RC.Amber) {
                    Cap("Günün alıntısı", RC.Amber)
                    Text("“${daily.text}”", fontStyle = FontStyle.Italic, fontSize = 19.sp, modifier = Modifier.padding(vertical = 8.dp))
                    Text("— ${Store.book(daily.bookId)?.let { it.title + if (it.author.isNotBlank()) ", ${it.author}" else "" } ?: ""}${daily.page?.let { " · s. $it" } ?: ""}", color = Muted, fontSize = 13.sp)
                    TextButton(onClick = { Share.text("“${daily.text}” — ${Store.book(daily.bookId)?.title ?: ""}") }) { Text("Paylaş", color = RC.Amber) }
                }
                Spacer(Modifier.height(12.dp))
            }
            if (quotes.isEmpty()) item { Empty(Icons.Rounded.FormatQuote, "Henüz alıntı yok", "Kitap ayrıntısında \"Alıntı ekle\" ile biriktir.") }
            items(quotes, key = { it.id }) { q ->
                RCard(Modifier.fillMaxWidth().padding(vertical = 5.dp), onClick = { Nav.go(Route.BookDetail(q.bookId)) }) {
                    Text("“${q.text}”", fontStyle = FontStyle.Italic)
                    Text("${Store.book(q.bookId)?.title ?: "Silinmiş kitap"}${q.page?.let { " · s. $it" } ?: ""}", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}

// ============================ Ayın Rotası hikâyesi ============================
@Composable
fun StoryScreen() {
    val ctx = LocalContext.current
    var ref by remember { mutableLongStateOf(today()) }
    val m = remember(ref, Store.data) { Story.month(ref) }
    val bmp = remember(m) { Story.render(ctx, m) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Ayın Rotası", back = { Nav.back() }) {
            IconButton(onClick = { ref = LocalDate.ofEpochDay(ref).minusMonths(1).toEpochDay() }) { Icon(Icons.Rounded.ChevronLeft, "Önceki ay") }
            IconButton(onClick = { ref = minOf(today(), LocalDate.ofEpochDay(ref).plusMonths(1).toEpochDay()) }) { Icon(Icons.Rounded.ChevronRight, "Sonraki ay") }
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 40.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            Image(bmp.asImageBitmap(), "Ayın Rotası hikâyesi", Modifier.clip(RoundedCornerShape(18.dp)))
        }
        PrimaryButton("Story olarak paylaş", Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), Icons.Rounded.Share) { Story.share(ctx, bmp) }
    }
}

// ============================ Ekosistem ve eşitleme ============================
@Composable
fun ConnectScreen() {
    val ctx = LocalContext.current
    val s = Store.s
    val scope = rememberCoroutineScope()
    var notion by remember { mutableStateOf("") }; var tmdb by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf("") }
    val hasN = Secret.get("notion") != null; val hasT = Secret.get("tmdb") != null
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("Ekosistem ve eşitleme", back = { Nav.back() })
        Group("Notion iki yönlü eşitleme") {
            Text("Durum, puan ve sayfa değişiklikleri Notion \"Okuma Listem\" veritabanına da yazılır; Notion'daki değişiklikler Rota'ya gelir. Notion'da bir entegrasyon oluştur, veritabanını ona bağla ve anahtarı buraya yapıştır. Anahtar telefonda Keystore ile şifreli tutulur.",
                color = Muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
            if (!hasN) Column(Modifier.padding(horizontal = 14.dp)) {
                Field(notion, { notion = it.trim() }, "Notion entegrasyon anahtarı (ntn_… / secret_…)")
                Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("Kaydet", enabled = notion.length > 20) { Secret.put("notion", notion); notion = ""; Store.settings { it.copy(notionSync = true) }; EcoWorker.schedule(ctx) }
                    GhostButton("Entegrasyon aç") { Lock.suppress = true; ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.notion.so/profile/integrations")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            } else {
                Toggle("Otomatik eşitle", "6 saatte bir, internet varken", s.notionSync) { v -> Store.settings { it.copy(notionSync = v) }; EcoWorker.schedule(ctx) }
                Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton(if (busy == "n") "Eşitleniyor…" else "Şimdi eşitle", enabled = busy.isEmpty()) { busy = "n"; scope.launch { Snack.show(runCatching { Notion.sync() }.getOrElse { "Notion: ${it.message}" }); busy = "" } }
                    GhostButton("Anahtarı sil", color = RC.Red) { Secret.put("notion", null); Store.settings { it.copy(notionSync = false) }; EcoWorker.schedule(ctx) }
                }
                Text(if (s.notionLast > 0) "Son eşitleme ${Fmt.stamp(s.notionLast)}${if (Notion.status.isNotBlank()) " · ${Notion.status}" else ""}" else "Henüz eşitlenmedi", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
            }
        }
        Group("Yeni bölüm bildirimi (TMDB)") {
            Text("İzleme listesindeki dizilerin yayın takvimi TMDB'den alınır; yeni bölüm çıktığı gün bildirim gelir.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
            if (!hasT) Column(Modifier.padding(horizontal = 14.dp)) {
                Field(tmdb, { tmdb = it.trim() }, "TMDB API anahtarı ya da okuma jetonu")
                Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("Kaydet", enabled = tmdb.length > 20) { Secret.put("tmdb", tmdb); tmdb = ""; Store.settings { it.copy(tmdbOn = true) }; EcoWorker.schedule(ctx) }
                    GhostButton("Anahtar al") { Lock.suppress = true; ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.themoviedb.org/settings/api")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            } else {
                Toggle("Bildirimler açık", null, s.tmdbOn) { v -> Store.settings { it.copy(tmdbOn = v) }; EcoWorker.schedule(ctx) }
                Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton(if (busy == "t") "Denetleniyor…" else "Şimdi denetle", enabled = busy.isEmpty()) { busy = "t"; scope.launch { Snack.show(runCatching { "${Tmdb.check(ctx)} yeni bölüm" }.getOrElse { "TMDB: ${it.message}" }); busy = "" } }
                    GhostButton("Anahtarı sil", color = RC.Red) { Secret.put("tmdb", null); Store.settings { it.copy(tmdbOn = false) }; EcoWorker.schedule(ctx) }
                }
                Store.data.media.filter { it.nextAir.isNotBlank() }.forEach { Text("📺 ${it.title}: ${it.nextLabel} · ${it.nextAir}", fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)) }
            }
        }
        Group("Derin odak") {
            Toggle("Seyir dikkat dağıtıcıları kapatsın", if (Pk.installed(ctx, Pk.SEYIR)) "Odak süresince engellenir" else "Seyir yüklü değil", s.deepSeyir) { v -> Store.settings { it.copy(deepSeyir = v) } }
            Toggle("Kadraj odak listesini çalsın", if (Pk.installed(ctx, Pk.KADRAJ)) "Odak başlayınca" else "Kadraj yüklü değil", s.deepKadraj) { v -> Store.settings { it.copy(deepKadraj = v) } }
            Text("Varsayılan ortam sesi", fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("Yok", s.ambient.isBlank()) { Store.settings { it.copy(ambient = "") } }
                Ambient.kinds.forEach { (k, l) -> Pill(l, s.ambient == k) { Store.settings { it.copy(ambient = k) } } }
            }
        }
        Group("Uygulamalar arası") {
            Row2(Icons.Rounded.School, "Nüsha sınav planını içe aktar", if (Eco.nushaReady(ctx)) "Hazırlık planı görev olarak gelir" else "Nüsha 2.0 yüklü değil", RC.BookBlue) {
                if (!Eco.nushaReady(ctx)) Snack.show("Nüsha 2.0 gerekli") else Snack.show(runCatching { "${Eco.importNusha(ctx)} görev eklendi" }.getOrElse { "Alınamadı: ${it.message}" })
            }
            Row2(Icons.Rounded.AutoStories, "Gün sonu → İz", if (Eco.izReady(ctx)) "Gün sonu değerlendirmesi İz'e taslak olarak gider" else "İz yüklü değilse metin paylaşılır", RC.Pink) { Eco.sendToIz(ctx) }
            Row2(Icons.Rounded.WbSunny, "Sabah ritüeli hatırlatıcısı", s.ritualReminder?.let { Fmt.time(it) } ?: "Kapalı", RC.Amber) {
                val opts = listOf(null, 7 * 60, 7 * 60 + 30, 8 * 60, 8 * 60 + 30, 9 * 60)
                val nx = opts[(opts.indexOf(s.ritualReminder) + 1) % opts.size]
                Store.settings { it.copy(ritualReminder = nx) }; Ritual.schedule(ctx)
            }
        }
        Text("Rota diğer uygulamalara content://com.rota.app.eco üzerinden yalnızca ekosistem imzasıyla açılır.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(20.dp))
    }
}
