package com.rota.app

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class AktarTest {
    private val bugun = LocalDate.of(2026, 12, 28).toEpochDay()
    private val okul = OkulVeri(dersler = listOf(Ders("Akışkanlar Mekaniği", "Akışkanlar")))

    @Test fun bloklar() {
        val b = Aktar.blok("a", "09:00 📚 Çalışma: Alttan · Dinamik (–10:15)", "weekly", "2026-12-07", "Çalışma").single()
        assertEquals(listOf(1, 540, 615, "Alttan · Dinamik", true), listOf(b.gun, b.bas, b.bit, b.ad, b.calisma))
        val t = Aktar.blok("b", "18:00 🤝 Takım çalışması (–19:45)", "weekly", "2026-12-08", "Takım").single(); assertEquals("Takım çalışması", t.ad); assertFalse(t.calisma); assertEquals(2, t.gun)
        assertTrue(Aktar.blok("c", "13:00 🎓 Dinamik (–14:50)", "weekly", "2026-12-07", "Ders").isEmpty()); assertEquals(7, Aktar.blok("d", "22:00 Kitap oku", "daily", "2026-12-07", "").size); assertTrue(Aktar.blok("e", "Kira", "monthly", "2026-12-07", "").isEmpty())
    }

    @Test fun kayitlar() {
        val e = Aktar.kayit("1", bugun, "Ar-Ge Kampı · Oturum 10", "10:00", false, false, "Kulüp", 1, 2, bugun); assertEquals(TaskStatus.OPEN, e.status); assertEquals(600, e.time); assertEquals(listOf("etkinlik"), e.tags)
        assertEquals(TaskStatus.ARCHIVED, Aktar.kayit("2", bugun - 27, "10:00 Da tören var", "10:00", false, false, "", 1, 2, bugun).status)
        val g = Aktar.kayit("3", bugun - 17, "Kartı incele", "16:00", true, false, "", 1, 2, bugun); assertEquals(TaskStatus.OPEN, g.status); assertNull(g.remindBefore)
        val l = Aktar.gorevEkle(listOf(e), e.copy(id = "x", title = "Yeni", updated = 5)); assertEquals(1, l.size); assertEquals("df-1", l[0].id); assertEquals("Yeni", l[0].title)
        val eski = Task(id = "rotada", title = "Zaten var", source = "defter:1", updated = 9); assertEquals(listOf(eski), Aktar.gorevEkle(listOf(eski), e))
        val d = Aktar.etkinlikTopla(RotaData(tasks = listOf(e, g)), bugun + 1); assertEquals(TaskStatus.ARCHIVED, d.tasks[0].status); assertEquals(TaskStatus.OPEN, d.tasks[1].status)
    }

    @Test fun defterYedegi() {
        val j = """{"kind":"haftalik-planlayici-yedek","exportedAt":1,"store":{"version":1,"categories":[{"id":"okul","name":"Okul","color":"#2f4b8f"}],
            "entries":[{"id":"e1","date":"2026-12-30","order":0,"text":"14:00 Rapor yaz","isTask":true,"done":false,"reminderAt":null,"notificationId":null,"categoryId":"okul","createdAt":10,"updatedAt":20},{"id":"e2","date":"2026-12-30","text":"Rotadan","isTask":true,"done":false,"sourceId":"rota:9","createdAt":1,"updatedAt":1}],
            "recurrences":[{"id":"r1","text":"18:00 🤝 Takım çalışması (–19:45)","rule":"weekly","startDate":"2026-12-07","isTask":false,"skipped":[],"doneDates":[]},{"id":"r2","text":"Kira","rule":"monthly","startDate":"2026-11-05","isTask":true,"skipped":[],"doneDates":[]}],
            "notes":[{"id":"n1","title":"","body":"Alışveriş\nekmek","kind":"note","updatedAt":5}],"weekNotes":{"2026-12-21":"Yoğundu"},"reviews":{"2026-12-21":{"good":"Kütüphane","change":""}},"important":[{"id":"i1","title":"Doğum günü","date":"2005-12-02","yearly":true,"emoji":"🎂","note":""}],
            "habits":[{"id":"h1","name":"Su"}],"habitLog":{"h1":["2026-12-20","2026-12-21"]},"deadlines":[{"id":"d1","course":"Mukavemet","title":"Mukavemet ödevi","kind":"ödev","due":"2026-12-16","time":null,"done":true,"notifId":null}],
            "grades":[{"id":"g1","name":"Akışkanlar Mekaniği-I","credit":3,"retake":false,"items":[{"name":"Vize","weight":30,"score":45},{"name":"Ödev","weight":10,"score":90},{"name":"Final","weight":60,"score":null}]}],"settings":{}}}"""
        val s = Aktar.coz(j, RotaData(), okul, bugun)!!; val d = s.veri
        val e = d.tasks.first { it.source == "defter:e1" }; assertEquals("Rapor yaz", e.title); assertEquals(840, e.time); assertEquals("Okul", e.category); assertTrue(d.tasks.none { it.title == "Rotadan" })
        assertEquals(LocalDate.of(2027, 1, 5).toEpochDay(), d.tasks.first { it.title == "Kira" }.date); assertEquals(LocalDate.of(2027, 12, 2).toEpochDay(), d.tasks.first { "Doğum" in it.title }.date); assertEquals(TaskStatus.DONE, d.tasks.first { it.source == "teslim:d1" }.status)
        assertEquals(1, d.program.size); assertEquals(3, d.notes.size); assertEquals(2, d.habitLogs.size); assertEquals(DersNot(45, 30, d.okul.notlar.values.first().odev, null), d.okul.notlar["Akışkanlar Mekaniği"]); assertEquals(60, d.okul.notlar.values.first().finYuzde)
        val i = Aktar.coz(j, d, okul, bugun)!!.veri; assertEquals(listOf(d.tasks.size, d.notes.size, d.program.size, d.habits.size, d.habitLogs.size), listOf(i.tasks.size, i.notes.size, i.program.size, i.habits.size, i.habitLogs.size)); assertTrue("Açık Defter" in i.settings.aktarilan)
    }

    @Test fun izYedegi() {
        val j = """{"app":"iz","format":2,"entries":[{"id":"a","created":1,"updated":9,"day":20800,"time":"22:10","title":"","body":"Uzun gün","mood":null,"energy":4,"tags":["okul"],"media":[{"file":"x.jpg","kind":"photo","dur":0}],"hidden":true,"sleep":7.5},{"id":"b","created":1,"updated":2,"day":20801,"time":"","title":"T","body":"eski","mood":"mutlu","tags":[],"media":[],"hidden":false}],
            "letters":[{"id":"m","written":1,"openDay":20900,"title":"Bana","body":"Selam","read":false}],"habits":{"defs":[{"key":"su","name":"Su","kind":"count","target":8,"icon":"water","unit":"bardak"},{"key":"spor","name":"Spor","kind":"check","target":1,"icon":"sport","unit":""}],"log":{"20800":{"su":8},"20801":{"su":3}}},"customMoods":[]}"""
        val d = Aktar.coz(j, RotaData(gunluk = listOf(Gunluk(id = "b", day = 20801, body = "yeni", updated = 50))), okul, bugun)!!; val v = d.veri
        assertEquals(2, v.gunluk.size); assertEquals("yeni", v.gunluk[0].body); val g = v.gunluk[1]; assertTrue(g.gizli); assertNull(g.mood); assertEquals(7.5, g.sleep, 0.0); assertEquals("Kendine mektup: Bana", v.notes[0].title)
        assertEquals(1, v.habits.size); assertEquals(listOf(HabitMark.DONE, HabitMark.PARTIAL), v.habitLogs.sortedBy { it.day }.map { it.mark }); assertTrue("1 fotoğraf" in d.ozet); assertNull(Aktar.coz("""{"x":1}""", v, okul))
        assertTrue(JSONObject(j).has("entries"))
    }

    @Test fun ekranSuresi() {
        fun o(t: Long, k: Int, p: String = "", s: String = "") = Ekran.Olay(t, k, p, s)
        val e = Ekran.hesap(listOf(o(50, 1, "a"), o(150, 2, "a"), o(150, 1, "b"), o(151, 23, "a"), o(200, 16), o(300, 18), o(310, 1, "ev"), o(320, 2, "ev"), o(320, 1, "a"), o(400, 2, "a"), o(950, 1, "b")), 100, 1000, setOf("ev"))
        assertEquals(mapOf("a" to 130L, "b" to 100L), e.uygulama.toMap()); assertEquals(230, e.ms); assertEquals(1, e.acma); assertEquals(10, e.ev)
        // uygulama içinde sayfa değişimi: eski sayfanın kapanışı yeni sayfa açıldıktan sonra gelir
        val s = Ekran.hesap(listOf(o(0, 1, "a", "Liste"), o(100, 2, "a", "Liste"), o(105, 1, "a", "Video"), o(600, 23, "a", "Liste"), o(5000, 2, "a", "Video"), o(5400, 23, "a", "Video")), 0, 9000, emptySet()); assertEquals(100L + 4895, s.ms)
        assertEquals(1000, Ekran.hesap(listOf(o(0, 1, "a"), o(1000, 26), o(5000, 27)), 0, 9000, emptySet()).ms)
    }
}
