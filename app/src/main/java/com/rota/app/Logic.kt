package com.rota.app

import android.content.Context
import android.net.Uri
import java.io.File
import java.text.Collator
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

val TR: Locale = Locale.forLanguageTag("tr-TR")

object Fmt {
    val trCollator: Collator = Collator.getInstance(TR).apply { strength = Collator.PRIMARY }
    private val zone get() = ZoneId.systemDefault()

    fun date(d: Long): LocalDate = LocalDate.ofEpochDay(d)
    fun dayOf(ms: Long): Long = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toEpochDay()
    fun month(m: Int) = java.time.Month.of(m).getDisplayName(TextStyle.FULL, TR).replaceFirstChar { it.titlecase(TR) }
    fun dow(d: LocalDate, short: Boolean = false) = d.dayOfWeek.getDisplayName(if (short) TextStyle.SHORT else TextStyle.FULL, TR).replaceFirstChar { it.titlecase(TR) }

    fun day(d: Long): String {
        val t = today()
        return when (d) {
            t -> "Bugün"; t + 1 -> "Yarın"; t - 1 -> "Dün"
            else -> { val x = date(d); "${x.dayOfMonth} ${month(x.monthValue)}" + if (x.year != LocalDate.now().year) " ${x.year}" else "" }
        }
    }
    fun longDay(d: Long): String { val x = date(d); return "${x.dayOfMonth} ${month(x.monthValue)} ${x.year}, ${dow(x)}" }
    fun time(min: Int) = "%02d:%02d".format(min / 60, min % 60)
    fun dur(min: Int): String = when { min <= 0 -> "0 dk"; min < 60 -> "$min dk"; min % 60 == 0 -> "${min / 60} sa"; else -> "${min / 60} sa ${min % 60} dk" }
    fun clock(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%02d:%02d".format(s / 60, s % 60) }
    fun stamp(ms: Long): String { val z = Instant.ofEpochMilli(ms).atZone(zone); return day(z.toLocalDate().toEpochDay()) + " " + "%02d:%02d".format(z.hour, z.minute) }

    fun weekStart(d: Long = today()): Long = date(d).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toEpochDay()
    fun weekendDay(): Long { val t = LocalDate.now(); return (if (t.dayOfWeek == DayOfWeek.SATURDAY || t.dayOfWeek == DayOfWeek.SUNDAY) t.plusDays(7) else t).with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY)).toEpochDay() }

    /** Türkçe büyük/küçük harf ve aksan duyarsız karşılaştırma için sadeleştirme (ı/i, ş/s, ğ/g ...). */
    fun fold(s: String): String = s.lowercase(TR).map {
        when (it) { 'ı' -> 'i'; 'ş' -> 's'; 'ğ' -> 'g'; 'ü' -> 'u'; 'ö' -> 'o'; 'ç' -> 'c'; 'â' -> 'a'; 'î' -> 'i'; 'û' -> 'u'; else -> it }
    }.joinToString("")
}

// ============================ Görev görünümleri ============================
enum class TaskView(val label: String) { TODAY("Bugün"), WEEK("Bu Hafta"), PENDING("Bekleyenler"), PLANNED("Planlanmış"), DONE("Tamamlanan"), ARCHIVE("Arşiv") }
enum class TaskSort(val label: String) { DATE("Tarih"), PRIORITY("Öncelik"), TITLE("Başlık"), CREATED("Eklenme") }

object Tasks {
    fun inView(v: TaskView, all: List<Task>): List<Task> {
        val t = today(); val ws = Fmt.weekStart(); val we = ws + 6
        return when (v) {
            // bugün: bugünün + gecikmiş açık görevler
            TaskView.TODAY -> all.filter { it.status == TaskStatus.OPEN && it.date != null && it.date <= t } + all.filter { it.status == TaskStatus.DONE && it.doneAt?.let { d -> Fmt.dayOf(d) } == t && (it.date == null || it.date <= t) }
            TaskView.WEEK -> all.filter { it.status != TaskStatus.ARCHIVED && it.date != null && it.date in ws..we }
            TaskView.PENDING -> all.filter { it.status == TaskStatus.OPEN && it.date == null }
            TaskView.PLANNED -> all.filter { it.status == TaskStatus.OPEN && it.date != null && it.date > t }
            TaskView.DONE -> all.filter { it.status == TaskStatus.DONE }
            TaskView.ARCHIVE -> all.filter { it.status == TaskStatus.ARCHIVED }
        }
    }

    fun sort(l: List<Task>, s: TaskSort): List<Task> {
        val open = compareBy<Task> { it.status == TaskStatus.DONE }.thenByDescending { it.pinned }
        return when (s) {
            TaskSort.DATE -> l.sortedWith(open.thenBy { it.date ?: Long.MAX_VALUE }.thenBy { it.time ?: Int.MAX_VALUE }.thenByDescending { it.priority.ordinal })
            TaskSort.PRIORITY -> l.sortedWith(open.thenByDescending { it.priority.ordinal }.thenBy { it.date ?: Long.MAX_VALUE }.thenBy { it.time ?: Int.MAX_VALUE })
            TaskSort.TITLE -> l.sortedWith(open.thenBy(Fmt.trCollator) { it.title })
            TaskSort.CREATED -> l.sortedWith(open.thenByDescending { it.created })
        }
    }

    fun overdue(t: Task) = t.status == TaskStatus.OPEN && t.date != null && (t.date < today() || (t.date == today() && t.time != null && t.time < java.time.LocalTime.now().let { it.hour * 60 + it.minute } - 1))
}

// ============================ Evrensel arama ============================
data class Hit(val kind: LinkKind, val id: String, val title: String, val context: String, val noteId: String? = null)

object Search {
    fun run(q: String, d: RotaData = Store.data, kinds: Set<LinkKind> = LinkKind.entries.toSet(), tag: String? = null): List<Hit> {
        val k = Fmt.fold(q.trim()); if (k.isEmpty() && tag == null) return emptyList()
        fun m(vararg s: String) = k.isEmpty() || s.any { Fmt.fold(it).contains(k) }
        fun tg(l: List<String>) = tag == null || tag in l
        val out = ArrayList<Hit>()
        if (LinkKind.TASK in kinds) d.tasks.filter { tg(it.tags) && m(it.title, it.desc, it.category, it.project, it.tags.joinToString(" "), it.subtasks.joinToString(" ") { s -> s.title }) }
            .forEach { out += Hit(LinkKind.TASK, it.id, it.title, listOfNotNull(it.date?.let { d -> Fmt.day(d) }, it.category.ifBlank { null }, it.status.label).joinToString(" · ")) }
        if (LinkKind.BOOK in kinds) d.books.filter { tg(it.tags) && m(it.title, it.author, it.series, it.genre, it.review, it.shelf) }
            .forEach { out += Hit(LinkKind.BOOK, it.id, it.title, listOf(it.author, it.status.label).filter { s -> s.isNotBlank() }.joinToString(" · ")) }
        if (LinkKind.BOOK in kinds && tag == null) d.bookNotes.filter { m(it.text) }.forEach { n ->
            val b = d.books.firstOrNull { it.id == n.bookId } ?: return@forEach
            out += Hit(LinkKind.BOOK, b.id, (if (n.quote) "Alıntı: " else "Not: ") + n.text.take(60), b.title + (n.page?.let { " · s. $it" } ?: ""))
        }
        if (LinkKind.MEDIA in kinds) d.media.filter { tg(it.tags) && m(it.title, it.genre, it.review, it.people, it.collection, it.companion) }
            .forEach { out += Hit(LinkKind.MEDIA, it.id, it.title, listOfNotNull(it.type.label, it.year?.toString(), it.status.label).joinToString(" · ")) }
        if (LinkKind.GOAL in kinds && tag == null) d.goals.filter { m(it.title, it.desc) }.forEach { out += Hit(LinkKind.GOAL, it.id, it.title, "Hedef") }
        if (LinkKind.HABIT in kinds && tag == null) d.habits.filter { m(it.name, it.note) }.forEach { out += Hit(LinkKind.HABIT, it.id, it.name, "Alışkanlık") }
        if (LinkKind.DAY in kinds) d.notes.filter { tg(it.tags) && m(it.title, it.body, it.tags.joinToString(" ")) }
            .forEach { out += Hit(LinkKind.DAY, it.id, it.title.ifBlank { it.body.take(40) }, "Not · " + Fmt.stamp(it.updated), noteId = it.id) }
        return out
    }
}

// ============================ İstatistik ============================
enum class Period(val label: String) { WEEK("Hafta"), MONTH("Ay"), YEAR("Yıl"), ALL("Tümü"), DAY("Gün") }

data class StatSet(
    val tasksDone: Int, val tasksTotal: Int, val tasksOverdue: Int, val postponed: Int, val focusMin: Int,
    val byCategory: List<Pair<String, Int>>,
    val habitRate: Float, val habitDone: Int, val habitDue: Int,
    val booksDone: Int, val pagesRead: Int, val readMin: Int, val pagesPerHour: Int, val avgBookRating: Float,
    val genres: List<Pair<String, Int>>,
    val moviesWatched: Int, val episodesWatched: Int, val watchMin: Int, val mediaGenres: List<Pair<String, Int>>, val avgMediaRating: Float,
    val daily: List<Pair<Long, Int>>,
)

object Stats {
    fun range(p: Period, ref: Long = today()): LongRange {
        val d = LocalDate.ofEpochDay(ref)
        return when (p) {
            Period.DAY -> ref..ref
            Period.WEEK -> Fmt.weekStart(ref)..Fmt.weekStart(ref) + 6
            Period.MONTH -> d.withDayOfMonth(1).toEpochDay()..d.withDayOfMonth(d.lengthOfMonth()).toEpochDay()
            Period.YEAR -> d.withDayOfYear(1).toEpochDay()..d.withDayOfYear(d.lengthOfYear()).toEpochDay()
            Period.ALL -> Long.MIN_VALUE / 2..Long.MAX_VALUE / 2
        }
    }

    fun compute(p: Period, ref: Long = today(), d: RotaData = Store.data): StatSet {
        val r = range(p, ref)
        val t = today()
        val done = d.tasks.filter { it.doneAt != null && Fmt.dayOf(it.doneAt) in r }
        val inRange = d.tasks.filter { (it.date != null && it.date in r) || (it.doneAt != null && Fmt.dayOf(it.doneAt) in r) }.filter { it.status != TaskStatus.ARCHIVED }
        val overdue = d.tasks.count { it.status == TaskStatus.OPEN && it.date != null && it.date < t && it.date in r }
        val cats = done.groupBy { it.category.ifBlank { "Diğer" } }.map { it.key to it.value.size }.sortedByDescending { it.second }
        // alışkanlık: dönem içindeki (bugüne kadar) beklenen gün sayısı
        val habits = d.habits.filter { !it.archived }
        val last = minOf(r.last, t)
        var due = 0; var hd = 0
        for (h in habits) {
            val first = maxOf(r.first, Fmt.dayOf(h.created))
            if (first > last) continue
            val days = (last - first + 1).toInt()
            due += if (h.freq == HabitFreq.DAILY) days else ((days / 7.0) * h.perWeek).toInt().coerceAtLeast(if (days > 0) 1 else 0)
            hd += d.habitLogs.count { it.habitId == h.id && it.day in first..last && it.mark == HabitMark.DONE } +
                d.habitLogs.count { it.habitId == h.id && it.day in first..last && it.mark == HabitMark.PARTIAL } / 2
        }
        val sessions = d.sessions.filter { Fmt.dayOf(it.start) in r }
        val pages = sessions.sumOf { it.pages }; val rmin = sessions.sumOf { it.minutes }
        val booksDone = d.books.filter { it.status == BookStatus.DONE && it.finished != null && it.finished in r }
        val logs = d.watchLogs.filter { it.day in r }
        val movies = logs.filter { it.episode == null }.map { it.mediaId }.distinct().size
        val eps = logs.count { it.episode != null }
        val watched = d.media.filter { m -> logs.any { it.mediaId == m.id } }
        val daily = if (p == Period.ALL || p == Period.YEAR) emptyList() else r.map { day -> day to d.tasks.count { it.doneAt != null && Fmt.dayOf(it.doneAt) == day } }
        return StatSet(
            tasksDone = done.size, tasksTotal = inRange.size, tasksOverdue = overdue, postponed = inRange.sumOf { it.postponed },
            focusMin = d.focus.filter { Fmt.dayOf(it.start) in r && it.kind == "focus" }.sumOf { it.minutes },
            byCategory = cats,
            habitRate = if (due > 0) (hd.toFloat() / due).coerceIn(0f, 1f) else 0f, habitDone = hd, habitDue = due,
            booksDone = booksDone.size, pagesRead = pages, readMin = rmin, pagesPerHour = if (rmin > 0) pages * 60 / rmin else 0,
            avgBookRating = booksDone.filter { it.rating > 0 }.map { it.rating }.average().takeIf { !it.isNaN() }?.toFloat() ?: 0f,
            genres = booksDone.groupBy { it.genre.ifBlank { "Diğer" } }.map { it.key to it.value.size }.sortedByDescending { it.second },
            moviesWatched = movies, episodesWatched = eps, watchMin = logs.sumOf { it.minutes },
            mediaGenres = watched.groupBy { it.genre.ifBlank { "Diğer" } }.map { it.key to it.value.size }.sortedByDescending { it.second },
            avgMediaRating = watched.filter { it.rating > 0 }.map { it.rating }.average().takeIf { !it.isNaN() }?.toFloat() ?: 0f,
            daily = daily,
        )
    }

    /** Bugünün ilerlemesi: görevler + sayfa hedefi + alışkanlıklar (veri yoksa 0, tahmin yok). */
    data class TodayProgress(val tasksDone: Int, val tasksTotal: Int, val pages: Int, val pageGoal: Int, val eps: Int, val habitsDone: Int, val habitsTotal: Int) {
        val ratio: Float get() {
            val parts = ArrayList<Float>()
            if (tasksTotal > 0) parts += tasksDone.toFloat() / tasksTotal
            if (pageGoal > 0) parts += (pages.toFloat() / pageGoal).coerceAtMost(1f)
            if (habitsTotal > 0) parts += habitsDone.toFloat() / habitsTotal
            return if (parts.isEmpty()) 0f else parts.average().toFloat()
        }
    }

    fun progress(d: RotaData = Store.data): TodayProgress {
        val t = com.rota.app.today()
        val list = Tasks.inView(TaskView.TODAY, d.tasks)
        val habits = d.habits.filter { !it.archived && it.freq == HabitFreq.DAILY }
        return TodayProgress(list.count { it.status == TaskStatus.DONE }, list.size, Store.pagesOn(t), d.settings.dailyPageGoal,
            d.watchLogs.count { it.day == t && it.episode != null },
            habits.count { h -> d.habitLogs.any { it.habitId == h.id && it.day == t && it.mark != HabitMark.SKIPPED } }, habits.size)
    }
}

// ============================ Yedekleme ============================
data class BackupPreview(val data: RotaData, val counts: List<Pair<String, Int>>, val created: Long, val format: Int)

object Backup {
    const val FORMAT = 1

    /** Dosyayı doğrula: bozuk/uyumsuzsa hata mesajı döner, mevcut veri korunur. */
    fun parse(text: String): Result<BackupPreview> = runCatching {
        val trimmed = text.trim()
        require(trimmed.startsWith("{")) { "Bu bir ROTA yedeği değil (JSON değil)" }
        val raw = RJson.parseToJsonElement(trimmed)
        val obj = raw as? kotlinx.serialization.json.JsonObject ?: error("Geçersiz dosya")
        require(obj.containsKey("format") && (obj.containsKey("tasks") || obj.containsKey("books") || obj.containsKey("media"))) { "Bu bir ROTA yedeği değil" }
        val f = obj["format"].toString().toIntOrNull() ?: 0
        require(f in 1..FORMAT) { "Bu yedek daha yeni bir ROTA sürümüyle alınmış (format $f). Önce uygulamayı güncelle." }
        val d = RJson.decodeFromJsonElement(RotaData.serializer(), raw)
        BackupPreview(d, counts(d), d.createdAt, f)
    }

    fun counts(d: RotaData) = listOf("Görev" to d.tasks.size, "Alışkanlık" to d.habits.size, "Hedef" to d.goals.size, "Kitap" to d.books.size,
        "Okuma oturumu" to d.sessions.size, "Not/alıntı" to d.bookNotes.size + d.notes.size, "Film/dizi" to d.media.size, "Koleksiyon" to d.collections.size)

    enum class Conflict(val label: String) { REPLACE("Mevcut verinin yerine koy"), MERGE_KEEP("Birleştir — çakışmada mevcut kalsın"), MERGE_NEW("Birleştir — çakışmada yedek kazansın") }

    fun merge(cur: RotaData, inc: RotaData, mode: Conflict): RotaData {
        if (mode == Conflict.REPLACE) return inc.copy(settings = inc.settings.copy(onboarded = true))
        fun <T> mg(a: List<T>, b: List<T>, id: (T) -> String): List<T> {
            val am = a.associateBy(id); val bm = b.associateBy(id)
            val keys = LinkedHashSet<String>().apply { addAll(am.keys); addAll(bm.keys) }
            return keys.mapNotNull { k -> if (mode == Conflict.MERGE_NEW) bm[k] ?: am[k] else am[k] ?: bm[k] }
        }
        return cur.copy(
            tasks = mg(cur.tasks, inc.tasks) { it.id }, templates = mg(cur.templates, inc.templates) { it.id },
            habits = mg(cur.habits, inc.habits) { it.id }, habitLogs = mg(cur.habitLogs, inc.habitLogs) { it.id },
            goals = mg(cur.goals, inc.goals) { it.id }, blocks = mg(cur.blocks, inc.blocks) { it.id }, focus = mg(cur.focus, inc.focus) { it.id },
            books = mg(cur.books, inc.books) { it.id }, sessions = mg(cur.sessions, inc.sessions) { it.id }, bookNotes = mg(cur.bookNotes, inc.bookNotes) { it.id },
            media = mg(cur.media, inc.media) { it.id }, watchLogs = mg(cur.watchLogs, inc.watchLogs) { it.id }, notes = mg(cur.notes, inc.notes) { it.id },
            tags = mg(cur.tags, inc.tags) { it.name }, collections = mg(cur.collections, inc.collections) { it.id },
            activity = mg(cur.activity, inc.activity) { it.id }.sortedByDescending { it.at }.take(2000), reviews = mg(cur.reviews, inc.reviews) { it.day.toString() },
        )
    }

    fun write(ctx: Context, uri: Uri): Boolean = try {
        ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(Store.exportJson().toByteArray()) }; true
    } catch (_: Exception) { false }

    fun read(ctx: Context, uri: Uri): Result<BackupPreview> = try {
        val txt = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error("Dosya açılamadı")
        parse(txt)
    } catch (e: Exception) { Result.failure(e) }

    // ---- cihaz içi otomatik yedek (son 7 gün) ----
    fun autoDir(ctx: Context) = File(ctx.filesDir, "autobackup").apply { mkdirs() }
    fun autoList(ctx: Context): List<File> = autoDir(ctx).listFiles()?.filter { it.name.endsWith(".json") }?.sortedByDescending { it.name } ?: emptyList()

    fun autoBackupIfDue(ctx: Context) {
        if (!Store.s.autoBackup) return
        val name = "rota-" + LocalDate.now() + ".json"
        val f = File(autoDir(ctx), name)
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < 6 * 3600_000L) return
        try {
            val tmp = File(f.path + ".tmp"); tmp.writeText(Store.exportJson()); tmp.renameTo(f.also { it.delete() })
            autoList(ctx).drop(7).forEach { it.delete() }
        } catch (_: Exception) { }
    }

    /** Modül bazında veri silme. */
    fun wipe(module: String) = Store.update { d ->
        when (module) {
            "tasks" -> d.copy(tasks = emptyList(), templates = emptyList(), blocks = emptyList(), focus = emptyList())
            "habits" -> d.copy(habits = emptyList(), habitLogs = emptyList(), goals = emptyList())
            "books" -> d.copy(books = emptyList(), sessions = emptyList(), bookNotes = emptyList())
            "media" -> d.copy(media = emptyList(), watchLogs = emptyList())
            "notes" -> d.copy(notes = emptyList(), tags = emptyList(), collections = emptyList())
            "all" -> RotaData(settings = d.settings.copy(onboarded = true))
            else -> d
        }
    }
}
