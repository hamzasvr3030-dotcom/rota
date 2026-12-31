package com.rota.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.composed
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.LocalTime

private val Big = RoundedCornerShape(18.dp)

/** Dakika cinsinden şimdi. */
fun nowMin(): Int = LocalTime.now().let { it.hour * 60 + it.minute }

/** Bugünün zaman çizelgesi: bloklar + saatli görevler (başlangıç, bitiş, başlık, görev?). */
data class Item(val start: Int, val end: Int, val title: String, val task: Task? = null, val block: TimeBlock? = null)

fun dayItems(day: Long, d: RotaData = Store.data): List<Item> =
    d.blocks.filter { it.day == day }.map { Item(it.start, it.end, it.title, it.taskId?.let { id -> d.tasks.firstOrNull { t -> t.id == id } }, it) } +
        d.tasks.filter { it.status != TaskStatus.ARCHIVED && it.date == day && it.time != null && d.blocks.none { b -> b.day == day && b.taskId == it.id } }
            .map { Item(it.time!!, it.time + Planner.dur(it), it.title, it) }

// ============================ 01 Bugünün Rotası ============================
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TodayScreen() {
    val d = Store.data; val n = simdi(); val g = n.toLocalDate(); val t = g.toEpochDay(); val h = Hava.veri
    val saatli = dayItems(t, d).mapNotNull { it.task?.id }.toSet()
    val isler = Planner.suggest(Tasks.inView(TaskView.TODAY, d.tasks).filter { it.status == TaskStatus.OPEN && it.id !in saatli }, t, d.dayPlans.firstOrNull { it.day == t }?.energy ?: 2)
    val al = d.habits.filter { !it.archived }
    LaunchedEffect(t) { CalismaPlani.kontrol() }
    LazyColumn(Modifier.fillMaxSize().arazi(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Row(Modifier.statusBarsPadding().padding(start = 24.dp, end = 18.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Baslik(Fmt.dow(g), boy = 41); Yazi("${g.dayOfMonth} ${Fmt.month(g.monthValue)}", 16, Tz.soluk) }
            if (h != null) Box(Modifier.cam(CircleShape, golge = 4.dp).clickable { Nav.go(Route.HavaDurumu) }.heightIn(min = 48.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { val b = h.gun(g); Yazi("${h.simdi}° " + when { h.kod in 71..77 -> "kar"; (b?.yagis ?: 0) >= 60 -> "yağmur"; h.kod in 0..1 -> "açık"; else -> Hava.ad(h.kod).lowercase(TR) }, 16, kalin = true, satir = 1) }
            Spacer(Modifier.width(8.dp)); YuvarlakDugme(Icons.Rounded.Search, "Her yerde ara") { Nav.go(Route.Search()) } } }
        item { AnlikKartlar(n) }
        item { Box(Modifier.padding(horizontal = 18.dp)) { GunYolu() } }
        if (isler.isNotEmpty()) item { Baslik("Saati olmayanlar", Modifier.padding(24.dp, 16.dp, 24.dp, 6.dp), 27) }
        items(isler, key = { "t" + it.id }) { x -> val gec = x.date != null && x.date < t
            Column {
            Row(Modifier.padding(horizontal = 18.dp, vertical = 4.dp).fillMaxWidth().cam(RoundedCornerShape(26.dp)).heightIn(min = 62.dp).combinedClickable(onLongClickLabel = "Seç", onLongClick = { Nav.go(Route.Secim("gorev", x.id)) }) { Nav.go(Route.TaskDetail(x.id)) }.padding(start = 3.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).clip(CircleShape).clickable(role = androidx.compose.ui.semantics.Role.Checkbox, onClickLabel = "Bitir") { Store.toggleDone(x.id); Snack.show("Bitti: ${x.title}") { Store.toggleDone(x.id) } }, contentAlignment = Alignment.Center) { Box(Modifier.size(26.dp).border(2.5.dp, if (x.priority == Priority.HIGH) Tz.turuncu else Tz.yosun, CircleShape)) }
                Column(Modifier.weight(1f)) { Yazi(x.title, 18, kalin = true, satir = 1); val a = listOfNotNull(if (gec) Fmt.day(x.date!!) else null, x.category.ifBlank { null }).joinToString(", "); if (a.isNotBlank()) Yazi(a, 14, if (gec) Tz.turuncuAcik else Tz.soluk, satir = 1) }
                YuvarlakDugme(Icons.Rounded.PlayArrow, "Odak", Tz.cizgi, boy = 44) { Nav.tab(Route.Focus(x.id)) } } } }
        if (al.isNotEmpty()) item { Column(Modifier.padding(16.dp, 12.dp)) { Kart(Tz.kart, tikla = { Nav.go(Route.Aliskanlik) }) { Row { Yazi("Alışkanlıklar", 18, kalin = true, modifier = Modifier.weight(1f)); Yazi("${al.count { Store.habitMark(it.id, t)?.mark == HabitMark.DONE }} / ${al.size}", 17, Tz.gok, true) } }
            LazyRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(al, key = { it.id }) { x -> HabitTile(x, t) } } } }
    }
}

/** Alışkanlık karosu: emoji + miktar; dokununca bir artar (su 6 → 7). */
@Composable
fun HabitTile(h: Habit, day: Long) {
    val log = Store.habitMark(h.id, day)
    val amt = log?.amount ?: 0.0
    val target = h.target.coerceAtLeast(1.0)
    val done = log?.mark == HabitMark.DONE
    val p = LocalPal.current
    Column(Modifier.width(96.dp).clip(RoundedCornerShape(24.dp)).background(if (done) RC.Blue.copy(alpha = 0.2f) else p.surface)
        .border(1.dp, if (done) RC.Blue.copy(alpha = 0.6f) else p.line, RoundedCornerShape(24.dp))
        .clickable {
            if (target <= 1.0) Store.markHabit(h.id, day, if (done) null else HabitMark.DONE, 1.0)
            else { val n = amt + 1; Store.markHabit(h.id, day, if (n >= target) HabitMark.DONE else HabitMark.PARTIAL, if (n > target) 0.0 else n) }
        }.padding(12.dp)) {
        Text(h.emoji.ifBlank { "✓" }, fontSize = 24.sp)
        Text(h.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        Text(if (target > 1) "${fmtNum(amt)}/${fmtNum(target)}${h.unit.let { if (it.isBlank()) "" else " $it" }}" else if (done) "tamam" else "bekliyor", color = if (done) RC.Blue else Muted, fontSize = 12.sp)
        if (target > 1) Bar((amt / target).toFloat(), RC.Blue, Modifier.padding(top = 6.dp), 4.dp)
    }
}

// ============================ Doğal dil hızlı ekle ============================
@Composable
fun QuickAddBar(autoFocus: Boolean = false, onDone: () -> Unit = {}) {
    var q by remember { mutableStateOf("") }
    val parsed = remember(q) { if (q.isBlank()) null else Nlp.parse(q) }
    val ctx = LocalContext.current
    val fr = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(autoFocus) { if (autoFocus) runCatching { fr.requestFocus() } }
    fun add() {
        val p = parsed ?: return
        val task = p.toTask()
        Store.saveTask(task); Reminders.rescheduleAll(ctx)
        Snack.show("Eklendi: ${task.title} · ${p.chips().joinToString(" ")}") { Store.deleteTask(task.id) }
        q = ""; onDone()
    }
    Column {
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().focusRequester(fr), singleLine = true, shape = RoundedCornerShape(14.dp),
            placeholder = { Text("Cuma 14:00 fizik ödevi #okul !yüksek 45dk", color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Rounded.Add, null, tint = RC.Blue) },
            trailingIcon = { if (q.isNotBlank()) IconButton(onClick = { add() }) { Icon(Icons.Rounded.ArrowUpward, "Ekle", tint = RC.Blue) } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add() }))
        if (parsed != null) Row(Modifier.padding(top = 6.dp).horizontalScrollSafe(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(parsed.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp).padding(end = 4.dp))
            parsed.chips().forEach { c ->
                Text(c, fontSize = 12.sp, color = RC.Blue, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(RC.Blue.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 3.dp))
            }
        }
    }
}

fun Modifier.horizontalScrollSafe(): Modifier = this.composed { horizontalScroll(rememberScrollState()) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickNlpSheet(dismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = dismiss, containerColor = LocalPal.current.surface, shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
            Text("Hızlı ekle", fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(bottom = 10.dp))
            QuickAddBar(autoFocus = true, onDone = dismiss)
            Text("Gün (yarın, cuma, 28 kas), saat (14:00), #etiket, @proje, !yüksek, 45dk, ~zor, her hafta yazabilirsin.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

// ============================ Sabah ritüeli (60 sn) ============================
@Composable
fun RitualScreen() {
    val t = today(); val d = Store.data
    val ex = d.dayPlans.firstOrNull { it.day == t }
    var step by remember { mutableIntStateOf(0) }
    var energy by remember { mutableIntStateOf(ex?.energy ?: 2) }
    val top = remember { mutableStateListOf<String>().apply { addAll(ex?.top3.orEmpty()) } }
    var left by remember { mutableIntStateOf(60) }
    LaunchedEffect(Unit) { while (left > 0) { kotlinx.coroutines.delay(1000); left-- } }
    val open = d.tasks.filter { it.status == TaskStatus.OPEN && (it.date == null || it.date <= t + 1) }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A3158), LocalPal.current.bg)))) {
        ScreenHeader("Sabah ritüeli", back = { Nav.back() }) { Text("${left} sn", color = RC.Amber, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 12.dp)) }
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { repeat(3) { i -> Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(if (i <= step) RC.Blue else LocalPal.current.line)) } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp)) {
            when (step) {
                0 -> {
                    Text("Bugün enerjin nasıl?", fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                    Text("Yüksek enerjide zor işler, düşükte hafif işler öne alınır.", color = Muted, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
                    listOf(Triple(3, "⚡", "Yüksek · zor işlere hazırım"), Triple(2, "🙂", "Orta · dengeli bir gün"), Triple(1, "🌙", "Düşük · hafif işler")).forEach { (v, e, l) ->
                        RCard(Modifier.fillMaxWidth().padding(vertical = 5.dp), accent = if (energy == v) RC.Blue else null, onClick = { energy = v; step = 1 }) {
                            Row(verticalAlignment = Alignment.CenterVertically) { Text(e, fontSize = 26.sp); Text("  $l", fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
                        }
                    }
                }
                1 -> {
                    Text("Bugünün 3 önemli işi", fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                    Text("${top.size}/3 seçildi · öneriler enerjine göre sıralı", color = Muted, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                    Planner.suggest(open, t, energy).take(12).forEach { tk ->
                        val sel = tk.id in top
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(if (sel) RC.Blue.copy(alpha = 0.16f) else LocalPal.current.surface)
                            .border(1.dp, if (sel) RC.Blue else LocalPal.current.line, RoundedCornerShape(14.dp)).clickable { if (sel) top.remove(tk.id) else if (top.size < 3) top.add(tk.id) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (sel) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, tint = if (sel) RC.Blue else Muted)
                            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                                Text(tk.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(listOfNotNull(tk.tags.firstOrNull()?.let { "#$it" }, if (tk.estMin > 0) Fmt.dur(tk.estMin) else null, listOf("", "hafif", "orta", "zor")[tk.energy.coerceIn(1, 3)], if (Tasks.overdue(tk)) "geciken" else null).joinToString(" · "), color = Muted, fontSize = 12.sp)
                            }
                        }
                    }
                    if (open.isEmpty()) Text("Açık görevin yok — hızlı ekleyebilirsin.", color = Muted)
                    Spacer(Modifier.height(10.dp)); QuickAddBar()
                }
                else -> {
                    Text("Takvim özeti", fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                    val items = dayItems(t).sortedBy { it.start }
                    val unplanned = open.filter { it.date != null && it.date <= t && it.time == null }
                    Text("${items.size} blok · ${unplanned.size} planlanmamış görev", color = Muted, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                    items.forEach { Row(Modifier.padding(vertical = 4.dp)) { Text(Fmt.time(it.start), color = RC.Blue, fontWeight = FontWeight.Bold, modifier = Modifier.width(56.dp)); Text(it.title) } }
                    if (unplanned.isNotEmpty()) GhostButton("Planlanmamışları boşluklara yerleştir", Modifier.fillMaxWidth().padding(top = 12.dp), Icons.Rounded.AutoAwesome) {
                        val n = AutoPlan.run(t, energy); Snack.show("$n görev takvime yerleştirildi")
                    }
                }
            }
        }
        PrimaryButton(if (step < 2) "Devam" else "Güne başla", Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), if (step < 2) Icons.Rounded.ArrowForward else Icons.Rounded.WbSunny) {
            if (step < 2) step++ else {
                Store.update { dd -> dd.copy(dayPlans = dd.dayPlans.filter { it.day != t } + DayPlan(t, energy, top.toList(), ritual = true)) }
                Snack.show("Rotan hazır — iyi günler"); Nav.back()
            }
        }
    }
}

/** Akıllı zaman bloklama: bugünün planlanmamış görevlerini boşluklara yerleştirir; geri alınabilir. */
object AutoPlan {
    var last by mutableStateOf<List<Pair<String, Int?>>>(emptyList())   // görev → önceki saat
    var lastDay by mutableLongStateOf(0L)

    fun candidates(day: Long, d: RotaData = Store.data) = d.tasks.filter { it.status == TaskStatus.OPEN && it.time == null && (it.date == day || (day == today() && it.date != null && it.date < day)) && Store.blockers(it).isEmpty() }

    fun run(day: Long, energy: Int = Ritual.energy(day)): Int {
        val d = Store.data; val s = d.settings
        val busy = dayItems(day, d).map { Slot(it.start, it.end) }
        val res = Planner.place(candidates(day, d), busy, day, s.dayStart, s.dayEnd, if (day == today()) nowMin() else null, energy)
        if (res.placed.isEmpty()) return 0
        val map = res.placed.associate { it.taskId to it.start }
        last = res.placed.map { p -> p.taskId to d.tasks.first { it.id == p.taskId }.time }; lastDay = day
        Store.update { dd -> dd.copy(tasks = dd.tasks.map { t -> map[t.id]?.let { st -> t.copy(time = st, date = day, auto = true, updated = now()) } ?: t }) }
        return res.placed.size
    }

    fun undo() {
        val m = last.toMap()
        Store.update { dd -> dd.copy(tasks = dd.tasks.map { t -> if (t.id in m) t.copy(time = m[t.id], auto = false, updated = now()) else t }) }
        last = emptyList()
    }
}
