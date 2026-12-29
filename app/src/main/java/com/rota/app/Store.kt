package com.rota.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.concurrent.Executors

val RJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true; prettyPrint = false }

/**
 * Tek veri kaynağı. Değişiklikler [update] ile yapılır; disk yazımı arka planda,
 * atomik (geçici dosya + yeniden adlandırma) ve önceki sürüm .bak olarak saklanır.
 */
object Store {
    var data by mutableStateOf(RotaData())
        private set
    private lateinit var dir: File
    private val io = Executors.newSingleThreadExecutor()
    @Volatile private var pending = false
    var loadError: String? = null
        private set
    var onChange: (() -> Unit)? = null

    val s: AppSettings get() = data.settings

    fun init(ctx: Context) {
        if (::dir.isInitialized) return
        dir = File(ctx.filesDir, "data").apply { mkdirs() }
        val f = File(dir, "rota.json"); val bak = File(dir, "rota.json.bak")
        data = try { read(f) } catch (e: Exception) {
            loadError = if (f.exists()) "Ana veri okunamadı, yedekten açıldı" else null
            try { read(bak) } catch (_: Exception) { RotaData() }
        }
        purgeTrash()
        data = Aktar.etkinlikTopla(data, today())
        data = data.copy(okul = OkulHesap.kuralGecir(data.okul))
        importNotion(ctx)
    }

    /** Notion "Okuma Listem"den aktarılan kitaplar; yalnızca bir kez, var olanları atlayarak eklenir. */
    private fun importNotion(ctx: Context) {
        val p = ctx.getSharedPreferences("imports", Context.MODE_PRIVATE)
        if (p.getBoolean("notion_kitaplar_1", false)) return
        runCatching {
            val have = data.books.map { it.title.trim().lowercase() }.toMutableSet()
            val t0 = now()
            val add = ctx.assets.open("notion_kitaplar.tsv").bufferedReader().readLines().filter { it.isNotBlank() }.mapIndexedNotNull { i, line ->
                val c = line.split('\t')
                val title = c[0].trim()
                if (!have.add(title.lowercase())) return@mapIndexedNotNull null
                val types = c.getOrElse(2) { "" }.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                val stars = c.getOrElse(3) { "" }.toIntOrNull() ?: 0
                val note = c.getOrElse(4) { "" }.trim()
                val rec = c.getOrElse(5) { "0" }.trim() == "1"
                val desc = listOfNotNull("Notion okuma listesinden.", if (stars > 0) "Beklenen puan: " + "★".repeat(stars) else null, note.ifBlank { null }?.let { "Öneri: $it" }).joinToString("\n")
                Book(title = title, author = c.getOrElse(1) { "" }.trim(), genre = types.joinToString(", "), shelf = "Notion",
                    status = BookStatus.TO_READ, desc = desc, tags = types + listOfNotNull(if (rec) "önerilen" else null), created = t0 - i, updated = t0 - i)
            }
            if (add.isNotEmpty()) update { d -> d.copy(books = d.books + add, settings = d.settings.copy(shelves = (d.settings.shelves + "Notion").distinct())) }
        }
        p.edit().putBoolean("notion_kitaplar_1", true).apply()
    }

    private fun read(f: File): RotaData = RJson.decodeFromString(RotaData.serializer(), f.readText())

    fun update(block: (RotaData) -> RotaData) {
        data = block(data)
        scheduleSave()
        onChange?.invoke()
        runCatching { kopru.sync.Kopru.poke(appCtx) }
    }

    fun settings(block: (AppSettings) -> AppSettings) = update { it.copy(settings = block(it.settings)) }

    private fun scheduleSave() {
        if (pending) return
        pending = true
        io.execute {
            Thread.sleep(250)
            pending = false
            writeNow()
        }
    }

    @Synchronized fun writeNow() {
        if (!::dir.isInitialized) return
        val f = File(dir, "rota.json"); val tmp = File(dir, "rota.json.tmp"); val bak = File(dir, "rota.json.bak")
        try {
            tmp.writeText(RJson.encodeToString(RotaData.serializer(), data))
            if (f.exists()) { bak.delete(); f.copyTo(bak, true) }
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        } catch (_: Exception) { }
    }

    fun flush() { io.submit { writeNow() }.get() }

    fun exportJson(): String = RJson.encodeToString(RotaData.serializer(), data.copy(createdAt = now()))

    fun replaceAll(d: RotaData) { data = d; flush(); onChange?.invoke() }

    // ============================ Etkinlik ============================
    private fun log(d: RotaData, kind: String, text: String, ref: LinkRef? = null): RotaData =
        d.copy(activity = (listOf(Activity(kind = kind, text = text, ref = ref)) + d.activity).take(2000))

    // ============================ Çöp kutusu ============================
    private fun purgeTrash() {
        val limit = now() - 30L * 86_400_000
        if (data.trash.any { it.at < limit }) data = data.copy(trash = data.trash.filter { it.at >= limit })
        if (data.gunluk.any { (it.sil ?: limit) < limit }) data = data.copy(gunluk = data.gunluk.filter { (it.sil ?: limit) >= limit })
        if (data.butce.kalem.any { (it.sil ?: limit) < limit }) data = data.copy(butce = data.butce.copy(kalem = data.butce.kalem.filter { (it.sil ?: limit) >= limit }))
        if (data.borc.any { (it.sil ?: limit) < limit }) data = data.copy(borc = data.borc.filter { (it.sil ?: limit) >= limit })
    }

    fun restoreTrash(t: TrashItem) = update { d ->
        val base = d.copy(trash = d.trash - t)
        try {
            when (t.kind) {
                LinkKind.TASK -> base.copy(tasks = base.tasks + RJson.decodeFromString(Task.serializer(), t.json))
                LinkKind.BOOK -> base.copy(books = base.books + RJson.decodeFromString(Book.serializer(), t.json))
                LinkKind.MEDIA -> base.copy(media = base.media + RJson.decodeFromString(MediaItem.serializer(), t.json))
                LinkKind.GOAL -> base.copy(goals = base.goals + RJson.decodeFromString(Goal.serializer(), t.json))
                LinkKind.HABIT -> base.copy(habits = base.habits + RJson.decodeFromString(Habit.serializer(), t.json))
                LinkKind.DAY -> base.copy(notes = base.notes + RJson.decodeFromString(Note.serializer(), t.json))
            }
        } catch (_: Exception) { base }
    }

    // ============================ Görevler ============================
    fun task(id: String) = data.tasks.firstOrNull { it.id == id }

    fun saveTask(t: Task) = update { d ->
        val exists = d.tasks.any { it.id == t.id }
        val nt = t.copy(updated = now())
        val tasks = if (exists) d.tasks.map { if (it.id == t.id) nt else it } else d.tasks + nt
        log(d.copy(tasks = tasks), if (exists) "task_edit" else "task_add", (if (exists) "Görev düzenlendi: " else "Görev eklendi: ") + t.title, LinkRef(LinkKind.TASK, t.id))
    }

    /** Tamamla / yeniden aç. Tekrarlayan görev tamamlanınca bir sonraki tekrar oluşturulur. */
    fun toggleDone(id: String) = update { d ->
        val t = d.tasks.firstOrNull { it.id == id } ?: return@update d
        if (t.status == TaskStatus.DONE) {
            log(d.copy(tasks = d.tasks.map { if (it.id == id) it.copy(status = TaskStatus.OPEN, doneAt = null, updated = now()) else it }), "task_reopen", "Görev yeniden açıldı: ${t.title}", LinkRef(LinkKind.TASK, id))
        } else {
            val done = t.copy(status = TaskStatus.DONE, doneAt = now(), updated = now())
            var tasks = d.tasks.map { if (it.id == id) done else it }
            nextOccurrence(t)?.let { n -> if (tasks.none { it.title == n.title && it.date == n.date && it.status == TaskStatus.OPEN }) tasks = tasks + n }
            log(d.copy(tasks = tasks), "task_done", "Görev tamamlandı: ${t.title}", LinkRef(LinkKind.TASK, id))
        }
    }

    fun nextOccurrence(t: Task): Task? {
        if (t.repeat == Repeat.NONE) return null
        val base = LocalDate.ofEpochDay(t.date ?: today())
        val next = when (t.repeat) {
            Repeat.DAILY -> base.plusDays(1)
            Repeat.WEEKDAYS -> { var x = base.plusDays(1); while (x.dayOfWeek == DayOfWeek.SATURDAY || x.dayOfWeek == DayOfWeek.SUNDAY) x = x.plusDays(1); x }
            Repeat.WEEKLY -> base.plusWeeks(1)
            Repeat.MONTHLY -> base.plusMonths(1)
            Repeat.CUSTOM -> base.plusDays(t.repeatEvery.coerceAtLeast(1).toLong())
            Repeat.NONE -> return null
        }
        return t.copy(id = newId(), status = TaskStatus.OPEN, date = next.toEpochDay(), doneAt = null, actualMin = 0, postponed = 0,
            subtasks = t.subtasks.map { it.copy(done = false) }, created = now(), updated = now())
    }

    fun postpone(id: String, toDay: Long) = update { d ->
        val t = d.tasks.firstOrNull { it.id == id } ?: return@update d
        log(d.copy(tasks = d.tasks.map { if (it.id == id) it.copy(date = toDay, postponed = it.postponed + 1, updated = now()) else it }),
            "task_postpone", "Ertelendi: ${t.title} → ${Fmt.day(toDay)}", LinkRef(LinkKind.TASK, id))
    }

    fun archiveTask(id: String) = update { d -> d.copy(tasks = d.tasks.map { if (it.id == id) it.copy(status = TaskStatus.ARCHIVED, updated = now()) else it }) }

    fun deleteTask(id: String) = update { d ->
        val t = d.tasks.firstOrNull { it.id == id } ?: return@update d
        d.copy(tasks = d.tasks.filter { it.id != id }.map { o -> if (id in o.dependsOn) o.copy(dependsOn = o.dependsOn - id) else o },
            trash = d.trash + TrashItem(kind = LinkKind.TASK, title = t.title, json = RJson.encodeToString(Task.serializer(), t)))
    }

    fun toggleSubtask(taskId: String, subId: String) = update { d ->
        d.copy(tasks = d.tasks.map { t -> if (t.id != taskId) t else t.copy(subtasks = t.subtasks.map { if (it.id == subId) it.copy(done = !it.done) else it }, updated = now()) })
    }

    /** Bu görevin bağlı olduğu ve henüz bitmemiş görevler. */
    fun blockers(t: Task): List<Task> = t.dependsOn.mapNotNull { task(it) }.filter { it.status != TaskStatus.DONE }

    /** Aynı gün, saatleri çakışan görevler / zaman blokları. */
    fun conflicts(day: Long, start: Int, durMin: Int, exceptId: String? = null): List<String> {
        val end = start + durMin.coerceAtLeast(15)
        val ts = data.tasks.filter { it.id != exceptId && it.status == TaskStatus.OPEN && it.date == day && it.time != null }
            .filter { o -> val oe = o.time!! + o.estMin.coerceAtLeast(15); o.time < end && start < oe }.map { it.title }
        val bs = data.blocks.filter { it.id != exceptId && it.day == day && it.start < end && start < it.end }.map { it.title }
        return ts + bs
    }

    // ============================ Alışkanlıklar ============================
    fun habitMark(habitId: String, day: Long): HabitLog? = data.habitLogs.lastOrNull { it.habitId == habitId && it.day == day }

    fun markHabit(habitId: String, day: Long, mark: HabitMark?, amount: Double = 0.0) = update { d ->
        val rest = d.habitLogs.filterNot { it.habitId == habitId && it.day == day }
        val h = d.habits.firstOrNull { it.id == habitId }
        if (mark == null) d.copy(habitLogs = rest)
        else log(d.copy(habitLogs = rest + HabitLog(habitId = habitId, day = day, mark = mark, amount = amount)), "habit", "${h?.name ?: "Alışkanlık"}: " +
            when (mark) { HabitMark.DONE -> "yapıldı"; HabitMark.PARTIAL -> "kısmen"; HabitMark.SKIPPED -> "atlandı" }, LinkRef(LinkKind.HABIT, habitId))
    }

    /** Seri: bugünden (bugün henüz işaretlenmediyse dünden) geriye kesintisiz yapılan gün sayısı. Kısmen de seriyi korur. */
    fun streak(habitId: String): Int {
        val days = data.habitLogs.filter { it.habitId == habitId && it.mark != HabitMark.SKIPPED }.map { it.day }.toHashSet()
        var d = today(); if (d !in days) d -= 1
        var n = 0
        while (d in days) { n++; d-- }
        return n
    }

    fun bestStreak(habitId: String): Int {
        val days = data.habitLogs.filter { it.habitId == habitId && it.mark != HabitMark.SKIPPED }.map { it.day }.distinct().sorted()
        var best = 0; var cur = 0; var prev = Long.MIN_VALUE
        for (x in days) { cur = if (x == prev + 1) cur + 1 else 1; best = maxOf(best, cur); prev = x }
        return best
    }

    fun saveHabit(h: Habit) = update { d -> if (d.habits.any { it.id == h.id }) d.copy(habits = d.habits.map { if (it.id == h.id) h.copy(updated = now()) else it }) else d.copy(habits = d.habits + h) }
    fun deleteHabit(id: String) = update { d ->
        val h = d.habits.firstOrNull { it.id == id } ?: return@update d
        d.copy(habits = d.habits - h, habitLogs = d.habitLogs.filter { it.habitId != id },
            trash = d.trash + TrashItem(kind = LinkKind.HABIT, title = h.name, json = RJson.encodeToString(Habit.serializer(), h)))
    }

    // ============================ Hedefler ============================
    fun saveGoal(g: Goal) = update { d ->
        val exists = d.goals.any { it.id == g.id }
        val ng = g.copy(updated = now())
        val goals = if (exists) d.goals.map { if (it.id == g.id) ng else it } else d.goals + ng
        if (!exists) log(d.copy(goals = goals), "goal_add", "Hedef eklendi: ${g.title}", LinkRef(LinkKind.GOAL, g.id)) else d.copy(goals = goals)
    }
    fun deleteGoal(id: String) = update { d ->
        val g = d.goals.firstOrNull { it.id == id } ?: return@update d
        d.copy(goals = d.goals - g, trash = d.trash + TrashItem(kind = LinkKind.GOAL, title = g.title, json = RJson.encodeToString(Goal.serializer(), g)))
    }
    /** Hedef ilerlemesi: ölçüt varsa current/target; yoksa kilometre taşları + bağlı görevler. */
    fun goalProgress(g: Goal): Float = GoalTree.progress(g, data)

    // ============================ Kitaplık ============================
    fun book(id: String) = data.books.firstOrNull { it.id == id }
    fun saveBook(b: Book) = update { d ->
        val exists = d.books.any { it.id == b.id }
        val fixed = b.copy(currentPage = if (b.pages > 0) b.currentPage.coerceIn(0, b.pages) else b.currentPage.coerceAtLeast(0), updated = now())
        val books = if (exists) d.books.map { if (it.id == b.id) fixed else it } else d.books + fixed
        if (!exists) log(d.copy(books = books), "book_add", "Kitap eklendi: ${b.title}", LinkRef(LinkKind.BOOK, b.id)) else d.copy(books = books)
    }

    /** Sayfa güncelle: durum ve tarihler tutarlı kalır. Son sayfaya gelince "Bitti" olur. */
    fun setPage(id: String, page: Int) = update { d ->
        val b = d.books.firstOrNull { it.id == id } ?: return@update d
        val p = if (b.pages > 0) page.coerceIn(0, b.pages) else page.coerceAtLeast(0)
        val finished = b.pages > 0 && p >= b.pages
        val nb = b.copy(currentPage = p,
            status = when { finished -> BookStatus.DONE; p > 0 && b.status == BookStatus.TO_READ -> BookStatus.READING; else -> b.status },
            started = b.started ?: if (p > 0) today() else null,
            finished = if (finished) (b.finished ?: today()) else b.finished, updated = now())
        val base = d.copy(books = d.books.map { if (it.id == id) nb else it })
        if (finished && b.status != BookStatus.DONE) log(base, "book_done", "Kitap bitti: ${b.title}", LinkRef(LinkKind.BOOK, id)) else base
    }

    fun addSession(s: ReadingSession) {
        update { d -> log(d.copy(sessions = d.sessions + s), "reading", "${book(s.bookId)?.title ?: "Kitap"}: ${s.pages} sayfa, ${s.minutes} dk", LinkRef(LinkKind.BOOK, s.bookId)) }
        if (s.toPage > 0) setPage(s.bookId, s.toPage)
    }

    fun addBookNote(n: BookNote) = update { d -> d.copy(bookNotes = d.bookNotes + n) }
    fun deleteBookNote(id: String) = update { d -> d.copy(bookNotes = d.bookNotes.filter { it.id != id }) }

    fun deleteBook(id: String, keepNotes: Boolean) = update { d ->
        val b = d.books.firstOrNull { it.id == id } ?: return@update d
        d.copy(books = d.books - b,
            sessions = if (keepNotes) d.sessions else d.sessions.filter { it.bookId != id },
            bookNotes = if (keepNotes) d.bookNotes else d.bookNotes.filter { it.bookId != id },
            trash = d.trash + TrashItem(kind = LinkKind.BOOK, title = b.title, json = RJson.encodeToString(Book.serializer(), b)))
    }

    /** Bugün okunan sayfa (oturumlardan). */
    fun pagesOn(day: Long): Int = data.sessions.filter { Fmt.dayOf(it.start) == day }.sumOf { it.pages }

    // ============================ İzleme ============================
    fun media(id: String) = data.media.firstOrNull { it.id == id }
    fun saveMedia(m: MediaItem) = update { d ->
        val exists = d.media.any { it.id == m.id }
        val list = if (exists) d.media.map { if (it.id == m.id) m.copy(updated = now()) else it } else d.media + m
        if (!exists) log(d.copy(media = list), "media_add", "${m.type.label} eklendi: ${m.title}", LinkRef(LinkKind.MEDIA, m.id)) else d.copy(media = list)
    }

    /** Bölümü izlendi/izlenmedi yap; durum otomatik güncellenir. */
    fun toggleEpisode(id: String, season: Int, ep: Int) = update { d ->
        val m = d.media.firstOrNull { it.id == id } ?: return@update d
        var added = false
        val seasons = m.seasons.map { s ->
            if (s.no != season) s
            else if (ep in s.watched) s.copy(watched = s.watched - ep, watchedAt = s.watchedAt - ep)
            else { added = true; s.copy(watched = (s.watched + ep).sorted(), watchedAt = s.watchedAt + (ep to now())) }
        }
        val nm0 = m.copy(seasons = seasons, updated = now())
        val all = nm0.totalEpisodes > 0 && nm0.watchedEpisodes >= nm0.totalEpisodes
        val nm = nm0.copy(status = when {
            all -> MediaStatus.WATCHED
            nm0.watchedEpisodes > 0 && (m.status == MediaStatus.TO_WATCH || m.status == MediaStatus.WATCHED) -> MediaStatus.WATCHING
            else -> m.status
        }, watchedOn = if (all) (m.watchedOn ?: today()) else m.watchedOn)
        var base = d.copy(media = d.media.map { if (it.id == id) nm else it })
        if (added) base = log(base.copy(watchLogs = base.watchLogs + WatchLog(mediaId = id, day = today(), season = season, episode = ep, minutes = m.minutes, companion = m.companion)),
            "watch", "${m.title} S$season B$ep izlendi", LinkRef(LinkKind.MEDIA, id))
        base
    }

    /** Film/tek kayıt: izlendi olarak işaretle (tarih + eşlik). */
    fun markWatched(id: String, day: Long, companion: String) = update { d ->
        val m = d.media.firstOrNull { it.id == id } ?: return@update d
        log(d.copy(media = d.media.map { if (it.id == id) it.copy(status = MediaStatus.WATCHED, watchedOn = day, companion = companion.ifBlank { it.companion }, updated = now()) else it },
            watchLogs = d.watchLogs + WatchLog(mediaId = id, day = day, minutes = m.minutes, companion = companion)),
            "watch", "${m.title} izlendi", LinkRef(LinkKind.MEDIA, id))
    }

    fun deleteMedia(id: String) = update { d ->
        val m = d.media.firstOrNull { it.id == id } ?: return@update d
        d.copy(media = d.media - m, trash = d.trash + TrashItem(kind = LinkKind.MEDIA, title = m.title, json = RJson.encodeToString(MediaItem.serializer(), m)))
    }

    // ============================ Notlar / etiket / koleksiyon ============================
    fun saveNote(n: Note) = update { d -> if (d.notes.any { it.id == n.id }) d.copy(notes = d.notes.map { if (it.id == n.id) n.copy(updated = now()) else it }) else d.copy(notes = listOf(n) + d.notes) }
    fun deleteNote(id: String) = update { d ->
        val n = d.notes.firstOrNull { it.id == id } ?: return@update d
        d.copy(notes = d.notes - n, trash = d.trash + TrashItem(kind = LinkKind.DAY, title = n.title, json = RJson.encodeToString(Note.serializer(), n)))
    }

    fun allTags(): List<String> = (data.tags.map { it.name } + data.tasks.flatMap { it.tags } + data.notes.flatMap { it.tags } + data.books.flatMap { it.tags } + data.media.flatMap { it.tags })
        .filter { it.isNotBlank() }.distinct().sortedWith(Fmt.trCollator)

    fun renameTag(from: String, to: String) = update { d ->
        fun f(l: List<String>) = l.map { if (it == from) to else it }.distinct()
        d.copy(tasks = d.tasks.map { it.copy(tags = f(it.tags)) }, notes = d.notes.map { it.copy(tags = f(it.tags)) },
            books = d.books.map { it.copy(tags = f(it.tags)) }, media = d.media.map { it.copy(tags = f(it.tags)) },
            tags = d.tags.filter { it.name != from && it.name != to } + Tag(to, d.tags.firstOrNull { it.name == from }?.color ?: 0))
    }

    fun deleteTag(name: String) = update { d ->
        d.copy(tasks = d.tasks.map { it.copy(tags = it.tags - name) }, notes = d.notes.map { it.copy(tags = it.tags - name) },
            books = d.books.map { it.copy(tags = it.tags - name) }, media = d.media.map { it.copy(tags = it.tags - name) }, tags = d.tags.filter { it.name != name })
    }

    fun setTagColor(name: String, color: Int) = update { d -> d.copy(tags = d.tags.filter { it.name != name } + Tag(name, color)) }

    fun saveCollection(c: Collection) = update { d -> if (d.collections.any { it.id == c.id }) d.copy(collections = d.collections.map { if (it.id == c.id) c else it }) else d.copy(collections = d.collections + c) }
    fun deleteCollection(id: String) = update { d -> d.copy(collections = d.collections.filter { it.id != id }) }

    fun saveReview(r: DayReview) = update { d -> log(d.copy(reviews = d.reviews.filter { it.day != r.day } + r), "review", "Gün sonu değerlendirmesi") }

    fun addFocus(f: FocusSession) = update { d ->
        var base = d.copy(focus = d.focus + f)
        if (f.taskId != null && f.kind == "focus") base = base.copy(tasks = base.tasks.map { if (it.id == f.taskId) it.copy(actualMin = it.actualMin + f.minutes) else it })
        log(base, "focus", "Odak oturumu: ${f.minutes} dk")
    }

    fun saveBlock(b: TimeBlock) = update { d -> if (d.blocks.any { it.id == b.id }) d.copy(blocks = d.blocks.map { if (it.id == b.id) b else it }) else d.copy(blocks = d.blocks + b) }
    fun deleteBlock(id: String) = update { d -> d.copy(blocks = d.blocks.filter { it.id != id }) }

    fun title(ref: LinkRef): String = when (ref.kind) {
        LinkKind.TASK -> task(ref.id)?.title
        LinkKind.BOOK -> book(ref.id)?.title
        LinkKind.MEDIA -> media(ref.id)?.title
        LinkKind.GOAL -> data.goals.firstOrNull { it.id == ref.id }?.title
        LinkKind.HABIT -> data.habits.firstOrNull { it.id == ref.id }?.name
        LinkKind.DAY -> ref.id.toLongOrNull()?.let { Fmt.day(it) }
    } ?: "(silinmiş)"
}
