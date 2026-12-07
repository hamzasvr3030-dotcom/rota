package com.rota.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

object TasksTab {
    /** 0 görevler, 1 alışkanlıklar, 2 hedefler */
    var mode by mutableIntStateOf(0)
    var view by mutableStateOf(TaskView.TODAY)
    var sort by mutableStateOf(TaskSort.DATE)
    var cat by mutableStateOf<String?>(null)
    var tag by mutableStateOf<String?>(null)
    var prio by mutableStateOf<Priority?>(null)
}

@Composable
fun TasksScreen() {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Görevler") {
            IconButton(onClick = { Nav.go(Route.Kanban()) }) { Icon(Icons.Rounded.ViewKanban, "Kanban") }
            IconButton(onClick = { Nav.go(Route.Eisen) }) { Icon(Icons.Rounded.GridView, "Eisenhower") }
            IconButton(onClick = { Nav.go(Route.Focus()) }) { Icon(Icons.Rounded.Timer, "Odak") }
            FilledIconButton(onClick = {
                when (TasksTab.mode) { 0 -> Nav.go(Route.TaskEdit(date = if (TasksTab.view == TaskView.PENDING) null else today())); 1 -> Nav.go(Route.HabitEdit()); else -> Nav.go(Route.GoalEdit()) }
            }, colors = IconButtonDefaults.filledIconButtonColors(containerColor = RC.Blue)) { Icon(Icons.Rounded.Add, "Ekle", tint = RC.OnAccent) }
            Spacer(Modifier.width(8.dp))
        }
        Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(LocalPal.current.surface2).padding(4.dp)) {
            listOf("Görevler", "Alışkanlıklar", "Hedefler").forEachIndexed { i, l ->
                Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (TasksTab.mode == i) RC.Blue else Color.Transparent).clickable { TasksTab.mode = i }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                    Text(l, color = if (TasksTab.mode == i) RC.OnAccent else Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        when (TasksTab.mode) { 0 -> TaskList(); 1 -> HabitList(); else -> GoalList() }
    }
}

@Composable
private fun TaskList() {
    val d = Store.data
    var selected by remember { mutableStateOf(setOf<String>()) }
    var sortMenu by remember { mutableStateOf(false) }
    var filterSheet by remember { mutableStateOf(false) }
    var bulkDate by remember { mutableStateOf(false) }
    var confirmDel by remember { mutableStateOf(false) }
    val base = Tasks.inView(TasksTab.view, d.tasks)
    val list = Tasks.sort(base.filter { t ->
        (TasksTab.cat == null || t.category == TasksTab.cat) && (TasksTab.tag == null || TasksTab.tag in t.tags) && (TasksTab.prio == null || t.priority == TasksTab.prio)
    }, TasksTab.sort)

    PillRow(TaskView.entries, TasksTab.view, { it.label }) { TasksTab.view = it; selected = emptySet() }
    Spacer(Modifier.height(10.dp))
    if (TasksTab.view == TaskView.TODAY || TasksTab.view == TaskView.WEEK) {
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("${base.count { it.status == TaskStatus.DONE }}", "Tamamlandı", Icons.Rounded.CheckCircle, RC.Green, Modifier.weight(1f))
            StatTile("${base.count { it.status == TaskStatus.OPEN }}", "Kalan", Icons.Rounded.Schedule, RC.Orange, Modifier.weight(1f))
            StatTile("${base.count { it.priority == Priority.HIGH && it.status == TaskStatus.OPEN }}", "Önemli", Icons.Rounded.Star, RC.Yellow, Modifier.weight(1f))
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (selected.isNotEmpty()) {
            Text("${selected.size} seçili", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 4.dp))
            IconButton(onClick = { selected.forEach { id -> if (Store.task(id)?.status == TaskStatus.OPEN) Store.toggleDone(id) }; Snack.show("${selected.size} görev tamamlandı"); selected = emptySet() }) { Icon(Icons.Rounded.DoneAll, "Tamamla") }
            IconButton(onClick = { bulkDate = true }) { Icon(Icons.Rounded.EventRepeat, "Ertele") }
            IconButton(onClick = { selected.forEach { Store.archiveTask(it) }; Snack.show("Arşivlendi"); selected = emptySet() }) { Icon(Icons.Rounded.Archive, "Arşivle") }
            IconButton(onClick = { confirmDel = true }) { Icon(Icons.Rounded.Delete, "Sil", tint = RC.Red) }
            IconButton(onClick = { selected = emptySet() }) { Icon(Icons.Rounded.Close, "Seçimi bırak") }
        } else {
            val filters = listOfNotNull(TasksTab.cat, TasksTab.tag?.let { "#$it" }, TasksTab.prio?.label)
            Text(if (filters.isEmpty()) "${list.size} görev" else "Filtre: " + filters.joinToString(), color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f).padding(start = 4.dp))
            if (filters.isNotEmpty()) Chipish("Temizle") { TasksTab.cat = null; TasksTab.tag = null; TasksTab.prio = null }
            IconButton(onClick = { filterSheet = true }) { Icon(Icons.Rounded.FilterList, "Filtrele") }
            Box {
                IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, "Sırala") }
                DropdownMenu(sortMenu, { sortMenu = false }) {
                    TaskSort.entries.forEach { s -> DropdownMenuItem({ Text(s.label + if (TasksTab.sort == s) "  ✓" else "") }, { TasksTab.sort = s; sortMenu = false }) }
                }
            }
        }
    }
    if (list.isEmpty()) {
        when (TasksTab.view) {
            TaskView.TODAY -> Empty(Icons.Rounded.WbSunny, "Bugün için görev yok", "Rotanı çizmek için bir görev ekle.", "Görev ekle") { Nav.go(Route.TaskEdit(date = today())) }
            TaskView.PENDING -> Empty(Icons.Rounded.Inbox, "Bekleyen görev yok", "Tarihsiz görevler burada toplanır.")
            TaskView.ARCHIVE -> Empty(Icons.Rounded.Archive, "Arşiv boş", "Arşivlediğin görevler burada saklanır.")
            else -> Empty(Icons.Rounded.TaskAlt, "Burada görev yok", "Filtreleri değiştirmeyi ya da yeni görev eklemeyi dene.")
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 90.dp)) {
        if (TasksTab.view == TaskView.WEEK || TasksTab.view == TaskView.PLANNED) {
            list.groupBy { it.date }.toSortedMap(compareBy { it ?: Long.MAX_VALUE }).forEach { (day, ts) ->
                item(key = "h$day") { Text(dayLabel(day) ?: "Tarihsiz", style = Label, color = if (day == today()) RC.Blue else Muted, modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp)) }
                items(ts, key = { it.id }) { t -> TaskCardRow(t, selected) { selected = it } }
            }
        } else items(list, key = { it.id }) { t -> TaskCardRow(t, selected) { selected = it } }
        item {
            RCard(Modifier.fillMaxWidth().padding(top = 8.dp), onClick = { Nav.go(Route.TaskEdit(date = if (TasksTab.view == TaskView.PENDING) null else today())) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(RC.Blue), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, null, tint = RC.OnAccent) }
                    Text("Yeni Görev Ekle", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 12.dp).weight(1f))
                    Icon(Icons.Rounded.ChevronRight, null, tint = Muted)
                }
            }
        }
    }
    if (filterSheet) TaskFilterSheet { filterSheet = false }
    if (bulkDate) DatePick(today() + 1, { bulkDate = false }) { day -> if (day != null) { selected.forEach { Store.postpone(it, day) }; Snack.show("${selected.size} görev ${Fmt.day(day)} gününe taşındı"); selected = emptySet() } }
    if (confirmDel) Confirm("Seçilenleri sil", "${selected.size} görev çöp kutusuna taşınacak (30 gün içinde geri alınabilir).", onDismiss = { confirmDel = false }) {
        selected.forEach { Store.deleteTask(it) }; selected = emptySet()
    }
}

@Composable
private fun TaskCardRow(t: Task, selected: Set<String>, setSel: (Set<String>) -> Unit) {
    val p = LocalPal.current
    val hi = t.priority == Priority.HIGH && t.status == TaskStatus.OPEN
    Box(Modifier.padding(vertical = 3.dp).clip(RoundedCornerShape(16.dp)).background(if (hi) RC.Orange.copy(alpha = 0.10f) else p.surface)
        .border(1.dp, if (hi) RC.Orange.copy(alpha = 0.5f) else p.line, RoundedCornerShape(16.dp))) {
        TaskRow(t, selected = t.id in selected,
            onLongClick = { setSel(if (t.id in selected) selected - t.id else selected + t.id) },
            onClick = if (selected.isNotEmpty()) ({ setSel(if (t.id in selected) selected - t.id else selected + t.id) }) else null)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskFilterSheet(dismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = dismiss, containerColor = LocalPal.current.surface) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState())) {
            Text("Filtrele", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            SmallLabel("Kategori")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("Hepsi", TasksTab.cat == null) { TasksTab.cat = null }
                (Store.s.categories + Store.data.tasks.map { it.category }).filter { it.isNotBlank() }.distinct().forEach { c -> Pill(c, TasksTab.cat == c, RC.Orange) { TasksTab.cat = c } }
            }
            SmallLabel("Öncelik")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("Hepsi", TasksTab.prio == null) { TasksTab.prio = null }
                Priority.entries.reversed().forEach { pr -> Pill(pr.label, TasksTab.prio == pr) { TasksTab.prio = pr } }
            }
            val tags = Store.allTags()
            if (tags.isNotEmpty()) {
                SmallLabel("Etiket")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("Hepsi", TasksTab.tag == null) { TasksTab.tag = null }
                    tags.forEach { t -> Pill("#$t", TasksTab.tag == t, RC.Purple) { TasksTab.tag = t } }
                }
            }
            Spacer(Modifier.height(18.dp))
            PrimaryButton("Uygula", Modifier.fillMaxWidth(), onClick = dismiss)
        }
    }
}

// ============================ Görev oluştur / düzenle ============================
@Composable
fun TaskEditScreen(id: String?, presetDate: Long?, fromTemplate: String?) {
    val existing = id?.let { Store.task(it) }
    val tpl = fromTemplate?.let { tid -> Store.data.templates.firstOrNull { it.id == tid } }
    var t by remember { mutableStateOf(existing ?: tpl?.task?.copy(id = newId(), date = presetDate, created = now()) ?: Task(title = "", date = presetDate)) }
    var datePick by remember { mutableStateOf(false) }
    var timePick by remember { mutableStateOf(false) }
    var subInput by remember { mutableStateOf("") }
    var depPick by remember { mutableStateOf(false) }
    var tplName by remember { mutableStateOf<String?>(null) }
    val conflicts = remember(t.date, t.time, t.estMin) { if (t.date != null && t.time != null) Store.conflicts(t.date!!, t.time!!, t.estMin, t.id) else emptyList() }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(if (existing == null) "Yeni Görev" else "Görevi düzenle", back = { Nav.back() }) {
            if (existing == null && Store.data.templates.isNotEmpty()) TextButton(onClick = { Nav.go(Route.Templates) }) { Text("Şablonlar") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            if (existing == null) Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Ring(1f, 72.dp, 6.dp) { Icon(Icons.Rounded.Check, null, tint = RC.Blue, modifier = Modifier.size(36.dp)) }
                Text("Yeni bir görev oluştur", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 8.dp))
                Text("Hedeflerine bir adım daha yaklaş!", color = Muted, fontSize = 13.sp)
            }
            Field(t.title, { t = t.copy(title = it) }, "Görev başlığı", placeholder = "Örn: Kitap oku")
            Spacer(Modifier.height(8.dp))
            Field(t.desc, { t = t.copy(desc = it) }, "Açıklama (isteğe bağlı)", singleLine = false, minLines = 2)
            Spacer(Modifier.height(6.dp))
            PickRow(Icons.Rounded.CalendarMonth, "Tarih seç", dayLabel(t.date), onClear = { t = t.copy(date = null, time = null) }) { datePick = true }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chipish("Bugün") { t = t.copy(date = today()) }; Chipish("Yarın") { t = t.copy(date = today() + 1) }
                Chipish("Hafta sonu") { t = t.copy(date = Fmt.weekendDay()) }; Chipish("Tarihsiz") { t = t.copy(date = null, time = null) }
            }
            PickRow(Icons.Rounded.Schedule, "Saat seç", t.time?.let { Fmt.time(it) }, onClear = { t = t.copy(time = null, remindBefore = null) }) { if (t.date == null) t = t.copy(date = today()); timePick = true }
            if (conflicts.isNotEmpty()) Text("⚠ Çakışma: " + conflicts.joinToString(), color = RC.Orange, fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp))

            SmallLabel("Öncelik seviyesi")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Priority.entries.forEach { pr ->
                    val c = when (pr) { Priority.LOW -> RC.Green; Priority.MID -> RC.Orange; Priority.HIGH -> RC.Red }
                    Pill(pr.label, t.priority == pr, c, Modifier.weight(1f)) { t = t.copy(priority = pr) }
                }
            }
            SmallLabel("Bağlam (kategori)")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Store.s.categories.forEach { c -> Pill(c, t.category == c, RC.Orange) { t = t.copy(category = if (t.category == c) "" else c) } }
            }
            TagEditor(t.tags) { t = t.copy(tags = it) }

            SmallLabel("Alt görevler")
            t.subtasks.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(s.done, { v -> t = t.copy(subtasks = t.subtasks.map { if (it.id == s.id) it.copy(done = v) else it }) })
                    Text(s.title, Modifier.weight(1f))
                    IconButton(onClick = { t = t.copy(subtasks = t.subtasks - s) }) { Icon(Icons.Rounded.Close, "Kaldır", tint = Muted) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Field(subInput, { subInput = it }, "Alt görev ekle", Modifier.weight(1f))
                TextButton(onClick = { if (subInput.isNotBlank()) { t = t.copy(subtasks = t.subtasks + Subtask(title = subInput.trim())); subInput = "" } }) { Text("Ekle") }
            }

            SmallLabel("Tekrar")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Repeat.entries.forEach { r -> Pill(r.label, t.repeat == r) { t = t.copy(repeat = r, date = t.date ?: if (r != Repeat.NONE) today() else null) } }
            }
            if (t.repeat == Repeat.CUSTOM) Field(t.repeatEvery.toString(), { t = t.copy(repeatEvery = it.filter(Char::isDigit).take(3).toIntOrNull() ?: 1) }, "Kaç günde bir", number = true)

            SmallLabel("Hatırlatma")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(null to "Yok", 0 to "Zamanında", 10 to "10 dk önce", 30 to "30 dk önce", 60 to "1 saat önce", 1440 to "1 gün önce").forEach { (v, l) ->
                    Pill(l, t.remindBefore == v) { t = t.copy(remindBefore = v, time = t.time ?: if (v != null) 9 * 60 else null, date = t.date ?: if (v != null) today() else null) }
                }
            }
            if (t.remindBefore != null && t.time == null) Text("Saat seçilmediği için 09:00 kullanılacak.", color = Muted, fontSize = 12.sp)

            SmallLabel("Konuma göre hatırlat")
            PlacePicker(t.place) { t = t.copy(place = it) }

            SmallLabel("Süre")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(if (t.estMin > 0) t.estMin.toString() else "", { t = t.copy(estMin = it.filter(Char::isDigit).take(4).toIntOrNull() ?: 0) }, "Tahmini (dk)", Modifier.weight(1f), number = true)
                Field(if (t.actualMin > 0) t.actualMin.toString() else "", { t = t.copy(actualMin = it.filter(Char::isDigit).take(4).toIntOrNull() ?: 0) }, "Gerçek (dk)", Modifier.weight(1f), number = true)
            }

            SmallLabel("Proje / hedef")
            val projects = (Store.data.goals.map { it.title } + Store.data.tasks.map { it.project }).filter { it.isNotBlank() }.distinct()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                projects.forEach { pj -> Pill(pj, t.project == pj, RC.Yellow) { t = t.copy(project = if (t.project == pj) "" else pj) } }
            }
            Field(t.project, { t = t.copy(project = it) }, "Proje adı (yeni)")

            SmallLabel("Bağımlılık")
            Text(if (t.dependsOn.isEmpty()) "Bu görev başka bir göreve bağlı değil." else "Önce bitmeli: " + t.dependsOn.mapNotNull { Store.task(it)?.title }.joinToString(), color = Muted, fontSize = 13.sp)
            TextButton(onClick = { depPick = true }) { Text("Bağımlılık seç") }

            Field(t.link, { t = t.copy(link = it) }, "Bağlantı (isteğe bağlı)")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(t.fav, { t = t.copy(fav = it) }); Text("Favori")
                Spacer(Modifier.width(16.dp))
                Checkbox(t.pinned, { t = t.copy(pinned = it) }); Text("Sabitle")
            }
            TextButton(onClick = { tplName = t.title }) { Icon(Icons.Rounded.ContentCopy, null); Text("  Şablon olarak kaydet") }
            Spacer(Modifier.height(80.dp))
        }
        val ctx = LocalContext.current
        PrimaryButton("Kaydet", Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), icon = Icons.Rounded.Check, enabled = t.title.isNotBlank()) {
            Store.saveTask(t.copy(title = t.title.trim()))
            Reminders.schedule(ctx, t)
            Snack.show(if (existing == null) "Görev eklendi" else "Kaydedildi")
            Nav.back()
        }
    }
    if (datePick) DatePick(t.date, { datePick = false }) { t = t.copy(date = it) }
    if (timePick) TimePick(t.time, { timePick = false }) { t = t.copy(time = it) }
    if (depPick) DependencyDialog(t, { depPick = false }) { t = t.copy(dependsOn = it) }
    tplName?.let { n ->
        AlertDialog(onDismissRequest = { tplName = null }, title = { Text("Şablon adı") }, text = { Field(n, { tplName = it }, "Ad") },
            confirmButton = { TextButton(onClick = { Store.update { d -> d.copy(templates = d.templates + TaskTemplate(name = n.ifBlank { "Şablon" }, task = t.copy(date = null, time = null))) }; Snack.show("Şablon kaydedildi"); tplName = null }) { Text("Kaydet") } },
            dismissButton = { TextButton(onClick = { tplName = null }) { Text("Vazgeç") } })
    }
}

@Composable
fun Pill(text: String, selected: Boolean, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier) { Pill(text, selected, color, onClick = onClick) }
}

@Composable
private fun DependencyDialog(t: Task, dismiss: () -> Unit, onPick: (List<String>) -> Unit) {
    var sel by remember { mutableStateOf(t.dependsOn.toSet()) }
    val options = Store.data.tasks.filter { it.id != t.id && it.status != TaskStatus.ARCHIVED && t.id !in it.dependsOn }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Önce bitmesi gerekenler") },
        text = {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                if (options.isEmpty()) item { Text("Seçilebilecek görev yok.", color = Muted) }
                items(options, key = { it.id }) { o ->
                    Row(Modifier.fillMaxWidth().clickable { sel = if (o.id in sel) sel - o.id else sel + o.id }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(o.id in sel, null); Text(o.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(sel.toList()); dismiss() }) { Text("Tamam") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Vazgeç") } })
}

@Composable
fun TemplatesScreen() {
    val list = Store.data.templates
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Görev şablonları", back = { Nav.back() })
        if (list.isEmpty()) Empty(Icons.Rounded.ContentCopy, "Şablon yok", "Görev düzenlerken \"Şablon olarak kaydet\"e dokun.")
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            items(list, key = { it.id }) { tp ->
                RCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), onClick = { Nav.back(); Nav.back(); Nav.go(Route.TaskEdit(date = today(), fromTemplate = tp.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tp.name, fontWeight = FontWeight.SemiBold)
                            Text(listOfNotNull(tp.task.category.ifBlank { null }, "${tp.task.subtasks.size} alt görev", tp.task.repeat.takeIf { it != Repeat.NONE }?.label).joinToString(" · "), color = Muted, fontSize = 13.sp)
                        }
                        IconButton(onClick = { Store.update { d -> d.copy(templates = d.templates - tp) } }) { Icon(Icons.Rounded.Delete, "Sil", tint = Muted) }
                    }
                }
            }
        }
    }
}

// ============================ Görev ayrıntısı ============================
@Composable
fun TaskDetailScreen(id: String) {
    val t = Store.task(id) ?: return Missing("Görev")
    var postpone by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val blockers = Store.blockers(t)
    val notes = Store.data.notes.filter { n -> n.links.any { it.kind == LinkKind.TASK && it.id == id } }
    val focus = Store.data.focus.filter { it.taskId == id }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Görev", back = { Nav.back() }) {
            IconButton(onClick = { Store.saveTask(t.copy(fav = !t.fav)) }) { Icon(if (t.fav) Icons.Rounded.Star else Icons.Rounded.StarBorder, "Favori", tint = if (t.fav) RC.Yellow else Ink) }
            IconButton(onClick = { Nav.go(Route.TaskEdit(t.id)) }) { Icon(Icons.Rounded.Edit, "Düzenle") }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Diğer") }
                DropdownMenu(menu, { menu = false }) {
                    MenuItem(if (t.pinned) "Sabitlemeyi kaldır" else "Sabitle", Icons.Rounded.PushPin) { Store.saveTask(t.copy(pinned = !t.pinned)); menu = false }
                    MenuItem("Kopyasını oluştur", Icons.Rounded.ContentCopy) { Store.saveTask(t.copy(id = newId(), status = TaskStatus.OPEN, doneAt = null, created = now())); Snack.show("Kopya oluşturuldu"); menu = false }
                    MenuItem("Arşivle", Icons.Rounded.Archive) { Store.archiveTask(t.id); menu = false; Nav.back(); Snack.show("Arşivlendi") }
                    MenuItem("Sil", Icons.Rounded.Delete) { del = true; menu = false }
                }
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
            item {
                Text(t.title, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Badge2(t.status.label, if (t.status == TaskStatus.DONE) RC.Green else RC.Blue)
                    Badge2(t.priority.label, when (t.priority) { Priority.HIGH -> RC.Red; Priority.MID -> RC.Orange; Priority.LOW -> RC.Green })
                    if (t.category.isNotBlank()) Badge2(t.category, RC.Orange)
                    if (Tasks.overdue(t)) Badge2("Gecikti", RC.Red)
                }
                if (t.desc.isNotBlank()) Text(t.desc, modifier = Modifier.padding(top = 12.dp), fontSize = 15.sp)
                Spacer(Modifier.height(12.dp))
                RCard(Modifier.fillMaxWidth(), pad = 4.dp) {
                    Row2(Icons.Rounded.CalendarMonth, "Tarih", dayLabel(t.date) ?: "Tarihsiz" + (t.time?.let { " · " + Fmt.time(it) } ?: ""))
                    t.time?.let { Row2(Icons.Rounded.Schedule, "Saat", Fmt.time(it) + (t.remindBefore?.let { r -> " · hatırlatma " + if (r == 0) "zamanında" else "${Fmt.dur(r)} önce" } ?: "")) }
                    if (t.repeat != Repeat.NONE) Row2(Icons.Rounded.Repeat, "Tekrar", if (t.repeat == Repeat.CUSTOM) "Her ${t.repeatEvery} günde" else t.repeat.label)
                    if (t.estMin > 0 || t.actualMin > 0) Row2(Icons.Rounded.Timer, "Süre", "Tahmini ${Fmt.dur(t.estMin)} · gerçek ${Fmt.dur(t.actualMin)}")
                    if (t.project.isNotBlank()) Row2(Icons.Rounded.Flag, "Proje", t.project, RC.Yellow) { Store.data.goals.firstOrNull { it.title == t.project }?.let { Nav.go(Route.GoalDetail(it.id)) } }
                    if (t.tags.isNotEmpty()) Row2(Icons.Rounded.Sell, "Etiketler", t.tags.joinToString(" ") { "#$it" }, RC.Purple)
                    if (t.link.isNotBlank()) Row2(Icons.Rounded.Link, "Bağlantı", t.link)
                    if (t.postponed > 0) Row2(Icons.Rounded.EventRepeat, "Erteleme", "${t.postponed} kez ertelendi", RC.Orange)
                    t.doneAt?.let { Row2(Icons.Rounded.CheckCircle, "Tamamlandı", Fmt.stamp(it), RC.Green) }
                }
                if (blockers.isNotEmpty()) {
                    SectionHead("Önce bitmeli")
                    RCard(Modifier.fillMaxWidth(), pad = 4.dp) { blockers.forEach { TaskRow(it, compact = true) } }
                }
                if (t.subtasks.isNotEmpty()) {
                    SectionHead("Alt görevler (${t.subtasks.count { it.done }}/${t.subtasks.size})")
                    Bar(t.subtasks.count { it.done }.toFloat() / t.subtasks.size, RC.Green)
                    t.subtasks.forEach { s ->
                        Row(Modifier.fillMaxWidth().clickable { Store.toggleSubtask(t.id, s.id) }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(s.done, { Store.toggleSubtask(t.id, s.id) }); Text(s.title, color = if (s.done) Muted else Ink)
                        }
                    }
                }
                SectionHead("Notlar", "Not ekle") { Nav.go(Route.NoteEdit(link = LinkRef(LinkKind.TASK, t.id))) }
                if (notes.isEmpty()) Text("Bu göreve bağlı not yok.", color = Muted, fontSize = 13.sp)
                notes.forEach { n -> NoteCard(n) }
                if (focus.isNotEmpty()) {
                    SectionHead("Odak geçmişi")
                    focus.sortedByDescending { it.start }.take(10).forEach { f -> Text("${Fmt.stamp(f.start)} · ${Fmt.dur(f.minutes)}", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 2.dp)) }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (t.status != TaskStatus.DONE) {
                GhostButton("Ertele", Modifier.weight(1f), Icons.Rounded.EventRepeat) { postpone = true }
                GhostButton("Odaklan", Modifier.weight(1f), Icons.Rounded.Timer) { Nav.go(Route.Focus(t.id)) }
            }
            PrimaryButton(if (t.status == TaskStatus.DONE) "Yeniden aç" else "Tamamla", Modifier.weight(1.2f), if (t.status == TaskStatus.DONE) Icons.Rounded.Undo else Icons.Rounded.Check,
                color = if (t.status == TaskStatus.DONE) RC.Blue else RC.Green) {
                if (t.status != TaskStatus.DONE && blockers.isNotEmpty()) Snack.show("Önce bağlı görevleri bitir")
                else { Store.toggleDone(t.id); if (t.status != TaskStatus.DONE && t.repeat != Repeat.NONE) Snack.show("Tamamlandı · sonraki tekrar eklendi") }
            }
        }
    }
    if (postpone) PostponeSheet(t) { postpone = false }
    if (del) Confirm("Görevi sil", "\"${t.title}\" çöp kutusuna taşınacak.", onDismiss = { del = false }) {
        Store.deleteTask(t.id); Nav.back(); Snack.show("Silindi") { Store.data.trash.lastOrNull { it.kind == LinkKind.TASK }?.let { Store.restoreTrash(it) } }
    }
}

@Composable
fun Badge2(text: String, c: Color) {
    Text(text, color = c, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(CircleShape).background(c.copy(alpha = 0.15f)).padding(horizontal = 10.dp, vertical = 4.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostponeSheet(t: Task, dismiss: () -> Unit) {
    var pick by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = dismiss, containerColor = LocalPal.current.surface) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text("Ertele", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Spacer(Modifier.height(8.dp))
            fun go(d: Long) { Store.postpone(t.id, d); Snack.show("${Fmt.day(d)} gününe ertelendi") { Store.saveTask(t) }; dismiss() }
            Row2(Icons.Rounded.WbSunny, "Yarın", dayLabel(today() + 1)) { go(today() + 1) }
            Row2(Icons.Rounded.Weekend, "Hafta sonu", dayLabel(Fmt.weekendDay())) { go(Fmt.weekendDay()) }
            Row2(Icons.Rounded.DateRange, "Gelecek hafta", dayLabel(Fmt.weekStart() + 7)) { go(Fmt.weekStart() + 7) }
            Row2(Icons.Rounded.CalendarMonth, "Tarih seç", null) { pick = true }
            Row2(Icons.Rounded.Inbox, "Tarihsiz yap (Bekleyenler)", null) { Store.saveTask(t.copy(date = null, time = null, postponed = t.postponed + 1)); dismiss() }
        }
    }
    if (pick) DatePick(today() + 1, { pick = false }) { d -> if (d != null) { Store.postpone(t.id, d); dismiss() } }
}

// ============================ Alışkanlıklar ============================
@Composable
private fun HabitList() {
    val d = Store.data
    val habits = d.habits.filter { !it.archived }
    val t = today()
    if (habits.isEmpty()) { Empty(Icons.Rounded.Repeat, "Alışkanlık yok", "Tekrar eden davranışlarını takip et: su içmek, yürüyüş, kitap okumak…", "Alışkanlık ekle") { Nav.go(Route.HabitEdit()) }; return }
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 90.dp)) {
        item {
            // haftalık şerit
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                (6 downTo 0).forEach { back ->
                    val day = t - back
                    val done = habits.count { h -> Store.habitMark(h.id, day)?.mark.let { it == HabitMark.DONE || it == HabitMark.PARTIAL } }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(Fmt.dow(LocalDate.ofEpochDay(day), true), fontSize = 11.sp, color = Muted)
                        Ring(if (habits.isEmpty()) 0f else done.toFloat() / habits.size, 34.dp, 4.dp, RC.Green, RC.Green) { Text("${LocalDate.ofEpochDay(day).dayOfMonth}", fontSize = 11.sp, fontWeight = if (day == t) FontWeight.Bold else FontWeight.Normal) }
                    }
                }
            }
            Text("Dokun: yapıldı → kısmen → atlandı. Atlamak seriyi bozar ama sorun değil; yarın yeniden.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
        }
        items(habits, key = { it.id }) { h ->
            RCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), pad = 4.dp) { HabitRow(h, t) }
        }
        val archived = d.habits.filter { it.archived }
        if (archived.isNotEmpty()) item { Text("Arşivde ${archived.size} alışkanlık", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(8.dp)) }
    }
}

@Composable
fun HabitEditScreen(id: String?) {
    val ex = id?.let { i -> Store.data.habits.firstOrNull { it.id == i } }
    var h by remember { mutableStateOf(ex ?: Habit(name = "")) }
    var timePick by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(if (ex == null) "Yeni alışkanlık" else "Alışkanlığı düzenle", back = { Nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Field(h.name, { h = h.copy(name = it) }, "Ad", placeholder = "Örn: 2 litre su iç")
            SmallLabel("Sıklık")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { HabitFreq.entries.forEach { f -> Pill(f.label, h.freq == f) { h = h.copy(freq = f, perWeek = if (f == HabitFreq.DAILY) 7 else h.perWeek.coerceAtMost(6)) } } }
            if (h.freq == HabitFreq.WEEKLY) {
                SmallLabel("Haftada kaç gün")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { (1..6).forEach { n -> Pill("$n", h.perWeek == n) { h = h.copy(perWeek = n) } } }
            }
            SmallLabel("Otomatik işaretleme")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("Elle", h.auto.isEmpty()) { h = h.copy(auto = "") }
                Pill("👣 Seyir adımları", h.auto == "steps", RC.Green) { h = h.copy(auto = "steps", unit = "adım", target = if (h.target < 100) 8000.0 else h.target) }
            }
            if (h.auto == "steps") Text("Seyir'deki adım sayın hedef miktarına ulaşınca bu alışkanlık kendiliğinden işaretlenir.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            SmallLabel("Hedef miktarı")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(fmtNum(h.target), { h = h.copy(target = it.replace(',', '.').toDoubleOrNull() ?: h.target) }, "Miktar", Modifier.weight(1f), number = true)
                Field(h.unit, { h = h.copy(unit = it) }, "Birim (sayfa, dk, bardak)", Modifier.weight(1.4f))
            }
            PickRow(Icons.Rounded.Notifications, "Hatırlatma", h.remindAt?.let { Fmt.time(it) }, onClear = { h = h.copy(remindAt = null) }) { timePick = true }
            SmallLabel("Renk")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RC.palette.indices.forEach { i -> Box(Modifier.size(30.dp).clip(CircleShape).background(RC.tag(i)).border(if (h.color == i) 3.dp else 0.dp, Color.White, CircleShape).clickable { h = h.copy(color = i) }) }
            }
            SmallLabel("Hedefe bağla")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("Yok", h.goalId == null) { h = h.copy(goalId = null) }
                Store.data.goals.forEach { g -> Pill(g.title, h.goalId == g.id, RC.Yellow) { h = h.copy(goalId = g.id) } }
            }
            Field(h.note, { h = h.copy(note = it) }, "Not", Modifier.padding(top = 10.dp), singleLine = false, minLines = 2)
            if (ex != null) TextButton(onClick = { Store.saveHabit(h.copy(archived = !h.archived)); Nav.back() }) { Text(if (h.archived) "Arşivden çıkar" else "Arşivle") }
        }
        PrimaryButton("Kaydet", Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), icon = Icons.Rounded.Check, enabled = h.name.isNotBlank()) {
            Store.saveHabit(h.copy(name = h.name.trim())); Reminders.rescheduleAll(ctx); Nav.back()
        }
    }
    if (timePick) TimePick(h.remindAt, { timePick = false }) { h = h.copy(remindAt = it) }
}

@Composable
fun HabitDetailScreen(id: String) {
    val h = Store.data.habits.firstOrNull { it.id == id } ?: return Missing("Alışkanlık")
    var del by remember { mutableStateOf(false) }
    var month by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    val c = RC.tag(h.color)
    val logs = Store.data.habitLogs.filter { it.habitId == id }
    val last30 = (0 until 30).map { today() - it }
    val rate30 = last30.count { d -> logs.any { it.day == d && it.mark != HabitMark.SKIPPED } }.toFloat() / 30
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(h.name, back = { Nav.back() }) {
            IconButton(onClick = { Nav.go(Route.HabitEdit(id)) }) { Icon(Icons.Rounded.Edit, "Düzenle") }
            IconButton(onClick = { del = true }) { Icon(Icons.Rounded.Delete, "Sil") }
        }
        LazyColumn(contentPadding = PaddingValues(20.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("${Habits.streak(h, Store.data.habitLogs).value}", "Seri", Icons.Rounded.LocalFireDepartment, RC.Orange, Modifier.weight(1f))
                    StatTile("${Habits.streak(h, Store.data.habitLogs).best}", "En iyi seri", Icons.Rounded.EmojiEvents, RC.Yellow, Modifier.weight(1f))
                    StatTile("%${(rate30 * 100).toInt()}", "Son 30 gün", Icons.Rounded.Insights, c, Modifier.weight(1f))
                }
                val si = Habits.streak(h, Store.data.habitLogs)
                Text("Esnek seri: ${si.value} ${si.unit}" + if (h.freq == HabitFreq.DAILY) " · bu ay ${si.freezesLeft} dondurma hakkı kaldı" else " · haftada ${h.perWeek} hedefi", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                SectionHead("20 haftalık geçmiş")
                HeatMap(h, c)
                SectionHead("Bugün")
                RCard(Modifier.fillMaxWidth(), pad = 4.dp) { HabitRow(h, today()) }
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.Rounded.ChevronLeft, "Önceki ay") }
                    Text("${Fmt.month(month.monthValue)} ${month.year}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                    IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.Rounded.ChevronRight, "Sonraki ay") }
                }
                MonthGrid(month, { day -> logs.lastOrNull { it.day == day }?.mark.let { m -> when (m) { HabitMark.DONE -> c; HabitMark.PARTIAL -> c.copy(alpha = 0.45f); HabitMark.SKIPPED -> Muted.copy(alpha = 0.3f); null -> null } } }) { day ->
                    if (day <= today()) {
                        val cur = Store.habitMark(id, day)?.mark
                        val next = when (cur) { null -> HabitMark.DONE; HabitMark.DONE -> HabitMark.PARTIAL; HabitMark.PARTIAL -> HabitMark.SKIPPED; HabitMark.SKIPPED -> null }
                        Store.markHabit(id, day, next, if (next == HabitMark.DONE) h.target else 0.0)
                    }
                }
                Text("Geçmiş bir günü düzeltmek için o güne dokun.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                if (h.note.isNotBlank()) { SectionHead("Not"); Text(h.note) }
                h.goalId?.let { gid -> Store.data.goals.firstOrNull { it.id == gid }?.let { g -> SectionHead("Bağlı hedef"); RCard(Modifier.fillMaxWidth(), onClick = { Nav.go(Route.GoalDetail(g.id)) }) { Text(g.title, fontWeight = FontWeight.SemiBold) } } }
            }
        }
    }
    if (del) Confirm("Alışkanlığı sil", "Tüm kayıtlarıyla silinecek.", onDismiss = { del = false }) { Store.deleteHabit(id); Nav.back() }
}

/** Ay takvimi ızgarası: her güne renk verir, dokunmayı bildirir. */
@Composable
fun MonthGrid(month: LocalDate, colorOf: @Composable (Long) -> Color?, dots: (Long) -> List<Color> = { emptyList() }, selected: Long? = null, onDay: (Long) -> Unit) {
    val first = month.withDayOfMonth(1)
    val offset = first.dayOfWeek.value - 1
    val days = first.lengthOfMonth()
    Column {
        Row { listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz").forEach { Text(it, Modifier.weight(1f), color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center) } }
        for (w in 0 until 6) {
            if (w * 7 - offset >= days) break
            Row {
                for (dd in 0 until 7) {
                    val n = w * 7 + dd - offset + 1
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp), contentAlignment = Alignment.Center) {
                        if (n in 1..days) {
                            val day = first.plusDays((n - 1).toLong()).toEpochDay()
                            val bg = colorOf(day)
                            val isSel = selected == day
                            Box(Modifier.fillMaxSize().clip(CircleShape).background(bg ?: if (isSel) RC.Blue else Color.Transparent)
                                .border(if (day == today()) 1.5.dp else 0.dp, RC.Blue, CircleShape).clickable { onDay(day) }, contentAlignment = Alignment.Center) {
                                Text("$n", fontSize = 13.sp, color = if (bg != null || isSel) Color.White else Ink, fontWeight = if (day == today()) FontWeight.Bold else FontWeight.Normal)
                                val ds = dots(day)
                                if (ds.isNotEmpty()) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    ds.take(3).forEach { Box(Modifier.size(4.dp).clip(CircleShape).background(it)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================ Hedefler ============================
@Composable
private fun GoalList() {
    val goals = Store.data.goals.sortedWith(compareBy<Goal> { it.done }.thenBy { it.end ?: Long.MAX_VALUE })
    if (goals.isEmpty()) { Empty(Icons.Rounded.Flag, "Hedef yok", "Ölçülebilir bir sonuç belirle: \"Bu yıl 24 kitap\", \"Dönem projesini bitir\"…", "Hedef ekle") { Nav.go(Route.GoalEdit()) }; return }
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 90.dp)) {
        items(goals, key = { it.id }) { g ->
            val pr = GoalTree.progress(g, Store.data)
            RCard(Modifier.fillMaxWidth().padding(vertical = 5.dp), accent = if (g.done) RC.Green else RC.Orange, onClick = { Nav.go(Route.GoalDetail(g.id)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring(pr, 52.dp, 6.dp, if (g.done) RC.Green else RC.Orange, RC.Yellow) { Text("%${(pr * 100).toInt()}", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    Column(Modifier.padding(start = 14.dp).weight(1f)) {
                        Text(g.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text(listOfNotNull(if (g.target > 0) "${fmtNum(g.current)} / ${fmtNum(g.target)} ${g.unit}" else null,
                            if (g.milestones.isNotEmpty()) "${g.milestones.count { it.done }}/${g.milestones.size} kilometre taşı" else null,
                            g.end?.let { "Bitiş ${Fmt.day(it)}" }, if (g.done) "Tamamlandı" else null).joinToString(" · "), color = Muted, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun GoalEditScreen(id: String?) {
    val ex = id?.let { i -> Store.data.goals.firstOrNull { it.id == i } }
    var g by remember { mutableStateOf(ex ?: Goal(title = "")) }
    var startPick by remember { mutableStateOf(false) }
    var endPick by remember { mutableStateOf(false) }
    var ms by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(if (ex == null) "Yeni hedef" else "Hedefi düzenle", back = { Nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Field(g.title, { g = g.copy(title = it) }, "Hedef", placeholder = "Örn: Bu yıl 24 kitap oku")
            Spacer(Modifier.height(8.dp))
            Field(g.desc, { g = g.copy(desc = it) }, "Açıklama", singleLine = false, minLines = 2)
            PickRow(Icons.Rounded.PlayArrow, "Başlangıç", dayLabel(g.start)) { startPick = true }
            PickRow(Icons.Rounded.Flag, "Bitiş", dayLabel(g.end), onClear = { g = g.copy(end = null) }) { endPick = true }
            SmallLabel("Ölçüt (isteğe bağlı)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(if (g.current > 0) fmtNum(g.current) else "", { g = g.copy(current = it.replace(',', '.').toDoubleOrNull() ?: 0.0) }, "Şu an", Modifier.weight(1f), number = true)
                Field(if (g.target > 0) fmtNum(g.target) else "", { g = g.copy(target = it.replace(',', '.').toDoubleOrNull() ?: 0.0) }, "Hedef", Modifier.weight(1f), number = true)
                Field(g.unit, { g = g.copy(unit = it) }, "Birim", Modifier.weight(1f))
            }
            SmallLabel("Kilometre taşları")
            g.milestones.forEach { m ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(m.done, { v -> g = g.copy(milestones = g.milestones.map { if (it.id == m.id) it.copy(done = v) else it }) })
                    Text(m.title, Modifier.weight(1f))
                    IconButton(onClick = { g = g.copy(milestones = g.milestones - m) }) { Icon(Icons.Rounded.Close, "Kaldır", tint = Muted) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Field(ms, { ms = it }, "Kilometre taşı ekle", Modifier.weight(1f))
                TextButton(onClick = { if (ms.isNotBlank()) { g = g.copy(milestones = g.milestones + Milestone(title = ms.trim())); ms = "" } }) { Text("Ekle") }
            }
            Text("İpucu: Görevlerde \"Proje\" olarak bu hedefin adını seçersen, o görevler de ilerlemeye sayılır.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
        }
        PrimaryButton("Kaydet", Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), icon = Icons.Rounded.Check, enabled = g.title.isNotBlank()) {
            if (ex != null && ex.title != g.title) Store.update { d -> d.copy(tasks = d.tasks.map { if (it.project == ex.title) it.copy(project = g.title) else it }) }
            Store.saveGoal(g.copy(title = g.title.trim())); Nav.back()
        }
    }
    if (startPick) DatePick(g.start, { startPick = false }) { it?.let { d -> g = g.copy(start = d) } }
    if (endPick) DatePick(g.end ?: today() + 30, { endPick = false }) { g = g.copy(end = it) }
}

@Composable
fun GoalDetailScreen(id: String) {
    val g = Store.data.goals.firstOrNull { it.id == id } ?: return Missing("Hedef")
    var del by remember { mutableStateOf(false) }
    var review by remember(g.id) { mutableStateOf(g.review) }
    val pr = GoalTree.progress(g, Store.data)
    val tasks = Store.data.tasks.filter { (it.goalId == g.id || (it.goalId == null && it.project == g.title)) && it.status != TaskStatus.ARCHIVED }
    val kids = GoalTree.children(g, Store.data.goals)
    val habits = Store.data.habits.filter { it.goalId == g.id }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Hedef", back = { Nav.back() }) {
            IconButton(onClick = { Nav.go(Route.GoalEdit(id)) }) { Icon(Icons.Rounded.Edit, "Düzenle") }
            IconButton(onClick = { del = true }) { Icon(Icons.Rounded.Delete, "Sil") }
        }
        LazyColumn(contentPadding = PaddingValues(20.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring(pr, 96.dp, 9.dp, RC.Orange, RC.Yellow) { Text("%${(pr * 100).toInt()}", fontWeight = FontWeight.Black, fontSize = 20.sp) }
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(g.title, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text("${Fmt.day(g.start)} → ${g.end?.let { Fmt.day(it) } ?: "süresiz"}", color = Muted, fontSize = 13.sp)
                        g.end?.let { if (!g.done) Text(if (it >= today()) "${it - today()} gün kaldı" else "Süresi ${today() - it} gün önce doldu", color = if (it >= today()) RC.Orange else RC.Red, fontSize = 13.sp) }
                    }
                }
                if (g.desc.isNotBlank()) Text(g.desc, Modifier.padding(top = 12.dp))
                if (g.target > 0) {
                    SectionHead("Ölçüt")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { Store.saveGoal(g.copy(current = (g.current - 1).coerceAtLeast(0.0))) }) { Icon(Icons.Rounded.RemoveCircleOutline, "Azalt") }
                        Text("${fmtNum(g.current)} / ${fmtNum(g.target)} ${g.unit}", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                        IconButton(onClick = { Store.saveGoal(g.copy(current = g.current + 1)) }) { Icon(Icons.Rounded.AddCircle, "Artır", tint = RC.Orange) }
                    }
                }
                if (g.milestones.isNotEmpty()) {
                    SectionHead("Kilometre taşları")
                    g.milestones.forEach { m ->
                        Row(Modifier.fillMaxWidth().clickable { Store.saveGoal(g.copy(milestones = g.milestones.map { if (it.id == m.id) it.copy(done = !it.done) else it })) }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(m.done, null); Text(m.title, color = if (m.done) Muted else Ink)
                        }
                    }
                }
                if (kids.isNotEmpty() || g.level != GoalLevel.MONTH) {
                    SectionHead("Alt hedefler", "Hedef ağacı") { Nav.go(Route.GoalTree) }
                    if (kids.isEmpty()) Text("Bu hedefi çeyrek ve aylık hedeflere bölmek için Hedef ağacını aç.", color = Muted, fontSize = 13.sp)
                    kids.forEach { k -> val kp = GoalTree.progress(k, Store.data)
                        RCard(Modifier.fillMaxWidth().padding(vertical = 3.dp), onClick = { Nav.go(Route.GoalDetail(k.id)) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) { Text(k.level.label, color = RC.Blue, fontSize = 12.sp, modifier = Modifier.width(56.dp)); Text(k.title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold); Text("%${(kp * 100).toInt()}", fontWeight = FontWeight.Bold) }
                            Bar(kp, RC.Blue, Modifier.padding(top = 6.dp))
                        } }
                }
                SectionHead("Bağlı görevler", "Görev ekle") { Nav.go(Route.TaskEdit(date = today())) }
                if (tasks.isEmpty()) Text("Görev eklerken proje olarak \"${g.title}\" seç.", color = Muted, fontSize = 13.sp)
                else RCard(Modifier.fillMaxWidth(), pad = 4.dp) { tasks.forEach { TaskRow(it, compact = true) } }
                if (habits.isNotEmpty()) { SectionHead("Bağlı alışkanlıklar"); RCard(Modifier.fillMaxWidth(), pad = 4.dp) { habits.forEach { HabitRow(it, today()) } } }
                SectionHead("Değerlendirme")
                Field(review, { review = it }, "Bu hedef sana ne kattı?", singleLine = false, minLines = 3)
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Notu kaydet", Modifier.weight(1f)) { Store.saveGoal(g.copy(review = review)); Snack.show("Kaydedildi") }
                    PrimaryButton(if (g.done) "Yeniden aç" else "Tamamlandı", Modifier.weight(1f), color = if (g.done) RC.Blue else RC.Green) { Store.saveGoal(g.copy(done = !g.done, review = review)) }
                }
            }
        }
    }
    if (del) Confirm("Hedefi sil", "Bağlı görevler silinmez, sadece hedef kaldırılır.", onDismiss = { del = false }) { Store.deleteGoal(id); Nav.back() }
}


/** Görevin yeri: o yere girince bildirim. Yerler bir kez "şu anki konumdan" kaydedilir. */
@Composable
fun PlacePicker(sel: String?, onPick: (String?) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    val places = Store.data.places
    val perm = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) adding = true else msg = "Konum izni verilmedi"
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Pill("Yok", sel == null) { onPick(null) }
        places.forEach { p -> Pill("📍 ${p.name}", sel == p.name) { onPick(p.name); if (!Geo.background(ctx)) msg = "Uygulama kapalıyken de çalışması için: Ayarlar › Uygulamalar › ROTA › İzinler › Konum › \"Her zaman izin ver\"" } }
        Pill("+ Yer kaydet", false) { if (Geo.fine(ctx)) adding = true else perm.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)) }
    }
    msg?.let { Text(it, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
    if (adding) AlertDialog(onDismissRequest = { if (!busy) adding = false },
        title = { Text("Şu anki konumu kaydet") },
        text = {
            Column {
                Text("Şu an bulunduğun yer bu adla kaydedilir (yaklaşık 150 m çevresi).", color = Muted, fontSize = 13.sp)
                OutlinedTextField(name, { name = it.take(24) }, placeholder = { Text("Okul, Ev, Kütüphane…") }, singleLine = true, modifier = Modifier.padding(top = 8.dp))
                if (busy) Text("Konum alınıyor…", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && !busy, onClick = {
                busy = true
                scope.launch {
                    val l = Geo.here(ctx)
                    busy = false
                    if (l == null) { msg = "Konum alınamadı — konum açık mı?"; adding = false; return@launch }
                    val n = name.trim()
                    Store.update { d -> d.copy(places = d.places.filter { it.name != n } + Place(n, l.latitude, l.longitude)) }
                    onPick(n); name = ""; adding = false
                    msg = "$n kaydedildi" + if (!Geo.background(ctx)) " · kapalıyken de çalışması için konum iznini \"Her zaman\" yap" else ""
                }
            }) { Text("Kaydet") }
        },
        dismissButton = { TextButton(onClick = { adding = false }, enabled = !busy) { Text("Vazgeç") } })
}
