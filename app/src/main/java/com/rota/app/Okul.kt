package com.rota.app

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.ceil

// ============================ Okul verisi (veri/okul.json) ============================
@Serializable data class Ders(val ad: String, val kisa: String = ad, val saat: Int = 3, val alttan: Boolean = false)
/** gun: 1 = Pazartesi … 7 = Pazar; bas/bit: dakika */
@Serializable data class DersSaati(val gun: Int, val bas: Int, val bit: Int, val ders: String)
@Serializable data class Sinav(val ders: String, val final: String, val salon: String = "", val but: String = "", val butSalon: String = "")
/** Ayın günleri sırayla; bir öğünün yemekleri "|" ile ayrılır, "/" ile başlayan seçenektir. */
@Serializable data class AyMenu(val k: List<String> = emptyList(), val o: List<String> = emptyList(), val a: List<String> = emptyList())

@Serializable
data class OkulVeri(
    val surum: Int = 0,
    val dersler: List<Ders> = emptyList(),
    val program: List<DersSaati> = emptyList(),
    /** derslerin son günü (yyyy-aa-gg, dahil) */
    val dersSonu: String = "",
    val tatil: List<String> = emptyList(),
    val sinavlar: List<Sinav> = emptyList(),
    val yemek: Map<String, AyMenu> = emptyMap(),
    val bagil: BagilKural = BagilKural(),
)

/** Kullanıcının kendi girdikleri; Rota yedeğine dahildir. */
@Serializable data class Odev(val id: String = newId(), val ad: String = "Ödev", val not: Int? = null, val yuzde: Int = 10)

/** Bir dersin notları. Final yüzdesi saklanmaz: vize ve ödevlerden artandır, toplam hep 100 olur. */
@Serializable
data class DersNot(val vize: Int? = null, val vizeYuzde: Int = 40, val odev: List<Odev> = emptyList(), val fin: Int? = null,
    /** bağıl sistem: sınıfın ham not ortalaması ve standart sapması; cansiz: bu derste çan uygulanmıyor */
    val ort: Double? = null, val ss: Double? = null, val cansiz: Boolean = false) {
    val finYuzde: Int get() = 100 - vizeYuzde - odev.sumOf { it.yuzde }
    /** Finalden önce toplanan puan (yüzde ile çarpılmış); girilmeyen ödev 0 sayılır. */
    val onPuan: Int get() = (vize ?: 0) * vizeYuzde + odev.sumOf { (it.not ?: 0) * it.yuzde }
    /** Vize yüzdesi değişince fark finalden karşılanır. */
    fun vizeYuzdesi(y: Int) = copy(vizeYuzde = y.coerceIn(0, 100 - odev.sumOf { it.yuzde }))
    /** Final yüzdesi değişince fark vizeden karşılanır. */
    fun finYuzdesi(y: Int) = vizeYuzdesi(100 - odev.sumOf { it.yuzde } - y.coerceIn(0, 100))
    /** Ödevin payı önce vizeden, yetmezse finalden gelir; final yüzdesi olabildiğince korunur. */
    fun odevYaz(o: Odev): DersNot { val f = finYuzde; val dig = odev.filter { it.id != o.id }.sumOf { it.yuzde }; val y = o.yuzde.coerceIn(0, 100 - dig); val n = o.copy(yuzde = y)
        val l = if (odev.any { it.id == o.id }) odev.map { if (it.id == o.id) n else it } else odev + n
        return copy(odev = l, vizeYuzde = (100 - f - dig - y).coerceAtLeast(0)) }
    fun odevSil(id: String): DersNot { val y = odev.firstOrNull { it.id == id }?.yuzde ?: 0; return copy(odev = odev.filter { it.id != id }, vizeYuzde = vizeYuzde + y) }
}

@Serializable
data class OkulKayit(
    /** ders → vize, ödev ve final notları ile yüzdeleri; yoksa eski genel ayardan doldurulur */
    val notlar: Map<String, DersNot> = emptyMap(),
    val vize: Map<String, Int> = emptyMap(),
    /** ders → gidilmeyen ders saati */
    val yok: Map<String, Int> = emptyMap(),
    /** ders → devamsızlık hakkı (saat); yoksa hesaplanır */
    val hak: Map<String, Int> = emptyMap(),
    val vizeYuzde: Int = 40,
    val gecme: Int = 60,
    /** finalden (ya da bütünlemeden) alınması gereken en düşük not */
    val baraj: Int = 60,
    /** 1: Dicle Üniversitesi yönetmeliğine geçildi (geçme 60, final barajı 60) */
    val kural: Int = 0,
    /** "gün~başlangıç" → derse girdi mi */
    val yoklama: Map<String, Boolean> = emptyMap(),
    /** bağıl değerlendirme (çan) açık mı; kapalıyken yukarıdaki geçme notu ve baraj geçerlidir */
    val bagil: Boolean = true,
    /** C2 (CC) için gereken T puanı; elle girilirse listedekinin yerine geçer */
    val gecmeT: Int? = null,
    /** finali geçilen dersler (bütünlemesi gösterilmez) */
    val gecti: List<String> = emptyList(),
)

data class SinavAn(val ders: String, val at: LocalDateTime, val salon: String, val but: Boolean)
data class DersAn(val ders: String, val gun: LocalDate, val bas: Int, val bit: Int) {
    val basla: LocalDateTime get() = gun.atStartOfDay().plusMinutes(bas.toLong())
    val bitir: LocalDateTime get() = gun.atStartOfDay().plusMinutes(bit.toLong())
}

/** Yan etkisiz hesaplar: birim testleri doğrudan bunları çağırır. */
object OkulHesap {
    /** Geçmek için finalden gereken en düşük not; 100'ü aşarsa geçmek mümkün değildir. */
    fun gereken(vize: Int, vizeYuzde: Int = 40, gecme: Int = 50): Int {
        val f = 100 - vizeYuzde
        if (f <= 0) return 0
        return ceil((gecme * 100 - vize * vizeYuzde) / f.toDouble()).toInt().coerceAtLeast(0)
    }

    fun not(k: OkulKayit, ders: String): DersNot = k.notlar[ders] ?: DersNot(vize = k.vize[ders], vizeYuzde = k.vizeYuzde)
    /** Ödevler dahil, finalden gereken en düşük not. Finalin payı yoksa null. */
    fun gereken(n: DersNot, gecme: Int, baraj: Int = 0): Int? = if (n.finYuzde <= 0) null else ceil((gecme * 100 - n.onPuan) / n.finYuzde.toDouble()).toInt().coerceAtLeast(baraj)
    fun gecti(n: DersNot, gecme: Int, baraj: Int): Boolean = toplam(n).let { it != null && it >= gecme * 100 } && (n.finYuzde <= 0 || (n.fin ?: 0) >= baraj)
    /** Eski örnek değer (50) kullanıcı değiştirmediyse yönetmelikteki 60 olur. */
    fun kuralGecir(k: OkulKayit): OkulKayit = if (k.kural >= 1) k else k.copy(gecme = if (k.gecme == 50) 60 else k.gecme, baraj = 60, kural = 1)
    /** Dönem ortalaması × 100; final girilmediyse null. */
    fun toplam(n: DersNot): Int? = if (n.fin == null && n.finYuzde > 0) null else n.onPuan + (n.fin ?: 0) * n.finYuzde
    /** Aşağı yuvarlanır ki 49,96 "50" görünmesin. */
    fun ortalamaYazi(t: Int): String = "${t / 100}" + (t % 100 / 10).let { if (it == 0) "" else ",$it" }

    /** Yönetmelik: yarıyıl 15 hafta, derslerin en az %70'ine katılmak gerekir; kalan %30 haktır (saat). */
    fun hak(haftalikSaat: Int) = haftalikSaat * 15 * 30 / 100

    fun dersler(v: OkulVeri, gun: LocalDate): List<DersAn> {
        val s = gun.toString()
        if (s in v.tatil || (v.dersSonu.isNotBlank() && s > v.dersSonu)) return emptyList()
        return v.program.filter { it.gun == gun.dayOfWeek.value }.sortedBy { it.bas }.map { DersAn(it.ders, gun, it.bas, it.bit) }
    }

    /** Süren ya da sıradaki ders (en çok 14 gün ileri bakar). */
    fun siradaki(v: OkulVeri, simdi: LocalDateTime): DersAn? =
        (0L..14L).asSequence().flatMap { dersler(v, simdi.toLocalDate().plusDays(it)).asSequence() }.firstOrNull { it.bitir > simdi }

    fun sinavlar(v: OkulVeri, simdi: LocalDateTime, gecti: List<String> = emptyList()): List<SinavAn> {
        fun an(s: String) = runCatching { LocalDateTime.parse(s) }.getOrNull()
        val f = v.sinavlar.mapNotNull { x -> an(x.final)?.let { SinavAn(x.ders, it, x.salon, false) } }
        val b = v.sinavlar.filter { it.ders !in gecti }.mapNotNull { x -> an(x.but)?.let { SinavAn(x.ders, it, x.butSalon, true) } }
        return (f + b).filter { it.at > simdi }.sortedBy { it.at }
    }

    fun gunKaldi(at: LocalDateTime, simdi: LocalDateTime): Long = at.toLocalDate().toEpochDay() - simdi.toLocalDate().toEpochDay()

    /** ogun: 0 kahvaltı, 1 öğle, 2 akşam. */
    fun yemek(v: OkulVeri, gun: LocalDate, ogun: Int): List<String> {
        val m = v.yemek["%04d-%02d".format(gun.year, gun.monthValue)] ?: return emptyList()
        return listOf(m.k, m.o, m.a)[ogun].getOrNull(gun.dayOfMonth - 1).orEmpty().split('|').filter { it.isNotBlank() }
    }

    /** Şu an sürecek ya da sıradaki öğün: gün ve öğün (0 kahvaltı 10.00, 1 öğle 14.00, 2 akşam 22.00'ye kadar). Yedi gün içinde liste yoksa null. */
    fun siradakiOgun(v: OkulVeri, simdi: LocalDateTime): Pair<LocalDate, Int>? =
        (0L..7L).asSequence().flatMap { g -> (0..2).asSequence().map { simdi.toLocalDate().plusDays(g) to it } }
            .firstOrNull { (g, i) -> ogunBiter(g, i) > simdi && yemek(v, g, i).isNotEmpty() }
    fun ogunBiter(g: LocalDate, i: Int): LocalDateTime = g.atTime(listOf(10, 14, 22)[i], 0)

    /** Elimizdeki son menü gününe kaç gün kaldı; menü yoksa -1. */
    fun menuBiter(v: OkulVeri, gun: LocalDate): Long {
        var d = gun; var n = -1L
        while (n < 40 && (0..2).any { yemek(v, d, it).isNotEmpty() }) { n++; d = d.plusDays(1) }
        return n
    }

    fun sabah(gun: LocalDate, v: OkulVeri, hava: HavaVeri?, isler: List<String>, gecti: List<String> = emptyList()): Pair<String, String> {
        val d = dersler(v, gun)
        val baslik = d.firstOrNull()?.let { "Günaydın, ilk ders ${Fmt.time(it.bas)}" } ?: "Günaydın, bugün ders yok"
        val satir = mutableListOf<String>()
        if (d.isNotEmpty()) satir += "📚 " + d.joinToString(", ") { "${Fmt.time(it.bas)} ${v.kisa(it.ders)}" }
        hava?.gun(gun)?.let { h -> satir += "${Hava.simge(h.kod)} ${h.enCok}° / ${h.enAz}°, " + if (h.yagis >= 40) "yağış %${h.yagis}, şemsiyeni al" else "yağış %${h.yagis}" }
        listOf("Kahvaltı", "Öğle", "Akşam").forEachIndexed { i, ad -> ana(yemek(v, gun, i)).takeIf { it.isNotBlank() }?.let { satir += "🍽 $ad: $it" } }
        if (isler.isNotEmpty()) satir += "✅ " + isler.take(3).joinToString(", ")
        sinavlar(v, gun.atStartOfDay(), gecti).firstOrNull()?.let { s ->
            val k = gunKaldi(s.at, gun.atStartOfDay()); val tur = if (s.but) "bütünlemesi" else "finali"
            satir += "🎯 ${v.kisa(s.ders)} $tur " + if (k == 0L) "bugün ${Fmt.time(s.at.hour * 60 + s.at.minute)}, salon ${s.salon}" else "$k gün sonra"
        }
        return baslik to satir.joinToString("\n")
    }

    /** Çorba ve seçenekleri atlayıp öğünün akılda kalan iki yemeği. */
    fun ana(l: List<String>): String = l.filter { !it.startsWith("/") }.let { x -> x.filter { !it.contains("çorba", true) }.ifEmpty { x } }.take(2).joinToString(", ")
}

fun OkulVeri.kisa(ders: String) = dersler.firstOrNull { it.ad == ders }?.kisa ?: ders

/** Paketteki liste ile başlar; depodaki veri/okul.json daha yeniyse onu alır (menü ve sınavlar için APK gerekmez). */
object Okul {
    private const val URL_VERI = "https://raw.githubusercontent.com/hamzasvr3030-dotcom/rota/main/veri/okul.json"
    var veri by mutableStateOf(OkulVeri()); private set
    private var hazir = false

    fun oku(s: String): OkulVeri = RJson.decodeFromString(OkulVeri.serializer(), s)

    @Synchronized fun init(ctx: Context) {
        if (hazir) return
        val paket = runCatching { oku(ctx.assets.open("okul.json").bufferedReader().readText()) }.getOrDefault(OkulVeri())
        val inen = runCatching { oku(File(ctx.filesDir, "okul.json").readText()) }.getOrNull()
        veri = if (inen != null && inen.surum >= paket.surum) inen else paket
        hazir = true
    }

    /** Arka plan iş parçacığında çağrılır. */
    fun yenile(ctx: Context, zorla: Boolean = false): Boolean {
        val p = ctx.getSharedPreferences("okul", Context.MODE_PRIVATE)
        if (!zorla && System.currentTimeMillis() - p.getLong("son", 0) < 6 * 3600_000L) return false
        val s = indir(URL_VERI) ?: return false
        val y = runCatching { oku(s) }.getOrNull() ?: return false
        p.edit().putLong("son", System.currentTimeMillis()).apply()
        if (y.surum <= veri.surum) return true
        val f = File(ctx.filesDir, "okul.json"); val t = File(ctx.filesDir, "okul.json.tmp")
        return runCatching { t.writeText(s); if (!t.renameTo(f)) { f.delete(); t.renameTo(f) }; veri = y; true }.getOrDefault(false)
    }

    internal fun indir(u: String): String? = runCatching {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 10000
        try { if (c.responseCode == 200) c.inputStream.bufferedReader().readText() else null } finally { c.disconnect() }
    }.getOrNull()

    fun bagil(ders: String): BagilDurum = Store.data.okul.let { Bagil.durum(OkulHesap.not(it, ders), veri.bagil, it.gecmeT ?: veri.bagil.gecmeT) }

    fun hak(ders: String): Int = Store.data.okul.hak[ders] ?: OkulHesap.hak(veri.dersler.firstOrNull { it.ad == ders }?.saat ?: 3)

    fun kaydet(b: (OkulKayit) -> OkulKayit) = Store.update { it.copy(okul = b(it.okul)) }

    fun yokEkle(ders: String, n: Int) = kaydet { k -> k.copy(yok = k.yok + (ders to ((k.yok[ders] ?: 0) + n).coerceAtLeast(0))) }
}

// ============================ Hava (Open-Meteo, anahtarsız) ============================
data class HavaGun(val gun: LocalDate, val enAz: Int, val enCok: Int, val yagis: Int, val kod: Int)
data class HavaVeri(val simdi: Int, val kod: Int, val gunler: List<HavaGun>, val at: Long) { fun gun(d: LocalDate) = gunler.firstOrNull { it.gun == d } }

object Hava {
    private const val U = "https://api.open-meteo.com/v1/forecast?latitude=37.91&longitude=40.24&current=temperature_2m,weather_code" +
        "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code&timezone=Europe%2FIstanbul&forecast_days=6"
    var veri by mutableStateOf<HavaVeri?>(null); private set

    fun coz(s: String, at: Long): HavaVeri? = runCatching {
        val o = JSONObject(s); val c = o.getJSONObject("current"); val d = o.getJSONObject("daily"); val t = d.getJSONArray("time")
        fun i(k: String, n: Int) = d.getJSONArray(k).let { if (it.isNull(n)) 0 else Math.round(it.getDouble(n)).toInt() }
        HavaVeri(Math.round(c.getDouble("temperature_2m")).toInt(), c.getInt("weather_code"),
            (0 until t.length()).map { n -> HavaGun(LocalDate.parse(t.getString(n)), i("temperature_2m_min", n), i("temperature_2m_max", n), i("precipitation_probability_max", n), i("weather_code", n)) }, at)
    }.getOrNull()

    fun init(ctx: Context) {
        if (veri != null) return
        val p = ctx.getSharedPreferences("hava", Context.MODE_PRIVATE)
        veri = p.getString("json", null)?.let { coz(it, p.getLong("at", 0)) }
    }

    fun yenile(ctx: Context, enEski: Long = 3 * 3600_000L): Boolean {
        init(ctx)
        val n = System.currentTimeMillis()
        if (n - (veri?.at ?: 0) < enEski) return true
        val s = Okul.indir(U) ?: return false
        val v = coz(s, n) ?: return false
        ctx.getSharedPreferences("hava", Context.MODE_PRIVATE).edit().putString("json", s).putLong("at", n).apply()
        veri = v
        return true
    }

    fun simge(k: Int) = when (k) { 0, 1 -> "☀️"; 2 -> "⛅"; 3 -> "☁️"; 45, 48 -> "🌫"; in 51..67, in 80..82 -> "🌧"; in 71..77, 85, 86 -> "❄️"; in 95..99 -> "⛈"; else -> "☁️" }
    fun ad(k: Int) = when (k) { 0, 1 -> "Açık"; 2 -> "Parçalı bulutlu"; 3 -> "Bulutlu"; 45, 48 -> "Sisli"; in 51..57 -> "Çiseleme"; in 61..67, in 80..82 -> "Yağmurlu"; in 71..77, 85, 86 -> "Karlı"; in 95..99 -> "Fırtına"; else -> "Bulutlu" }
}

// ============================ Sabah kartı ============================
object SabahKarti {
    const val ID = 7201

    /** Arka plan iş parçacığında: veriyi tazeler, sonra bildirimi gösterir. Ağ yoksa eldekiyle çıkar. */
    fun goster(ctx: Context) {
        Okul.init(ctx); Okul.yenile(ctx); Hava.yenile(ctx, 3600_000L)
        val t = today()
        val isler = Store.data.tasks.filter { it.status == TaskStatus.OPEN && it.date == t }.sortedBy { it.time ?: 1440 }.map { it.title }
        val (b, m) = OkulHesap.sabah(LocalDate.now(), Okul.veri, Hava.veri, isler, Store.data.okul.gecti)
        Reminders.channels(ctx)
        Reminders.notify(ctx, ID, Reminders.CH_TASK, b, m, Intent().putExtra("go", "okul"))
    }
}

fun LocalDateTime.ms(): Long = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
