package com.rota.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import java.io.File
import java.time.LocalTime

@Composable
fun HomeScreen() {
    val d = Store.data
    val s = d.settings
    val t = today()
    var quick by remember { mutableStateOf(false) }
    val prog = Stats.progress(d)
    val hour = LocalTime.now().hour
    val hello = when (hour) { in 5..11 -> "Günaydın"; in 12..17 -> "İyi günler"; in 18..22 -> "İyi akşamlar"; else -> "İyi geceler" }
    val cards = s.homeCards.filter { it !in s.hiddenCards }.let { if (s.minimalHome) it.filter { c -> c in setOf("progress", "route", "continue") } else it }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
            item {
                Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF16275A).copy(alpha = if (LocalPal.current.dark) 0.9f else 0.25f), Color.Transparent)))
                    .statusBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp)) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Explore, null, tint = RC.Blue, modifier = Modifier.size(30.dp))
                            Text(" ROTA", fontWeight = FontWeight.Black, fontSize = 22.sp, color = RC.BlueSoft, letterSpacing = 2.sp, modifier = Modifier.weight(1f))
                            IconButton(onClick = { Nav.go(Route.Search()) }) { Icon(Icons.Rounded.Search, "Ara") }
                            IconButton(onClick = { Nav.go(Route.Calendar) }) { Icon(Icons.Rounded.CalendarMonth, "Takvim") }
                        }
                        Spacer(Modifier.height(10.dp))
                        val who = s.name.ifBlank { kasa.sdk.rememberUserName().orEmpty() }
                        Text(if (who.isNotBlank()) "$hello, $who!" else "$hello!", fontWeight = FontWeight.Bold, fontSize = 26.sp)
                        Text(Fmt.longDay(t) + " · " + routeLine(prog), color = Muted, fontSize = 14.sp)
                    }
                }
            }
            if (!s.minimalHome) item { XpCard() }
            cards.forEach { c ->
                when (c) {
                    "progress" -> item { ProgressCard(prog) }
                    "route" -> item { RouteCard(t) }
                    "priority" -> item { PriorityCard(t) }
                    "continue" -> item { ContinueCard() }
                    "habits" -> item { HabitsToday(t) }
                    "goals" -> item { GoalsCard() }
                    "dayend" -> if (hour >= 18 || hour < 3) item { DayEndCard(t) }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    SectionHead("Son hareketler", "Tümü") { Nav.go(Route.ActivityFeed) }
                    val acts = d.activity.take(4)
                    if (acts.isEmpty()) Text("Henüz kayıt yok. Bir görev ya da kitap ekleyerek başla.", color = Muted, fontSize = 14.sp)
                    acts.forEach { a -> ActivityRow(a) }
                }
            }
        }
        FloatingActionButton(onClick = { quick = true }, containerColor = RC.Blue, contentColor = RC.OnAccent, shape = CircleShape,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)) { Icon(Icons.Rounded.Add, "Hızlı ekle") }
    }
    if (quick) QuickAddSheet { quick = false }
}

private fun routeLine(p: Stats.TodayProgress): String = when {
    p.tasksTotal == 0 && p.habitsTotal == 0 -> "Bugün boş, rotanı çiz."
    p.ratio >= 1f -> "Bugünün rotası tamam!"
    else -> "Bugünün rotası hazır."
}

@Composable
private fun ProgressCard(p: Stats.TodayProgress) {
    RCard(Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth(), onClick = { Nav.go(Route.Stats) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(p.ratio, 104.dp) { Text("%${(p.ratio * 100).toInt()}", fontWeight = FontWeight.Black, fontSize = 24.sp) }
            Column(Modifier.padding(start = 18.dp)) {
                Text("Bugünün İlerlemesi", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(6.dp))
                ProgLine(Icons.Rounded.CheckCircle, RC.Green, "${p.tasksDone} / ${p.tasksTotal} görev")
                if (p.pageGoal > 0 || p.pages > 0) ProgLine(Icons.AutoMirrored_MenuBook, RC.BookBlue, "${p.pages}" + (if (p.pageGoal > 0) " / ${p.pageGoal}" else "") + " sayfa")
                if (p.habitsTotal > 0) ProgLine(Icons.Rounded.Repeat, RC.Orange, "${p.habitsDone} / ${p.habitsTotal} alışkanlık")
                if (p.eps > 0) ProgLine(Icons.Rounded.PlayCircle, RC.Purple, "${p.eps} bölüm")
            }
        }
    }
}

@Composable
private fun ProgLine(icon: androidx.compose.ui.graphics.vector.ImageVector, c: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
        Icon(icon, null, tint = c, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(text, fontSize = 14.sp)
    }
}

/** Saatli görevler ve zaman blokları sırayla; saatsizler altta. */
@Composable
private fun RouteCard(t: Long) {
    val d = Store.data
    val tasks = Tasks.inView(TaskView.TODAY, d.tasks)
    val blocks = d.blocks.filter { it.day == t }
    Column(Modifier.padding(horizontal = 20.dp)) {
        SectionHead("Bugünün Rotası", "Tümünü gör") { Nav.tab(Route.Tasks) }
        if (tasks.isEmpty() && blocks.isEmpty()) {
            RCard(Modifier.fillMaxWidth(), onClick = { Nav.go(Route.TaskEdit(date = t)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Icons.Rounded.Add, RC.Blue); Spacer(Modifier.width(12.dp))
                    Column { Text("Bugün için görev yok", fontWeight = FontWeight.SemiBold); Text("Dokun, ilk görevini ekle", color = Muted, fontSize = 13.sp) }
                }
            }
            return@Column
        }
        data class Item(val at: Int?, val task: Task? = null, val block: TimeBlock? = null)
        val items = (tasks.map { Item(it.time, task = it) } + blocks.map { Item(it.start, block = it) })
            .sortedWith(compareBy<Item> { it.task?.status == TaskStatus.DONE }.thenBy { it.at ?: Int.MAX_VALUE })
        RCard(Modifier.fillMaxWidth(), pad = 4.dp) {
            items.take(8).forEach { i ->
                if (i.task != null) TaskRow(i.task, compact = true)
                else i.block?.let { b ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(width = 4.dp, height = 34.dp).clip(CircleShape).background(RC.tag(b.color)))
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(b.title, fontWeight = FontWeight.Medium)
                            Text("Zaman bloğu", color = Muted, fontSize = 12.sp)
                        }
                        Text("${Fmt.time(b.start)}–${Fmt.time(b.end)}", color = Muted, fontSize = 13.sp)
                    }
                }
            }
            if (items.size > 8) Text("+${items.size - 8} daha", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
        }
    }
}

@Composable
private fun PriorityCard(t: Long) {
    val d = Store.data
    val soon = d.tasks.filter { it.status == TaskStatus.OPEN && (it.priority == Priority.HIGH || (it.date != null && it.date in t + 1..t + 3)) && (it.date == null || it.date > t || it.priority == Priority.HIGH) }
        .filter { !(it.date != null && it.date <= t) } // bugünkiler zaten rotada
        .sortedWith(compareByDescending<Task> { it.priority.ordinal }.thenBy { it.date ?: Long.MAX_VALUE }).take(4)
    if (soon.isEmpty()) return
    Column(Modifier.padding(horizontal = 20.dp)) {
        SectionHead("Öncelikli ve yaklaşanlar")
        RCard(Modifier.fillMaxWidth(), pad = 4.dp) { soon.forEach { TaskRow(it, compact = true) } }
    }
}

@Composable
private fun ContinueCard() {
    val d = Store.data
    val books = d.books.filter { it.status == BookStatus.READING }.sortedByDescending { it.updated }
    val media = d.media.filter { it.status == MediaStatus.WATCHING || it.status == MediaStatus.HALF }.sortedByDescending { it.updated }
    if (books.isEmpty() && media.isEmpty()) return
    Column {
        Box(Modifier.padding(horizontal = 20.dp)) { SectionHead("Devam Et") }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 20.dp)) {
            items(books, key = { it.id }) { b ->
                ContinueTile(b.title, b.author, b.cover, RC.BookBlue, b.percent / 100f, "%${b.percent} · ${b.remaining} sayfa kaldı") { Nav.go(Route.BookDetail(b.id)) }
            }
            items(media, key = { it.id }) { m ->
                val next = m.nextEpisode
                val sub = if (m.type == MediaType.MOVIE) m.status.label else next?.let { "Sıradaki: S${it.first} B${it.second}" } ?: "Bölüm ${m.watchedEpisodes}/${m.totalEpisodes}"
                ContinueTile(m.title, m.type.label, m.poster, RC.Purple, if (m.totalEpisodes > 0) m.watchedEpisodes.toFloat() / m.totalEpisodes else 0.5f, sub) { Nav.go(Route.MediaDetail(m.id)) }
            }
        }
    }
}

@Composable
private fun ContinueTile(title: String, sub: String, cover: String, c: Color, prog: Float, line: String, onClick: () -> Unit) {
    RCard(Modifier.width(250.dp), pad = 10.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Cover(cover, title, c, Modifier.size(width = 52.dp, height = 74.dp))
            Column(Modifier.padding(start = 10.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(sub, color = Muted, fontSize = 12.sp, maxLines = 1)
                Spacer(Modifier.height(6.dp))
                Bar(prog, c)
                Text(line, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp), maxLines = 1)
            }
        }
    }
}

@Composable
private fun HabitsToday(t: Long) {
    val d = Store.data
    val habits = d.habits.filter { !it.archived }
    if (habits.isEmpty()) return
    Column(Modifier.padding(horizontal = 20.dp)) {
        SectionHead("Bugünkü alışkanlıklar", "Tümü") { Nav.tab(Route.Tasks); TasksTab.mode = 1 }
        RCard(Modifier.fillMaxWidth(), pad = 4.dp) { habits.take(6).forEach { HabitRow(it, t) } }
    }
}

@Composable
private fun GoalsCard() {
    val goals = Store.data.goals.filter { !it.done }.take(3)
    if (goals.isEmpty()) return
    Column(Modifier.padding(horizontal = 20.dp)) {
        SectionHead("Hedefler", "Tümü") { Nav.tab(Route.Tasks); TasksTab.mode = 2 }
        goals.forEach { g ->
            val pr = Store.goalProgress(g)
            RCard(Modifier.fillMaxWidth().padding(bottom = 8.dp), accent = RC.Orange, onClick = { Nav.go(Route.GoalDetail(g.id)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Flag, null, tint = RC.Orange); Spacer(Modifier.width(10.dp))
                    Text(g.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("%${(pr * 100).toInt()}", fontWeight = FontWeight.Bold, color = RC.Orange)
                }
                Spacer(Modifier.height(8.dp)); Bar(pr, RC.Orange)
                g.end?.let { Text("Bitiş: ${Fmt.day(it)}" + if (it < today()) " · süresi geçti" else " · ${it - today()} gün kaldı", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
            }
        }
    }
}

@Composable
private fun DayEndCard(t: Long) {
    val rv = Store.data.reviews.firstOrNull { it.day == t }
    Column(Modifier.padding(horizontal = 20.dp)) {
        SectionHead("Gün sonu")
        RCard(Modifier.fillMaxWidth(), accent = RC.Purple, onClick = { Nav.go(Route.DayEnd) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(Icons.Rounded.NightsStay, RC.Purple); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (rv == null) "Günü kapat" else "Bugünü değerlendirdin", fontWeight = FontWeight.SemiBold)
                    Text(if (rv == null) "Tamamlananlar, ertelenenler ve kısa bir not" else rv.text.ifBlank { "Değerlendirme kaydedildi" }, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = Muted)
            }
        }
    }
}

@Composable
fun ActivityRow(a: Activity) {
    val (ic, c) = when {
        a.kind.startsWith("task") -> Icons.Rounded.TaskAlt to RC.Orange
        a.kind.startsWith("book") || a.kind == "reading" -> Icons.AutoMirrored_MenuBook to RC.BookBlue
        a.kind.startsWith("media") || a.kind == "watch" -> Icons.Rounded.PlayCircle to RC.Purple
        a.kind == "habit" -> Icons.Rounded.Repeat to RC.Green
        a.kind == "focus" -> Icons.Rounded.Timer to RC.Blue
        else -> Icons.Rounded.Bolt to RC.Blue
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = a.ref != null) { a.ref?.let { Nav.open(it) } }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(ic, c, 32.dp)
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(a.text, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(Fmt.stamp(a.at), color = Muted, fontSize = 12.sp)
        }
    }
}

// ============================ Ortak: görev satırı ============================
@Composable
fun TaskRow(t: Task, compact: Boolean = false, selected: Boolean = false, onLongClick: (() -> Unit)? = null, onClick: (() -> Unit)? = null) {
    val done = t.status == TaskStatus.DONE
    val over = Tasks.overdue(t)
    val pc = when (t.priority) { Priority.HIGH -> RC.Red; Priority.MID -> RC.Orange; Priority.LOW -> RC.Green }
    val blockers = remember(t, Store.data.tasks) { Store.blockers(t) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
        .background(if (selected) RC.Blue.copy(alpha = 0.18f) else Color.Transparent)
        .combinedClick(onClick = onClick ?: { Nav.go(Route.TaskDetail(t.id)) }, onLong = onLongClick)
        .padding(horizontal = 10.dp, vertical = if (compact) 8.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = {
            if (!done && blockers.isNotEmpty()) { Snack.show("Önce bitmesi gereken: " + blockers.joinToString { it.title }); return@IconButton }
            Store.toggleDone(t.id)
            if (!done) Snack.show("Tamamlandı: ${t.title}") { Store.toggleDone(t.id) }
        }, modifier = Modifier.size(36.dp)) {
            Icon(if (done) Icons.Rounded.CheckCircle else if (blockers.isNotEmpty()) Icons.Rounded.Lock else Icons.Rounded.RadioButtonUnchecked,
                if (done) "Tamamlandı, geri al" else "Tamamla", tint = if (done) RC.Green else pc, modifier = Modifier.size(26.dp))
        }
        Column(Modifier.weight(1f).padding(start = 6.dp)) {
            Text(t.title, fontWeight = FontWeight.Medium, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                textDecoration = if (done) TextDecoration.LineThrough else null, color = if (done) Muted else Ink)
            val meta = buildList {
                t.date?.let { add(Fmt.day(it) + (t.time?.let { m -> " · " + Fmt.time(m) } ?: "")) }
                if (t.category.isNotBlank()) add(t.category)
                if (t.subtasks.isNotEmpty()) add("${t.subtasks.count { it.done }}/${t.subtasks.size}")
                if (t.repeat != Repeat.NONE) add("↻ " + t.repeat.label.lowercase(TR))
                if (t.estMin > 0) add(Fmt.dur(t.estMin))
            }
            if (meta.isNotEmpty()) Text(meta.joinToString(" · "), color = if (over) RC.Red else Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (over) Text("Gecikti", color = RC.Red, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 4.dp))
        if (t.fav) Icon(Icons.Rounded.Star, "Favori", tint = RC.Yellow, modifier = Modifier.size(18.dp))
        if (t.pinned) Icon(Icons.Rounded.PushPin, "Sabit", tint = RC.Blue, modifier = Modifier.size(18.dp))
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun Modifier.combinedClick(onClick: () -> Unit, onLong: (() -> Unit)?): Modifier = this.combinedClickable(onClick = onClick, onLongClick = onLong)

@Composable
fun HabitRow(h: Habit, day: Long) {
    val log = Store.habitMark(h.id, day)
    val streak = Store.streak(h.id)
    val c = RC.tag(h.color)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { Nav.go(Route.HabitDetail(h.id)) }.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val icon = when (log?.mark) { HabitMark.DONE -> Icons.Rounded.CheckCircle; HabitMark.PARTIAL -> Icons.Rounded.Contrast; HabitMark.SKIPPED -> Icons.Rounded.RemoveCircleOutline; null -> Icons.Rounded.RadioButtonUnchecked }
        IconButton(onClick = {
            // dokun: yapıldı → kısmen → atlandı → boş
            val next = when (log?.mark) { null -> HabitMark.DONE; HabitMark.DONE -> HabitMark.PARTIAL; HabitMark.PARTIAL -> HabitMark.SKIPPED; HabitMark.SKIPPED -> null }
            Store.markHabit(h.id, day, next, if (next == HabitMark.DONE) h.target else if (next == HabitMark.PARTIAL) h.target / 2 else 0.0)
        }, modifier = Modifier.size(36.dp)) {
            Icon(icon, "Durum: " + (log?.mark?.name ?: "işaretlenmedi"), tint = if (log == null) Muted else c, modifier = Modifier.size(26.dp))
        }
        Column(Modifier.weight(1f).padding(start = 6.dp)) {
            Text(h.name, fontWeight = FontWeight.Medium)
            Text(listOfNotNull(if (h.unit.isNotBlank()) "${fmtNum(h.target)} ${h.unit}" else null, when (log?.mark) { HabitMark.DONE -> "Yapıldı"; HabitMark.PARTIAL -> "Kısmen"; HabitMark.SKIPPED -> "Bugün atlandı — sorun değil"; null -> null }).joinToString(" · "),
                color = Muted, fontSize = 12.sp)
        }
        if (streak > 0) Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.LocalFireDepartment, null, tint = RC.Orange, modifier = Modifier.size(18.dp)); Text("$streak", fontWeight = FontWeight.Bold, color = RC.Orange)
        }
    }
}

fun fmtNum(x: Double): String = if (x == x.toLong().toDouble()) x.toLong().toString() else "%.1f".format(x)

/** Kapak/poster: yerel dosya yoksa adın baş harfleriyle renkli kart. */
@Composable
fun Cover(path: String, title: String, c: Color, modifier: Modifier, corner: Dp = 10.dp) {
    val shape = RoundedCornerShape(corner)
    Box(modifier.clip(shape).background(Brush.linearGradient(listOf(c, c.copy(alpha = 0.35f)))).border(1.dp, Color.White.copy(alpha = 0.08f), shape), contentAlignment = Alignment.Center) {
        if (path.isNotBlank() && File(path).exists()) AsyncImage(File(path), title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(title.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase(TR) }, fontWeight = FontWeight.Black, fontSize = 18.sp, color = Color.White)
    }
}

// ============================ Hızlı ekle ============================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddSheet(dismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val voice = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        val said = r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!said.isNullOrBlank()) {
            val p = Nlp.parse(said)
            Store.saveTask(p.toTask().let { if (it.date == null) it.copy(date = today()) else it })
            Snack.show("Eklendi: ${p.title}" + p.chips().take(2).joinToString("") { " · $it" }); dismiss()
        }
    }
    ModalBottomSheet(onDismissRequest = dismiss, containerColor = LocalPal.current.surface) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Hızlı ekle", fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.weight(1f))
                androidx.compose.material3.FilledTonalButton(onClick = {
                    val i = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                        .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Örn: yarın 3'te fizik ödevi")
                    runCatching { voice.launch(i) }.onFailure { Snack.show("Bu telefonda sesle yazma yok") }
                }) { Icon(Icons.Rounded.Mic, null); Spacer(Modifier.width(6.dp)); Text("Sesle ekle") }
            }
            Spacer(Modifier.height(12.dp))
            Field(text, { text = it }, "Bugün için görev", placeholder = "Örn: Matematik çalış 14:00")
            Spacer(Modifier.height(10.dp))
            PrimaryButton("Bugüne ekle", Modifier.fillMaxWidth(), icon = Icons.Rounded.Add, enabled = text.isNotBlank()) {
                val (title, time) = QuickParse.parse(text)
                Store.saveTask(Task(title = title, date = today(), time = time))
                Snack.show("Eklendi: $title"); dismiss()
            }
            Spacer(Modifier.height(16.dp))
            Text("ya da", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            val opts = listOf(
                Triple("Ayrıntılı görev", Icons.Rounded.TaskAlt, RC.Orange) to { Nav.go(Route.TaskEdit(date = today())) },
                Triple("Kitap", Icons.AutoMirrored_MenuBook, RC.BookBlue) to { Nav.go(Route.BookEdit()) },
                Triple("Film / dizi", Icons.Rounded.PlayCircle, RC.Purple) to { Nav.go(Route.MediaEdit()) },
                Triple("Not", Icons.AutoMirrored.Rounded.Notes, RC.Pink) to { Nav.go(Route.NoteEdit()) },
                Triple("Hedef", Icons.Rounded.Flag, RC.Yellow) to { Nav.go(Route.GoalEdit()) },
                Triple("Alışkanlık", Icons.Rounded.Repeat, RC.Green) to { Nav.go(Route.HabitEdit()) },
            )
            opts.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (tr, go) ->
                        RCard(Modifier.weight(1f), pad = 12.dp, onClick = { dismiss(); go() }) {
                            Icon(tr.second, null, tint = tr.third); Spacer(Modifier.height(6.dp)); Text(tr.first, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

/** "Spor yap 20:00" → ("Spor yap", 1200) */
object QuickParse {
    private val re = Regex("""\b([01]?\d|2[0-3])[:.]([0-5]\d)\b""")
    fun parse(s: String): Pair<String, Int?> {
        val m = re.find(s) ?: return s.trim() to null
        val t = m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
        val title = s.removeRange(m.range).replace(Regex("\\s+"), " ").trim().ifBlank { s.trim() }
        return title to t
    }
}
