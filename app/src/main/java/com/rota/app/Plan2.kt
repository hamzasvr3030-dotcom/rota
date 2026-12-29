package com.rota.app

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.ceil
import kotlin.math.roundToInt

// ============================ Final çalışma planı ============================
/** Tek çalışma dilimi. gun = epochDay, bas = gün içindeki dakika. */
@Serializable data class Dilim(val id: String = newId(), val gun: Long, val bas: Int, val dk: Int = 50, val ders: String, val konu: String, val bitti: Boolean = false)
@Serializable data class Konu(val ad: String, val bitti: Boolean = false)
/** gunluk: günde en çok kaç dakika; uretim: planın son kurulduğu gün. */
@Serializable data class Calisma(val acik: Boolean = false, val gunluk: Int = 200, val dilimler: List<Dilim> = emptyList(), val konular: Map<String, List<Konu>> = emptyMap(), val haric: List<String> = emptyList(), val uretim: Long = 0)

object CalismaPlani {
    const val DK = 50
    private val yemekler = listOf(Slot(12 * 60, 13 * 60), Slot(18 * 60, 19 * 60))

    /** Dersin zorluğu: finalden gereken not yükseldikçe pay artar. Not girilmediyse orta sayılır. */
    fun agirlik(n: DersNot, b: BagilDurum?, k: OkulKayit): Double {
        val g = if (n.vize == null) 60 else if (k.bagil) (b?.can ?: b?.kesin ?: 60) else (OkulHesap.gereken(n, k.gecme, k.baraj) ?: 60)
        return (g.coerceIn(30, 110) / 60.0)
    }

    /** Bir günün dolu saatleri: dersler, sınavlar, saatli işler, program ve öğünler. */
    fun dolu(d: RotaData, v: OkulVeri, gun: LocalDate): List<Slot> {
        val g = gun.toEpochDay()
        return OkulHesap.dersler(v, gun).map { Slot(it.bas, it.bit) } + yemekler +
            sinavlar(v, d.okul).filter { it.at.toLocalDate() == gun }.map { val b = it.at.hour * 60 + it.at.minute; Slot(b - 60, b + 120) } +
            d.blocks.filter { it.day == g }.map { Slot(it.start, it.end) } +
            d.tasks.filter { it.status == TaskStatus.OPEN && it.date == g && it.time != null }.map { Slot(it.time!!, it.time + Planner.dur(it)) } +
            d.program.filter { it.gun == gun.dayOfWeek.value && !it.calisma }.map { Slot(it.bas, it.bit) }
    }
    private fun sinavlar(v: OkulVeri, k: OkulKayit): List<SinavAn> = v.sinavlar.mapNotNull { s -> runCatching { SinavAn(s.ders, LocalDateTime.parse(s.final), s.salon, false) }.getOrNull() } +
        v.sinavlar.filter { it.ders !in k.gecti && it.but.isNotBlank() }.mapNotNull { s -> runCatching { SinavAn(s.ders, LocalDateTime.parse(s.but), s.butSalon, true) }.getOrNull() }

    /** Planı şu andan yeniden kurar. Biten dilimler durur, kaçanlar kalan günlere dağılır. */
    fun kur(d: RotaData, v: OkulVeri, simdi: LocalDateTime): Calisma {
        val c = d.calisma; val biten = c.dilimler.filter { it.bitti }
        // finaller sürerken bütünlemeye çalışma verilmez
        val sinav = v.sinavlar.mapNotNull { s -> runCatching { s.ders to LocalDateTime.parse(s.final) }.getOrNull() }.filter { it.second > simdi && it.first !in c.haric }.sortedBy { it.second }
            .ifEmpty { v.sinavlar.filter { it.ders !in d.okul.gecti && it.but.isNotBlank() }.mapNotNull { s -> runCatching { s.ders to LocalDateTime.parse(s.but) }.getOrNull() }.filter { it.second > simdi && it.first !in c.haric }.sortedBy { it.second } }
        if (sinav.isEmpty()) return c.copy(dilimler = biten, uretim = simdi.toLocalDate().toEpochDay())
        val ag = sinav.associate { (a, _) -> val n = OkulHesap.not(d.okul, a); a to agirlik(n, Bagil.durum(n, v.bagil, d.okul.gecmeT ?: v.bagil.gecmeT), d.okul) }
        val yapilan = biten.groupingBy { it.ders }.eachCount(); val verilen = HashMap<String, Int>()
        val yeni = ArrayList<Dilim>(); var gun = simdi.toLocalDate(); val son = sinav.last().second.toLocalDate()
        while (gun <= son) {
            val g = gun.toEpochDay(); val basla = if (gun == simdi.toLocalDate()) maxOf(d.settings.dayStart + 60, ((simdi.hour * 60 + simdi.minute + 14) / 15) * 15) else d.settings.dayStart + 60
            var kota = c.gunluk / DK - biten.count { it.gun == g }; var once: String? = null; var ust = 0
            val dolu = dolu(d, v, gun) + biten.filter { it.gun == g }.map { Slot(it.bas, it.bas + it.dk) }
            for (b in Planner.gaps(dolu, basla, d.settings.dayEnd)) { var x = b.start
                while (x + DK <= b.end && kota > 0) {
                    val an = gun.atStartOfDay().plusMinutes((x + DK).toLong())
                    val ders = sinav.filter { it.second > an }.maxByOrNull { (a, z) ->
                        val kalan = java.time.Duration.between(gun.atStartOfDay(), z).toHours() / 24.0
                        val pay = ag.getValue(a) / (1.0 + (yapilan[a] ?: 0) + (verilen[a] ?: 0)) * (1 + 9 / (kalan + 1)); if (a == once && ust >= 2 && kalan > 2) pay * .35 else pay }?.first ?: break
                    ust = if (ders == once) ust + 1 else 1; once = ders
                    verilen[ders] = (verilen[ders] ?: 0) + 1; yeni += Dilim(gun = g, bas = x, ders = ders, konu = ""); kota--; x += DK + 10
                } }
            gun = gun.plusDays(1)
        }
        // konular sırayla; son çeyrek tekrar ve soru
        val adli = yeni.groupBy { it.ders }.flatMap { (a, l) -> val k = c.konular[a].orEmpty().filter { !it.bitti }.map { it.ad }; val tekrar = if (l.size >= 3) ceil(l.size * .25).toInt() else 0; val ilk = l.size - tekrar
            l.sortedWith(compareBy({ it.gun }, { it.bas })).mapIndexed { i, x -> x.copy(konu = when { i >= ilk -> if (i == l.size - 1) "Son tekrar" else "Çıkmış sorular"; k.isEmpty() -> if (i < (ilk + 1) / 2) "Konu çalışması" else "Soru çözümü"
                k.size >= ilk -> { val a1 = i * k.size / ilk; val b1 = ((i + 1) * k.size / ilk).coerceAtLeast(a1 + 1); k.subList(a1, b1).joinToString(", ") }; else -> k[i * k.size / ilk] }) } }
        return c.copy(dilimler = (biten + adli).sortedWith(compareBy({ it.gun }, { it.bas })), uretim = simdi.toLocalDate().toEpochDay())
    }

    fun yenile() { val s = LocalDateTime.now(); Store.update { it.copy(calisma = kur(it, Okul.veri, s)) } }
    /** Gün değiştiyse kaçan dilimleri yayar. */
    fun kontrol() { val c = Store.data.calisma; if (c.acik && c.uretim != today()) yenile() }
    fun bitir(id: String, evet: Boolean) = Store.update { d -> d.copy(calisma = d.calisma.copy(dilimler = d.calisma.dilimler.map { if (it.id == id) it.copy(bitti = evet) else it })) }
    fun siradaki(c: Calisma, n: LocalDateTime): Dilim? = if (!c.acik) null else c.dilimler.filter { !it.bitti && an(it) > n }.minByOrNull { an(it) }
    fun an(x: Dilim): LocalDateTime = LocalDate.ofEpochDay(x.gun).atStartOfDay().plusMinutes(x.bas.toLong())
}

// ============================ Dönem ortalaması ============================
/** kredi: dersin ağırlığı; tahmin: dönem notu tahmini (0–100). onceki*: önceki dönemlerin toplamı. */
@Serializable data class OrtKayit(val kredi: Map<String, Int> = emptyMap(), val tahmin: Map<String, Int> = emptyMap(), val hedef: Double = 2.5, val oncekiKredi: Int = 0, val oncekiOrt: Double = 0.0)

object Ortalama {
    /** Mutlak harf ve katsayısı. 60 altı geçmez, ortalamaya 0 girer. */
    val tablo = listOf(Triple(90, "AA", 4.0), Triple(85, "BA", 3.5), Triple(75, "BB", 3.0), Triple(70, "CB", 2.5), Triple(60, "CC", 2.0), Triple(0, "Kaldı", 0.0))
    fun harf(not: Int) = tablo.first { not >= it.first }
    fun kredi(k: OrtKayit, d: Ders) = k.kredi[d.ad] ?: d.saat
    /** Dönem notu: final girildiyse gerçek, değilse tahmin; ikisi de yoksa null. */
    fun not(k: OkulKayit, o: OrtKayit, d: Ders): Int? { val n = OkulHesap.not(k, d.ad); return OkulHesap.toplam(n)?.let { if (n.finYuzde > 0 && (n.fin ?: 0) < 35) 0 else (it / 100.0).roundToInt() } ?: o.tahmin[d.ad] }
    fun kesin(k: OkulKayit, d: Ders) = OkulHesap.toplam(OkulHesap.not(k, d.ad)) != null
    fun donem(k: OkulKayit, o: OrtKayit, l: List<Ders>): Double? { val x = l.mapNotNull { d -> not(k, o, d)?.let { harf(it).third to kredi(o, d) } }; val t = x.sumOf { it.second }; return if (t == 0) null else x.sumOf { it.first * it.second } / t }
    fun genel(k: OkulKayit, o: OrtKayit, l: List<Ders>): Double? { if (o.oncekiKredi <= 0) return null; val x = l.mapNotNull { d -> not(k, o, d)?.let { harf(it).third to kredi(o, d) } }; return (x.sumOf { it.first * it.second } + o.oncekiOrt * o.oncekiKredi) / (x.sumOf { it.second } + o.oncekiKredi) }
    /** Finali girilmemiş bütün derslerden en az hangi harf gerekir; yetmiyorsa null. */
    fun gereken(k: OkulKayit, o: OrtKayit, l: List<Ders>): Triple<Int, String, Double>? {
        val (belli, acik) = l.partition { kesin(k, it) }; val top = l.sumOf { kredi(o, it) }; if (acik.isEmpty() || top == 0) return null
        val var_ = belli.sumOf { harf(not(k, o, it)!!).third * kredi(o, it) }; val kr = acik.sumOf { kredi(o, it) }
        return tablo.dropLast(1).lastOrNull { (var_ + it.third * kr) / top >= o.hedef - 1e-9 }
    }
    /** Dönem notunu tutturmak için finalden gereken; vize yoksa null. */
    fun final(k: OkulKayit, d: Ders, donemNotu: Int): Int? = OkulHesap.not(k, d.ad).let { if (it.vize == null) null else OkulHesap.gereken(it, donemNotu, 35) }
}

// ============================ Yoklama, çıkış saati, boş saat ============================
object Yol {
    /** Günün ilk dersi için evden çıkış; yağmur ya da kar varsa 10 dakika erken. */
    fun cikis(v: OkulVeri, gun: LocalDate, yolDk: Int, h: HavaVeri?): Pair<LocalDateTime, DersAn>? { val x = OkulHesap.dersler(v, gun).minByOrNull { it.bas } ?: return null; return x.basla.minusMinutes((yolDk + if (islak(h, gun)) 10 else 0).toLong()) to x }
    fun islak(h: HavaVeri?, gun: LocalDate) = h?.gun(gun)?.let { it.yagis >= 50 || it.kod in 71..77 } == true
    fun siradaki(v: OkulVeri, n: LocalDateTime, yolDk: Int, h: HavaVeri?) = (0L..14L).firstNotNullOfOrNull { cikis(v, n.toLocalDate().plusDays(it), yolDk, h)?.takeIf { c -> c.first > n } }
}
object Yoklama {
    fun anahtar(x: DersAn) = "${x.gun}~${x.bas}"
    /** Yoklaması sayılan dersler: alttan alınıp devamı daha önce tamamlananlar sorulmaz. */
    fun sayilir(v: OkulVeri, k: OkulKayit, ders: String) = v.dersler.firstOrNull { it.ad == ders }?.let { !it.alttan || it.ad in k.hak } ?: false
    fun siradaki(v: OkulVeri, k: OkulKayit, n: LocalDateTime): DersAn? = (0L..14L).asSequence().flatMap { OkulHesap.dersler(v, n.toLocalDate().plusDays(it)).asSequence() }.firstOrNull { it.bitir > n && sayilir(v, k, it.ders) }
    fun saat(v: OkulVeri, x: DersAn) = minOf(((x.bit - x.bas) / 60).coerceAtLeast(1), v.dersler.firstOrNull { it.ad == x.ders }?.saat ?: 3)
    /** Cevabı işler; aynı ders iki kez sayılmaz, cevap değişirse saat geri alınır. */
    fun isle(k: OkulKayit, v: OkulVeri, x: DersAn, girdi: Boolean): OkulKayit { val a = anahtar(x); val eski = k.yoklama[a]; if (eski == girdi) return k; val s = saat(v, x); val fark = if (!girdi) s else if (eski == false) -s else 0
        return k.copy(yoklama = k.yoklama + (a to girdi), yok = if (fark == 0) k.yok else k.yok + (x.ders to ((k.yok[x.ders] ?: 0) + fark).coerceAtLeast(0))) }
    /** Bugün bitmiş ama cevaplanmamış dersler. */
    fun bekleyen(v: OkulVeri, k: OkulKayit, n: LocalDateTime) = OkulHesap.dersler(v, n.toLocalDate()).filter { it.bitir <= n && sayilir(v, k, it.ders) && anahtar(it) !in k.yoklama }
}
object BosSaat {
    data class Oneri(val bas: Int, val bit: Int, val gorev: Task?, val dilim: Dilim?)
    /** Şu an içinde olunan boşluk ve sığan en uygun iş. Yalnızca gündüz ve sıradaki sabit işe kadar. */
    fun bul(d: RotaData, v: OkulVeri, n: LocalDateTime): Oneri? {
        val gun = n.toLocalDate(); val g = gun.toEpochDay(); val dk = n.hour * 60 + n.minute; val s = d.settings
        if (dk < s.dayStart || dk > s.dayEnd - 20) return null
        val sabit = OkulHesap.dersler(v, gun).map { Slot(it.bas, it.bit) } + d.blocks.filter { it.day == g }.map { Slot(it.start, it.end) } + d.tasks.filter { it.status == TaskStatus.OPEN && it.date == g && it.time != null }.map { Slot(it.time!!, it.time + Planner.dur(it)) } + d.program.filter { it.gun == gun.dayOfWeek.value }.map { Slot(it.bas, it.bit) }
        if (sabit.any { dk in it.start until it.end }) return null
        val son = sabit.filter { it.start > dk }.minOfOrNull { it.start } ?: return null; val sure = son - dk; if (sure !in 20..240) return null
        val dilim = if (d.calisma.acik) d.calisma.dilimler.firstOrNull { it.gun == g && !it.bitti && it.bas < son && it.dk <= sure } else null
        val gorev = if (dilim != null) null else Planner.suggest(d.tasks.filter { it.status == TaskStatus.OPEN && it.time == null && it.date?.let { x -> x <= g + 7 } != false && Aktar.ETKINLIK !in it.tags && Planner.dur(it) <= sure }, g, 2).firstOrNull()
        return if (dilim == null && gorev == null) null else Oneri(dk, son, gorev, dilim)
    }
    /** İki ders arasındaki en az 30 dakikalık sıradaki boşluğun başı. */
    fun siradaki(v: OkulVeri, n: LocalDateTime): LocalDateTime? = (0L..7L).asSequence().flatMap { g -> val l = OkulHesap.dersler(v, n.toLocalDate().plusDays(g)).sortedBy { it.bas }; l.zipWithNext().filter { (a, b) -> b.bas - a.bit >= 30 }.map { it.first.bitir.plusMinutes(2) }.asSequence() }.firstOrNull { it > n }
}

// ============================ Borç defteri ============================
/** ver = true: ben verdim, bana borçlu. */
@Serializable data class Borc(val id: String = newId(), val kisi: String, val tutar: Double, val ver: Boolean, val day: Long = today(), val vade: Long? = null, val not: String = "", val odendi: Long? = null, val sil: Long? = null)
object BorcHesap {
    fun acik(l: List<Borc>) = l.filter { it.sil == null && it.odendi == null }
    /** (alacağım, borcum) */
    fun toplam(l: List<Borc>) = acik(l).let { a -> a.filter { it.ver }.sumOf { it.tutar } to a.filter { !it.ver }.sumOf { it.tutar } }
    private val verdim = Regex("""borç verdim|ödünç verdim|bana borcu|bana .*borçlu""", RegexOption.IGNORE_CASE); private val aldim = Regex("""borç aldım|ödünç aldım|borcum var|borçluyum|borçlandım""", RegexOption.IGNORE_CASE)
    fun mi(s: String) = verdim.containsMatchIn(s) || aldim.containsMatchIn(s)
    /** "Robin'e 200 TL borç verdim, cuma alacağım" */
    fun coz(s: String, ref: Long = today()): Borc? {
        if (!mi(s)) return null; val h = ButceHesap.coz(s) ?: return null
        val ad = Regex("""(\p{Lu}[\p{L}]+(?:\s\p{Lu}[\p{L}]+)?)\s?['’]?\s?(?:y?[ea]|n?[ıiuü]n|[dt][ea]n)?(?=\s)""").findAll(" $s ").map { it.groupValues[1] }.firstOrNull { Fmt.fold(it) !in setOf("bugun", "yarin", "tl", "borc", "bana", "ben", "cuma", "pazartesi", "sali", "carsamba", "persembe", "cumartesi", "pazar") } ?: s.trim().split(' ').first()
        val kisi = if ('\'' in s || '’' in s) ad else ad.replace(Regex("(?<=[aıou])(?:ya|dan)$|(?<=[eiöü])(?:ye|den)$"), "")
        val v = Nlp.parse(s.replace(',', ' '), ref).date?.takeIf { it > ref }
        return Borc(kisi = kisi, tutar = h.tutar, ver = verdim.containsMatchIn(s), day = ref, vade = v)
    }
    fun ekle(b: Borc) = Store.update { it.copy(borc = it.borc + b) }
    fun degis(id: String, f: (Borc) -> Borc) = Store.update { d -> d.copy(borc = d.borc.map { if (it.id == id) f(it) else it }) }
    fun sil(ids: Set<String>, geri: Boolean = false) = Store.update { d -> d.copy(borc = d.borc.map { if (it.id in ids) it.copy(sil = if (geri) null else now()) else it }) }
}

/** Söyleneni ayrı kayıtlara böler: "yarın 3'te Robin'le buluşma, bir de cuma raporu bitir". */
fun cumleler(s: String): List<String> = s.split(Regex("""\s*(?:;|\n|,?\s+(?:bir de|ayrıca|ondan sonra|sonra da)\s+)\s*""", RegexOption.IGNORE_CASE)).map { it.trim().trimEnd(',').replaceFirstChar { c -> c.titlecase(TR) } }.filter { it.isNotBlank() }
