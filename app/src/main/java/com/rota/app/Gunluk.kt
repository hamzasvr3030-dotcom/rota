package com.rota.app

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.serialization.Serializable
import kopru.sync.Kopru
import kopru.sync.Kopru.isDeleted
import kopru.sync.Kopru.str
import kopru.sync.Kopru.upd
import kopru.sync.Table
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

// ============================ Günlük ============================
/** İz ile aynı alanlar: ikisi Köprü'de aynı tabloyu paylaşır. */
@Serializable
data class Gunluk(
    val id: String = java.util.UUID.randomUUID().toString(), val day: Long = today(), val time: String = "", val title: String = "", val body: String = "",
    val mood: String? = null, val tags: List<String> = emptyList(), val energy: Int = 0, val sleep: Double = 0.0,
    val created: Long = now(), val updated: Long = now(),
    /** silindiyse zamanı; 30 gün geri alınabilir */
    val sil: Long? = null,
    /** İz'de gizlenen yazı: Köprü'ye gitmez, yalnız günlük kilidi açıkken görünür */
    val gizli: Boolean = false,
)

@Serializable data class Harcama(val id: String = newId(), val day: Long = today(), val tutar: Double, val kat: String = "Diğer", val not: String = "", val at: Long = now(), val sil: Long? = null)
@Serializable data class Butce(val aylik: Int = 0, val kalem: List<Harcama> = emptyList())

/** Ruh hâlinin yükseltisi: 1 vadi … 5 zirve. Anahtarlar İz'inkilerle aynıdır. */
object Ruh {
    val secenek = listOf("uzgun" to "Zor", "yorgun" to "Yorgun", "kararsiz" to "Orta", "sakin" to "İyi", "mutlu" to "Harika")
    private val puan = mapOf("mutlu" to 5, "heyecanli" to 5, "huzurlu" to 4, "sakin" to 4, "odakli" to 4, "kararsiz" to 3, "karisik" to 3, "yorgun" to 2, "uzgun" to 1, "ofkeli" to 1)
    fun puan(k: String?): Int? = k?.let { puan[it] ?: 3 }
    fun ad(k: String?): String = secenek.firstOrNull { it.first == k }?.second ?: when (k) { "heyecanli" -> "Heyecanlı"; "huzurlu" -> "Huzurlu"; "odakli" -> "Odaklanmış"; "karisik" -> "Karışık"; "ofkeli" -> "Öfkeli"; null -> ""; else -> k.replaceFirstChar { it.titlecase(TR) } }

    /** Verilen günlerin ortalama ruh hâli; yazılmamış gün null. */
    fun hafta(l: List<Gunluk>, bas: Long, gun: Int = 7): List<Float?> = (0 until gun).map { i -> l.filter { it.sil == null && it.day == bas + i }.mapNotNull { puan(it.mood) }.let { if (it.isEmpty()) null else it.average().toFloat() } }
}

object GunlukDepo {
    val hepsi: List<Gunluk> get() = Store.data.gunluk.filter { it.sil == null && (!it.gizli || (Store.s.gunlukKilit && Kilit.acik)) }.sortedWith(compareByDescending<Gunluk> { it.day }.thenByDescending { it.time })
    fun kaydet(g: Gunluk) = Store.update { d -> val n = g.copy(updated = now()); d.copy(gunluk = if (d.gunluk.any { it.id == g.id }) d.gunluk.map { if (it.id == g.id) n else it } else d.gunluk + n) }
    fun sil(ids: Set<String>) = Store.update { d -> val t = now(); d.copy(gunluk = d.gunluk.map { if (it.id in ids) it.copy(sil = t, updated = t) else it }) }
    fun geriAl(ids: Set<String>) = Store.update { d -> d.copy(gunluk = d.gunluk.map { if (it.id in ids) it.copy(sil = null, updated = now()) else it }) }
}

/** Rota günlüğü ↔ Köprü "iz/entries": İz ve Claude ile ortak. Silme açık işaretle gider, kaybolan yerel veri sunucuyu silmez. */
object KopruGunluk : Table {
    override val path = "iz/entries"
    override val sendDeletes = false
    override suspend fun local(): List<JSONObject> = Store.data.gunluk.filter { !it.gizli }.map { e ->
        if (e.sil != null) JSONObject().put("id", e.id).put("updated", e.updated).put("deleted", 1)
        else JSONObject().put("id", e.id).put("created", e.created).put("updated", e.updated).put("day", Kopru.dayStr(e.day)).put("time", e.time).put("title", e.title).put("body", e.body)
            .put("mood", e.mood ?: JSONObject.NULL).put("tags", JSONArray(e.tags)).put("source", "iz")
            .put("energy", if (e.energy > 0) e.energy else JSONObject.NULL).put("sleep", if (e.sleep > 0) e.sleep else JSONObject.NULL)
    }

    override suspend fun apply(rows: List<JSONObject>) = Store.update { d -> d.copy(gunluk = birlestir(d.gunluk, rows)) }

    /** Son yazan kazanır; sunucudan silinen kayıt çöp kutusuna düşer. */
    fun birlestir(eski: List<Gunluk>, rows: List<JSONObject>): List<Gunluk> {
        val m = LinkedHashMap<String, Gunluk>(); eski.forEach { m[it.id] = it }
        for (r in rows) {
            val id = r.getString("id"); val cur = m[id]
            if (cur != null && cur.updated >= r.upd()) continue
            if (r.isDeleted()) { if (cur != null && cur.sil == null) m[id] = cur.copy(sil = r.upd(), updated = r.upd()); continue }
            val day = Kopru.dayOf(r.str("day")) ?: continue
            val b = cur ?: Gunluk(id = id, created = r.optLong("created").takeIf { it > 0 } ?: r.upd())
            m[id] = b.copy(day = day, time = r.str("time").orEmpty(), title = r.str("title").orEmpty(), body = r.str("body").orEmpty(), mood = r.str("mood")?.ifBlank { null }, tags = Kopru.strings(r.str("tags")),
                energy = if (r.has("energy") && !r.isNull("energy")) r.optInt("energy") else b.energy, sleep = if (r.has("sleep") && !r.isNull("sleep")) r.optDouble("sleep") else b.sleep, updated = r.upd(), sil = null)
        }
        return m.values.toList()
    }
}

// ============================ Bütçe ============================
object ButceHesap {
    val kategoriler = listOf("Yemek", "Ulaşım", "Kırtasiye", "Eğlence", "Giyim", "Fatura", "Diğer")
    data class Ozet(val harcanan: Double, val kalan: Double, val gun: Int, val gunluk: Double, val dagilim: List<Pair<String, Double>>)

    fun ozet(b: Butce, gun: LocalDate): Ozet {
        val ay = YearMonth.from(gun)
        val l = b.kalem.filter { it.sil == null && YearMonth.from(LocalDate.ofEpochDay(it.day)) == ay }
        val h = l.sumOf { it.tutar }; val g = ay.lengthOfMonth() - gun.dayOfMonth + 1; val k = b.aylik - h
        return Ozet(h, k, g, (k / g).coerceAtLeast(0.0), l.groupBy { it.kat }.map { (a, x) -> a to x.sumOf { it.tutar } }.sortedByDescending { it.second })
    }

    /** "45 tl dolmuş" → 45, Ulaşım, dolmuş. Tutar yoksa null. */
    fun coz(s: String): Harcama? {
        val m = Regex("""(\d{1,3}(?:\.\d{3})+|\d+)(?:,(\d{1,2}))?\s*(?:tl|lira|₺)?""", RegexOption.IGNORE_CASE).find(s) ?: return null
        val t = (m.groupValues[1].replace(".", "") + "." + m.groupValues[2].ifBlank { "0" }).toDouble().takeIf { it > 0 } ?: return null
        val not = s.removeRange(m.range).replace(Regex("\\s+"), " ").trim()
        val f = Fmt.fold(not)
        val kat = when {
            listOf("dolmus", "otobus", "taksi", "minibus", "bilet", "kart dolum", "benzin").any { it in f } -> "Ulaşım"
            listOf("yemek", "doner", "cay", "kahve", "market", "su", "simit", "lahmacun", "tost", "cikolata").any { k -> f.split(' ').any { it.startsWith(k) } } -> "Yemek"
            listOf("kalem", "defter", "fotokopi", "kitap", "cikti", "kirtasiye").any { it in f } -> "Kırtasiye"
            listOf("sinema", "oyun", "konser", "mac").any { k -> f.split(' ').any { it.startsWith(k) } } -> "Eğlence"
            listOf("ayakkabi", "kazak", "mont", "pantolon", "tisort").any { it in f } -> "Giyim"
            listOf("fatura", "internet", "abonelik", "telefon").any { it in f } -> "Fatura"
            else -> "Diğer"
        }
        return Harcama(tutar = t, kat = kat, not = not.replaceFirstChar { it.titlecase(TR) })
    }

    fun tl(x: Double): String = java.text.NumberFormat.getIntegerInstance(TR).format(Math.round(x)) + " TL"
    fun ekle(h: Harcama) = Store.update { it.copy(butce = it.butce.copy(kalem = it.butce.kalem + h)) }
    fun sil(ids: Set<String>, geri: Boolean = false) = Store.update { d -> d.copy(butce = d.butce.copy(kalem = d.butce.kalem.map { if (it.id in ids) it.copy(sil = if (geri) null else now()) else it })) }
}

// ============================ Odak: gerçek süre ============================
/** Odak sürerken ekran açıkken başka uygulamada geçen süre. Yan etkisiz sayaç. */
class DisariSayac {
    var ms = 0L; private set
    private var bas = 0L; private var disarida = false
    fun sifirla(v: Long = 0) { ms = v; bas = 0; disarida = false }
    fun cikti(t: Long, ekranAcik: Boolean) { disarida = true; bas = if (ekranAcik) t else 0 }
    fun ekran(t: Long, acik: Boolean, son: Long = Long.MAX_VALUE) { if (!disarida) return; if (acik) { if (bas == 0L) bas = t } else kapat(t, son) }
    fun geldi(t: Long, son: Long = Long.MAX_VALUE) { kapat(t, son); disarida = false }
    private fun kapat(t: Long, son: Long) { if (bas > 0) ms += (minOf(t, son) - bas).coerceAtLeast(0); bas = 0 }
}

object Odak {
    val sayac = DisariSayac()
    private fun p(ctx: Context) = ctx.getSharedPreferences("odak", Context.MODE_PRIVATE)
    val suruyor get() = FocusState.endAt > 0
    val calisma get() = FocusState.phase == "focus"

    fun yukle(ctx: Context) {
        val s = p(ctx); if (FocusState.endAt != 0L || FocusState.paused != 0L) return
        FocusState.endAt = s.getLong("end", 0); FocusState.paused = s.getLong("pau", 0); FocusState.startedAt = s.getLong("start", 0)
        FocusState.planned = s.getInt("plan", 45); FocusState.phase = s.getString("phase", "focus") ?: "focus"; FocusState.taskId = s.getString("task", null); sayac.sifirla(s.getLong("dis", 0))
    }
    fun sakla(ctx: Context) = p(ctx).edit().putLong("end", FocusState.endAt).putLong("pau", FocusState.paused).putLong("start", FocusState.startedAt).putInt("plan", FocusState.planned)
        .putString("phase", FocusState.phase).putString("task", FocusState.taskId).putLong("dis", sayac.ms).apply()

    fun basla(ctx: Context) {
        val ms = if (FocusState.paused > 0) FocusState.paused else (if (calisma) FocusState.planned else Store.s.pomodoroBreak) * 60_000L
        if (FocusState.paused == 0L) { FocusState.startedAt = System.currentTimeMillis(); sayac.sifirla() }
        FocusState.endAt = System.currentTimeMillis() + ms; FocusState.paused = 0
        FocusAlarm.set(ctx, FocusState.endAt, calisma)
        if (calisma) Deep.start(ctx, (ms / 60_000).toInt(), FocusState.taskId?.let { Store.task(it)?.title })
        sakla(ctx)
    }
    fun duraklat(ctx: Context) { FocusState.paused = (FocusState.endAt - System.currentTimeMillis()).coerceAtLeast(1000); FocusState.endAt = 0; FocusAlarm.cancel(ctx); sakla(ctx) }

    /** Geçen çalışma süresi (ms), duraklamalar hariç. */
    fun gecen(simdi: Long = System.currentTimeMillis()): Long {
        val top = (if (calisma) FocusState.planned else Store.s.pomodoroBreak) * 60_000L
        return when { suruyor -> top - (FocusState.endAt - simdi).coerceIn(0, top); FocusState.paused > 0 -> top - FocusState.paused; else -> 0 }
    }

    /** Oturumu kapatır; bir dakikadan kısa odak kaydedilmez. */
    fun bitir(ctx: Context) {
        val dk = (gecen() / 60_000).toInt(); val dis = (sayac.ms / 60_000).toInt().coerceAtMost(dk)
        FocusAlarm.cancel(ctx)
        if (calisma) { if (dk >= 1) Store.addFocus(FocusSession(taskId = FocusState.taskId, start = FocusState.startedAt, minutes = dk, planned = FocusState.planned, phone = dis)); Deep.end(ctx) }
        FocusState.endAt = 0; FocusState.paused = 0; FocusState.phase = if (calisma && dk >= 1) "break" else "focus"; sayac.sifirla()
        sakla(ctx)
    }
    /** Süre dolduysa kapatır (uygulama kapalıyken dolmuş olabilir). */
    fun kontrol(ctx: Context): Boolean { if (suruyor && System.currentTimeMillis() >= FocusState.endAt) { bitir(ctx); return true }; return false }
}

// ============================ Hafta ============================
object Hafta {
    data class Gun(val gorev: Int, val odak: Int, val ruh: Float?)
    data class Ozet(val gunler: List<Gun>, val dersDk: Int, val odakDk: Int, val disDk: Int, val bitti: Int, val toplam: Int, val harcama: Double, val zirve: Int?, val enIyiSaat: Int?)

    fun ozet(bas: Long, d: RotaData, v: OkulVeri): Ozet {
        val r = bas..bas + 6
        val gunler = r.map { g -> Gun(d.tasks.count { t -> t.doneAt?.let { Fmt.dayOf(it) } == g }, d.focus.filter { it.kind == "focus" && Fmt.dayOf(it.start) == g }.sumOf { it.minutes - it.phone }, Ruh.hafta(d.gunluk, g, 1)[0]) }
        val od = d.focus.filter { it.kind == "focus" && Fmt.dayOf(it.start) in r }
        val saat = if (od.size < 3) null else od.groupBy { Instant.ofEpochMilli(it.start).atZone(ZoneId.systemDefault()).hour / 2 * 2 }.maxByOrNull { (_, l) -> l.sumOf { it.minutes - it.phone } }?.key
        val isler = d.tasks.filter { it.status != TaskStatus.ARCHIVED && it.date != null && it.date in r }
        return Ozet(gunler, r.sumOf { g -> OkulHesap.dersler(v, LocalDate.ofEpochDay(g)).sumOf { it.bit - it.bas } }, od.sumOf { it.minutes - it.phone }, od.sumOf { it.phone },
            isler.count { it.status == TaskStatus.DONE }, isler.size, d.butce.kalem.filter { it.sil == null && it.day in r }.sumOf { it.tutar },
            gunler.map(::yukselti).let { y -> y.maxOrNull()?.takeIf { it > 0 }?.let { m -> y.indexOf(m) } }, saat)
    }
    fun yukselti(g: Gun): Float = g.gorev * 1f + g.odak / 30f + (g.ruh ?: 0f)
}

// ============================ Telefon takvimi (yalnızca okuma) ============================
data class Etkinlik(val day: Long, val bas: Int?, val ad: String)
object Takvim {
    fun izin(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    fun oku(ctx: Context, a: LocalDate, b: LocalDate): List<Etkinlik> {
        if (!Store.s.takvimOku || !izin(ctx)) return emptyList()
        val u = CalendarContract.Instances.CONTENT_URI.buildUpon().also { ContentUris.appendId(it, a.atStartOfDay().ms()); ContentUris.appendId(it, b.plusDays(1).atStartOfDay().ms()) }.build()
        return runCatching { ctx.contentResolver.query(u, arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY), null, null, "begin")?.use { c ->
            buildList { while (c.moveToNext()) { val tum = c.getInt(2) == 1; val z = Instant.ofEpochMilli(c.getLong(1)).atZone(if (tum) ZoneId.of("UTC") else ZoneId.systemDefault()); add(Etkinlik(z.toLocalDate().toEpochDay(), if (tum) null else z.hour * 60 + z.minute, c.getString(0) ?: "Etkinlik")) } }
        } }.getOrNull().orEmpty()
    }
}

/** Ders, sınav ve pazar özeti uyarılarının zamanları. */
object Uyari {
    fun dersler(v: OkulVeri, n: LocalDateTime, once: Long = 15, atla: Boolean = false): Pair<LocalDateTime, DersAn>? =
        (0L..14L).asSequence().flatMap { OkulHesap.dersler(v, n.toLocalDate().plusDays(it)).sortedBy { x -> x.bas }.drop(if (atla) 1 else 0).asSequence() }.map { it.basla.minusMinutes(once) to it }.firstOrNull { it.first > n }
    fun sinavlar(v: OkulVeri, n: LocalDateTime, gecti: List<String>): List<Pair<LocalDateTime, SinavAn>> =
        OkulHesap.sinavlar(v, n, gecti).flatMap { s -> listOf(7L, 1L).map { s.at.toLocalDate().minusDays(it).atTime(19, 0) to s } }.filter { it.first > n }.sortedBy { it.first }.take(6)
    fun pazar(n: LocalDateTime): LocalDateTime { var g = n.toLocalDate(); while (g.dayOfWeek != DayOfWeek.SUNDAY || g.atTime(20, 0) <= n) g = g.plusDays(1); return g.atTime(20, 0) }
}
