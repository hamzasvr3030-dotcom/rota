package com.rota.app

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kopru.sync.Kopru
import kopru.sync.Kopru.isDeleted
import kopru.sync.Kopru.str
import kopru.sync.Kopru.upd
import kopru.sync.Table
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import java.util.zip.ZipInputStream

/** Haftalık sabit plan: çalışma bloğu, takım çalışması. gun 1 = Pazartesi … 7 = Pazar; saatler dakika. */
@Serializable data class Blok(val id: String = newId(), val gun: Int, val bas: Int, val bit: Int, val ad: String, val calisma: Boolean = false)

/** Eski uygulamalardan (Açık Defter, İz) Rota'ya veri çevirme. Yan etkisiz: aynı veri iki kez verilirse iki kez eklenmez. */
object Aktar {
    const val ETKINLIK = "etkinlik"
    private val bassaat = Regex("""^\s*(\d{1,2})[:.](\d{2})\s*""")
    private val bitsaat = Regex("""\(\s*[–-]\s*(\d{1,2})[:.](\d{2})\s*\)""")
    private fun dk(s: String?): Int? = s?.split(':', '.')?.takeIf { it.size == 2 }?.let { (a, b) -> val h = a.trim().toIntOrNull(); val m = b.trim().toIntOrNull(); if (h != null && m != null && h in 0..23 && m in 0..59) h * 60 + m else null }
    private fun JSONArray?.nesne(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
    private fun JSONArray?.yazi(): List<String> = if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).ifBlank { null } }

    /** Metnin başındaki saati ayırır: "10:00 Tören" → 600, "Tören". */
    fun ayir(metin: String, saat: String? = null): Pair<Int?, String> { val m = bassaat.find(metin); val b = m?.let { dk("${it.groupValues[1]}:${it.groupValues[2]}") }; val a = if (b != null) metin.removeRange(m.range).trim().ifBlank { metin.trim() } else metin.trim(); return (dk(saat) ?: b) to a.replaceFirstChar { it.titlecase(TR) } }

    /** Tekrar eden kayıt → haftalık blok(lar). Dersler Okul'da zaten var, alınmaz. */
    fun blok(id: String, metin: String, kural: String, basla: String?, kat: String, saat: String? = null): List<Blok> {
        if ("🎓" in metin || kat == "Ders") return emptyList()
        val (b, ad0) = ayir(metin, saat); if (b == null) return emptyList()
        val son = bitsaat.find(ad0); val bit = son?.let { dk("${it.groupValues[1]}:${it.groupValues[2]}") }?.takeIf { it > b } ?: (b + 60).coerceAtMost(1439)
        val ad = ad0.replace(bitsaat, "").replace(Regex("[\\p{So}\\p{Cs}\\uFE0F]"), "").trim(); val cal = ad.startsWith("Çalışma"); val g = Kopru.dayOf(basla)?.let { LocalDate.ofEpochDay(it).dayOfWeek.value }
        val gunler = when (kural) { "daily" -> (1..7).toList(); "weekly" -> listOfNotNull(g); else -> emptyList() }
        return gunler.map { Blok("df-$id-$it", it, b, bit, ad.removePrefix("Çalışma:").trim().ifBlank { "Çalışma" }, cal) }
    }

    /** Açık Defter kaydı → görev. Geçmişteki etkinlik arşive, gelecekteki etkinlik "etkinlik" etiketiyle bugüne düşer. */
    fun kayit(id: String, tarih: Long, metin: String, saat: String?, gorev: Boolean, bitti: Boolean, kat: String, ol: Long, gun: Long, bugun: Long): Task {
        val (z, ad) = ayir(metin, saat)
        return Task(id = "df-$id", title = ad, date = tarih, time = z, category = kat, tags = if (gorev) emptyList() else listOf(ETKINLIK), source = "defter:$id", created = ol, updated = gun, remindBefore = if (z != null && tarih >= bugun) 10 else null,
            status = if (bitti) TaskStatus.DONE else if (!gorev && tarih < bugun) TaskStatus.ARCHIVED else TaskStatus.OPEN, doneAt = if (bitti) gun else null)
    }
    fun teslim(id: String, ders: String, ad: String, tur: String, son: Long, saat: String?, bitti: Boolean, ol: Long, gun: Long): Task =
        Task(id = "tes-$id", title = ad.ifBlank { "$ders $tur".trim() }.replaceFirstChar { it.titlecase(TR) }, date = son, time = dk(saat), category = ders, tags = listOf(tur.ifBlank { "ödev" }), source = "teslim:$id", created = ol, updated = gun, remindBefore = if (saat != null) 60 else null,
            status = if (bitti) TaskStatus.DONE else TaskStatus.OPEN, doneAt = if (bitti) gun else null)

    /** Aynı kaynaktan gelen görev varsa daha yeni olan kalır. */
    fun gorevEkle(l: List<Task>, t: Task): List<Task> { val i = l.indexOfFirst { it.source == t.source }; if (i < 0) return l + t; val e = l[i]; if (e.updated >= t.updated) return l
        return l.toMutableList().also { it[i] = e.copy(title = t.title, date = t.date, time = t.time, category = t.category.ifBlank { e.category }, status = if (e.status == TaskStatus.ARCHIVED) e.status else t.status, doneAt = if (t.status == TaskStatus.DONE) e.doneAt ?: t.doneAt else null, updated = t.updated) } }

    /** Günü geçen etkinlik gecikmiş görev gibi durmasın. */
    fun etkinlikTopla(d: RotaData, bugun: Long): RotaData = if (d.tasks.none { ETKINLIK in it.tags && it.status == TaskStatus.OPEN && (it.date ?: bugun) < bugun }) d
        else d.copy(tasks = d.tasks.map { if (ETKINLIK in it.tags && it.status == TaskStatus.OPEN && (it.date ?: bugun) < bugun) it.copy(status = TaskStatus.ARCHIVED, updated = now()) else it })

    class Sonuc(val uygulama: String, val veri: RotaData, val ozet: String)

    fun coz(json: String, d: RotaData, okul: OkulVeri, bugun: Long = today()): Sonuc? {
        val r = JSONObject(json)
        return if (r.optString("kind") == "haftalik-planlayici-yedek") defter(r.getJSONObject("store"), d, okul, bugun) else if (r.optString("app") == "iz") iz(r, d) else null
    }

    private fun defter(s: JSONObject, d0: RotaData, okul: OkulVeri, bugun: Long): Sonuc {
        var d = d0; val kat = s.optJSONArray("categories").nesne().associate { it.optString("id") to it.optString("name") }; val an = now(); val say = LinkedHashMap<String, Int>()
        fun ekle(ad: String, n: Int) { if (n > 0) say[ad] = (say[ad] ?: 0) + n }
        s.optJSONArray("entries").nesne().filter { !it.optString("sourceId").startsWith("rota:") && it.optString("text").isNotBlank() }.forEach { e -> val g = Kopru.dayOf(e.optString("date")) ?: return@forEach
            d = d.copy(tasks = gorevEkle(d.tasks, kayit(e.getString("id"), g, e.getString("text"), null, e.optBoolean("isTask"), e.optBoolean("done"), kat[e.optString("categoryId")].orEmpty(), e.optLong("createdAt", an), e.optLong("updatedAt", an), bugun))); ekle("kayıt", 1) }
        s.optJSONArray("deadlines").nesne().forEach { e -> val g = Kopru.dayOf(e.optString("due")) ?: return@forEach
            d = d.copy(tasks = gorevEkle(d.tasks, teslim(e.getString("id"), e.optString("course"), e.optString("title"), e.optString("kind"), g, e.str("time"), e.optBoolean("done"), an, an))); ekle("teslim", 1) }
        val bl = s.optJSONArray("recurrences").nesne().flatMap { blok(it.optString("id"), it.optString("text"), it.optString("rule"), it.optString("startDate"), kat[it.optString("categoryId")].orEmpty()) }
        d = d.copy(program = d.program + bl.filter { b -> d.program.none { it.id == b.id } }); ekle("haftalık blok", bl.size)
        // aylık ve yıllık tekrarlar ile önemli günler: sıradaki tarihe görev
        fun sirada(t: LocalDate, ay: Boolean): LocalDate { var x = t; var i = 1L; while (x.toEpochDay() < bugun) { x = if (ay) t.plusMonths(i) else t.plusYears(i); i++ }; return x }
        s.optJSONArray("recurrences").nesne().filter { it.optString("rule") in listOf("monthly", "yearly") }.forEach { e -> val t = Kopru.dayOf(e.optString("startDate"))?.let(LocalDate::ofEpochDay) ?: return@forEach; val ay = e.optString("rule") == "monthly"; val (z, ad) = ayir(e.optString("text"))
            d = d.copy(tasks = gorevEkle(d.tasks, Task(id = "dt-${e.optString("id")}", title = ad, date = sirada(t, ay).toEpochDay(), time = z, repeat = if (ay) Repeat.MONTHLY else Repeat.NONE, source = "tekrar:${e.optString("id")}"))); ekle("tekrar", 1) }
        s.optJSONArray("important").nesne().forEach { e -> val t = Kopru.dayOf(e.optString("date"))?.let(LocalDate::ofEpochDay) ?: return@forEach; val g = if (e.optBoolean("yearly")) sirada(t, false) else t; if (g.toEpochDay() < bugun) return@forEach
            d = d.copy(tasks = gorevEkle(d.tasks, Task(id = "do-${e.optString("id")}", title = (e.optString("emoji") + " " + e.optString("title")).trim(), desc = e.optString("note"), date = g.toEpochDay(), tags = listOf(ETKINLIK), source = "onemli:${e.optString("id")}"))); ekle("önemli gün", 1) }
        val not = s.optJSONArray("notes").nesne().map { Note(id = "dn-${it.optString("id")}", title = it.optString("title").ifBlank { it.optString("body").lineSequence().first().take(60).ifBlank { "Not" } }, body = it.optString("body"), updated = it.optLong("updatedAt", an)) } +
            (s.optJSONObject("weekNotes")?.let { o -> o.keys().asSequence().filter { o.optString(it).isNotBlank() }.map { Note(id = "dw-$it", title = "Hafta notu, $it", body = o.optString(it)) }.toList() } ?: emptyList()) +
            (s.optJSONObject("reviews")?.let { o -> o.keys().asSequence().mapNotNull { k -> o.optJSONObject(k)?.let { v -> listOf(v.optString("good").let { if (it.isBlank()) "" else "İyi giden: $it" }, v.optString("change").let { if (it.isBlank()) "" else "Değişecek: $it" }).filter(String::isNotBlank).joinToString("\n").ifBlank { null }?.let { b -> Note(id = "dr-$k", title = "Hafta değerlendirmesi, $k", body = b) } } }.toList() } ?: emptyList())
        d = d.copy(notes = not.filter { n -> d.notes.none { it.id == n.id } } + d.notes); ekle("not", not.size)
        val al = s.optJSONArray("habits").nesne().mapIndexed { i, h -> Habit(id = "dh-${h.optString("id")}", name = h.optString("name"), color = d0.habits.size + i) }; val lg = s.optJSONObject("habitLog")
        val kl = al.flatMap { h -> lg?.optJSONArray(h.id.removePrefix("dh-")).yazi().mapNotNull(Kopru::dayOf).map { HabitLog(id = "dl-${h.id}-$it", habitId = h.id, day = it, mark = HabitMark.DONE) } }; d = alis(d, al, kl); ekle("alışkanlık", al.size)
        s.optJSONArray("grades").nesne().forEach { g -> val ders = okul.dersler.firstOrNull { x -> Fmt.fold(g.optString("name")).let { it.contains(Fmt.fold(x.ad)) || it.contains(Fmt.fold(x.kisa)) || Fmt.fold(x.ad).contains(it) } } ?: return@forEach; if (d.okul.notlar[ders.ad] != null) return@forEach
            val k = g.optJSONArray("items").nesne(); val p = { o: JSONObject -> if (o.isNull("score")) null else o.optDouble("score").toInt().coerceIn(0, 100) }; if (k.sumOf { it.optInt("weight") } != 100 || k.all { p(it) == null }) return@forEach
            val v = k.firstOrNull { "vize" in Fmt.fold(it.optString("name")) }; val f = k.firstOrNull { "final" in Fmt.fold(it.optString("name")) }
            d = d.copy(okul = d.okul.copy(notlar = d.okul.notlar + (ders.ad to DersNot(v?.let(p), v?.optInt("weight") ?: 0, k.filter { it !== v && it !== f }.map { Odev(ad = it.optString("name"), not = p(it), yuzde = it.optInt("weight")) }, f?.let(p))))); ekle("ders notu", 1) }
        d = d.copy(settings = d.settings.copy(aktarilan = d.settings.aktarilan + ("Açık Defter" to bugun)))
        return Sonuc("Açık Defter", d, say.entries.joinToString { "${it.value} ${it.key}" }.ifBlank { "dosya boş" })
    }

    private fun alis(d: RotaData, h: List<Habit>, l: List<HabitLog>) = d.copy(habits = d.habits + h.filter { x -> d.habits.none { it.id == x.id } }, habitLogs = d.habitLogs + l.filter { x -> d.habitLogs.none { it.id == x.id || (it.habitId == x.habitId && it.day == x.day) } })

    private fun iz(r: JSONObject, d0: RotaData): Sonuc {
        var d = d0; var medya = 0; val say = LinkedHashMap<String, Int>()
        val l = r.optJSONArray("entries").nesne().map { e -> medya += e.optJSONArray("media")?.length() ?: 0
            Gunluk(id = e.getString("id"), day = e.optLong("day"), time = e.optString("time"), title = e.optString("title"), body = e.optString("body"), mood = e.str("mood")?.ifBlank { null }, tags = e.optJSONArray("tags").yazi(), energy = e.optInt("energy"), sleep = e.optDouble("sleep", 0.0).takeIf { !it.isNaN() } ?: 0.0, created = e.optLong("created"), updated = e.optLong("updated"), gizli = e.optBoolean("hidden")) }
        val m = LinkedHashMap<String, Gunluk>(); d.gunluk.forEach { m[it.id] = it }; l.forEach { g -> val c = m[g.id]; if (c == null || g.updated > c.updated) m[g.id] = g else if (g.gizli) m[g.id] = c.copy(gizli = true) }
        d = d.copy(gunluk = m.values.toList()); if (l.isNotEmpty()) say["günlük yazısı"] = l.size
        val mk = r.optJSONArray("letters").nesne().map { x -> val gov = x.optString("body").ifBlank { x.optString("text") }; Note(id = "im-" + x.optString("id"), title = "Kendine mektup" + x.optString("title").let { if (it.isBlank()) "" else ": $it" }, body = gov) }.filter { it.body.isNotBlank() }
        d = d.copy(notes = mk.filter { n -> d.notes.none { it.id == n.id } } + d.notes); if (mk.isNotEmpty()) say["mektup"] = mk.size
        r.optJSONObject("habits")?.let { h -> val log = h.optJSONObject("log"); val kul = HashMap<String, MutableList<Pair<Long, Double>>>()
            log?.keys()?.forEach { g -> val gn = g.toLongOrNull() ?: return@forEach; log.optJSONObject(g)?.let { o -> o.keys().forEach { k -> if (o.optDouble(k, 0.0) > 0) kul.getOrPut(k) { mutableListOf() }.add(gn to o.optDouble(k)) } } }
            val def = h.optJSONArray("defs").nesne().filter { it.optString("key") in kul }; val al = def.mapIndexed { i, x -> Habit(id = "ih-" + x.optString("key"), name = x.optString("name"), target = x.optDouble("target", 1.0), unit = x.optString("unit"), color = d0.habits.size + i) }
            val kl = al.flatMap { a -> kul[a.id.removePrefix("ih-")].orEmpty().map { (g, v) -> HabitLog(id = "${a.id}-$g", habitId = a.id, day = g, mark = if (v >= a.target) HabitMark.DONE else HabitMark.PARTIAL, amount = v) } }; d = alis(d, al, kl); if (al.isNotEmpty()) say["alışkanlık"] = al.size }
        d = d.copy(settings = d.settings.copy(aktarilan = d.settings.aktarilan + ("İz" to today())))
        return Sonuc("İz", d, say.entries.joinToString { "${it.value} ${it.key}" }.ifBlank { "dosya boş" } + if (medya > 0) ". $medya fotoğraf ya da ses alınmadı, yedek dosyasını sakla" else "")
    }

    /** Dosyayı okur: JSON ya da içinde iz.json olan ZIP. Parolalı yedek açılmaz. */
    fun oku(ctx: Context, u: Uri): String = ctx.contentResolver.openInputStream(u)!!.buffered().use { s -> s.mark(8); val a = s.read(); val b = s.read(); s.reset()
        if (a == 'P'.code && b == 'K'.code) ZipInputStream(s).let { z -> var t: String? = null; while (t == null) { val e = z.nextEntry ?: break; if (e.name == "iz.json") t = z.readBytes().decodeToString() }; t ?: error("Bu ZIP bir İz yedeği değil") }
        else if (a == '{'.code) s.readBytes().decodeToString() else error("Bu dosya parolalı ya da yedek değil. Yedeği parolasız al.") }
}

// ============================ Köprü: Açık Defter'in yerini Rota alır ============================
/** Açık Defter'e (telefondan ya da Claude'dan) yazılan kayıtlar Rota'ya görev olarak iner; silinirse kalkar. */
object KopruDefter : Table {
    override val path = "defter/items"; override val pullOnly = true; override val optional = true
    override suspend fun local() = emptyList<JSONObject>()
    override suspend fun apply(rows: List<JSONObject>) { Store.update { d -> var l = d.tasks
        for (r in rows) { val id = r.getString("id"); if (r.isDeleted()) { l = l.filterNot { it.source == "defter:$id" && it.updated <= r.upd() }; continue }
            val g = Kopru.dayOf(r.str("date")) ?: continue; val k = r.str("category").orEmpty().let { if (Regex("[a-z0-9]{14,}").matches(it)) "" else it }
            l = Aktar.gorevEkle(l, Aktar.kayit(id, g, r.str("text").orEmpty(), r.str("time"), r.optInt("is_task") == 1, r.optInt("done") == 1, k, r.optLong("created").takeIf { it > 0 } ?: r.upd(), r.upd(), today())) }
        d.copy(tasks = l) }; Reminders.rescheduleAll(appCtx) }
}

/** Ödev ve proje teslimleri: iki yönlü. Görevlerle birlikte gitmez, sunucuda iki kez görünmesin. */
object KopruTeslim : Table {
    override val path = "defter/deadlines"; override val optional = true
    override suspend fun local(): List<JSONObject> = Store.data.tasks.filter { it.source.startsWith("teslim:") && it.date != null }.map { t ->
        JSONObject().put("id", t.source.removePrefix("teslim:")).put("created", t.created).put("updated", t.updated).put("course", t.category).put("title", t.title).put("kind", t.tags.firstOrNull { it in TURLER } ?: "ödev")
            .put("due", Kopru.dayStr(t.date!!)).put("time", t.time?.let { "%02d:%02d".format(it / 60, it % 60) } ?: JSONObject.NULL).put("done", if (t.status == TaskStatus.OPEN) 0 else 1).put("remind", JSONObject.NULL).put("source", "defter") }
    val TURLER = listOf("ödev", "proje", "rapor", "sınav", "quiz")
    override suspend fun apply(rows: List<JSONObject>) { Store.update { d -> var l = d.tasks
        for (r in rows) { val id = r.getString("id"); if (r.isDeleted()) { l = l.filterNot { it.source == "teslim:$id" && it.updated <= r.upd() }; continue }
            val g = Kopru.dayOf(r.str("due")) ?: continue
            l = Aktar.gorevEkle(l, Aktar.teslim(id, r.str("course").orEmpty(), r.str("title").orEmpty(), r.str("kind").orEmpty(), g, r.str("time"), r.optInt("done") == 1, r.optLong("created").takeIf { it > 0 } ?: r.upd(), r.upd())) }
        d.copy(tasks = l) }; Reminders.rescheduleAll(appCtx) }
}

/** Haftalık çalışma ve takım blokları. */
object KopruProgram : Table {
    override val path = "defter/recurrences"; override val pullOnly = true; override val optional = true
    override suspend fun local() = emptyList<JSONObject>()
    override suspend fun apply(rows: List<JSONObject>) = Store.update { d -> val b = rows.filter { !it.isDeleted() }.flatMap { r -> Aktar.blok(r.getString("id"), r.str("text").orEmpty(), r.str("rule").orEmpty(), r.str("start_date"), r.str("category").orEmpty(), r.str("time")) }
        d.copy(program = d.program + b.filter { x -> d.program.none { it.id == x.id } }) }
}

// ============================ Ekran süresi ============================
/** ms: uygulamalarda geçen toplam; ev: ana ekranda geçen süre (toplama girmez). */
data class EkranGun(val ms: Long, val acma: Int, val uygulama: List<Pair<String, Long>>, val ev: Long = 0)

object Ekran {
    /** tur: 1 sayfa öne geldi, 2/23 sayfa arkaya gitti, 16 ekran kapandı, 18 kilit açıldı, 26/27 telefon kapandı/açıldı */
    data class Olay(val t: Long, val tur: Int, val pkg: String = "", val sayfa: String = "")

    /**
     * Sıralı olaylardan süre. Uygulamanın en az bir sayfası öndeyken sayılır: yeni sayfa açıldıktan sonra
     * eski sayfanın kapanma olayı gelir, bu yüzden sayfalar tek tek izlenir (yoksa süre erken kesilir).
     */
    fun hesap(l: List<Olay>, bas: Long, bit: Long, evler: Set<String>): EkranGun {
        val s = HashMap<String, Long>(); val acik = HashMap<String, HashSet<String>>(); val t0 = HashMap<String, Long>(); var acma = 0
        fun kapat(p: String, t: Long) { acik.remove(p); val b = t0.remove(p) ?: return; val m = minOf(t, bit) - maxOf(b, bas); if (m > 0) s[p] = (s[p] ?: 0) + m }
        fun hepsi(t: Long) = acik.keys.toList().forEach { kapat(it, t) }
        for (o in l) when (o.tur) {
            1 -> { if (o.pkg !in acik) { acik[o.pkg] = HashSet(); t0[o.pkg] = o.t }; acik.getValue(o.pkg).add(o.sayfa) }
            2, 23 -> acik[o.pkg]?.let { it.remove(o.sayfa); if (it.isEmpty()) kapat(o.pkg, o.t) }
            16, 26, 27 -> hepsi(o.t)
            18 -> if (o.t in bas until bit) acma++
        }
        hepsi(bit)
        val u = s.filterKeys { it !in evler }
        return EkranGun(u.values.sum(), acma, u.toList().sortedByDescending { it.second }, s.filterKeys { it in evler }.values.sum())
    }

    @Suppress("DEPRECATION")
    fun izin(ctx: Context) = ctx.getSystemService(AppOpsManager::class.java).checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED

    fun gun(ctx: Context, g: LocalDate): EkranGun {
        val z = ZoneId.systemDefault(); val a = g.atStartOfDay(z).toInstant().toEpochMilli(); val b = minOf(g.plusDays(1).atStartOfDay(z).toInstant().toEpochMilli(), System.currentTimeMillis())
        val l = ArrayList<Olay>(); val e = UsageEvents.Event(); val q = ctx.getSystemService(UsageStatsManager::class.java).queryEvents(a - 6 * 3600_000L, b)
        while (q != null && q.hasNextEvent()) { q.getNextEvent(e); if (e.eventType in listOf(1, 2, 23, 16, 18, 26, 27)) l += Olay(e.timeStamp, e.eventType, e.packageName.orEmpty(), e.className.orEmpty()) }
        val ev = ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0).map { it.activityInfo.packageName }.toSet() + "com.android.systemui"
        return hesap(l, a, b, ev)
    }
    fun ad(ctx: Context, p: String): String = runCatching { ctx.packageManager.let { it.getApplicationLabel(it.getApplicationInfo(p, 0)).toString() } }.getOrDefault(p.substringAfterLast('.'))
}

/** Seyir'in günlük özetini Rota gönderir: süre, kilit açma ve ilk 5 uygulama. İzin yoksa hiçbir şey gitmez. */
object KopruEkran : Table {
    override val path = "seyir/days"; override val pushOnly = true; override val sendDeletes = false; override val optional = true
    override suspend fun local(): List<JSONObject> = withContext(Dispatchers.IO) { if (!Ekran.izin(appCtx)) emptyList() else (0L..1L).mapNotNull { k -> val g = LocalDate.now().minusDays(k); val e = Ekran.gun(appCtx, g); if (e.ms <= 0) return@mapNotNull null
        val u = if (k == 0L) System.currentTimeMillis() / 1_800_000 * 1_800_000 else g.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        JSONObject().put("id", g.toString()).put("day", g.toString()).put("created", u).put("updated", u).put("screen_min", e.ms / 60_000).put("unlocks", e.acma).put("focus_min", withContext(Dispatchers.Main) { Store.data.focus.filter { it.kind == "focus" && Fmt.dayOf(it.start) == g.toEpochDay() }.sumOf { it.minutes - it.phone } })
            .put("top_apps", JSONArray().apply { e.uygulama.take(5).forEach { (p, m) -> put(JSONObject().put("uygulama", Ekran.ad(appCtx, p)).put("dk", m / 60_000)) } }).put("source", "seyir") } }
    override suspend fun apply(rows: List<JSONObject>) {}
}

@Composable
fun EkranEkrani() {
    val ctx = LocalContext.current; var izin by remember { mutableStateOf(Ekran.izin(ctx)) }; var tur by remember { mutableIntStateOf(0) }; LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { izin = Ekran.izin(ctx); tur++ }; val bg = LocalDate.now(); var sec by remember { mutableStateOf(bg) }
    val hafta by produceState<Map<LocalDate, EkranGun>?>(null, izin, tur) { value = if (!izin) null else withContext(Dispatchers.IO) { (6L downTo 0L).associate { bg.minusDays(it).let { g -> g to Ekran.gun(ctx, g) } } } }
    Sayfa("Ekran süresi", if (izin) Fmt.longDay(sec.toEpochDay()) else "Telefonda geçen zaman") {
        if (!izin) { Kart(Tz.krem, Modifier.gir(), yatay = 20, dikey = 18) { Baslik("İzin gerekiyor", boy = 30, renk = Tz.zemin); Yazi("Açılan listede Rota'yı bul ve kullanım erişimini aç.", 17, Tz.zemin); GenisDugme("İzin ver", Modifier.fillMaxWidth().padding(top = 12.dp), Tz.zemin, Tz.krem) { runCatching { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } } }; return@Sayfa }
        val h = hafta ?: run { Yazi("Hesaplanıyor", 17, Tz.soluk); return@Sayfa }; val e = h[sec] ?: return@Sayfa
        Kart(Tz.krem, Modifier.gir(), yatay = 20, dikey = 18) { Baslik(Fmt.dur((e.ms / 60_000).toInt()), boy = 64, renk = Tz.zemin); Yazi("Kilidi ${e.acma} kez açtın", 17, Tz.zemin); if (e.ev >= 60_000) Yazi("Ana ekranda ${Fmt.dur((e.ev / 60_000).toInt())} daha var, toplama girmedi", 15, Tz.kremYazi) }
        val enb = h.values.maxOf { it.ms }.coerceAtLeast(1)
        Row(Modifier.padding(vertical = 18.dp).height(150.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) { h.forEach { (g, x) -> Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).combinedClickable { sec = g }, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height((110f * x.ms / enb).coerceAtLeast(6f).dp).clip(RoundedCornerShape(10.dp)).background(if (g == sec) Tz.turuncu else Tz.cizgi)); Yazi(Fmt.dow(g, true), 15, if (g == sec) Tz.krem else Tz.soluk, true, Modifier.padding(top = 6.dp), 1, TextAlign.Center) } } }
        e.uygulama.take(12).forEachIndexed { i, (p, m) -> Column(Modifier.padding(4.dp, 7.dp)) { Row { Yazi(remember(p) { Ekran.ad(ctx, p) }, 18, kalin = true, modifier = Modifier.weight(1f), satir = 1); Yazi(Fmt.dur((m / 60_000).toInt()), 17) }; Spacer(Modifier.height(6.dp)); Cubuk(m.toFloat() / e.uygulama[0].second, listOf(Tz.turuncu, Tz.gok, Tz.yesil, Tz.sari)[i % 4]) } }
        if (e.uygulama.isEmpty()) Yazi("Bu gün için kayıt yok", 17, Tz.soluk)
    }
}

// ============================ Haftalık plan ============================
private val GUNLER = listOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")
@Composable
fun ProgramEkrani() {
    val p = Store.data.program; var ekle by remember { mutableStateOf(false) }
    Sayfa("Haftalık plan", "Her hafta tekrarlayan çalışma ve takım saatleri", { YuvarlakDugme(Icons.Rounded.Add, "Blok ekle", Tz.turuncu, Tz.zemin) { ekle = true } }) {
        if (p.isEmpty()) Kart(Tz.krem) { Yazi("Henüz blok yok. Açık Defter'deki çalışma ve takım saatlerin Köprü açıkken kendiliğinden gelir.", 17, Tz.zemin) }
        (1..7).forEach { g -> val l = p.filter { it.gun == g }.sortedBy { it.bas }; if (l.isNotEmpty()) { Baslik(GUNLER[g - 1], Modifier.padding(4.dp, 12.dp, 4.dp, 6.dp), 27)
            l.forEach { b -> Row(Modifier.padding(bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Tz.kart).combinedClickable(onLongClickLabel = "Seç", onLongClick = { Nav.go(Route.Secim("program", b.id)) }) { Nav.go(Route.Secim("program", b.id)) }.padding(18.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Yazi(b.ad, 18, kalin = true, satir = 1); Yazi("${Fmt.time(b.bas)} – ${Fmt.time(b.bit)}", 15, Tz.soluk) }; Box(Modifier.size(14.dp).clip(RoundedCornerShape(7.dp)).background(if (b.calisma) Tz.gok else Tz.sari)) } } } }
    }
    if (ekle) { var ad by remember { mutableStateOf("") }; var g by remember { mutableIntStateOf(LocalDate.now().dayOfWeek.value) }; var bas by remember { mutableIntStateOf(18 * 60) }; var bit by remember { mutableIntStateOf(19 * 60) }; var sr by remember { mutableIntStateOf(0) }
        Alttan({ ekle = false }) { Baslik("Yeni blok", boy = 30); Spacer(Modifier.height(10.dp)); Field(ad, { ad = it }, "Adı, örnek: Isı Transferi")
            Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) { GUNLER.forEachIndexed { i, x -> Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp)).background(if (g == i + 1) Tz.turuncu else Tz.cizgi).combinedClickable { g = i + 1 }, contentAlignment = Alignment.Center) { Yazi(listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")[i], 15, if (g == i + 1) Tz.zemin else Tz.krem, true, satir = 1) } } }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { GenisDugme("Başla ${Fmt.time(bas)}", Modifier.weight(1f), Tz.cizgi, Tz.krem, 48) { sr = 1 }; GenisDugme("Bitir ${Fmt.time(bit)}", Modifier.weight(1f), Tz.cizgi, Tz.krem, 48) { sr = 2 } }
            GenisDugme("Kaydet", Modifier.fillMaxWidth().padding(top = 14.dp), acik = ad.isNotBlank() && bit > bas) { Store.update { it.copy(program = it.program + Blok(gun = g, bas = bas, bit = bit, ad = ad.trim(), calisma = true)) }; ekle = false } }
        if (sr > 0) TimePick(if (sr == 1) bas else bit, { sr = 0 }) { if (sr == 1) { bas = it; if (bit <= it) bit = (it + 60).coerceAtMost(1439) } else bit = it; sr = 0 } }
}

// ============================ Eski uygulamadan taşı ============================
@Composable
fun AktarEkrani() {
    val ctx = LocalContext.current; val sc = rememberCoroutineScope(); val d = Store.data; var son by remember { mutableStateOf<String?>(null) }; var mesgul by remember { mutableStateOf(false) }
    val sec = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) sc.launch { mesgul = true
        val r = withContext(Dispatchers.IO) { runCatching { Aktar.oku(ctx, u) } }.mapCatching { j -> Aktar.coz(j, Store.data, Okul.veri) ?: error("Bu dosya Açık Defter ya da İz yedeği değil") }
        r.onSuccess { s -> Store.update { s.veri }; Reminders.rescheduleAll(ctx); Widgets.refreshAll(ctx); Kopru.poke(ctx, 500); son = "${s.uygulama}: ${s.ozet}" }.onFailure { son = it.message ?: "Dosya okunamadı" }; mesgul = false } }
    val kopru = Kopru.enabled && Kopru.hasToken; val dn = d.tasks.count { it.source.startsWith("defter:") || it.source.startsWith("teslim:") }
    @Composable fun kart(ad: String, i: Int, bitti: Boolean, durum: String, adim: List<String>) = Kart(if (bitti) Tz.kart else Tz.krem, Modifier.padding(bottom = 12.dp).gir(i), yatay = 20, dikey = 16) { val c = if (bitti) Tz.krem else Tz.zemin
        Row(verticalAlignment = Alignment.CenterVertically) { Baslik(ad, Modifier.weight(1f), 28, c); if (bitti) Icon(Icons.Rounded.CheckCircle, null, tint = Tz.yesil) }; Yazi(durum, 16, if (bitti) Tz.yesil else Tz.kiremit, true); if (!bitti) adim.forEachIndexed { n, x -> Yazi("${n + 1}. $x", 16, c, modifier = Modifier.padding(top = 4.dp)) } }
    Sayfa("Eskiden taşı", "Yeşil olanı telefondan silebilirsin") {
        kart("İz", 0, "İz" in d.settings.aktarilan, if ("İz" in d.settings.aktarilan) "Taşındı, silebilirsin" else "Henüz silme", listOf("İz'i aç, Ayarlar'dan Tam yedek al (ZIP)", "Parola sorarsa şifresiz olanı seç", "Aşağıdan o dosyayı seç"))
        kart("Açık Defter", 1, "Açık Defter" in d.settings.aktarilan, if ("Açık Defter" in d.settings.aktarilan) "Taşındı, silebilirsin" else if (kopru && dn > 0) "Köprü'den $dn kayıt geldi, kalanı dosyada" else "Henüz silme", listOf("Açık Defter'i aç, Ayarlar'da Yedekleme ve dışa aktarma", "Yedek dosyası oluştur'a bas, telefona kaydet", "Aşağıdan o dosyayı seç"))
        val iz = remember(son) { Ekran.izin(ctx) }; kart("Seyir", 2, iz, if (iz) "Ekran süresi Rota'da, silebilirsin" else "Önce Rota'ya izin ver", listOf("Ekran süresi sayfasını aç ve izni ver")); 
        if (!iz) GenisDugme("Ekran süresini aç", Modifier.fillMaxWidth().padding(bottom = 12.dp), Tz.kart, Tz.krem, 48) { Nav.go(Route.EkranSuresi) }
        Yazi("Seyir'in uygulama sınırları ve engelleme özelliği Rota'da yok. Kullanıyorsan Seyir kalsın.", 15, Tz.soluk, modifier = Modifier.padding(4.dp))
        son?.let { Kart(Tz.nav, Modifier.padding(vertical = 8.dp)) { Yazi(it, 17, kalin = true) } }
        GenisDugme(if (mesgul) "Alınıyor" else "Yedek dosyası seç", Modifier.fillMaxWidth().padding(top = 8.dp), acik = !mesgul) { Lock.suppress = true; sec.launch(arrayOf("*/*")) }
    }
}
