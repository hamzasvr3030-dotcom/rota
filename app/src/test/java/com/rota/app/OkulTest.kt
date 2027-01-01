package com.rota.app

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

class OkulTest {
    private val v = Okul.oku(File("../veri/okul.json").readText())
    private val pzt = LocalDate.of(2026, 12, 28)

    @Test fun gerekenNot() {
        assertEquals(54, OkulHesap.gereken(45)); assertEquals(50, OkulHesap.gereken(50)); assertEquals(17, OkulHesap.gereken(100)); assertEquals(84, OkulHesap.gereken(0))
        assertEquals(100, OkulHesap.gereken(0, 40, 60)); assertTrue(OkulHesap.gereken(0, 50, 60) > 100)
        for (x in 0..100) { val g = OkulHesap.gereken(x); assertTrue(x * 40 + g * 60 >= 5000); if (g > 0) assertTrue(x * 40 + (g - 1) * 60 < 5000) }
    }
    @Test fun veriTutarli() {
        val ad = v.dersler.map { it.ad }.toSet()
        assertEquals(11, v.sinavlar.size); assertEquals(ad, v.sinavlar.map { it.ders }.toSet()); assertTrue(v.program.all { it.ders in ad && it.bas < it.bit })
        v.sinavlar.forEach { assertTrue(LocalDateTime.parse(it.but) > LocalDateTime.parse(it.final)) }
        v.yemek.forEach { (ay, m) -> val g = java.time.YearMonth.parse(ay).lengthOfMonth(); assertEquals(listOf(g, g, g), listOf(m.k.size, m.o.size, m.a.size)) }
    }
    @Test fun dersler() {
        assertEquals(listOf("Akışkanlar Mekaniği", "Mühendislik Ekonomisi"), OkulHesap.dersler(v, pzt).map { it.ders })
        assertTrue(OkulHesap.dersler(v, LocalDate.of(2027, 1, 1)).isEmpty()); assertTrue(OkulHesap.dersler(v, LocalDate.of(2027, 1, 11)).isEmpty())
        assertEquals("Akışkanlar Mekaniği", OkulHesap.siradaki(v, pzt.atTime(14, 20))!!.ders)
        assertEquals("Mühendislik Ekonomisi", OkulHesap.siradaki(v, pzt.atTime(15, 0))!!.ders)
        assertEquals(LocalDate.of(2026, 12, 30), OkulHesap.siradaki(v, pzt.atTime(17, 0))!!.gun)
        assertEquals(LocalDate.of(2027, 1, 4), OkulHesap.siradaki(v, LocalDateTime.of(2026, 12, 31, 16, 0))!!.gun)
        assertNull(OkulHesap.siradaki(v, LocalDateTime.of(2027, 1, 8, 12, 0)))
    }
    @Test fun sinavlar() {
        val l = OkulHesap.sinavlar(v, pzt.atStartOfDay())
        assertEquals(22, l.size); assertEquals("Akışkanlar Mekaniği", l.first().ders); assertEquals(15L, OkulHesap.gunKaldi(l.first().at, pzt.atTime(23, 59)))
        assertEquals(21, OkulHesap.sinavlar(v, pzt.atStartOfDay(), listOf("Dinamik")).size)
        assertTrue(OkulHesap.sinavlar(v, LocalDateTime.of(2027, 1, 23, 0, 0)).all { it.but })
        assertTrue(OkulHesap.sinavlar(v, LocalDateTime.of(2027, 2, 1, 0, 0)).isEmpty())
    }
    @Test fun yemek() {
        assertEquals("Etli nohut, Şehriyeli bulgur pilavı", OkulHesap.ana(OkulHesap.yemek(v, pzt, 1)))
        assertEquals("Lahmacun, ekmek arası köfte, Soslu makarna", OkulHesap.ana(OkulHesap.yemek(v, pzt, 2)))
        assertTrue(OkulHesap.yemek(v, LocalDate.of(2027, 2, 2), 0).isEmpty()); assertEquals("Çiftlik köfte, Salçalı makarna", OkulHesap.ana(OkulHesap.yemek(v, LocalDate.of(2027, 1, 2), 2)))
        assertEquals(34L, OkulHesap.menuBiter(v, pzt)); assertEquals(-1L, OkulHesap.menuBiter(v, LocalDate.of(2027, 2, 1)))
    }
    @Test fun sabahKarti() {
        val h = HavaVeri(8, 51, listOf(HavaGun(pzt, 6, 9, 42, 51)), 0)
        val (b, m) = OkulHesap.sabah(pzt, v, h, listOf("Isı tekrarı"))
        assertEquals("Günaydın, ilk ders 13:00", b)
        listOf("13:00 Akışkanlar", "şemsiyeni al", "Öğle: Etli nohut", "Isı tekrarı", "Akışkanlar finali 15 gün sonra").forEach { assertTrue("$it yok: $m", it in m) }
        assertTrue("bugün 10:30, salon 3103" in OkulHesap.sabah(LocalDate.of(2027, 1, 12), v, null, emptyList()).second)
        assertEquals("Günaydın, bugün ders yok", OkulHesap.sabah(pzt.plusDays(1), v, null, emptyList()).first)
    }
    @Test fun eskiYedekAcilir() { val d = RJson.decodeFromString(RotaData.serializer(), """{"format":1,"settings":{"name":"x"}}"""); assertEquals(510, d.settings.sabahAt); assertTrue(d.okul.vize.isEmpty()) }

    @Test fun odevliNot() {
        val a = DersNot(vize = 45); assertEquals(60, a.finYuzde); assertEquals(54, OkulHesap.gereken(a, 50)); assertNull(OkulHesap.toplam(a))
        val o = Odev(id = "1", not = 90, yuzde = 10); val b = a.odevYaz(o); assertEquals(30, b.vizeYuzde); assertEquals(60, b.finYuzde); assertEquals(46, OkulHesap.gereken(b, 50))   // 50·100 − 45·30 − 90·10 = 2750 → 45,8
        val c = b.odevYaz(o.copy(yuzde = 50)); assertEquals(0, c.vizeYuzde); assertEquals(50, c.finYuzde); assertEquals(20, b.odevYaz(o.copy(yuzde = 20)).vizeYuzde)
        assertEquals(a.copy(), b.odevSil("1")); assertEquals(50, b.finYuzdesi(50).finYuzde); assertEquals(40, b.finYuzdesi(50).vizeYuzde); assertEquals(0, b.vizeYuzdesi(99).finYuzde); assertEquals(0, b.finYuzdesi(95).vizeYuzde)
        assertEquals(5000, OkulHesap.toplam(DersNot(50, 40, fin = 50))); assertEquals("49,9", OkulHesap.ortalamaYazi(4996)); assertEquals("50", OkulHesap.ortalamaYazi(5000))
        for (y in -5..105) for (z in listOf(b, c)) { listOf(z.vizeYuzdesi(y), z.finYuzdesi(y), z.odevYaz(o.copy(yuzde = y)), z.odevYaz(Odev(yuzde = y))).forEach { n -> assertTrue(n.vizeYuzde >= 0 && n.finYuzde >= 0 && n.odev.all { it.yuzde >= 0 }) } }
        val k = OkulKayit(vize = mapOf("X" to 45), vizeYuzde = 50); assertEquals(45, OkulHesap.not(k, "X").vize); assertEquals(50, OkulHesap.not(k, "X").finYuzde)
    }

    @Test fun dicleKurallari() {
        assertEquals(listOf(9, 13, 18), listOf(2, 3, 4).map(OkulHesap::hak)); for (h in 1..6) { val top = h * 15; val y = OkulHesap.hak(h); assertTrue((top - y) * 100 >= top * 70); assertTrue((top - y - 1) * 100 < top * 70) }
        val n = DersNot(45, 20, listOf(Odev(not = 90, yuzde = 20))); assertEquals(60, OkulHesap.gereken(n, 60, 60)); assertEquals(55, OkulHesap.gereken(n, 60, 0)); assertEquals(70, OkulHesap.gereken(DersNot(45), 60, 60))
        assertTrue(OkulHesap.gecti(DersNot(60, fin = 60), 60, 60)); assertFalse(OkulHesap.gecti(DersNot(100, fin = 55), 60, 60)); assertFalse(OkulHesap.gecti(DersNot(40, fin = 60), 60, 60)); assertFalse(OkulHesap.gecti(DersNot(90), 60, 60))
        assertEquals(60, OkulHesap.kuralGecir(OkulKayit(gecme = 50)).gecme); assertEquals(45, OkulHesap.kuralGecir(OkulKayit(gecme = 45)).gecme); assertEquals(50, OkulHesap.kuralGecir(OkulKayit(gecme = 50, kural = 1)).gecme)
    }

    @Test fun bagilSistem() {
        val k = BagilKural(); fun d(n: DersNot, t: Int? = null) = Bagil.durum(n, k, t)
        assertEquals(BagilHal.VIZE_YOK, d(DersNot()).hal)
        d(DersNot(50)).let { assertEquals(BagilHal.BEKLIYOR, it.hal); assertEquals(35, it.giris); assertEquals(67, it.kesin); assertNull(it.can) }
        d(DersNot(20)).let { assertEquals(54, it.giris); assertEquals(87, it.kesin) }
        // baraj: ham not 60'ı geçse de final 35 altıysa kalır
        assertEquals(BagilHal.BARAJ, d(DersNot(100, fin = 34)).hal); assertEquals(BagilHal.GECTI, d(DersNot(100, fin = 35)).hal)
        assertEquals(BagilHal.HAM, d(DersNot(40, fin = 39)).hal); assertEquals(BagilHal.CANDA, d(DersNot(40, fin = 40)).hal)
        // T = 10·Z + 50
        val n = DersNot(50, fin = 50, ort = 45.0, ss = 10.0); assertEquals(55.0, d(n).t!!, 1e-9); assertEquals(BagilHal.CANDA, d(n).hal)
        assertEquals(BagilHal.CAN_GECTI, d(n, 55).hal); assertEquals(BagilHal.CAN_KALDI, d(n, 56).hal)
        // çan notu düşürmez: 60 ve üstü, T ne olursa olsun geçer
        assertEquals(BagilHal.GECTI, d(DersNot(60, fin = 60, ort = 75.0, ss = 5.0), 50).hal)
        // çan uygulanmayan durumlar
        listOf(n.copy(cansiz = true), n.copy(ort = 80.0), n.copy(ss = 0.0)).forEach { assertEquals(BagilHal.KALDI, d(it, 40).hal); assertNull(d(it).giris) }
        // gereken final gerçekten yeter, bir eksiği yetmez
        for (v in 0..100 step 5) for (t in listOf(40, 45, 50, 55)) { val x = DersNot(v, ort = 48.0, ss = 12.0); val f = d(x, t).can!!; if (f in 0..100) { assertTrue("$v $t $f", d(x.copy(fin = f), t).hal in setOf(BagilHal.GECTI, BagilHal.CAN_GECTI)); if (f > 0) assertFalse("$v $t $f", d(x.copy(fin = f - 1), t).hal in setOf(BagilHal.GECTI, BagilHal.CAN_GECTI)) } }
        assertTrue(OkulKayit().bagil); assertNull(v.bagil.gecmeT)
    }

    @Test fun siradakiOgun() {
        fun s(g: Int, sa: Int, dk: Int = 0) = OkulHesap.siradakiOgun(v, LocalDateTime.of(2026, 12, g, sa, dk))
        assertEquals(LocalDate.of(2026, 12, 28) to 0, s(28, 7)); assertEquals(LocalDate.of(2026, 12, 28) to 1, s(28, 10)); assertEquals(LocalDate.of(2026, 12, 28) to 2, s(28, 14)); assertEquals(LocalDate.of(2026, 12, 29) to 0, s(28, 22))
        assertEquals(LocalDate.of(2026, 12, 26) to 2, s(26, 12)); assertNull(OkulHesap.siradakiOgun(v, LocalDateTime.of(2027, 2, 1, 9, 0)))
    }
}
