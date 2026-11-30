package com.rota.app

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min

// ============================ Doğal dil hızlı ekle ============================
/** "Cuma 14:00 fizik ödevi #okul !yüksek 45dk" → ayrıştırılmış görev. */
data class Parsed(
    val title: String, val date: Long? = null, val time: Int? = null, val tags: List<String> = emptyList(), val priority: Priority? = null,
    val estMin: Int = 0, val repeat: Repeat = Repeat.NONE, val project: String = "", val energy: Int? = null,
) {
    /** Kullanıcıya gösterilen çözümleme özeti (çipler). */
    fun chips(ref: Long = today()): List<String> = listOfNotNull(
        date?.let { Nlp.dayName(it, ref) }, time?.let { Fmt.time(it) }, if (estMin > 0) Fmt.dur(estMin) else null,
        priority?.let { "!" + it.label.lowercase(TR) }, if (repeat != Repeat.NONE) repeat.label else null, project.ifBlank { null }?.let { "@$it" },
        energy?.let { listOf("", "hafif", "orta", "zor")[it] },
    ) + tags.map { "#$it" }

    fun toTask(): Task = Task(title = title, date = date ?: if (time != null) today() else null, time = time, tags = tags, priority = priority ?: Priority.MID,
        estMin = estMin, repeat = repeat, project = project, energy = energy ?: 2, category = tags.firstOrNull()?.replaceFirstChar { it.titlecase(TR) } ?: "")
}

object Nlp {
    private val days = listOf("pazartesi", "salı", "çarşamba", "perşembe", "cuma", "cumartesi", "pazar")
    private val daysShort = listOf("pzt", "sal", "çar", "per", "cum", "cmt", "paz")
    private val months = listOf("oca", "şub", "mar", "nis", "may", "haz", "tem", "ağu", "eyl", "eki", "kas", "ara")

    fun dayName(d: Long, ref: Long = today()): String = when (d - ref) {
        0L -> "Bugün"; 1L -> "Yarın"; 2L -> "Öbür gün"
        else -> LocalDate.ofEpochDay(d).let { if (d - ref in 3..6) Fmt.dow(it) else "${it.dayOfMonth} ${Fmt.month(it.monthValue).take(3)}" }
    }

    fun parse(input: String, ref: Long = today()): Parsed {
        var s = " " + input.trim() + " "
        val base = LocalDate.ofEpochDay(ref)
        var date: Long? = null; var time: Int? = null; var pr: Priority? = null; var est = 0; var rep = Repeat.NONE; var proj = ""; var energy: Int? = null
        val tags = mutableListOf<String>()
        fun cut(r: Regex, f: (MatchResult) -> Unit) { r.find(s)?.let { m -> f(m); s = s.removeRange(m.range).let { " $it " } } }
        val lo = { x: String -> x.lowercase(TR) }

        // etiket, proje, öncelik, enerji
        Regex("""(?<=\s)#([\p{L}\p{N}_\-]+)""").findAll(s).toList().forEach { tags += it.groupValues[1] }
        s = s.replace(Regex("""(?<=\s)#[\p{L}\p{N}_\-]+"""), " ")
        cut(Regex("""(?<=\s)@([\p{L}\p{N}_\-]+)""")) { proj = it.groupValues[1] }
        cut(Regex("""(?<=\s)!(yüksek|yuksek|acil|önemli|orta|düşük|dusuk|[123]|!+)(?=\s)""", RegexOption.IGNORE_CASE)) {
            pr = when (lo(it.groupValues[1])) { "yüksek", "yuksek", "acil", "önemli", "3", "!", "!!" -> Priority.HIGH; "orta", "2" -> Priority.MID; else -> Priority.LOW }
        }
        cut(Regex("""(?<=\s)~(zor|hafif|orta)(?=\s)""", RegexOption.IGNORE_CASE)) { energy = when (lo(it.groupValues[1])) { "zor" -> 3; "hafif" -> 1; else -> 2 } }
        // süre
        cut(Regex("""(?<=\s)(\d+(?:[.,]\d+)?)\s?(dk|dakika|sa|saat|s)(?=\s)""", RegexOption.IGNORE_CASE)) {
            val n = it.groupValues[1].replace(',', '.').toDouble()
            est = if (lo(it.groupValues[2]).startsWith("d")) n.toInt() else (n * 60).toInt()
        }
        // tekrar
        cut(Regex("""(?<=\s)her\s(gün|hafta içi|hafta|ay)(?=\s)""", RegexOption.IGNORE_CASE)) {
            rep = when (lo(it.groupValues[1])) { "gün" -> Repeat.DAILY; "hafta içi" -> Repeat.WEEKDAYS; "hafta" -> Repeat.WEEKLY; else -> Repeat.MONTHLY }
        }
        // saat
        cut(Regex("""(?<=\s)(?:saat\s)?([01]?\d|2[0-3])[:.]([0-5]\d)(?=\s)""")) { time = it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }
        if (time == null) cut(Regex("""(?<=\s)saat\s([01]?\d|2[0-3])(?=\s)""", RegexOption.IGNORE_CASE)) { time = it.groupValues[1].toInt() * 60 }
        // "3'te", "5'de", "11’da": 1–7 arası öğleden sonra sayılır
        if (time == null) cut(Regex("""(?<=\s)(?:saat\s)?([01]?\d|2[0-3])(?:[:.]([0-5]\d))?['’]?(?:te|ta|de|da)(?=\s)""", RegexOption.IGNORE_CASE)) {
            var h = it.groupValues[1].toInt(); if (h in 1..7) h += 12
            time = h * 60 + (it.groupValues[2].toIntOrNull() ?: 0)
        }
        // tarih: bugün / yarın / öbür gün / gün adı / 28 kas / 28.11
        cut(Regex("""(?<=\s)(bugün|bu akşam|yarın|öbür gün|ertesi gün)(?=\s)""", RegexOption.IGNORE_CASE)) {
            date = ref + when (lo(it.groupValues[1])) { "yarın", "ertesi gün" -> 1; "öbür gün" -> 2; else -> 0 }
            if (lo(it.groupValues[1]) == "bu akşam" && time == null) time = 20 * 60
        }
        if (date == null) cut(Regex("""(?<=\s)(gelecek\s|haftaya\s)?(${(days + daysShort).joinToString("|")})(?=\s)""", RegexOption.IGNORE_CASE)) {
            val w = lo(it.groupValues[2]); val idx = days.indexOf(w).takeIf { i -> i >= 0 } ?: daysShort.indexOf(w)
            val target = DayOfWeek.of(idx + 1)
            var x = base; while (x.dayOfWeek != target) x = x.plusDays(1)
            if (it.groupValues[1].isNotBlank() && x.toEpochDay() - ref < 7) x = x.plusDays(7)
            date = x.toEpochDay()
        }
        if (date == null) cut(Regex("""(?<=\s)(\d{1,2})\s(${months.joinToString("|")})[\p{L}]*(?=\s)""", RegexOption.IGNORE_CASE)) {
            val m = months.indexOf(lo(it.groupValues[2]).take(3)) + 1
            date = runCatching { LocalDate.of(base.year, m, it.groupValues[1].toInt()).let { d -> if (d.isBefore(base)) d.plusYears(1) else d }.toEpochDay() }.getOrNull()
        }
        if (date == null) cut(Regex("""(?<=\s)(\d{1,2})[./](\d{1,2})(?:[./](\d{2,4}))?(?=\s)""")) {
            val y = it.groupValues[3].takeIf { y -> y.isNotBlank() }?.toInt()?.let { y -> if (y < 100) 2000 + y else y }
            date = runCatching { LocalDate.of(y ?: base.year, it.groupValues[2].toInt(), it.groupValues[1].toInt()).let { d -> if (y == null && d.isBefore(base)) d.plusYears(1) else d }.toEpochDay() }.getOrNull()
        }
        val title = s.replace(Regex("\\s+"), " ").trim().replaceFirstChar { it.titlecase(TR) }.ifBlank { input.trim() }
        return Parsed(title, date, time, tags.distinct(), pr, est, rep, proj, energy)
    }
}

// ============================ Akıllı zaman bloklama ============================
data class Slot(val start: Int, val end: Int)
data class Placement(val taskId: String, val start: Int)
data class PlanResult(val placed: List<Placement>, val unplaced: List<String>)

object Planner {
    fun dur(t: Task) = if (t.estMin > 0) t.estMin else 30
    private fun round15(m: Int) = ((m + 14) / 15) * 15

    /** öncelik × aciliyet puanı (+ enerji uyumu). */
    fun score(t: Task, day: Long, energy: Int): Double {
        val p = when (t.priority) { Priority.HIGH -> 3.0; Priority.MID -> 2.0; Priority.LOW -> 1.0 }
        val due = t.date
        val urg = when { due == null -> 1.0; due < day -> 3.0; due == day -> 2.5; due - day <= 2 -> 2.0; due - day <= 7 -> 1.4; else -> 1.0 }
        val fit = when (energy) { 3 -> 1.0 + 0.15 * (t.energy - 2); 1 -> 1.0 - 0.2 * (t.energy - 2); else -> 1.0 }
        return p * urg * fit
    }

    /** Enerjiye göre öneri sırası: yüksek enerjide zor işler, düşükte hafif işler öne. */
    fun suggest(tasks: List<Task>, day: Long, energy: Int): List<Task> = tasks.sortedWith(compareByDescending<Task> { score(it, day, energy) }.thenBy { it.time ?: 9999 })

    /** Boş aralıklar. busy: dolu (başlangıç, bitiş) dakikaları. */
    fun gaps(busy: List<Slot>, from: Int, to: Int): List<Slot> {
        val out = mutableListOf<Slot>(); var cur = from
        for (b in busy.sortedBy { it.start }) {
            if (b.end <= cur) continue
            if (b.start > cur) out += Slot(cur, min(b.start, to))
            cur = max(cur, b.end); if (cur >= to) break
        }
        if (cur < to) out += Slot(cur, to)
        return out.filter { it.end - it.start >= 15 }
    }

    /**
     * Açgözlü yerleştirme: puana göre sırala, süreye sığan ilk boşluğa koy.
     * Yüksek enerjide zor işler günün başına; düşük enerjide hafif işler başa, zorlar sona.
     */
    fun place(tasks: List<Task>, busy: List<Slot>, day: Long, dayStart: Int, dayEnd: Int, nowMin: Int?, energy: Int): PlanResult {
        val from = max(dayStart, nowMin?.let { round15(it + 5) } ?: dayStart)
        val occupied = busy.toMutableList(); val placed = mutableListOf<Placement>(); val unplaced = mutableListOf<String>()
        for (t in suggest(tasks, day, energy)) {
            val d = dur(t)
            val g = gaps(occupied, from, dayEnd).let { gs ->
                if (energy == 1 && t.energy == 3) gs.reversed().firstOrNull { it.end - it.start >= d }?.let { Slot(max(it.start, it.end - d) / 15 * 15, it.end) }
                else gs.firstOrNull { it.end - it.start >= d }
            }
            if (g == null) { unplaced += t.id; continue }
            val st = if (energy == 1 && t.energy == 3) max(g.start, g.end - d) else g.start
            placed += Placement(t.id, st); occupied += Slot(st, st + d)
        }
        return PlanResult(placed, unplaced)
    }

    /** Takvim görünümü için çakışan öğeleri sütunlara böler: (öğe, sütun, sütun sayısı). */
    fun <T> lanes(items: List<T>, start: (T) -> Int, end: (T) -> Int): List<Triple<T, Int, Int>> {
        val sorted = items.sortedBy(start); val out = mutableListOf<Triple<T, Int, Int>>()
        var group = mutableListOf<Pair<T, Int>>(); var groupEnd = -1
        fun flush() { val n = (group.maxOfOrNull { it.second } ?: -1) + 1; group.forEach { out += Triple(it.first, it.second, n) }; group = mutableListOf() }
        for (it in sorted) {
            if (start(it) >= groupEnd && group.isNotEmpty()) flush()
            val used = group.filter { g -> end(g.first) > start(it) }.map { g -> g.second }.toSet()
            var lane = 0; while (lane in used) lane++
            group += it to lane; groupEnd = max(groupEnd, end(it))
        }
        flush(); return out
    }
}

// ============================ Alışkanlıklar: esnek seri ve ısı haritası ============================
data class StreakInfo(val value: Int, val unit: String, val best: Int, val freezesUsed: Int, val freezesLeft: Int)

object Habits {
    private fun doneDays(logs: List<HabitLog>, id: String) = logs.filter { it.habitId == id && it.mark != HabitMark.SKIPPED }.map { it.day }.toHashSet()

    /**
     * Esnek seri: günlük alışkanlıkta ayda [Habit.freezes] kadar atlanan gün seriyi bozmaz (dondurma hakkı).
     * "Haftada N" alışkanlıkta seri hafta sayısıdır; hedefin tuttuğu her hafta seriye eklenir, tek atlanan gün bozmaz.
     */
    fun streak(h: Habit, logs: List<HabitLog>, ref: Long = today()): StreakInfo {
        val days = doneDays(logs, h.id)
        if (h.freq == HabitFreq.WEEKLY && h.perWeek in 1..6) {
            var w = Fmt.weekStart(ref); var n = 0
            fun cnt(ws: Long) = (ws until ws + 7).count { it in days }
            if (cnt(w) < h.perWeek) w -= 7   // bu hafta henüz tamamlanmadıysa geçen haftadan say
            while (cnt(w) >= h.perWeek) { n++; w -= 7 }
            var best = 0; var cur = 0
            val first = days.minOrNull()?.let { Fmt.weekStart(it) } ?: ref
            var x = first; while (x <= Fmt.weekStart(ref)) { cur = if (cnt(x) >= h.perWeek) cur + 1 else 0; best = max(best, cur); x += 7 }
            return StreakInfo(n, "hafta", max(best, n), 0, 0)
        }
        val used = mutableMapOf<Int, Int>()   // ay → kullanılan dondurma
        fun monthKey(d: Long) = LocalDate.ofEpochDay(d).let { it.year * 12 + it.monthValue }
        var d = ref; if (d !in days) d -= 1
        var n = 0; var froze = 0
        while (true) {
            if (d in days) { n++; d--; continue }
            val k = monthKey(d)
            if ((used[k] ?: 0) < h.freezes && (d - 1) in days.let { s -> s } && n > 0) { used[k] = (used[k] ?: 0) + 1; froze++; d--; continue }
            break
        }
        // en iyi seri (dondurmalarla)
        var best = 0; var cur = 0; val used2 = mutableMapOf<Int, Int>()
        val sorted = days.sorted()
        if (sorted.isNotEmpty()) {
            var x = sorted.first()
            while (x <= ref) {
                if (x in days) cur++ else {
                    val k = monthKey(x)
                    if ((used2[k] ?: 0) < h.freezes && (x + 1) in days && cur > 0) used2[k] = (used2[k] ?: 0) + 1 else cur = 0
                }
                best = max(best, cur); x++
            }
        }
        val left = h.freezes - (used[monthKey(ref)] ?: 0)
        return StreakInfo(n, "gün", max(best, n), froze, left.coerceAtLeast(0))
    }

    /** 20 haftalık GitHub tarzı ısı haritası: [hafta][gün] → 0..1 yoğunluk (-1 = gelecek). */
    fun heat(h: Habit, logs: List<HabitLog>, weeks: Int = 20, ref: Long = today()): List<List<Float>> {
        val byDay = logs.filter { it.habitId == h.id }.associateBy { it.day }
        val start = Fmt.weekStart(ref) - (weeks - 1) * 7
        return (0 until weeks).map { w -> (0 until 7).map { i ->
            val d = start + w * 7 + i
            if (d > ref) -1f else byDay[d]?.let { l -> when (l.mark) {
                HabitMark.DONE -> if (h.target > 1 && l.amount > 0) (l.amount / h.target).toFloat().coerceIn(0.35f, 1f) else 1f
                HabitMark.PARTIAL -> if (h.target > 0 && l.amount > 0) (l.amount / h.target).toFloat().coerceIn(0.2f, 0.8f) else 0.5f
                HabitMark.SKIPPED -> 0f
            } } ?: 0f
        } }
    }
}

// ============================ Kitap: bitiş tahmini ve meydan okuma ============================
data class Challenge(val done: Int, val goal: Int, val expected: Double, val diff: Int, val perWeek: Double, val weeksLeft: Double)

object Reading {
    /** Son 14 günlük okuma hızı (sayfa/gün); bu kitapta oturum yoksa tüm kitapların hızı. */
    fun pace(b: Book, sessions: List<ReadingSession>, ref: Long = today()): Double {
        val from = ref - 13
        val mine = sessions.filter { it.bookId == b.id && Fmt.dayOf(it.start) in from..ref }.sumOf { it.pages }
        if (mine > 0) return mine / 14.0
        val all = sessions.filter { Fmt.dayOf(it.start) in from..ref }.sumOf { it.pages }
        return all / 14.0
    }

    /** Bu hızla bitiş günü; hız yoksa null. */
    fun finishDay(b: Book, sessions: List<ReadingSession>, ref: Long = today()): Long? {
        if (b.pages <= 0 || b.status == BookStatus.DONE) return null
        val p = pace(b, sessions, ref); if (p <= 0.01) return null
        return ref + kotlin.math.ceil(b.remaining / p).toLong()
    }

    fun challenge(books: List<Book>, goal: Int, ref: Long = today()): Challenge {
        val d = LocalDate.ofEpochDay(ref); val y = d.year
        val done = books.count { b -> b.status == BookStatus.DONE && b.finished?.let { LocalDate.ofEpochDay(Fmt.dayOf(it)).year == y } == true }
        val len = d.lengthOfYear().toDouble()
        val expected = goal * d.dayOfYear / len
        val weeksLeft = ((len - d.dayOfYear) / 7.0).coerceAtLeast(0.5)
        return Challenge(done, goal, expected, (done - expected).let { if (it >= 0) kotlin.math.floor(it) else -kotlin.math.ceil(-it) }.toInt(), ((goal - done).coerceAtLeast(0) / weeksLeft), weeksLeft)
    }
}

// ============================ Yaşam dengesi, hedef ağacı, Eisenhower ============================
object Balance {
    fun areaOf(t: Task, s: AppSettings): String {
        if (t.area.isNotBlank()) return t.area
        val keys = listOf(t.category) + t.tags
        for (k in keys) { s.areaOf[k]?.let { return it }; s.areas.firstOrNull { it.equals(k, true) }?.let { return it } }
        return ""
    }

    /** Son [days] günde alanlara harcanan dakika (odak oturumları + zaman blokları + tamamlanan görevlerin süresi). */
    fun minutes(d: RotaData, days: Int = 30, ref: Long = today()): Map<String, Int> {
        val s = d.settings; val from = ref - days + 1
        val m = s.areas.associateWith { 0 }.toMutableMap()
        fun add(a: String, v: Int) { if (a.isNotBlank()) m[a] = (m[a] ?: 0) + v }
        val byId = d.tasks.associateBy { it.id }
        val counted = mutableSetOf<String>()
        d.focus.filter { it.kind == "focus" && Fmt.dayOf(it.start) in from..ref }.forEach { f -> f.taskId?.let { byId[it] }?.let { t -> add(areaOf(t, s), f.minutes); counted += t.id } }
        d.blocks.filter { it.day in from..ref }.forEach { b ->
            val t = b.taskId?.let { byId[it] }
            val a = t?.let { areaOf(it, s) } ?: s.areas.firstOrNull { b.title.contains(it, true) } ?: ""
            if (t == null || t.id !in counted) add(a, b.end - b.start)
            t?.let { counted += it.id }
        }
        d.tasks.filter { it.status == TaskStatus.DONE && it.id !in counted && (it.doneAt?.let { x -> Fmt.dayOf(x) in from..ref } == true) }.forEach { add(areaOf(it, s), if (it.actualMin > 0) it.actualMin else Planner.dur(it)) }
        return m
    }

    /** Geride kalan alan (ortalamanın %40'ının altında). */
    fun lagging(m: Map<String, Int>): String? {
        if (m.values.sum() < 60) return null
        val avg = m.values.average()
        return m.filter { it.key != "Okul" }.minByOrNull { it.value }?.takeIf { it.value < avg * 0.4 }?.key
    }
}

object GoalTree {
    fun children(g: Goal, all: List<Goal>) = all.filter { it.parentId == g.id }

    /** Hedef yüzdesi: alt hedeflerin, kilometre taşlarının ve bağlı görevlerin ortalaması. */
    fun progress(g: Goal, d: RotaData, depth: Int = 0): Float {
        if (g.done) return 1f
        if (g.target > 0) return (g.current / g.target).toFloat().coerceIn(0f, 1f)
        val kids = if (depth < 6) children(g, d.goals) else emptyList()
        val tasks = d.tasks.filter { it.goalId == g.id || (it.goalId == null && it.project.isNotBlank() && it.project == g.title) }.filter { it.status != TaskStatus.ARCHIVED }
        val parts = kids.map { progress(it, d, depth + 1) } + g.milestones.map { if (it.done) 1f else 0f } + tasks.map { if (it.status == TaskStatus.DONE) 1f else 0f }
        return if (parts.isEmpty()) 0f else parts.average().toFloat()
    }

    fun linkedTasks(g: Goal, d: RotaData) = d.tasks.count { it.goalId == g.id || (it.goalId == null && it.project == g.title && g.title.isNotBlank()) }
}

enum class Quad(val label: String, val sub: String) { DO("Hemen yap", "Acil · önemli"), PLAN("Planla", "Önemli · acil değil"), DELEGATE("Devret / kısalt", "Acil · önemli değil"), DROP("Bırak", "Ne acil ne önemli") }

object Eisen {
    fun urgent(t: Task, ref: Long = today()) = t.urgent ?: (t.date != null && t.date <= ref + 2)
    fun important(t: Task) = t.important ?: (t.priority == Priority.HIGH || t.goalId != null)
    fun quad(t: Task, ref: Long = today()): Quad {
        val u = urgent(t, ref); val i = important(t)
        return when { u && i -> Quad.DO; i -> Quad.PLAN; u -> Quad.DELEGATE; else -> Quad.DROP }
    }
    fun flags(q: Quad) = when (q) { Quad.DO -> true to true; Quad.PLAN -> false to true; Quad.DELEGATE -> true to false; Quad.DROP -> false to false }
}

fun daysBetween(a: LocalDate, b: LocalDate) = ChronoUnit.DAYS.between(a, b)
