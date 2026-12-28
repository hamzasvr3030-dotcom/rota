package com.rota.app

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class GunlukTest {
    @Test fun konusmadakiSaat() {
        assertEquals("Yarın 18:00 Isı Transferi ödevine başla", Ekleme.saatler("Yarın akşam altıda Isı Transferi ödevine başla"))
        assertEquals("cuma 14:30 toplantı", Ekleme.saatler("cuma saat iki buçukta toplantı"))
        assertEquals("18:30 buluş", Ekleme.saatler("akşam 6.30'da buluş"))
        assertEquals("iki ders tekrar et", Ekleme.saatler("iki ders tekrar et"))
        assertEquals("altı soru çöz", Ekleme.saatler("altı soru çöz"))
        assertEquals("10 sayfa oku", Ekleme.saatler("10 sayfa oku"))
        assertEquals("5 tane kalem al", Ekleme.saatler("5 tane kalem al"))
    }

    @Test fun harcamaCozumu() {
        ButceHesap.coz("45 TL dolmuş")!!.let { assertEquals(45.0, it.tutar, 0.0); assertEquals("Ulaşım", it.kat); assertEquals("Dolmuş", it.not) }
        assertEquals(1250.5, ButceHesap.coz("1.250,50 lira ayakkabı")!!.tutar, 0.001)
        assertEquals("Yemek", ButceHesap.coz("lahmacun 90")!!.kat)
        assertNull(ButceHesap.coz("dolmuş"))
    }

    @Test fun butceOzeti() {
        val g = LocalDate.of(2026, 12, 29); val b = Butce(1000, listOf(Harcama(day = g.toEpochDay(), tutar = 360.0, kat = "Yemek"), Harcama(day = g.toEpochDay(), tutar = 50.0, sil = 1L), Harcama(day = g.minusMonths(1).toEpochDay(), tutar = 500.0)))
        val o = ButceHesap.ozet(b, g); assertEquals(640.0, o.kalan, 0.0); assertEquals(3, o.gun); assertEquals(213.33, o.gunluk, 0.01); assertEquals(1, o.dagilim.size)
    }

    @Test fun disariSayaci() {
        val s = DisariSayac(); s.cikti(1000, true); s.geldi(61_000); assertEquals(60_000, s.ms)
        s.cikti(100_000, false); s.geldi(200_000); assertEquals(60_000, s.ms)              // ekran kapalıydı
        s.cikti(300_000, false); s.ekran(310_000, true); s.ekran(320_000, false); s.geldi(400_000); assertEquals(70_000, s.ms)
        s.cikti(500_000, true); s.geldi(900_000, 510_000); assertEquals(80_000, s.ms)       // süre dolunca sayma
        s.geldi(950_000); assertEquals(80_000, s.ms)
    }

    @Test fun gunlukBirlesir() {
        fun r(id: String, u: Long, b: String = "x", sil: Int = 0) = JSONObject().put("id", id).put("updated", u).put("day", "2026-12-28").put("body", b).put("mood", "mutlu").put("deleted", sil)
        var l = KopruGunluk.birlestir(emptyList(), listOf(r("a", 10), r("b", 10))); assertEquals(2, l.size); assertEquals(LocalDate.of(2026, 12, 28).toEpochDay(), l[0].day); assertEquals("mutlu", l[0].mood)
        l = KopruGunluk.birlestir(l, listOf(r("a", 5, "eski"))); assertEquals("x", l[0].body)
        l = KopruGunluk.birlestir(l, listOf(r("a", 20, "yeni"), r("b", 20, sil = 1))); assertEquals("yeni", l[0].body); assertEquals(20L, l[1].sil)
        assertEquals(2, KopruGunluk.birlestir(l, listOf(r("yok", 30, sil = 1))).size)
    }

    @Test fun haftaVeUyari() {
        val b = 20_000L; val v = Ruh.hafta(listOf(Gunluk(day = b, mood = "mutlu"), Gunluk(day = b, mood = "uzgun"), Gunluk(day = b + 1, mood = "mutlu", sil = 1)), b); assertEquals(3f, v[0]!!, 0f); assertNull(v[1]); assertEquals(7, v.size)
        assertEquals(LocalDateTime.of(2027, 1, 3, 20, 0), Uyari.pazar(LocalDateTime.of(2026, 12, 28, 3, 0))); assertEquals(LocalDateTime.of(2027, 1, 10, 20, 0), Uyari.pazar(LocalDateTime.of(2027, 1, 3, 20, 0)))
    }

    @Test fun eskiKayitAcilir() { val d = RJson.decodeFromString(RotaData.serializer(), """{"tasks":[{"title":"a"}],"focus":[{"start":1,"minutes":5,"planned":25}]}"""); assertEquals(0, d.focus[0].phone); assertTrue(d.gunluk.isEmpty()); assertTrue(d.settings.dersUyari) }
}
