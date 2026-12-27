package com.rota.app

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

// ============================ Profil ============================
@Composable
fun ProfileScreen() {
    val d = Store.data; val s = d.settings
    val ctx = LocalContext.current
    val all = Stats.compute(Period.ALL)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("Daha")
        RCard(Modifier.padding(horizontal = 20.dp).fillMaxWidth(), accent = RC.Blue) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(Brush.linearGradient(listOf(RC.Blue, RC.Purple))), contentAlignment = Alignment.Center) {
                    Text(s.name.take(1).uppercase(TR).ifBlank { "R" }, fontWeight = FontWeight.Black, fontSize = 28.sp, color = Color.White)
                }
                Column(Modifier.padding(start = 16.dp)) {
                    Text(s.name.ifBlank { "ROTA kullanıcısı" }, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    val since = (d.tasks.map { it.created } + d.books.map { it.created } + d.media.map { it.created }).minOrNull()
                    Text(since?.let { "${(now() - it) / 86_400_000 + 1}. gün" } ?: "Yeni başladın", color = Muted)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("${all.tasksDone}", "Görev", Icons.Rounded.TaskAlt, RC.Orange, Modifier.weight(1f))
                StatTile("${d.books.count { it.status == BookStatus.DONE }}", "Kitap", Icons.AutoMirrored_MenuBook, RC.BookBlue, Modifier.weight(1f))
                StatTile("${d.media.count { it.status == MediaStatus.WATCHED }}", "Yapım", Icons.Rounded.Movie, RC.Purple, Modifier.weight(1f))
            }
        }
        Group("Rota 2.0") {
            Row2(Icons.Rounded.RateReview, "Haftalık inceleme", "5 adımda geçen hafta ve gelecek hafta planı", RC.Blue) { Nav.go(Route.WeekReview) }
            Row2(Icons.Rounded.ViewKanban, "Kanban panosu", "Proje başına Yapılacak / Sürüyor / Bitti", RC.Amber) { Nav.go(Route.Kanban()) }
            Row2(Icons.Rounded.GridView, "Eisenhower matrisi", "Acil–önemli dörtlüsü", RC.Red) { Nav.go(Route.Eisen) }
            Row2(Icons.Rounded.FolderOpen, "Projeler", "İlerleme, kilometre taşları, mini Gantt", RC.BookBlue) { Nav.go(Route.Projects) }
            Row2(Icons.Rounded.AccountTree, "Hedef ağacı", "Yıllık → çeyrek → aylık", RC.Green) { Nav.go(Route.GoalTree) }
            Row2(Icons.Rounded.Insights, "Alışkanlıklar ve yaşam dengesi", "Isı haritası, esnek seriler, denge radarı", RC.Purple) { Nav.go(Route.Growth) }
            Row2(Icons.Rounded.FormatQuote, "Alıntı duvarı", "${d.bookNotes.count { it.quote }} alıntı · günün alıntısı", RC.Amber) { Nav.go(Route.Quotes) }
            Row2(Icons.AutoMirrored_MenuBook, "Kitaplık", "${d.books.size} kitap", RC.BookBlue) { Nav.go(Route.Library) }
            Row2(Icons.Rounded.PlayCircle, "İzleme listesi", "${d.media.size} yapım · yeni bölüm takvimi", RC.Pink) { Nav.go(Route.Watch) }
            Row2(Icons.Rounded.AutoAwesome, "Ayın Rotası", "Paylaşılabilir aylık story", RC.Blue) { Nav.go(Route.Story) }
            Row2(Icons.Rounded.Hub, "Ekosistem ve eşitleme", "Notion, TMDB, Seyir, Kadraj, Nüsha, İz", RC.Green) { Nav.go(Route.Connect) }
        }
        Group("Takip") {
            Row2(Icons.Rounded.BarChart, "İstatistikler", "Gün, hafta, ay, yıl ve Ayın Rotası") { Nav.go(Route.Stats) }
            Row2(Icons.Rounded.CalendarMonth, "Takvim", "Ay / hafta / gün, zaman blokları", RC.Orange) { Nav.go(Route.Calendar) }
            Row2(Icons.Rounded.Timer, "Odak oturumu", "Pomodoro ${s.pomodoroWork}/${s.pomodoroBreak} dk", RC.Green) { Nav.go(Route.Focus()) }
            Row2(Icons.Rounded.NightsStay, "Gün sonu değerlendirmesi", null, RC.Purple) { Nav.go(Route.DayEnd) }
            Row2(Icons.Rounded.Bolt, "Aktivite akışı", "${d.activity.size} hareket", RC.Yellow) { Nav.go(Route.ActivityFeed) }
        }
        Group("Ortak hafıza") {
            Row2(Icons.AutoMirrored.Rounded.Notes, "Notlar", "${d.notes.count { !it.archived }} not", RC.Pink) { Nav.go(Route.Notes) }
            Row2(Icons.Rounded.Search, "Evrensel arama", null) { Nav.go(Route.Search()) }
            Row2(Icons.Rounded.Sell, "Etiketler", "${Store.allTags().size} etiket", RC.Purple) { Nav.go(Route.Tags) }
            Row2(Icons.Rounded.CollectionsBookmark, "Koleksiyonlar", "${d.collections.size} koleksiyon", RC.BookBlue) { Nav.go(Route.Collections) }
            Row2(Icons.Rounded.ContentCopy, "Görev şablonları", "${d.templates.size} şablon", RC.Orange) { Nav.go(Route.Templates) }
            Row2(Icons.Rounded.Favorite, "Favoriler", "${d.tasks.count { it.fav } + d.books.count { it.fav } + d.media.count { it.fav } + d.notes.count { it.fav }} kayıt", RC.Pink) { FavState.open = true }
        }
        Group("Uygulama") {
            Row2(Icons.Rounded.Settings, "Ayarlar", "Tema, ana sayfa, bildirim, erişilebilirlik") { Nav.go(Route.Settings) }
            Row2(Icons.Rounded.Backup, "Yedekleme ve dışa aktarma", "JSON yedek, geri yükleme, veri silme", RC.Green) { Nav.go(Route.DataMgmt) }
            Row2(Icons.Rounded.Lock, "Uygulama kilidi", if (s.lock) "Açık" else "Kapalı", RC.Red) { Nav.go(Route.Settings) }
            Row2(Icons.Rounded.DeleteOutline, "Çöp kutusu", "${d.trash.size} kayıt", Muted) { Nav.go(Route.Trash) }
            UpdateRow()
            Row2(Icons.Rounded.Email, "Geri bildirim", "Öneri ya da hata bildir", RC.BlueSoft) {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${Updater.REPO}/issues/new"))) }
            }
        }
        Text("ROTA ${Updater.current(ctx)} · Planla. Takip Et. Başar.\nVerilerin yalnızca bu telefonda.", color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
    }
    if (FavState.open) FavoritesSheet { FavState.open = false }
}

object FavState { var open by mutableStateOf(false) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FavoritesSheet(dismiss: () -> Unit) {
    val d = Store.data
    ModalBottomSheet(onDismissRequest = dismiss, containerColor = LocalPal.current.surface) {
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 30.dp)) {
            item { Text("Favoriler", fontWeight = FontWeight.Bold, fontSize = 20.sp) }
            val refs = d.tasks.filter { it.fav }.map { LinkRef(LinkKind.TASK, it.id) } + d.books.filter { it.fav }.map { LinkRef(LinkKind.BOOK, it.id) } + d.media.filter { it.fav }.map { LinkRef(LinkKind.MEDIA, it.id) }
            if (refs.isEmpty() && d.notes.none { it.fav }) item { Text("Henüz favori yok. Kayıtlarda ★ ya da ♥ simgesine dokun.", color = Muted, modifier = Modifier.padding(vertical = 12.dp)) }
            items(refs) { r -> val (ic, c) = kindIcon(r.kind); Row2(ic, Store.title(r), r.kind.label, c) { dismiss(); Nav.open(r) } }
            items(d.notes.filter { it.fav }) { n -> Row2(Icons.AutoMirrored.Rounded.Notes, n.title.ifBlank { "Not" }, "Not", RC.Pink) { dismiss(); Nav.go(Route.NoteEdit(n.id)) } }
        }
    }
}

@Composable
fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp)) {
        SectionHead(title)
        RCard(Modifier.fillMaxWidth(), pad = 0.dp, content = content)
    }
}

@Composable
private fun UpdateRow() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf<String?>(null) }
    var upd by remember { mutableStateOf<Updater.Rel?>(null) }
    Row2(Icons.Rounded.SystemUpdate, "Sürüm ${Updater.current(ctx)}", msg ?: "Güncellemeleri denetle", RC.Blue) {
        msg = "Denetleniyor…"
        scope.launch {
            val r = Updater.check()
            msg = when { r == null -> Updater.lastError ?: "Denetlenemedi"; Updater.newer(r.version, Updater.current(ctx)) -> { upd = r; "Yeni sürüm: ${r.version}" }; else -> "En güncel sürümü kullanıyorsun" }
        }
    }
    upd?.let { UpdateDialog(it) { upd = null } }
}

// ============================ İstatistik ============================
@Composable
fun StatsScreen() {
    var period by remember { mutableStateOf(Period.WEEK) }
    var tab by remember { mutableIntStateOf(0) }
    val st = remember(period, Store.data) { Stats.compute(period) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("İstatistikler", back = { Nav.back() }) {
            IconButton(onClick = { Share.text(Report.month()) }) { Icon(Icons.Rounded.Share, "Raporu paylaş") }
        }
        PillRow(listOf(Period.DAY, Period.WEEK, Period.MONTH, Period.YEAR, Period.ALL), period, { if (it == Period.DAY) "Gün" else it.label }) { period = it }
        Spacer(Modifier.height(6.dp))
        PillRow(listOf(0, 1, 2, 3, 4), tab, { listOf("Genel", "Görevler", "Okuma", "İzleme", "Alışkanlık")[it] }, RC.Purple) { tab = it }
        LazyColumn(contentPadding = PaddingValues(20.dp)) {
            item {
                when (tab) {
                    0 -> {
                        val rate = if (st.tasksTotal > 0) st.tasksDone.toFloat() / st.tasksTotal else 0f
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Ring(rate, 130.dp, 12.dp) { Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("%${(rate * 100).toInt()}", fontWeight = FontWeight.Black, fontSize = 28.sp); Text("görev oranı", color = Muted, fontSize = 11.sp) } }
                            Column(Modifier.padding(start = 18.dp)) {
                                StatLine(Icons.Rounded.TaskAlt, RC.Orange, "${st.tasksDone}", "tamamlanan görev")
                                StatLine(Icons.AutoMirrored_MenuBook, RC.BookBlue, "${st.booksDone}", "bitirilen kitap")
                                StatLine(Icons.Rounded.Movie, RC.Purple, "${st.moviesWatched + st.episodesWatched}", "film/bölüm")
                                StatLine(Icons.Rounded.Repeat, RC.Green, "%${(st.habitRate * 100).toInt()}", "alışkanlık")
                            }
                        }
                        if (st.daily.isNotEmpty()) { SectionHead("Günlük tamamlanan görev"); BarChart(st.daily.takeLast(31).map { (d, v) -> (if (st.daily.size <= 7) Fmt.dow(LocalDate.ofEpochDay(d), true) else "${LocalDate.ofEpochDay(d).dayOfMonth}") to v }) }
                        if (st.tasksDone == 0 && st.pagesRead == 0 && st.episodesWatched == 0 && st.moviesWatched == 0) Text("Bu dönemde kayıt yok. İstatistikler yalnızca girdiğin verilerden hesaplanır.", color = Muted, modifier = Modifier.padding(top = 16.dp))
                    }
                    1 -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatTile("${st.tasksDone}", "Tamamlanan", Icons.Rounded.CheckCircle, RC.Green, Modifier.weight(1f))
                            StatTile("${st.tasksOverdue}", "Geciken", Icons.Rounded.Warning, RC.Red, Modifier.weight(1f))
                            StatTile("${st.postponed}", "Erteleme", Icons.Rounded.EventRepeat, RC.Orange, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatTile(if (st.tasksTotal > 0) "%${st.tasksDone * 100 / st.tasksTotal}" else "–", "Tamamlama oranı", Icons.Rounded.Percent, RC.Blue, Modifier.weight(1f))
                            StatTile(Fmt.dur(st.focusMin), "Odak süresi", Icons.Rounded.Timer, RC.Green, Modifier.weight(1f))
                        }
                        if (st.byCategory.isNotEmpty()) { SectionHead("Kategoriye göre"); st.byCategory.forEach { (c, n) -> BarLine(c, n, st.byCategory.maxOf { it.second }, RC.Orange) } }
                        TimeReport(period)
                    }
                    2 -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatTile("${st.pagesRead}", "Sayfa", Icons.AutoMirrored_MenuBook, RC.BookBlue, Modifier.weight(1f))
                            StatTile(Fmt.dur(st.readMin), "Süre", Icons.Rounded.Timer, RC.Blue, Modifier.weight(1f))
                            StatTile("${st.booksDone}", "Bitirilen", Icons.Rounded.DoneAll, RC.Green, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatTile(if (st.pagesPerHour > 0) "${st.pagesPerHour}" else "–", "Sayfa / saat", Icons.Rounded.Speed, RC.Purple, Modifier.weight(1f))
                            StatTile(if (st.avgBookRating > 0) "%.1f".format(st.avgBookRating) else "–", "Ort. puan", Icons.Rounded.Star, RC.Yellow, Modifier.weight(1f))
                        }
                        if (st.genres.isNotEmpty()) { SectionHead("Türler"); st.genres.forEach { (g, n) -> BarLine(g, n, st.genres.maxOf { it.second }, RC.BookBlue) } }
                    }
                    3 -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatTile("${st.moviesWatched}", "Film/yapım", Icons.Rounded.Movie, RC.Purple, Modifier.weight(1f))
                            StatTile("${st.episodesWatched}", "Bölüm", Icons.Rounded.Tv, RC.Pink, Modifier.weight(1f))
                            StatTile(Fmt.dur(st.watchMin), "Kayıtlı süre", Icons.Rounded.Timer, RC.Blue, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        StatTile(if (st.avgMediaRating > 0) "%.1f".format(st.avgMediaRating) else "–", "Ortalama puan", Icons.Rounded.Star, RC.Yellow, Modifier.fillMaxWidth())
                        if (st.mediaGenres.isNotEmpty()) { SectionHead("Türler"); st.mediaGenres.forEach { (g, n) -> BarLine(g, n, st.mediaGenres.maxOf { it.second }, RC.Purple) } }
                    }
                    else -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatTile("%${(st.habitRate * 100).toInt()}", "Tamamlama", Icons.Rounded.Percent, RC.Green, Modifier.weight(1f))
                            StatTile("${st.habitDone}/${st.habitDue}", "Yapılan / beklenen", Icons.Rounded.Repeat, RC.Orange, Modifier.weight(1f))
                        }
                        SectionHead("Seriler")
                        Store.data.habits.filter { !it.archived }.forEach { h ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(h.name, Modifier.weight(1f)); Text("🔥 ${Store.streak(h.id)}  ·  en iyi ${Store.bestStreak(h.id)}", color = Muted, fontSize = 13.sp)
                            }
                        }
                        // dönem karşılaştırması
                        val prev = Stats.compute(period, Stats.range(period).first - 1)
                        if (period != Period.ALL) Text("Önceki ${period.label.lowercase(TR)}: %${(prev.habitRate * 100).toInt()} " + when {
                            st.habitRate > prev.habitRate -> "→ yükseliştesin 👏"; st.habitRate < prev.habitRate -> "→ biraz düştü, sorun değil"; else -> "→ aynı" }, color = Muted, modifier = Modifier.padding(top = 10.dp))
                    }
                }
                SectionHead("Ayın Rotası")
                RCard(Modifier.fillMaxWidth(), accent = RC.Blue) {
                    Text(Report.month(), fontSize = 14.sp)
                    GhostButton("Metin olarak paylaş", Modifier.fillMaxWidth().padding(top = 10.dp), Icons.Rounded.Share) { Share.text(Report.month()) }
                }
            }
        }
    }
}

@Composable private fun StatLine(icon: androidx.compose.ui.graphics.vector.ImageVector, c: Color, v: String, l: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) { Icon(icon, null, tint = c, modifier = Modifier.size(18.dp)); Text("  $v ", fontWeight = FontWeight.Bold); Text(l, color = Muted, fontSize = 13.sp) }
}

@Composable private fun BarLine(label: String, v: Int, max: Int, c: Color) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Row { Text(label, Modifier.weight(1f), fontSize = 14.sp); Text("$v", fontWeight = FontWeight.SemiBold) }
        Bar(v.toFloat() / max.coerceAtLeast(1), c)
    }
}

object Report {
    fun month(ref: Long = today()): String {
        val st = Stats.compute(Period.MONTH, ref)
        val d = LocalDate.ofEpochDay(ref)
        val done = Store.data.books.filter { it.status == BookStatus.DONE && it.finished != null && it.finished in Stats.range(Period.MONTH, ref) }
        val best = Store.data.habits.filter { !it.archived }.maxByOrNull { Store.streak(it.id) }
        return buildString {
            appendLine("🧭 ROTA · ${Fmt.month(d.monthValue)} ${d.year}")
            appendLine("✅ ${st.tasksDone} görev tamamlandı" + if (st.tasksTotal > 0) " (%${st.tasksDone * 100 / st.tasksTotal})" else "")
            if (st.focusMin > 0) appendLine("⏱ ${Fmt.dur(st.focusMin)} odak")
            if (st.pagesRead > 0) appendLine("📖 ${st.pagesRead} sayfa · ${st.booksDone} kitap bitti" + if (done.isNotEmpty()) ": " + done.joinToString { it.title } else "")
            if (st.moviesWatched + st.episodesWatched > 0) appendLine("🎬 ${st.moviesWatched} yapım, ${st.episodesWatched} bölüm")
            if (st.habitDue > 0) appendLine("🔁 Alışkanlıklar %${(st.habitRate * 100).toInt()}" + (best?.let { " · en uzun seri: ${it.name} (${Store.streak(it.id)})" } ?: ""))
            append("Planla. Takip Et. Başar.")
        }
    }
}

// ============================ Takvim ============================
@Composable
fun CalendarScreen() {
    var mode by remember { mutableIntStateOf(0) } // 0 ay, 1 hafta, 2 gün
    var month by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    var sel by remember { mutableLongStateOf(today()) }
    var blockDlg by remember { mutableStateOf<TimeBlock?>(null) }
    val d = Store.data
    fun dots(day: Long): List<Color> = buildList {
        if (d.tasks.any { it.date == day && it.status != TaskStatus.ARCHIVED }) add(RC.Orange)
        if (d.sessions.any { Fmt.dayOf(it.start) == day }) add(RC.BookBlue)
        if (d.watchLogs.any { it.day == day }) add(RC.Purple)
        if (d.blocks.any { it.day == day }) add(RC.Green)
    }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Takvim", back = { Nav.back() }) {
            IconButton(onClick = { sel = today(); month = LocalDate.now().withDayOfMonth(1) }) { Icon(Icons.Rounded.Today, "Bugün") }
        }
        PillRow(listOf(0, 1, 2), mode, { listOf("Ay", "Hafta", "Gün")[it] }) { mode = it }
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            item {
                when (mode) {
                    0 -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.Rounded.ChevronLeft, "Önceki ay") }
                            Text("${Fmt.month(month.monthValue)} ${month.year}", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                            IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.Rounded.ChevronRight, "Sonraki ay") }
                        }
                        MonthGrid(month, { null }, ::dots, sel) { sel = it }
                    }
                    1 -> {
                        val ws = Fmt.weekStart(sel)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { sel -= 7 }) { Icon(Icons.Rounded.ChevronLeft, "Önceki hafta") }
                            Text("${Fmt.day(ws)} – ${Fmt.day(ws + 6)}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                            IconButton(onClick = { sel += 7 }) { Icon(Icons.Rounded.ChevronRight, "Sonraki hafta") }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            (0..6).forEach { i ->
                                val day = ws + i; val ld = LocalDate.ofEpochDay(day)
                                val n = d.tasks.count { it.date == day && it.status != TaskStatus.ARCHIVED }
                                Column(Modifier.clip(RoundedCornerShape(14.dp)).background(if (day == sel) RC.Blue else Color.Transparent).clickable { sel = day }.padding(horizontal = 8.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(Fmt.dow(ld, true), fontSize = 12.sp, color = if (day == sel) RC.OnAccent else Muted)
                                    Text("${ld.dayOfMonth}", fontWeight = FontWeight.Bold, color = if (day == sel) RC.OnAccent else Ink)
                                    Text(if (n > 0) "$n" else "·", fontSize = 11.sp, color = if (day == sel) RC.OnAccent else RC.Orange)
                                }
                            }
                        }
                        val load = (0..6).map { ws + it }.map { day -> d.tasks.filter { it.date == day && it.status == TaskStatus.OPEN }.sumOf { it.estMin.coerceAtLeast(30) } }
                        val busy = load.withIndex().filter { it.value > 8 * 60 }
                        if (busy.isNotEmpty()) Text("⚠ Yoğun gün: " + busy.joinToString { Fmt.dow(LocalDate.ofEpochDay(ws + it.index)) + " (" + Fmt.dur(it.value) + ")" } + ". Bazı görevleri ertelemeyi düşünebilirsin.", color = RC.Orange, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                    else -> Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { sel -= 1 }) { Icon(Icons.Rounded.ChevronLeft, "Önceki gün") }
                        Text(Fmt.longDay(sel), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                        IconButton(onClick = { sel += 1 }) { Icon(Icons.Rounded.ChevronRight, "Sonraki gün") }
                    }
                }
                Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(dayLabel(sel) ?: "", fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
                    Chipish("+ Görev") { Nav.go(Route.TaskEdit(date = sel)) }
                    Chipish("+ Blok") { blockDlg = TimeBlock(title = "", day = sel, start = 9 * 60, end = 10 * 60) }
                    Chipish("+ Not") { Nav.go(Route.NoteEdit(link = LinkRef(LinkKind.DAY, sel.toString()))) }
                }
            }
            val tasks = d.tasks.filter { it.date == sel && it.status != TaskStatus.ARCHIVED }.sortedBy { it.time ?: Int.MAX_VALUE }
            val blocks = d.blocks.filter { it.day == sel }.sortedBy { it.start }
            val sess = d.sessions.filter { Fmt.dayOf(it.start) == sel }
            val watch = d.watchLogs.filter { it.day == sel }
            val notes = d.notes.filter { n -> n.links.any { it.kind == LinkKind.DAY && it.id == sel.toString() } }
            if (mode == 2) item { DayTimeline(sel, tasks, blocks) { blockDlg = it } }
            else {
                if (blocks.isNotEmpty()) { item { SmallLabel("Zaman blokları") }; items(blocks, key = { it.id }) { b -> BlockRow(b) { blockDlg = b } } }
                if (tasks.isNotEmpty()) { item { SmallLabel("Görevler") }; items(tasks, key = { it.id }) { TaskRow(it, compact = true) } }
            }
            if (sess.isNotEmpty()) { item { SmallLabel("Okuma") }; items(sess, key = { it.id }) { s -> Row2(Icons.AutoMirrored_MenuBook, Store.book(s.bookId)?.title ?: "Kitap", "${s.pages} sayfa · ${Fmt.dur(s.minutes)}", RC.BookBlue) { Nav.go(Route.BookDetail(s.bookId)) } } }
            if (watch.isNotEmpty()) { item { SmallLabel("İzleme") }; items(watch, key = { it.id }) { w -> Row2(Icons.Rounded.PlayCircle, Store.media(w.mediaId)?.title ?: "Yapım", if (w.episode != null) "S${w.season} B${w.episode}" else "İzlendi", RC.Purple) { Nav.go(Route.MediaDetail(w.mediaId)) } } }
            if (notes.isNotEmpty()) { item { SmallLabel("Notlar") }; items(notes, key = { it.id }) { NoteCard(it) } }
            Store.data.reviews.firstOrNull { it.day == sel }?.let { r -> item { SmallLabel("Gün sonu"); Text(listOf("", "😞", "😕", "😐", "🙂", "😄").getOrElse(r.mood) { "" } + " " + r.text) } }
            if (tasks.isEmpty() && blocks.isEmpty() && sess.isEmpty() && watch.isEmpty() && notes.isEmpty()) item { Text("Bu gün için kayıt yok.", color = Muted, modifier = Modifier.padding(vertical = 16.dp)) }
        }
    }
    blockDlg?.let { b -> BlockDialog(b) { blockDlg = null } }
}

@Composable
private fun BlockRow(b: TimeBlock, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 4.dp, height = 36.dp).clip(CircleShape).background(RC.tag(b.color)))
        Column(Modifier.padding(start = 12.dp).weight(1f)) { Text(b.title, fontWeight = FontWeight.Medium); Text("${Fmt.time(b.start)} – ${Fmt.time(b.end)} · ${Fmt.dur(b.end - b.start)}", color = Muted, fontSize = 12.sp) }
    }
}

/** Gün görünümü: 06:00–24:00 saat çizelgesi. */
@Composable
private fun DayTimeline(day: Long, tasks: List<Task>, blocks: List<TimeBlock>, onBlock: (TimeBlock) -> Unit) {
    Column(Modifier.padding(top = 8.dp)) {
        for (h in 6..23) {
            val ts = tasks.filter { (it.time ?: -1) / 60 == h }
            val bs = blocks.filter { it.start / 60 <= h && it.end > h * 60 }
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp)) {
                Text("%02d:00".format(h), color = Muted, fontSize = 12.sp, modifier = Modifier.width(52.dp).padding(top = 4.dp))
                Column(Modifier.weight(1f)) {
                    HorizontalDivider(color = LocalPal.current.line)
                    bs.forEach { b -> Text(b.title + if (b.start / 60 == h) " (${Fmt.time(b.start)}–${Fmt.time(b.end)})" else "", fontSize = 13.sp, color = Color.White,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(8.dp)).background(RC.tag(b.color).copy(alpha = 0.75f)).clickable { onBlock(b) }.padding(horizontal = 8.dp, vertical = 4.dp)) }
                    ts.forEach { TaskRow(it, compact = true) }
                }
            }
        }
        val untimed = tasks.filter { it.time == null }
        if (untimed.isNotEmpty()) { SmallLabel("Saatsiz"); untimed.forEach { TaskRow(it, compact = true) } }
    }
}

@Composable
private fun BlockDialog(b0: TimeBlock, dismiss: () -> Unit) {
    var b by remember { mutableStateOf(b0) }
    var pickS by remember { mutableStateOf(false) }; var pickE by remember { mutableStateOf(false) }
    val exists = Store.data.blocks.any { it.id == b.id }
    val conflicts = Store.conflicts(b.day, b.start, b.end - b.start, b.id)
    AlertDialog(onDismissRequest = dismiss, title = { Text(if (exists) "Zaman bloğu" else "Yeni zaman bloğu") },
        text = { Column {
            Field(b.title, { b = b.copy(title = it) }, "Ad (Ders çalışma, spor…)")
            PickRow(Icons.Rounded.Schedule, "Başlangıç", Fmt.time(b.start)) { pickS = true }
            PickRow(Icons.Rounded.Schedule, "Bitiş", Fmt.time(b.end)) { pickE = true }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                (0..5).forEach { i -> Box(Modifier.size(26.dp).clip(CircleShape).background(RC.tag(i)).clickable { b = b.copy(color = i) }) }
            }
            if (b.end <= b.start) Text("Bitiş başlangıçtan sonra olmalı.", color = RC.Red, fontSize = 12.sp)
            if (conflicts.isNotEmpty()) Text("⚠ Çakışma: " + conflicts.joinToString(), color = RC.Orange, fontSize = 12.sp)
        } },
        confirmButton = { TextButton(enabled = b.title.isNotBlank() && b.end > b.start, onClick = { Store.saveBlock(b); dismiss() }) { Text("Kaydet") } },
        dismissButton = { Row { if (exists) TextButton(onClick = { Store.deleteBlock(b.id); dismiss() }) { Text("Sil", color = RC.Red) }; TextButton(onClick = dismiss) { Text("Vazgeç") } } })
    if (pickS) TimePick(b.start, { pickS = false }) { b = b.copy(start = it, end = if (b.end <= it) it + 60 else b.end) }
    if (pickE) TimePick(b.end, { pickE = false }) { b = b.copy(end = it) }
}

// ============================ Odak / pomodoro ============================
object FocusState {
    var endAt by mutableLongStateOf(0L)
    var phase by mutableStateOf("focus")   // focus | break
    var taskId by mutableStateOf<String?>(null)
    var startedAt by mutableLongStateOf(0L)
    var planned by mutableIntStateOf(25)
    var paused by mutableLongStateOf(0L)   // duraklatıldıysa kalan ms
    var round by mutableIntStateOf(1)
}

@Composable
fun FocusScreen(taskIdIn: String?) {
    val s = Store.s
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { if (FocusState.endAt == 0L && FocusState.paused == 0L) { FocusState.taskId = taskIdIn ?: FocusState.taskId; FocusState.planned = s.pomodoroWork } }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { nowMs = System.currentTimeMillis(); delay(500) } }
    val running = FocusState.endAt > 0
    val remain = if (running) (FocusState.endAt - nowMs).coerceAtLeast(0) else if (FocusState.paused > 0) FocusState.paused else FocusState.planned * 60_000L
    val total = (if (FocusState.phase == "focus") FocusState.planned else s.pomodoroBreak) * 60_000L
    val c = if (FocusState.phase == "focus") RC.Blue else RC.Green
    fun finishPhase() {
        val mins = ((System.currentTimeMillis() - FocusState.startedAt) / 60_000).toInt().coerceAtLeast(1)
        if (FocusState.phase == "focus") Store.addFocus(FocusSession(taskId = FocusState.taskId, start = FocusState.startedAt, minutes = mins.coerceAtMost(FocusState.planned), planned = FocusState.planned))
        FocusAlarm.cancel(ctx)
        if (FocusState.phase == "focus") Deep.end(ctx)
        FocusState.endAt = 0; FocusState.paused = 0
        FocusState.phase = if (FocusState.phase == "focus") "break" else "focus"
        if (FocusState.phase == "focus") FocusState.round++
    }
    LaunchedEffect(remain, running) { if (running && remain == 0L) { finishPhase(); Snack.show(if (FocusState.phase == "break") "Odak bitti — ${s.pomodoroBreak} dk mola" else "Mola bitti — yeni tur") } }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(c.copy(alpha = 0.22f), LocalPal.current.bg))), horizontalAlignment = Alignment.CenterHorizontally) {
        ScreenHeader("Odak oturumu", back = { Nav.back() })
        Text(if (FocusState.phase == "focus") "Odak · tur ${FocusState.round}" else "Mola", color = c, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        FocusState.taskId?.let { Store.task(it) }?.let { Text(it.title, color = Muted, modifier = Modifier.padding(4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        Spacer(Modifier.height(24.dp))
        Ring(1f - remain.toFloat() / total.coerceAtLeast(1), 240.dp, 14.dp, c, if (FocusState.phase == "focus") RC.Purple else RC.BookBlue) {
            Text(Fmt.clock(remain), fontWeight = FontWeight.Black, fontSize = 50.sp)
        }
        Spacer(Modifier.height(20.dp))
        if (!running && FocusState.paused == 0L && FocusState.phase == "focus") Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(15, 25, 45, 60, 90).forEach { m -> Pill("$m dk", FocusState.planned == m, c) { FocusState.planned = m } }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(horizontal = 24.dp)) {
            if (running) GhostButton("Duraklat", Modifier.weight(1f), Icons.Rounded.Pause, c) { FocusState.paused = remain; FocusState.endAt = 0; FocusAlarm.cancel(ctx) }
            else PrimaryButton(if (FocusState.paused > 0) "Devam" else "Başlat", Modifier.weight(1f), Icons.Rounded.PlayArrow, c) {
                val ms = if (FocusState.paused > 0) FocusState.paused else (if (FocusState.phase == "focus") FocusState.planned else s.pomodoroBreak) * 60_000L
                if (FocusState.paused == 0L) FocusState.startedAt = System.currentTimeMillis()
                FocusState.endAt = System.currentTimeMillis() + ms; FocusState.paused = 0
                FocusAlarm.set(ctx, FocusState.endAt, FocusState.phase == "focus")
                if (FocusState.phase == "focus") Deep.start(ctx, (ms / 60_000).toInt(), FocusState.taskId?.let { Store.task(it)?.title })
            }
            if (running || FocusState.paused > 0) GhostButton(if (FocusState.phase == "focus") "Bitir" else "Molayı geç", Modifier.weight(1f), Icons.Rounded.Stop, RC.Red) { finishPhase() }
        }
        if (FocusState.taskId == null) {
            val open = Store.data.tasks.filter { it.status == TaskStatus.OPEN && (it.date == null || it.date <= today()) }.take(6)
            if (open.isNotEmpty()) {
                Text("Bir göreve bağla (süresi göreve yazılır)", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 20.dp))
                FlowRow(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { open.forEach { t -> Pill(t.title.take(24), false, c) { FocusState.taskId = t.id } } }
            }
        }
        Text("Ortam sesi", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 18.dp))
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { Ambient.kinds.forEach { (k, l) -> Pill(l, Ambient.playing == k, c) { Ambient.toggle(k) } } }
        if (Ambient.playing.isNotBlank()) Slider(Store.s.ambientVol, { v -> Store.settings { it.copy(ambientVol = v) } }, Modifier.padding(horizontal = 40.dp), colors = SliderDefaults.colors(thumbColor = c, activeTrackColor = c))
        val deep = listOfNotNull(if (Store.s.deepSeyir && Pk.installed(ctx, Pk.SEYIR)) "Seyir dikkat dağıtıcıları kapatır" else null, if (Store.s.deepKadraj && Pk.installed(ctx, Pk.KADRAJ)) "Kadraj odak listesini çalar" else null)
        if (deep.isNotEmpty()) Text("Derin odak: " + deep.joinToString(" · "), color = Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
        val todayMin = Store.data.focus.filter { Fmt.dayOf(it.start) == today() && it.kind == "focus" }.sumOf { it.minutes }
        Text("Bugün toplam odak: ${Fmt.dur(todayMin)}", color = Muted, modifier = Modifier.padding(16.dp))
    }
    if (running) KeepScreenOn()
}

// ============================ Gün sonu ============================
@Composable
fun DayEndScreen() {
    val t = today()
    val d = Store.data
    val ex = d.reviews.firstOrNull { it.day == t }
    var mood by remember { mutableIntStateOf(ex?.mood ?: 0) }
    var text by remember { mutableStateOf(ex?.text ?: "") }
    val done = d.tasks.filter { it.doneAt?.let { x -> Fmt.dayOf(x) } == t }
    val left = d.tasks.filter { it.status == TaskStatus.OPEN && it.date != null && it.date <= t }
    val pages = Store.pagesOn(t)
    val eps = d.watchLogs.filter { it.day == t }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Gün sonu", back = { Nav.back() })
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(20.dp)) {
            item {
                Text(Fmt.longDay(t), color = Muted)
                Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("${done.size}", "Tamamlanan", Icons.Rounded.CheckCircle, RC.Green, Modifier.weight(1f))
                    StatTile("${left.size}", "Kalan", Icons.Rounded.Schedule, RC.Orange, Modifier.weight(1f))
                    StatTile("$pages", "Sayfa", Icons.AutoMirrored_MenuBook, RC.BookBlue, Modifier.weight(1f))
                }
                if (eps.isNotEmpty()) Text("🎬 Bugün izlediklerin: " + eps.mapNotNull { Store.media(it.mediaId)?.title }.distinct().joinToString(), modifier = Modifier.padding(bottom = 8.dp))
                if (done.isNotEmpty()) { SmallLabel("Bugün bitirdiklerin"); done.forEach { Text("✓ ${it.title}", modifier = Modifier.padding(vertical = 2.dp)) } }
                if (left.isNotEmpty()) {
                    SmallLabel("Kalanları planla")
                    Text("Yarına taşımak istediklerini seç. Hiçbiri otomatik taşınmaz.", color = Muted, fontSize = 12.sp)
                }
            }
            items(left, key = { it.id }) { tk ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                    Text(tk.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Chipish("Yarın") { Store.postpone(tk.id, t + 1) }
                    Chipish("Tamamla") { Store.toggleDone(tk.id) }
                }
            }
            item {
                if (left.size > 1) TextButton(onClick = { left.forEach { Store.postpone(it.id, t + 1) }; Snack.show("${left.size} görev yarına taşındı") }) { Text("Hepsini yarına taşı") }
                SmallLabel("Bugün nasıldı?")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("😞", "😕", "😐", "🙂", "😄").forEachIndexed { i, e ->
                        Box(Modifier.size(48.dp).clip(CircleShape).background(if (mood == i + 1) RC.Purple.copy(alpha = 0.35f) else LocalPal.current.surface2).clickable { mood = i + 1 }, contentAlignment = Alignment.Center) { Text(e, fontSize = 24.sp) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Field(text, { text = it }, "Kısa değerlendirme (isteğe bağlı)", singleLine = false, minLines = 3)
            }
        }
        PrimaryButton("Günü kapat", Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), Icons.Rounded.NightsStay, RC.Purple) {
            Store.saveReview(DayReview(t, mood, text.trim())); Snack.show("İyi geceler 🌙"); Nav.back()
        }
        val ctxIz = LocalContext.current
        TextButton(onClick = { Store.saveReview(DayReview(t, mood, text.trim())); Eco.sendToIz(ctxIz, mood) }, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp)) {
            Text(if (Eco.izReady(ctxIz)) "İz'e girdi taslağı olarak gönder" else "Günün özetini paylaş", color = RC.Pink)
        }
    }
}

// ============================ Ayarlar ============================
@Composable
fun SettingsScreen() {
    val s = Store.s
    val ctx = LocalContext.current
    var cardsDlg by remember { mutableStateOf(false) }
    var newCat by remember { mutableStateOf("") }
    var timeFor by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Ayarlar", back = { Nav.back() })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 30.dp)) {
            Group("Görünüm") {
                Column(Modifier.padding(14.dp)) {
                    Text("Tema", fontWeight = FontWeight.Medium)
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { ThemeMode.entries.forEach { m -> Pill(m.label, s.theme == m) { Store.settings { it.copy(theme = m) } } } }
                    Text("Yazı boyutu", fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 14.dp))
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0.9f to "Küçük", 1f to "Normal", 1.15f to "Büyük", 1.3f to "Çok büyük").forEach { (v, l) -> Pill(l, s.fontScale == v) { Store.settings { it.copy(fontScale = v) } } }
                    }
                }
                Toggle("Azaltılmış hareket", "Geçiş animasyonlarını kapatır, pil dostu", s.reduceMotion) { v -> Store.settings { it.copy(reduceMotion = v) } }
                Toggle("Ekosistem temasını izle", "Kasa'da ortak tema açıksa mod ve vurgu rengi oradan gelir", s.ecoFollow) { v -> Store.settings { it.copy(ecoFollow = v) }; EcoTheme.load(ctx) }
                Toggle("Sade ana sayfa", "Sadece ilerleme, rota ve devam et", s.minimalHome) { v -> Store.settings { it.copy(minimalHome = v) } }
                Row2(Icons.Rounded.Dashboard, "Ana sayfa kartları", "Sırala ve gizle") { cardsDlg = true }
                Field(s.name, { v -> Store.settings { it.copy(name = v.take(30)) } }, "Adın", Modifier.padding(14.dp))
            }
            Group("Bildirimler") {
                Toggle("Görev hatırlatmaları", null, s.notifTasks) { v -> Store.settings { it.copy(notifTasks = v) }; Reminders.rescheduleAll(ctx) }
                Toggle("Sabah kartı", "Ders, hava, yemek ve ilk işlerin tek bildirimde", s.sabahAt != null) { v -> Store.settings { it.copy(sabahAt = if (v) 8 * 60 + 30 else null) }; Reminders.rescheduleAll(ctx) }
                s.sabahAt?.let { sa -> Row2(Icons.Rounded.WbSunny, "Sabah kartı saati", Fmt.time(sa)) { timeFor = "sabah" } }
                Toggle("Alışkanlık hatırlatmaları", null, s.notifHabits) { v -> Store.settings { it.copy(notifHabits = v) }; Reminders.rescheduleAll(ctx) }
                Toggle("Okuma hatırlatması", "Her gün ${Fmt.time(s.readingRemindAt)}", s.notifReading) { v -> Store.settings { it.copy(notifReading = v) }; Reminders.rescheduleAll(ctx) }
                if (s.notifReading) Row2(Icons.Rounded.Schedule, "Okuma hatırlatma saati", Fmt.time(s.readingRemindAt)) { timeFor = "read" }
                Toggle("Akşam izleme önerisi", "İzlenecek listenden bir öneri (20:30)", s.notifWatch) { v -> Store.settings { it.copy(notifWatch = v) }; Reminders.rescheduleAll(ctx) }
                Row2(Icons.Rounded.DoNotDisturbOn, "Sessiz saatler", "${Fmt.time(s.quietFrom)} – ${Fmt.time(s.quietTo)} arası bildirim yok") { timeFor = "qf" }
                Toggle("Bildirim içeriğini gizle", "Kilit ekranında görev adı yerine \"Hatırlatman var\"", s.hideNotifContent) { v -> Store.settings { it.copy(hideNotifContent = v) } }
            }
            Group("Hedefler ve odak") {
                Column(Modifier.padding(14.dp)) {
                    Field(if (s.dailyPageGoal > 0) "${s.dailyPageGoal}" else "", { v -> Store.settings { it.copy(dailyPageGoal = v.filter(Char::isDigit).take(4).toIntOrNull() ?: 0) } }, "Günlük sayfa hedefi (0 = yok)", number = true)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("${s.pomodoroWork}", { v -> Store.settings { it.copy(pomodoroWork = v.filter(Char::isDigit).take(3).toIntOrNull()?.coerceIn(5, 180) ?: 25) } }, "Odak (dk)", Modifier.weight(1f), number = true)
                        Field("${s.pomodoroBreak}", { v -> Store.settings { it.copy(pomodoroBreak = v.filter(Char::isDigit).take(2).toIntOrNull()?.coerceIn(1, 60) ?: 5) } }, "Mola (dk)", Modifier.weight(1f), number = true)
                    }
                }
            }
            Group("Kategoriler") {
                Column(Modifier.padding(14.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        s.categories.forEach { c -> Pill("$c  ✕", false, RC.Orange) { Store.settings { it.copy(categories = it.categories - c) } } }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Field(newCat, { newCat = it }, "Yeni kategori", Modifier.weight(1f))
                        TextButton(onClick = { if (newCat.isNotBlank()) Store.settings { it.copy(categories = (it.categories + newCat.trim()).distinct()) }; newCat = "" }) { Text("Ekle") }
                    }
                }
            }
            Group("Gizlilik ve güvenlik") {
                Toggle("Uygulama kilidi", "Açılışta parmak izi / yüz / telefon şifresi", s.lock) { v ->
                    val ok = BiometricManager.from(ctx).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS
                    if (v && !ok) Snack.show("Önce telefona ekran kilidi tanımla") else Store.settings { it.copy(lock = v) }
                }
                Row2(Icons.Rounded.Shield, "Verilerin nerede?", "Hepsi bu telefonda, uygulamanın özel klasöründe. Köprü eşitlemesini açarsan yalnızca görevler (başlık, not, tarih, saat, öncelik, kategori, durum) Köprü sunucusuna gider; gerisi telefonda kalır.")
            }
            Group("Köprü · Claude") {
                kopru.sync.KopruCard("Giden: görevlerin başlığı, notu, tarihi, saati, önceliği, kategorisi ve tamamlanma durumu. Arşivlenenler, alt görevler, alışkanlıklar, odak ve diğer her şey telefonda kalır. Claude'un eklediği saatli görevlere 10 dk önce hatırlatma kurulur.", Modifier.padding(8.dp))
            }
            Group("Widget") {
                Row2(Icons.Rounded.Widgets, "Ana ekran widget'ı", "Ana ekranda boş yere basılı tut → Widget'lar → ROTA. Bugünkü görevler, ilerleme, aktif kitap ve hızlı ekle.")
            }
        }
    }
    if (cardsDlg) HomeCardsDialog { cardsDlg = false }
    timeFor?.let { k ->
        TimePick(when (k) { "read" -> s.readingRemindAt; "sabah" -> s.sabahAt ?: 510; "qf" -> s.quietFrom; else -> s.quietTo }, { timeFor = null }) { v ->
            when (k) { "read" -> Store.settings { it.copy(readingRemindAt = v) }; "sabah" -> Store.settings { it.copy(sabahAt = v) }; "qf" -> { Store.settings { it.copy(quietFrom = v) }; timeFor = "qt"; return@TimePick }; else -> Store.settings { it.copy(quietTo = v) } }
            Reminders.rescheduleAll(ctx)
        }
    }
}

@Composable
fun Toggle(title: String, sub: String?, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium); if (sub != null) Text(sub, color = Muted, fontSize = 13.sp) }
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = RC.Blue))
    }
}

private val cardNames = mapOf("progress" to "Günün ilerlemesi", "route" to "Bugünün rotası", "priority" to "Öncelikli ve yaklaşanlar", "continue" to "Devam et", "habits" to "Alışkanlıklar", "goals" to "Hedefler", "dayend" to "Gün sonu (akşam)")

@Composable
private fun HomeCardsDialog(dismiss: () -> Unit) {
    var order by remember { mutableStateOf(Store.s.homeCards) }
    var hidden by remember { mutableStateOf(Store.s.hiddenCards.toSet()) }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Ana sayfa kartları") },
        text = { Column {
            order.forEachIndexed { i, c ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(c !in hidden, { v -> hidden = if (v) hidden - c else hidden + c })
                    Text(cardNames[c] ?: c, Modifier.weight(1f), fontSize = 14.sp)
                    IconButton(onClick = { if (i > 0) order = order.toMutableList().apply { add(i - 1, removeAt(i)) } }, enabled = i > 0) { Icon(Icons.Rounded.KeyboardArrowUp, "Yukarı") }
                    IconButton(onClick = { if (i < order.lastIndex) order = order.toMutableList().apply { add(i + 1, removeAt(i)) } }, enabled = i < order.lastIndex) { Icon(Icons.Rounded.KeyboardArrowDown, "Aşağı") }
                }
            }
        } },
        confirmButton = { TextButton(onClick = { Store.settings { it.copy(homeCards = order, hiddenCards = hidden.toList()) }; dismiss() }) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Vazgeç") } })
}

// ============================ Veri yönetimi ============================
@Composable
fun DataScreen() {
    val ctx = LocalContext.current
    var preview by remember { mutableStateOf<BackupPreview?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var wipe by remember { mutableStateOf<String?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) Snack.show(if (Backup.write(ctx, uri)) "Yedek kaydedildi" else "Yedek yazılamadı")
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) Backup.read(ctx, uri).onSuccess { preview = it }.onFailure { err = it.message ?: "Dosya okunamadı" }
    }
    val autos = remember(Store.data) { Backup.autoList(ctx) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Yedekleme ve veri", back = { Nav.back() })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 30.dp)) {
            RCard(Modifier.padding(horizontal = 20.dp).fillMaxWidth(), accent = RC.Orange) {
                Text("⚠ Yedek dosyası kişisel içerik taşır", fontWeight = FontWeight.SemiBold)
                Text("Görevlerin, notların, alıntıların ve izleme geçmişin dosyada açık metin olarak bulunur. Güvendiğin bir yerde sakla.", color = Muted, fontSize = 13.sp)
            }
            Group("Yedekle") {
                Row2(Icons.Rounded.Download, "JSON olarak dışa aktar", Backup.counts(Store.data).filter { it.second > 0 }.joinToString { "${it.second} ${it.first.lowercase(TR)}" }.ifBlank { "Henüz veri yok" }, RC.Green) {
                    Lock.suppress = true; export.launch("rota-yedek-${LocalDate.now()}.json")
                }
                Row2(Icons.Rounded.Upload, "Yedekten geri yükle", "Dosya seç → doğrula → önizle → onayla") { Lock.suppress = true; import.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
                Row2(Icons.Rounded.Share, "Yedeği paylaş", "Drive, e-posta vb. uygulamaya gönder", RC.BlueSoft) { Share.file(ctx, "rota-yedek-${LocalDate.now()}.json", Store.exportJson()) }
            }
            Group("Cihaz içi otomatik yedek") {
                Toggle("Otomatik yedek", "Günde bir kez, son 7 gün telefonda saklanır", Store.s.autoBackup) { v -> Store.settings { it.copy(autoBackup = v) }; if (v) Backup.autoBackupIfDue(ctx) }
                if (autos.isEmpty()) Text("Henüz otomatik yedek yok.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(14.dp))
                autos.forEach { f ->
                    Row2(Icons.Rounded.History, f.name.removePrefix("rota-").removeSuffix(".json"), "%.0f KB · geri yüklemek için dokun".format(f.length() / 1024.0), Muted) {
                        Backup.parse(f.readText()).onSuccess { preview = it }.onFailure { err = it.message }
                    }
                }
            }
            Group("Veriyi sil") {
                listOf("tasks" to "Görevler, şablonlar ve zaman blokları", "habits" to "Alışkanlıklar ve hedefler", "books" to "Kitaplık, oturumlar ve notlar", "media" to "İzleme listesi ve geçmiş", "notes" to "Notlar, etiketler ve koleksiyonlar", "all" to "TÜM VERİ")
                    .forEach { (k, l) -> Row2(Icons.Rounded.DeleteForever, l, null, RC.Red) { wipe = k } }
            }
        }
    }
    preview?.let { p -> RestoreDialog(p) { preview = null } }
    err?.let { e -> AlertDialog(onDismissRequest = { err = null }, title = { Text("Geri yükleme yapılamadı") }, text = { Text("$e\n\nMevcut verine dokunulmadı.") }, confirmButton = { TextButton(onClick = { err = null }) { Text("Tamam") } }) }
    wipe?.let { k ->
        var typed by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { wipe = null }, title = { Text("Kalıcı olarak sil") },
            text = { Column { Text("Bu işlem geri alınamaz. Önce yedek almanı öneririz.\nOnaylamak için SİL yaz."); Field(typed, { typed = it }, "SİL") } },
            confirmButton = { TextButton(enabled = typed.trim().uppercase(TR) == "SİL", onClick = { Backup.autoBackupIfDue(ctx); Backup.wipe(k); wipe = null; Snack.show("Silindi") }) { Text("Sil", color = RC.Red) } },
            dismissButton = { TextButton(onClick = { wipe = null }) { Text("Vazgeç") } })
    }
}

@Composable
private fun RestoreDialog(p: BackupPreview, dismiss: () -> Unit) {
    var mode by remember { mutableStateOf(Backup.Conflict.MERGE_KEEP) }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Yedek önizlemesi") },
        text = { Column {
            Text("Oluşturulma: ${Fmt.stamp(p.created)} · format ${p.format}", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            p.counts.filter { it.second > 0 }.forEach { (k, v) -> Row { Text(k, Modifier.weight(1f)); Text("$v", fontWeight = FontWeight.Bold) } }
            if (p.counts.all { it.second == 0 }) Text("Yedek boş görünüyor.", color = RC.Orange)
            SmallLabel("Çakışma durumunda")
            Backup.Conflict.entries.forEach { c ->
                Row(Modifier.fillMaxWidth().clickable { mode = c }, verticalAlignment = Alignment.CenterVertically) { RadioButton(mode == c, { mode = c }); Text(c.label, fontSize = 14.sp) }
            }
        } },
        confirmButton = { TextButton(onClick = {
            Store.writeNow()
            Store.replaceAll(Backup.merge(Store.data, p.data, mode))
            dismiss(); Snack.show("Geri yüklendi")
        }) { Text("Geri yükle") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Vazgeç") } })
}


/** Zaman nereye gitti: odak oturumları + elle girilen gerçek süre, görev ve kategoriye göre; tahmin isabeti. */
@Composable
private fun TimeReport(period: Period) {
    val d = Store.data
    val r = remember(period) { Stats.range(period) }
    val rep = remember(period, d) {
        val byTask = HashMap<String, Int>()
        d.focus.filter { it.kind == "focus" && it.taskId != null && Fmt.dayOf(it.start) in r }.forEach { byTask[it.taskId!!] = (byTask[it.taskId] ?: 0) + it.minutes }
        // odak oturumu olmayan, elle "gerçek süre" girilmiş bitmiş görevler
        d.tasks.filter { it.actualMin > 0 && it.doneAt != null && Fmt.dayOf(it.doneAt) in r && it.id !in byTask }.forEach { byTask[it.id] = it.actualMin }
        val tasks = byTask.mapNotNull { (id, m) -> d.tasks.firstOrNull { it.id == id }?.let { it to m } }.sortedByDescending { it.second }
        val cats = tasks.groupBy { it.first.category.ifBlank { "Diğer" } }.map { (c, l) -> c to l.sumOf { it.second } }.sortedByDescending { it.second }
        val est = d.tasks.filter { it.estMin > 0 && it.doneAt != null && Fmt.dayOf(it.doneAt) in r }.mapNotNull { t -> (byTask[t.id] ?: t.actualMin.takeIf { it > 0 })?.let { t.estMin to it } }
        Triple(tasks, cats, est)
    }
    val (tasks, cats, est) = rep
    SectionHead("Zaman nereye gitti?")
    if (tasks.isEmpty()) { Text("Bu dönemde göreve bağlı odak süresi yok. Görevden \"Odaklan\" ile başlarsan süre o göreve yazılır.", color = Muted, fontSize = 13.sp); return }
    val total = tasks.sumOf { it.second }
    Text("Toplam ${Fmt.dur(total)} · ${tasks.size} görev", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
    cats.take(6).forEach { (c, m) -> BarLine("$c · ${Fmt.dur(m)}", m, cats.first().second, RC.Green) }
    Spacer(Modifier.height(8.dp))
    tasks.take(8).forEach { (t, m) -> BarLine("${t.title.take(28)} · ${Fmt.dur(m)}", m, tasks.first().second, RC.Blue) }
    if (est.size >= 2) {
        val ratio = est.sumOf { it.second }.toFloat() / est.sumOf { it.first }.coerceAtLeast(1)
        Text(when {
            ratio > 1.25f -> "Tahminlerin ortalama %${((ratio - 1) * 100).toInt()} kısa kalıyor — süreleri biraz bol tut."
            ratio < 0.8f -> "Görevler tahmininden %${((1 - ratio) * 100).toInt()} kısa sürüyor — daha sıkı planlayabilirsin."
            else -> "Tahminlerin isabetli (±%20) 👍"
        } + " (${est.size} görev)", fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
    }
}
