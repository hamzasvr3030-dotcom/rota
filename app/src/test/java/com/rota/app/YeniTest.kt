package com.rota.app

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.*

class YeniTest {
    private val v = Okul.oku(File("../veri/okul.json").readText()); private val sali = LocalDate.of(2026, 12, 29)
    private fun kur(d: RotaData, n: LocalDateTime) = d.copy(calisma = CalismaPlani.kur(d, v, n))

    @Test fun plan() {
        val d0 = RotaData(calisma = Calisma(acik = true, gunluk = 200), blocks = listOf(TimeBlock(title = "x", day = sali.toEpochDay(), start = 840, end = 900))); val n = sali.atTime(13, 30); val d = kur(d0, n); val l = d.calisma.dilimler
        assertTrue(l.size > 40); assertEquals(v.sinavlar.map { it.ders }.toSet(), l.map { it.ders }.toSet())
        assertTrue(l.groupBy { it.gun }.values.all { it.sumOf { x -> x.dk } <= 200 })
        l.forEach { x -> val b = CalismaPlani.an(x); assertTrue(b >= n); assertTrue(x.konu.isNotBlank()); val s = LocalDateTime.parse(v.sinavlar.first { it.ders == x.ders }.final); assertTrue("$x", b.plusMinutes(50) <= s)
            CalismaPlani.dolu(d0, v, LocalDate.ofEpochDay(x.gun)).forEach { s2 -> assertTrue("$x $s2", x.bas + x.dk <= s2.start || x.bas >= s2.end) } }
        // sınavdan önceki gün o ders var
        v.sinavlar.forEach { s -> val g = LocalDateTime.parse(s.final).toLocalDate().minusDays(1).toEpochDay(); assertTrue(s.ders, l.any { it.ders == s.ders && it.gun in g - 1..g + 1 }) }
        // zayıf dersin payı artar
        val zayif = kur(d0.copy(okul = OkulKayit(notlar = mapOf("Isı Transferi" to DersNot(10), "Isıtma Havalandırma" to DersNot(95)))), n).calisma.dilimler.groupingBy { it.ders }.eachCount(); assertTrue(zayif["Isı Transferi"]!! > zayif["Isıtma Havalandırma"]!!)
        // kaçan dilim yayılır, biten durur
        val bir = l.first(); val ertesi = kur(d.copy(calisma = d.calisma.copy(dilimler = l.map { if (it.id == bir.id) it.copy(bitti = true) else it })), sali.plusDays(1).atTime(7, 0)).calisma.dilimler
        assertTrue(ertesi.any { it.id == bir.id && it.bitti }); assertTrue(ertesi.none { !it.bitti && it.gun <= sali.toEpochDay() }); assertEquals(ertesi.size, ertesi.map { it.gun to it.bas }.toSet().size)
        // konular eksiksiz dağılır
        for (k in listOf(1, 3, 25)) { val x = kur(d0.copy(calisma = d0.calisma.copy(konular = mapOf("Dinamik" to (1..k).map { Konu("K$it") }))), n).calisma.dilimler.filter { it.ders == "Dinamik" }.joinToString(", ") { it.konu }; (1..k).forEach { assertTrue("$k $it: $x", "K$it" in x.split(", ")) } }
        assertTrue(kur(d0.copy(calisma = d0.calisma.copy(haric = listOf("Dinamik"))), n).calisma.dilimler.none { it.ders == "Dinamik" }); assertTrue(kur(d0, LocalDateTime.of(2027, 3, 1, 9, 0)).calisma.dilimler.isEmpty())
    }
    @Test fun ortalama() {
        val l = listOf(Ders("A", saat = 3), Ders("B", saat = 1)); val k = OkulKayit(notlar = mapOf("A" to DersNot(90, fin = 90)))
        assertEquals(4.0, Ortalama.donem(k, OrtKayit(), l)!!, 1e-9); assertEquals(3.5, Ortalama.donem(k, OrtKayit(tahmin = mapOf("B" to 65)), l)!!, 1e-9); assertEquals(3.0, Ortalama.donem(k, OrtKayit(tahmin = mapOf("B" to 40)), l)!!, 1e-9)
        assertEquals("CC", Ortalama.gereken(k, OrtKayit(hedef = 3.5), l)!!.second); assertEquals("AA", Ortalama.gereken(k, OrtKayit(hedef = 3.9), l)!!.second); assertNull(Ortalama.gereken(OkulKayit(notlar = mapOf("A" to DersNot(60, fin = 60))), OrtKayit(hedef = 3.5), l))
        assertEquals(0, Ortalama.not(OkulKayit(notlar = mapOf("A" to DersNot(100, fin = 34))), OrtKayit(), l[0])); assertEquals(2.6, Ortalama.genel(k, OrtKayit(oncekiKredi = 6, oncekiOrt = 2.0, tahmin = mapOf("B" to 60)), l.map { if (it.ad == "B") it.copy(saat = 1) else it })!!, 1e-9)
        assertEquals(70, Ortalama.final(OkulKayit(notlar = mapOf("A" to DersNot(45))), l[0], 60)); assertNull(Ortalama.donem(OkulKayit(), OrtKayit(), l))
    }
    @Test fun yoklama() {
        val pzt = LocalDate.of(2026, 12, 28); val x = OkulHesap.dersler(v, pzt).first(); assertEquals(2, Yoklama.saat(v, x)); var k = Yoklama.isle(OkulKayit(), v, x, false); assertEquals(2, k.yok[x.ders]); assertEquals(k, Yoklama.isle(k, v, x, false)); k = Yoklama.isle(k, v, x, true); assertEquals(0, k.yok[x.ders])
        assertEquals(1, Yoklama.bekleyen(v, OkulKayit(), pzt.atTime(15, 5)).size); assertEquals(0, Yoklama.bekleyen(v, k, pzt.atTime(15, 5)).size); assertEquals(LocalDate.of(2026, 12, 30), Yoklama.siradaki(v, k, pzt.atTime(18, 0))!!.gun)
        val h = HavaVeri(5, 61, listOf(HavaGun(pzt, 1, 6, 80, 61)), 0); assertEquals(pzt.atTime(12, 30), Yol.cikis(v, pzt, 20, h)!!.first); assertEquals(pzt.atTime(12, 40), Yol.cikis(v, pzt, 20, null)!!.first); assertNull(Yol.cikis(v, sali, 20, null))
        val cars = LocalDate.of(2026, 12, 30); assertEquals(cars.atTime(12, 2), BosSaat.siradaki(v, pzt.atTime(18, 0))); val d = RotaData(tasks = listOf(Task(title = "Uzun", estMin = 90, date = cars.toEpochDay()), Task(title = "Kısa", estMin = 30, date = cars.toEpochDay())))
        assertEquals("Kısa", BosSaat.bul(d, v, cars.atTime(12, 5))!!.gorev!!.title); assertNull(BosSaat.bul(d, v, cars.atTime(10, 0))); assertNull(BosSaat.bul(d, v, cars.atTime(17, 0)))
        assertEquals(cars.atTime(13, 0).minusMinutes(15), Uyari.dersler(v, pzt.atTime(18, 0), atla = true)!!.first)
    }
    @Test fun borc() {
        val r = sali.toEpochDay(); BorcHesap.coz("Robin'e 200 TL borç verdim", r)!!.let { assertEquals("Robin", it.kisi); assertEquals(200.0, it.tutar, 0.0); assertTrue(it.ver); assertNull(it.vade) }
        BorcHesap.coz("Hayri'den 150 lira borç aldım cuma ödeyeceğim", r)!!.let { assertEquals("Hayri", it.kisi); assertFalse(it.ver); assertEquals(LocalDate.of(2027, 1, 1).toEpochDay(), it.vade) }
        assertNull(BorcHesap.coz("45 TL dolmuş", r)); assertEquals("Borç", Ekleme.tahmin("Dilyar'a 50 tl borç verdim")); assertEquals("Harcama", Ekleme.tahmin("45 TL dolmuş"))
        val l = listOf(Borc(kisi = "a", tutar = 10.0, ver = true), Borc(kisi = "b", tutar = 4.0, ver = false), Borc(kisi = "c", tutar = 9.0, ver = true, odendi = 1)); assertEquals(10.0 to 4.0, BorcHesap.toplam(l))
        assertEquals(listOf("Yarın 3'te Robin'le buluşma", "Cuma raporu bitir", "45 TL dolmuş"), cumleler("yarın 3'te Robin'le buluşma, bir de cuma raporu bitir ayrıca 45 TL dolmuş")); assertEquals(1, cumleler("Isı Transferi ve Dinamik çalış").size)
    }
    @Test fun ters() { val a = TersAlgi(); assertNull(a.olc(0f, 0f, 9.8f, 0)); assertNull(a.olc(0f, 0f, -9.8f, 100)); assertNull(a.olc(0f, 0f, -9.8f, 900)); assertEquals(true, a.olc(0f, 0f, -9.8f, 1100)); assertNull(a.olc(0f, 0f, -9.8f, 5000)); assertNull(a.olc(0f, 5f, 2f, 5100)); assertNull(a.olc(0f, 0f, -9.8f, 5200)); assertNull(a.olc(0f, 5f, 2f, 5300)); assertEquals(false, a.olc(0f, 5f, 2f, 5900)) }
}
