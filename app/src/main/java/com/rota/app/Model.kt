package com.rota.app

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString().substring(0, 12)
fun now(): Long = System.currentTimeMillis()
fun today(): Long = LocalDate.now().toEpochDay()

// ============================ Görevler ============================
enum class Priority(val label: String) { LOW("Düşük"), MID("Orta"), HIGH("Yüksek") }
enum class TaskStatus(val label: String) { OPEN("Açık"), DONE("Tamamlandı"), ARCHIVED("Arşiv") }
/** Tekrar: NONE, DAILY, WEEKDAYS (pzt-cum), WEEKLY, MONTHLY, CUSTOM (her N günde) */
enum class Repeat(val label: String) { NONE("Tekrar yok"), DAILY("Her gün"), WEEKDAYS("Hafta içi"), WEEKLY("Her hafta"), MONTHLY("Her ay"), CUSTOM("Her N günde") }

@Serializable
data class Subtask(val id: String = newId(), val title: String, val done: Boolean = false)

@Serializable
data class Task(
    val id: String = newId(),
    val title: String,
    val desc: String = "",
    val status: TaskStatus = TaskStatus.OPEN,
    val priority: Priority = Priority.MID,
    /** epochDay; null = tarihsiz (Bekleyenler) */
    val date: Long? = null,
    /** gün içindeki dakika; null = saatsiz */
    val time: Int? = null,
    val estMin: Int = 0,
    val actualMin: Int = 0,
    val category: String = "",
    val tags: List<String> = emptyList(),
    val fav: Boolean = false,
    val pinned: Boolean = false,
    val subtasks: List<Subtask> = emptyList(),
    val repeat: Repeat = Repeat.NONE,
    val repeatEvery: Int = 1,
    /** hatırlatma: görev saatinden kaç dakika önce; null = yok */
    val remindBefore: Int? = null,
    val project: String = "",
    val dependsOn: List<String> = emptyList(),
    val link: String = "",
    val postponed: Int = 0,
    val doneAt: Long? = null,
    val created: Long = now(),
    val updated: Long = now(),
    // 2.0
    val goalId: String? = null,
    /** 1 hafif · 2 orta · 3 zor (enerjiye göre öneri) */
    val energy: Int = 2,
    /** Eisenhower: null = öncelik/son tarihten türetilir */
    val urgent: Boolean? = null,
    val important: Boolean? = null,
    /** Kanban sütunu: todo | doing (bitti = DONE durumu) */
    val kanban: String = "todo",
    val area: String = "",
    /** akıllı zaman bloklamayla yerleştirildi */
    val auto: Boolean = false,
    /** konuma göre hatırlatma: kayıtlı yerin adı (RotaData.places) */
    val place: String? = null,
    /** dış kaynak: "nusha:<id>" vb. */
    val source: String = "",
)

@Serializable
data class TaskTemplate(val id: String = newId(), val name: String, val task: Task)

// ============================ Alışkanlık / hedef ============================
enum class HabitFreq(val label: String) { DAILY("Her gün"), WEEKLY("Haftada N gün") }
enum class HabitMark { DONE, PARTIAL, SKIPPED }

@Serializable
data class Habit(
    val id: String = newId(),
    val name: String,
    val freq: HabitFreq = HabitFreq.DAILY,
    /** haftada kaç gün (WEEKLY için) */
    val perWeek: Int = 7,
    val target: Double = 1.0,
    val unit: String = "",
    val remindAt: Int? = null,
    val note: String = "",
    val color: Int = 0,
    val archived: Boolean = false,
    val goalId: String? = null,
    val created: Long = now(),
    val updated: Long = now(),
    // 2.0
    val emoji: String = "",
    /** ayda kaç dondurma hakkı (esnek seri) */
    val freezes: Int = 2,
    val area: String = "",
    /** "steps": Seyir'in adım sayacından otomatik işaretlenir */
    val auto: String = "",
)

@Serializable
data class HabitLog(val id: String = newId(), val habitId: String, val day: Long, val mark: HabitMark, val amount: Double = 0.0, val note: String = "", val at: Long = now())

@Serializable
data class Milestone(val id: String = newId(), val title: String, val done: Boolean = false)

@Serializable
data class Goal(
    val id: String = newId(),
    val title: String,
    val desc: String = "",
    val start: Long = today(),
    val end: Long? = null,
    /** ölçüt: hedef sayı ve mevcut değer (örn. 12 kitap / 3) */
    val target: Double = 0.0,
    val current: Double = 0.0,
    val unit: String = "",
    val milestones: List<Milestone> = emptyList(),
    val done: Boolean = false,
    val review: String = "",
    val created: Long = now(),
    val updated: Long = now(),
    // 2.0 hedef ağacı
    val parentId: String? = null,
    val level: GoalLevel = GoalLevel.FREE,
    val area: String = "",
)

enum class GoalLevel(val label: String) { YEAR("Yıllık"), QUARTER("Çeyrek"), MONTH("Aylık"), FREE("Serbest") }

// ============================ Zaman ============================
@Serializable
data class TimeBlock(val id: String = newId(), val title: String, val day: Long, val start: Int, val end: Int, val taskId: String? = null, val color: Int = 0)

@Serializable
data class FocusSession(val id: String = newId(), val taskId: String? = null, val start: Long, val minutes: Int, val planned: Int, val kind: String = "focus", /** oturum sırasında telefonda geçen dakika */ val phone: Int = 0)

// ============================ Kitaplık ============================
enum class BookStatus(val label: String) { TO_READ("Okunacak"), READING("Okunuyor"), PAUSED("Ara verildi"), DONE("Bitti"), DROPPED("Vazgeçildi") }
enum class BookFormat(val label: String) { PRINT("Basılı"), EBOOK("E-kitap"), AUDIO("Sesli") }

@Serializable
data class Book(
    val id: String = newId(),
    val title: String,
    val author: String = "",
    val series: String = "",
    val genre: String = "",
    val year: Int? = null,
    val isbn: String = "",
    val cover: String = "",
    val pages: Int = 0,
    val currentPage: Int = 0,
    val format: BookFormat = BookFormat.PRINT,
    val status: BookStatus = BookStatus.TO_READ,
    val shelf: String = "",
    val started: Long? = null,
    val finished: Long? = null,
    val rating: Int = 0,
    val review: String = "",
    val closing: String = "",
    val desc: String = "",
    val fav: Boolean = false,
    val tags: List<String> = emptyList(),
    val created: Long = now(),
    val updated: Long = now(),
    // 2.0 Notion iki yönlü eşitleme
    val notionId: String = "",
    val notionAt: Long = 0,
) {
    val percent: Int get() = if (pages > 0) (currentPage * 100 / pages).coerceIn(0, 100) else 0
    val remaining: Int get() = (pages - currentPage).coerceAtLeast(0)
}

@Serializable
data class ReadingSession(val id: String = newId(), val bookId: String, val start: Long, val minutes: Int, val fromPage: Int, val toPage: Int) {
    val pages: Int get() = (toPage - fromPage).coerceAtLeast(0)
}

@Serializable
data class BookNote(val id: String = newId(), val bookId: String, val text: String, val page: Int? = null, val quote: Boolean = false, val at: Long = now())

// ============================ İzleme ============================
enum class MediaType(val label: String) { MOVIE("Film"), SERIES("Dizi"), MINI("Mini dizi") }
enum class MediaStatus(val label: String) { TO_WATCH("İzlenecek"), WATCHING("İzleniyor"), HALF("Yarım kaldı"), WATCHED("İzlendi"), DROPPED("Bırakıldı") }

@Serializable
data class Season(val no: Int, val episodes: Int, val watched: List<Int> = emptyList(), val watchedAt: Map<Int, Long> = emptyMap())

@Serializable
data class MediaItem(
    val id: String = newId(),
    val title: String,
    val type: MediaType = MediaType.MOVIE,
    val genre: String = "",
    val year: Int? = null,
    val poster: String = "",
    val desc: String = "",
    val people: String = "",
    val status: MediaStatus = MediaStatus.TO_WATCH,
    val seasons: List<Season> = emptyList(),
    val minutes: Int = 0,
    val rating: Int = 0,
    val review: String = "",
    val spoiler: String = "",
    val companion: String = "",
    val collection: String = "",
    val fav: Boolean = false,
    val watchedOn: Long? = null,
    val tags: List<String> = emptyList(),
    val created: Long = now(),
    val updated: Long = now(),
    // 2.0 TMDB yayın takvimi
    val tmdbId: Int = 0,
    val nextAir: String = "",
    val nextLabel: String = "",
    val notifiedAir: String = "",
) {
    val totalEpisodes: Int get() = seasons.sumOf { it.episodes }
    val watchedEpisodes: Int get() = seasons.sumOf { it.watched.size }
    /** Son izlenen bölüm (sezon, bölüm) */
    val lastEpisode: Pair<Int, Int>? get() = seasons.filter { it.watched.isNotEmpty() }.maxByOrNull { it.no }?.let { it.no to it.watched.max() }
    val nextEpisode: Pair<Int, Int>? get() {
        for (s in seasons.sortedBy { it.no }) for (e in 1..s.episodes) if (e !in s.watched) return s.no to e
        return null
    }
}

@Serializable
data class WatchLog(val id: String = newId(), val mediaId: String, val day: Long, val season: Int? = null, val episode: Int? = null, val minutes: Int = 0, val companion: String = "", val at: Long = now())

// ============================ Notlar / ortak hafıza ============================
enum class LinkKind(val label: String) { TASK("Görev"), BOOK("Kitap"), MEDIA("Yapım"), GOAL("Hedef"), DAY("Gün"), HABIT("Alışkanlık") }

@Serializable
data class LinkRef(val kind: LinkKind, val id: String)

@Serializable
data class Note(
    val id: String = newId(),
    val title: String,
    val body: String = "",
    val tags: List<String> = emptyList(),
    val fav: Boolean = false,
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val links: List<LinkRef> = emptyList(),
    val created: Long = now(),
    val updated: Long = now(),
)

@Serializable
data class Tag(val name: String, val color: Int = 0)

@Serializable
data class Collection(val id: String = newId(), val name: String, val desc: String = "", val items: List<LinkRef> = emptyList(), val created: Long = now())

@Serializable
data class Activity(val id: String = newId(), val at: Long = now(), val kind: String, val text: String, val ref: LinkRef? = null)

@Serializable
data class DayReview(val day: Long, val mood: Int = 0, val text: String = "", val at: Long = now())

// ============================ Ayarlar ============================
enum class ThemeMode(val label: String) { OLED("OLED siyahı"), NIGHT("Gece"), SYSTEM("Sistem"), LIGHT("Açık") }

@Serializable
data class AppSettings(
    val name: String = "",
    val onboarded: Boolean = false,
    val theme: ThemeMode = ThemeMode.NIGHT,
    val fontScale: Float = 1f,
    val reduceMotion: Boolean = false,
    val minimalHome: Boolean = false,
    /** ana sayfa kart sırası ve görünürlüğü */
    val homeCards: List<String> = listOf("progress", "route", "priority", "continue", "habits", "goals", "dayend"),
    val hiddenCards: List<String> = emptyList(),
    val notifTasks: Boolean = true,
    val notifHabits: Boolean = true,
    val notifReading: Boolean = false,
    val notifWatch: Boolean = false,
    val readingRemindAt: Int = 21 * 60,
    val quietFrom: Int = 23 * 60,
    val quietTo: Int = 8 * 60,
    val hideNotifContent: Boolean = false,
    val lock: Boolean = false,
    val autoBackup: Boolean = true,
    val dailyPageGoal: Int = 20,
    val weeklyPageGoal: Int = 0,
    val pomodoroWork: Int = 25,
    val pomodoroBreak: Int = 5,
    val categories: List<String> = listOf("Kişisel", "Üniversite", "Ders", "İş", "Sağlık"),
    val shelves: List<String> = listOf("Favoriler", "Klasikler"),
    val recentSearches: List<String> = emptyList(),
    val lastAutoBackup: Long = 0,
    // 2.0
    val dayStart: Int = 8 * 60,
    val dayEnd: Int = 22 * 60,
    val yearBookGoal: Int = 24,
    val areas: List<String> = listOf("Okul", "Sağlık", "Sosyal", "Hobi", "Kulüp", "Dinlenme"),
    /** kategori/etiket → yaşam alanı */
    val areaOf: Map<String, String> = mapOf("Üniversite" to "Okul", "Ders" to "Okul", "okul" to "Okul", "Sağlık" to "Sağlık", "Kişisel" to "Dinlenme", "kulüp" to "Kulüp", "İş" to "Okul"),
    val notionSync: Boolean = false,
    val notionDs: String = "41f5f4de-b0f3-81ec-be5a-000ba76f8e80",
    val notionLast: Long = 0,
    val tmdbOn: Boolean = false,
    val deepSeyir: Boolean = true,
    val deepKadraj: Boolean = true,
    val ambient: String = "",
    val ambientVol: Float = 0.6f,
    val ecoFollow: Boolean = true,
    val ritualReminder: Int? = 8 * 60,
    /** sabah kartı saati (dk); null = kapalı */
    val sabahAt: Int? = 8 * 60 + 30,
    // 3.0
    val dersUyari: Boolean = true,
    val sinavUyari: Boolean = true,
    val pazarOzeti: Boolean = true,
    val gunlukKilit: Boolean = false,
    val takvimOku: Boolean = false,
    /** eski uygulama → verisinin taşındığı gün */
    val aktarilan: Map<String, Long> = emptyMap(),
    val reviewDay: Int = 7,
    // 3.4
    val yoklama: Boolean = true,
    /** okula yol süresi (dk); null = çıkış uyarısı kapalı */
    val yolDk: Int? = 20,
    val bosSaat: Boolean = true,
    val tersCevir: Boolean = true,
)

/** Sabah ritüeli: enerji ve günün 3 önemli işi. */
@Serializable
data class DayPlan(val day: Long, val energy: Int = 2, val top3: List<String> = emptyList(), val ritual: Boolean = false, val at: Long = now())

/** Proje: Kanban panosu ve mini Gantt şeridi. */
@Serializable
data class Project(val id: String = newId(), val name: String, val desc: String = "", val color: Int = 0, val start: Long = today(), val end: Long? = null,
    val milestones: List<ProjectMilestone> = emptyList(), val goalId: String? = null, val archived: Boolean = false, val created: Long = now())

@Serializable
data class ProjectMilestone(val id: String = newId(), val title: String, val day: Long, val done: Boolean = false)

/** Haftalık inceleme sihirbazının kaydı. */
@Serializable
data class WeekReview(val week: Long, val wins: String = "", val lessons: String = "", val focus: List<String> = emptyList(), val score: Int = 0, val at: Long = now())

/** Tüm veri: tek JSON dosyası (format sürümüyle). */
@Serializable
data class RotaData(
    val format: Int = 1,
    val createdAt: Long = now(),
    val tasks: List<Task> = emptyList(),
    val templates: List<TaskTemplate> = emptyList(),
    val habits: List<Habit> = emptyList(),
    val habitLogs: List<HabitLog> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val blocks: List<TimeBlock> = emptyList(),
    val focus: List<FocusSession> = emptyList(),
    val books: List<Book> = emptyList(),
    val sessions: List<ReadingSession> = emptyList(),
    val bookNotes: List<BookNote> = emptyList(),
    val media: List<MediaItem> = emptyList(),
    val watchLogs: List<WatchLog> = emptyList(),
    val notes: List<Note> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val collections: List<Collection> = emptyList(),
    val activity: List<Activity> = emptyList(),
    val reviews: List<DayReview> = emptyList(),
    val trash: List<TrashItem> = emptyList(),
    val settings: AppSettings = AppSettings(),
    // 2.0
    val dayPlans: List<DayPlan> = emptyList(),
    val projects: List<Project> = emptyList(),
    val weekReviews: List<WeekReview> = emptyList(),
    /** konum hatırlatmaları için kayıtlı yerler */
    val places: List<Place> = emptyList(),
    // 2.6
    val okul: OkulKayit = OkulKayit(),
    // 3.0
    val gunluk: List<Gunluk> = emptyList(),
    val butce: Butce = Butce(),
    val program: List<Blok> = emptyList(),
    // 3.4
    val calisma: Calisma = Calisma(),
    val ort: OrtKayit = OrtKayit(),
    val borc: List<Borc> = emptyList(),
)

@Serializable
data class Place(val name: String, val lat: Double, val lon: Double, val radius: Int = 150)

/** Silinenler: 30 gün çöp kutusunda (geri alınabilir). */
@Serializable
data class TrashItem(val id: String = newId(), val kind: LinkKind, val title: String, val json: String, val at: Long = now())
