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
        assertTrue(OkulHesap.yemek(v, LocalDate.of(2027, 1, 2), 0).isEmpty())
        assertEquals(3L, OkulHesap.menuBiter(v, pzt)); assertEquals(-1L, OkulHesap.menuBiter(v, LocalDate.of(2027, 1, 1)))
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
}
