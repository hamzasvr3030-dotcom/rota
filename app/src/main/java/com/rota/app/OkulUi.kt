package com.rota.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime

/** Dakikada bir tazelenen saat. */
@Composable
fun simdi(): LocalDateTime {
    var n by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000L - System.currentTimeMillis() % 60_000L + 50); n = LocalDateTime.now() } }
    return n
}

private data class Durak(val bas: Int, val bit: Int, val ust: String, val ad: String, val tur: Int, val gorev: String? = null, val odak: Boolean = false, val bitti: Boolean = false, val calis: (() -> Unit)? = null, val ac: () -> Unit)

/** Bugün: dersler, öğünler ve saatli işler saat sırasıyla; sıradaki ders en üstte büyük yazılır. */
@Composable
fun GunYolu() {
    val n = simdi(); val dk = n.hour * 60 + n.minute; val v = Okul.veri; val gun = n.toLocalDate(); val d = Store.data
    val duraklar = remember(v, d.tasks, d.blocks, d.gunluk, d.program, d.calisma, d.settings.yolDk, Hava.veri, gun) {
        val y = listOf(Triple(0, 8 * 60, "yurtta kahvaltı"), Triple(1, 12 * 60, "okulda öğle yemeği"), Triple(2, 18 * 60, "yurtta akşam yemeği")).mapNotNull { (i, s, ad) ->
            OkulHesap.ana(OkulHesap.yemek(v, gun, i)).takeIf { it.isNotBlank() }?.let { Durak(s, s + 60, "${Fmt.time(s)}, $ad", it, 0) { Nav.go(Route.Yemek) } } }
        val ders = OkulHesap.dersler(v, gun).map { Durak(it.bas, it.bit, "${Fmt.time(it.bas)} – ${Fmt.time(it.bit)}", it.ders, 1) { Nav.tab(Route.Okul) } }
        val isler = dayItems(gun.toEpochDay(), d).map { x -> Durak(x.start, x.end, "${Fmt.time(x.start)}, ${if (x.task == null) "plan" else if (Aktar.ETKINLIK in x.task.tags) "etkinlik" else "görev"}", x.title, 2, x.task?.id, x.task != null && Aktar.ETKINLIK !in x.task.tags, x.task?.status == TaskStatus.DONE) { x.task?.let { Nav.go(Route.TaskDetail(it.id)) } ?: Nav.go(Route.Calendar) } }
        val plan = d.program.filter { it.gun == gun.dayOfWeek.value }.map { Durak(it.bas, it.bit, "${Fmt.time(it.bas)} – ${Fmt.time(it.bit)}" + if (it.calisma) ", çalışma" else "", it.ad, 2, null, it.calisma) { Nav.go(Route.Program) } }
        val calisma = if (!d.calisma.acik) emptyList() else d.calisma.dilimler.filter { it.gun == gun.toEpochDay() }.map { x -> Durak(x.bas, x.bas + x.dk, "${Fmt.time(x.bas)}, ${x.konu}", "${v.kisa(x.ders)} çalış", 2, null, true, x.bitti, { dilimBasla(x) }) { Nav.go(Route.CalismaPlan) } }
        val cikis = d.settings.yolDk?.let { y -> Yol.cikis(v, gun, y, Hava.veri) }?.let { (z, x) -> val b = z.hour * 60 + z.minute; listOf(Durak(b, x.bas, "${Fmt.time(b)}, ${if (Yol.islak(Hava.veri, gun)) "yağış var, erken çık" else "çıkış saati"}", "Okula çık", 2) { Nav.go(Route.HavaDurumu) }) }.orEmpty()
        val yazi = d.gunluk.firstOrNull { it.sil == null && it.day == gun.toEpochDay() }
        (y + ders + isler + plan + calisma + cikis).sortedBy { it.bas } + Durak(22 * 60 + 30, 24 * 60, "22:30, günün sonu", if (yazi == null) "Günlüğünü yaz" else "Günlüğün yazıldı", 3, bitti = yazi != null) { Nav.go(Route.GunlukYaz(yazi?.id)) } }
    val ok = duraklar.indexOfFirst { dk < it.bit }; var hep by rememberSaveable { mutableStateOf(false) }
    val ders = duraklar.firstOrNull { it.tur == 1 && dk < it.bit }; val ana = ders ?: duraklar.getOrNull(ok)
    Column(Modifier.fillMaxWidth()) {
        if (ana != null) { val icinde = dk >= ana.bas; val m = if (icinde) ana.bit - dk else ana.bas - dk
            BuyukBilgi(if (m >= 60) "%d:%02d".format(m / 60, m % 60) else "$m dk", ana.ad, if (icinde) " bitmesine kaldı" else if (ana.tur == 1) " dersine kaldı" else " için kaldı", Modifier.fillMaxWidth().gir().clip(RoundedCornerShape(24.dp)).clickable(onClick = ana.ac)); Spacer(Modifier.height(10.dp)) }
        val biten = duraklar.take(if (ok < 0) duraklar.size else ok); val kalan = if (ok < 0) emptyList() else duraklar.drop(ok)
        if (biten.isNotEmpty() || kalan.isNotEmpty()) Liste { if (biten.isNotEmpty()) CizgiSatir(if (hep) "Geçenleri gizle" else "Geçen ${biten.size}", "", sonuk = true, tikla = { hep = !hep })
        ((if (hep) biten else emptyList()) + kalan).forEach { x -> val gecti = dk >= x.bit; val simdi = !gecti && dk >= x.bas
            CizgiSatir(x.ad, if (simdi) "${x.bit - dk} dk kaldı" else "", alt = x.ust, vurgu = simdi, sonuk = gecti || x.bitti, tikla = x.ac) {
                if (gecti || x.bitti) Icon(Icons.Rounded.Check, "Bitti", Modifier.size(20.dp), tint = Tz.yosun)
                else if (x.odak) GenisDugme("Odak", Modifier.padding(start = 10.dp), Tz.cizgi, Tz.krem, 44) { x.calis?.invoke() ?: Nav.tab(Route.Focus(x.gorev)) } } } }
    }
}

@Composable
fun OkulScreen() {
    val n = simdi(); val v = Okul.veri; val k = Store.data.okul; val ctx = LocalContext.current; val scope = rememberCoroutineScope(); var yuk by remember { mutableStateOf(false) }
    val sinav = OkulHesap.sinavlar(v, n, k.gecti).firstOrNull(); var ad by rememberSaveable { mutableStateOf("") }; val d = v.dersler.firstOrNull { it.ad == ad } ?: v.dersler.firstOrNull { it.ad == sinav?.ders } ?: v.dersler.firstOrNull(); var sec by remember { mutableStateOf(false) }
    Sayfa("Okul", sag = { YuvarlakDugme(Icons.Rounded.Refresh, "Yenile", yazi = if (yuk) Tz.turuncu else Tz.krem) { if (!yuk) { yuk = true; scope.launch { val ok = withContext(Dispatchers.IO) { val a = Okul.yenile(ctx, true); val b = Hava.yenile(ctx, 0); Widgets.refreshAll(ctx); a || b }; yuk = false; Snack.show(if (ok) "Güncellendi" else "Bağlanılamadı, eldeki bilgiler duruyor") } } } }) {
        if (d != null) NotKarti(d.ad) { sec = true }
        if (sinav != null) Kart(Tz.kart, Modifier.padding(top = 12.dp).gir(1), yatay = 20, tikla = { Nav.go(Route.Finaller) }) { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Baslik("Finaller", boy = 27, renk = Tz.krem); Yazi("${v.kisa(sinav.ders)}, ${sinav.at.dayOfMonth} ${Fmt.month(sinav.at.monthValue)}", 16, Tz.krem) }; Baslik(OkulHesap.gunKaldi(sinav.at, n).let { if (it == 0L) "bugün" else "$it gün" }, boy = 36, renk = Tz.krem) } }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { Karo("Çalışma planı", Icons.Rounded.EventNote, Modifier.weight(1f)) { Nav.go(Route.CalismaPlan) }; Karo("Ortalama", Icons.Rounded.QueryStats, Modifier.weight(1f)) { Nav.go(Route.Ortalama) } }
        Baslik("Dersler", Modifier.padding(4.dp, 18.dp, 4.dp, 8.dp), 27)
        Kart(Tz.kart, yatay = 18, dikey = 6) { v.dersler.forEach { x -> DersSatiri(x, k, x.ad == d?.ad) { ad = x.ad } } }
        Baslik("Devamsızlık", Modifier.padding(4.dp, 18.dp, 4.dp, 4.dp), 27); Devamsizlik()
    }
    if (sec) Alttan({ sec = false }) { v.dersler.forEach { x -> Yazi(x.ad, 18, if (x.ad == d?.ad) Tz.turuncuAcik else Tz.krem, true, Modifier.fillMaxWidth().clickable { ad = x.ad; sec = false }.padding(vertical = 13.dp)) } }
}

/** Tek dersin not hesabı: vize, istenirse ödevler ve final; her birinin notu ve yüzdesi. */
@Composable
private fun NotKarti(ders: String, dersSec: () -> Unit) {
    val k = Store.data.okul; val n = OkulHesap.not(k, ders); var acik by remember(ders) { mutableStateOf<String?>(null) }
    fun yaz(f: (DersNot) -> DersNot) = Okul.kaydet { it.copy(notlar = it.notlar + (ders to f(OkulHesap.not(it, ders)))) }
    val t = OkulHesap.toplam(n); val g = OkulHesap.gereken(n, k.gecme, k.baraj); val eksik = n.odev.any { it.not == null && it.yuzde > 0 }; val vizeYok = n.vize == null && n.vizeYuzde > 0
    Kart(Tz.kart, Modifier.gir(), yatay = 20, dikey = 18) {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(onClick = dersSec), verticalAlignment = Alignment.CenterVertically) { Yazi(ders, 17, Tz.krem, true, Modifier.weight(1f, false), 1); Icon(Icons.Rounded.ExpandMore, "Ders seç", tint = Tz.krem) }
        if (k.bagil) BagilOzet(n, Okul.bagil(ders)) else {
        val gecti = OkulHesap.gecti(n, k.gecme, k.baraj); val barajda = t != null && t >= k.gecme * 100 && !gecti
        Row(verticalAlignment = Alignment.Bottom) {
            Yazi(when { vizeYok -> "Vize notunu yaz"; t != null -> if (gecti) "Geçtin, ortalaman" else if (barajda) "Ortalaman yetiyor ama finalden en az ${k.baraj} gerekiyor" else "Ortalaman, geçme notunun altında"; g!! > 100 -> "Final tek başına yetmiyor"; else -> "Geçmek için finalden en az" }, 17, Tz.krem, modifier = Modifier.weight(1f).padding(bottom = 10.dp))
            Baslik(when { vizeYok -> "–"; t != null -> OkulHesap.ortalamaYazi(t); g!! > 100 -> "100+"; else -> "$g" }, boy = 84, renk = when { vizeYok -> Tz.yosun; t != null -> if (gecti) Tz.orman else Tz.kirmizi; g!! >= 70 -> Tz.kirmizi; g >= 50 -> Tz.kiremit; else -> Tz.orman }) }
        }
        // yüzdelerin yolu: her parçanın genişliği payıdır
        Row(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(12.dp).clip(CircleShape)) { (listOf(n.vizeYuzde to Tz.kor) + n.odev.map { it.yuzde to Tz.sari } + (n.finYuzde to Tz.tepe1)).forEach { (y, r) -> if (y > 0) Box(Modifier.weight(y.toFloat()).fillMaxHeight().background(r)) } }
        NotSatiri("Vize", Tz.kor, n.vizeYuzde, n.vize, { acik = "v" }) { x -> yaz { it.copy(vize = x) } }
        n.odev.forEach { o -> key(o.id) { NotSatiri(o.ad, Tz.sari, o.yuzde, o.not, { acik = o.id }) { x -> yaz { d -> d.copy(odev = d.odev.map { if (it.id == o.id) it.copy(not = x) else it }) } } } }
        NotSatiri("Final", Tz.tepe1, n.finYuzde, n.fin, { acik = "f" }) { x -> yaz { it.copy(fin = x) } }
        if (k.bagil) Row(Modifier.padding(vertical = 4.dp).fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).clickable { acik = "s" }, verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Yazi("Sınıf", 18, Tz.krem, true); Yazi(when { n.cansiz -> "Bu derste çan yok"; n.ort == null -> "Ortalama açıklanınca yaz"; else -> "Ortalama ${sayi(n.ort)}" + (n.ss?.let { ", sapma ${sayi(it)}" } ?: ", sapma yok") }, 15, Tz.kremYazi) }; Icon(Icons.Rounded.ChevronRight, "Sınıf bilgisi", tint = Tz.krem) }
        if (!k.bagil && t == null && !vizeYok && g == k.baraj) Yazi("Finalden en az ${k.baraj} almak zorunlu", 14, Tz.kremYazi, modifier = Modifier.padding(top = 4.dp))
        if (eksik && !vizeYok) Yazi("Notu yazılmayan ödev şimdilik 0 sayılıyor", 14, Tz.kiremit, true, Modifier.padding(top = 4.dp))
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GenisDugme("Ödev ekle", Modifier.weight(1f), Tz.turuncu, Tz.zemin, 48, n.odev.sumOf { it.yuzde } < 100) { val o = Odev(ad = if (n.odev.isEmpty()) "Ödev" else "Ödev ${n.odev.size + 1}"); yaz { it.odevYaz(o) }; acik = o.id }
            GenisDugme(if (k.bagil) "Bağıl sistem" else "Geçme notu ${k.gecme}", Modifier.weight(1f), Tz.cizgi, Tz.krem, 48) { acik = "g" } }
    }
    acik?.let { a -> Alttan({ acik = null }) { val o = n.odev.firstOrNull { it.id == a }
        when {
            a == "s" -> SinifBilgisi(n) { f -> yaz(f) }
            a == "g" -> { Baslik("Not sistemi", boy = 30); Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(true to "Bağıl (çan)", false to "Mutlak").forEach { (b, y) -> GenisDugme(y, Modifier.weight(1f), if (k.bagil == b) Tz.turuncu else Tz.cizgi, if (k.bagil == b) Tz.zemin else Tz.krem, 48) { Okul.kaydet { it.copy(bagil = b) } } } } }
        }
        if (a == "g" && k.bagil) BagilKurallari()
        when {
            a == "g" && !k.bagil -> { Baslik("Geçme notu", boy = 30); Secenek(k.gecme, listOf(50, 55, 60, 65), "") { x -> Okul.kaydet { it.copy(gecme = x.coerceIn(0, 100)) } }; Baslik("Finalden en az", boy = 30); Secenek(k.baraj, listOf(0, 45, 50, 60), "") { x -> Okul.kaydet { it.copy(baraj = x.coerceIn(0, 100)) } } }
            a == "g" || a == "s" -> {}
            a == "v" -> { Baslik("Vizenin yüzdesi", boy = 30); Yazi("Değişen pay finale geçer. Final: %${n.finYuzde}", 16, Tz.soluk); Secenek(n.vizeYuzde, listOf(20, 30, 40, 50), "%") { x -> yaz { it.vizeYuzdesi(x) } } }
            a == "f" -> { Baslik("Finalin yüzdesi", boy = 30); Yazi("Değişen pay vizeye geçer. Vize: %${n.vizeYuzde}", 16, Tz.soluk); Secenek(n.finYuzde, listOf(40, 50, 60, 70), "%") { x -> yaz { it.finYuzdesi(x) } } }
            o != null -> { Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Tz.kart).padding(18.dp, 12.dp)) { SadeAlan(o.ad, { y -> yaz { d -> d.copy(odev = d.odev.map { if (it.id == a) it.copy(ad = y.take(40)) else it }) } }, "Ödevin adı", Modifier.fillMaxWidth(), 20, tekSatir = true, kalin = true) }
                Yazi("Ödevin payı vizeden düşer. Vize: %${n.vizeYuzde}, final: %${n.finYuzde}", 16, Tz.soluk, modifier = Modifier.padding(top = 12.dp)); Secenek(o.yuzde, listOf(5, 10, 15, 20), "%") { x -> yaz { it.odevYaz(o.copy(yuzde = x)) } }
                GenisDugme("Ödevi sil", Modifier.fillMaxWidth().padding(top = 6.dp), Tz.kirmizi, Tz.zemin, 48) { val eski = n; acik = null; yaz { it.odevSil(a) }; Snack.show("${o.ad} silindi") { yaz { eski } } } }
        }
        GenisDugme("Tamam", Modifier.fillMaxWidth().padding(top = 10.dp)) { acik = null } } }
}

@Composable
private fun NotSatiri(ad: String, renk: Color, yuzde: Int, not: Int?, yuzdeSec: () -> Unit, yaz: (Int?) -> Unit) =
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(renk)); Yazi(ad.ifBlank { "Ödev" }, 18, Tz.krem, true, Modifier.padding(start = 10.dp, end = 8.dp).weight(1f), 1)
        Row(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(Tz.cizgi).clickable(onClickLabel = "$ad yüzdesini seç", onClick = yuzdeSec).padding(start = 12.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) { Yazi("%$yuzde", 17, Tz.krem, true, satir = 1); Icon(Icons.Rounded.ExpandMore, null, Modifier.size(20.dp), tint = Tz.krem) }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.width(74.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(Tz.cizgi).padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
            SadeAlan(not?.toString() ?: "", { s -> val c = s.filter(Char::isDigit); if (c.isEmpty()) yaz(null) else c.toIntOrNull()?.takeIf { it <= 100 }?.let(yaz) }, "Not", boy = 20, tekSatir = true, sayi = true, kalin = true) }
    }

private fun sayi(d: Double) = if (d % 1.0 == 0.0) "${d.toInt()}" else String.format(TR, "%.1f", d)

/** Bağıl sistemde kartın üst kısmı: gereken final ve notun hangi bölgede kaldığı. */
@Composable
private fun BagilOzet(n: DersNot, b: BagilDurum) {
    val k = Okul.veri.bagil; val t = OkulHesap.toplam(n); val hedef = b.can ?: b.kesin
    val (yazi, renk) = when (b.hal) {
        BagilHal.VIZE_YOK -> "Vize notunu yaz" to Tz.yosun
        BagilHal.BEKLIYOR -> (if (b.can != null) "Çanla geçmek için finalden en az" else if (n.cansiz) "Geçmek için finalden en az" else "Çana bakmadan geçmek için finalden en az") to (hedef ?: 0).let { if (it >= 70) Tz.kirmizi else if (it >= 50) Tz.kiremit else Tz.orman }
        BagilHal.GECTI -> "Geçtin, ham notun" to Tz.orman
        BagilHal.BARAJ -> "Final ${k.baraj}'in altında, kaldın. Ham notun" to Tz.kirmizi
        BagilHal.HAM -> "Ham not ${k.ham}'ın altında, çana girmiyor" to Tz.kirmizi
        BagilHal.KALDI -> "Çan yok, ${k.mutlak} gerekiyordu. Ham notun" to Tz.kirmizi
        BagilHal.CANDA -> "Çana girdin, harfin sınıfa bağlı. Ham notun" to Tz.kiremit
        BagilHal.CAN_GECTI -> "Çanla geçtin, T puanın" to Tz.orman
        BagilHal.CAN_KALDI -> "Çan yetmedi, T puanın" to Tz.kirmizi
    }
    Row(verticalAlignment = Alignment.Bottom) {
        Yazi(yazi, 17, Tz.krem, modifier = Modifier.weight(1f).padding(end = 8.dp, bottom = 10.dp))
        Baslik(when (b.hal) { BagilHal.VIZE_YOK -> "–"; BagilHal.BEKLIYOR -> if (hedef == null) "–" else if (hedef > 100) "100+" else "$hedef"; BagilHal.CAN_GECTI, BagilHal.CAN_KALDI -> sayi(b.t!!); else -> OkulHesap.ortalamaYazi(t!!) }, boy = 84, renk = renk)
    }
    if (b.hal == BagilHal.BEKLIYOR && b.giris != null && b.kesin != null) {
        val a = b.giris.coerceAtMost(100); val c = b.kesin.coerceIn(a, 100)
        Row(Modifier.padding(top = 6.dp).fillMaxWidth().height(26.dp).clip(RoundedCornerShape(9.dp))) { listOf(a to Tz.kirmizi, (c - a) to Tz.sari, (100 - c) to Tz.orman).forEach { (w, r) -> if (w > 0) Box(Modifier.weight(w.toFloat()).fillMaxHeight().background(r)) } }
        Yazi(when { b.giris > 100 -> "Finalden 100 alsan da çana girmiyor"; c >= 100 && b.kesin > 100 -> "Final $a altı kalır, $a ve üstü çana girer"; c == a -> "Final $a altı kalır, $a ve üstü geçer"; else -> "Final $a altı kalır, $a ile ${c - 1} arası çana bağlı, $c ve üstü geçer" }, 15, Tz.krem, modifier = Modifier.padding(top = 6.dp))
        if (b.orta != null && b.can == null) Yazi(if (b.orta > 100) "Sınıf ortalamasını final tek başına yakalatmıyor" else "Sınıf ortalamasını yakalamak için (T 50) finalden ${b.orta}", 15, Tz.kiremit, true, Modifier.padding(top = 4.dp))
    }
    if (b.hal == BagilHal.CANDA && b.t != null) Yazi("T puanın ${sayi(b.t)}. C2 sınırını Bağıl sistem'e yazarsan sonucu söylerim.", 15, Tz.kiremit, true, Modifier.padding(top = 4.dp))
    Spacer(Modifier.height(6.dp))
}

/** Bütün dersler tek bakışta: vize ve finalden gereken. */
@Composable
private fun DersSatiri(d: Ders, k: OkulKayit, secili: Boolean, sec: () -> Unit) {
    val n = OkulHesap.not(k, d.ad); val b = Okul.bagil(d.ad); val g = OkulHesap.gereken(n, k.gecme, k.baraj); val t = OkulHesap.toplam(n)
    val (y, r) = if (!k.bagil) when { n.vize == null -> "vize yok" to Tz.yosun; t != null -> if (OkulHesap.gecti(n, k.gecme, k.baraj)) "geçtin" to Tz.yesil else "kaldın" to RC.Red; else -> "final ${g?.let { if (it > 100) "100+" else "$it" }}" to Tz.krem }
    else when (b.hal) { BagilHal.VIZE_YOK -> "vize yok" to Tz.yosun; BagilHal.BEKLIYOR -> (b.can?.let { "çanla ${if (it > 100) "100+" else "$it"}" } ?: b.giris?.let { "çan $it, kesin ${if ((b.kesin ?: 0) > 100) "100+" else "${b.kesin}"}" } ?: "final ${b.kesin ?: "–"}") to Tz.krem
        BagilHal.GECTI, BagilHal.CAN_GECTI -> "geçtin" to Tz.yesil; BagilHal.CANDA -> "çanda" to Tz.sari; else -> "kaldın" to RC.Red }
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clickable(onClick = sec), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Yazi(d.kisa, 17, if (secili) Tz.turuncuAcik else Tz.krem, true, satir = 1); Yazi(listOfNotNull(n.vize?.let { "Vize $it" }, n.fin?.let { "final $it" }, if (d.alttan) "alttan" else null).joinToString(", ").ifEmpty { "Not girilmedi" }, 14, Tz.soluk, satir = 1) }
        Yazi(y, 16, r, true, Modifier.padding(start = 10.dp), 1) }
}

@Composable
private fun OndalikAlan(ad: String, v: Double?, enCok: Double, yaz: (Double?) -> Unit) { var s by remember { mutableStateOf(v?.let { sayi(it) } ?: "") }
    Field(s, { x -> val c = x.replace('.', ',').filter { it.isDigit() || it == ',' }.take(5); val d = c.replace(',', '.').toDoubleOrNull(); if (c.isEmpty()) { s = c; yaz(null) } else if (d != null && d <= enCok) { s = c; yaz(d) } }, ad, number = true) }

@Composable
private fun ColumnScope.SinifBilgisi(n: DersNot, yaz: ((DersNot) -> DersNot) -> Unit) {
    Baslik("Sınıf bilgisi", boy = 30); Yazi("Ortalama ve sapma, finalden 35 ve ham nottan 40 barajını geçenlerden hesaplanır. Açıklanmadan önce tahmin yazıp deneyebilirsin.", 15, Tz.soluk, modifier = Modifier.padding(vertical = 8.dp))
    OndalikAlan("Ham not ortalaması", n.ort, 100.0) { x -> yaz { it.copy(ort = x) } }; Spacer(Modifier.height(8.dp)); OndalikAlan("Standart sapma", n.ss, 50.0) { x -> yaz { it.copy(ss = x) } }
    GenisDugme(if (n.cansiz) "Çan yok: açmak için dokun" else "Bu derste çan uygulanmıyor", Modifier.fillMaxWidth().padding(top = 12.dp), if (n.cansiz) Tz.turuncu else Tz.cizgi, if (n.cansiz) Tz.zemin else Tz.krem, 48) { yaz { it.copy(cansiz = !it.cansiz) } }
    Yazi("Sınıf 20 kişiden azsa, ortalama 80 ve üstüyse ya da sapma 0 ise çan uygulanmaz.", 14, Tz.soluk, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun ColumnScope.BagilKurallari() { val v = Okul.veri.bagil; val k = Store.data.okul
    listOf("Vize %40 ve final %60 toplanır, ham notun çıkar.", "Final ya da bütünleme en az ${v.baraj}, ham not en az ${v.ham} ise çana girersin.", "T = 10 × (ham not − ortalama) ÷ sapma + 50", "Geçmek için en az C2 (CC) gerekir, koşullu geçme yok.", "Çan notunu düşürmez: mutlak harfin yüksekse o geçerli.", "Bütünlemede finalin ortalaması ve sapması kullanılır.").forEach { Yazi("•  $it", 16, modifier = Modifier.padding(vertical = 3.dp)) }
    Baslik("C2 için T puanı", Modifier.padding(top = 12.dp), 30); Yazi(if (k.gecmeT ?: v.gecmeT == null) "Yönergedeki tabloda yazıyor, elimizde henüz yok. Öğrenince yaz, çanla geçip geçmediğini hesaplarım." else "T puanın bu sayıya ulaşınca geçersin.", 15, Tz.soluk)
    OndalikAlan("T sınırı", (k.gecmeT ?: v.gecmeT)?.toDouble(), 100.0) { x -> Okul.kaydet { it.copy(gecmeT = x?.toInt()) } }
}

/** Hazır değerler ve 1'er artırıp azaltma. */
@Composable
private fun Secenek(v: Int, hazir: List<Int>, on: String, sec: (Int) -> Unit) = Column(Modifier.padding(vertical = 12.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) { YuvarlakDugme(Icons.Rounded.Remove, "Azalt", boy = 56) { sec(v - 1) }; Baslik("$on$v", Modifier.widthIn(min = 150.dp).wrapContentWidth(), 64); YuvarlakDugme(Icons.Rounded.Add, "Artır", boy = 56) { sec(v + 1) } }
    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { hazir.forEach { h -> GenisDugme("$on$h", Modifier.weight(1f), if (h == v) Tz.turuncu else Tz.cizgi, if (h == v) Tz.zemin else Tz.krem, 48) { sec(h) } } }
}

@Composable
fun FinalEkrani() {
    val n = simdi(); val v = Okul.veri; val l = OkulHesap.sinavlar(v, n, Store.data.okul.gecti); val f = l.filter { !it.but }; val b = l.filter { it.but }
    LazyColumn(Modifier.fillMaxSize().arazi(), contentPadding = PaddingValues(bottom = 28.dp)) {
        item { Row(Modifier.statusBarsPadding().padding(24.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) { Baslik("Finaller", Modifier.weight(1f), 44); Yazi("${f.size} sınav", 17, Tz.soluk) } }
        if (l.isEmpty()) item { Yazi("Sınav kalmadı. Yeni dönemin sınavları eklenince burada görünür.", 18, Tz.soluk, modifier = Modifier.padding(24.dp)) }
        val satir: @Composable (Int, SinavAn, Color) -> Unit = { i, x, c -> val g = OkulHesap.gunKaldi(x.at, n); val ilk = x == l.first()
            Row(Modifier.padding(horizontal = 16.dp, vertical = 3.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (ilk) Tz.panel else Tz.kart).heightIn(min = 68.dp).padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).gir(i.coerceAtMost(8))) { Yazi(v.kisa(x.ders), 18, if (ilk) Tz.panelYazi else Tz.krem, true, satir = 1); Yazi("${x.at.dayOfMonth} ${Fmt.month(x.at.monthValue).take(3)} ${Fmt.time(x.at.hour * 60 + x.at.minute)}, salon ${x.salon}", 14, if (ilk) Tz.panelSoluk else Tz.soluk, satir = 1) }
                if (x.but) TextButton(onClick = { Okul.kaydet { it.copy(gecti = it.gecti + x.ders) }; Snack.show("${v.kisa(x.ders)} geçildi") { Okul.kaydet { it.copy(gecti = it.gecti - x.ders) } } }) { Text("Geçtim", color = if (ilk) Tz.panelYazi else c) }
                Baslik(if (g == 0L) "bugün" else "$g gün", boy = 27, renk = if (ilk) Tz.panelYazi else Tz.krem) } }
        itemsIndexed(f, key = { _, x -> "f" + x.ders }) { i, x -> satir(i, x, Tz.turuncu) }
        if (b.isNotEmpty()) item { Column(Modifier.padding(24.dp, 14.dp)) { Baslik("Bütünlemeler", boy = 31); Yazi("Geçtiğin dersi işaretle, listeden ve widget'tan kalksın.", 15, Tz.soluk) } }
        itemsIndexed(b, key = { _, x -> "b" + x.ders }) { i, x -> satir(i, x, Tz.gok) }
    }
}

@Composable
private fun Devamsizlik() {
    val v = Okul.veri; val k = Store.data.okul; var duzen by remember { mutableStateOf<Ders?>(null) }
    val zorunlu = v.dersler.filter { !it.alttan || it.ad in k.hak }; val alttan = v.dersler - zorunlu.toSet()
    zorunlu.forEach { d -> val yok = k.yok[d.ad] ?: 0; val hak = Okul.hak(d.ad); val kal = hak - yok; val c = when { kal <= 0 -> RC.Red; kal <= d.saat -> Tz.turuncuAcik; else -> Tz.gok }
        Column(Modifier.padding(4.dp, 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f).clickable { duzen = d }) { Yazi(d.ad, 17, kalin = true, satir = 1); Yazi(when { kal < 0 -> "Hakkını ${-kal} saat aştın"
            kal == 0 -> "Hakkın bitti"; kal < d.saat -> "$kal saat hakkın var, bir haftaya yetmez"
            else -> "$kal saat hakkın var, ${kal / d.saat} hafta" }, 15, c, true) }
                YuvarlakDugme(Icons.Rounded.Remove, "${d.ad} bir saat azalt", boy = 40, yazi = if (yok > 0) Tz.krem else Tz.yosun) { if (yok > 0) Okul.yokEkle(d.ad, -1) }; Baslik("$yok", Modifier.widthIn(min = 40.dp).padding(horizontal = 8.dp), 26); YuvarlakDugme(Icons.Rounded.Add, "${d.ad} bir saat ekle", boy = 40) { Okul.yokEkle(d.ad, 1) } }
            Spacer(Modifier.height(8.dp)); Cubuk(if (hak <= 0) 1f else yok.toFloat() / hak, c) } }
    if (alttan.isNotEmpty()) Kart(Tz.kart, Modifier.padding(top = 10.dp)) { Yazi("Alttan alınanlar", 17, kalin = true); Yazi("Devamını daha önce aldıysan yoklama sayılmaz. Devamsızlıktan kaldığın ders varsa dokun, takip edeyim.", 15, Tz.soluk)
        FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { alttan.forEach { d -> Etiket(v.kisa(d.ad), Tz.cizgi, Tz.krem) { Okul.kaydet { it.copy(hak = it.hak + (d.ad to OkulHesap.hak(d.saat))) } } } } }
    Yazi("Hak: 15 haftanın %30'u, ders saati olarak. Raporlu gün de sayılır. Dersin hakkı farklıysa adına dokunup düzelt.", 14, Tz.soluk, modifier = Modifier.padding(4.dp, 8.dp))
    duzen?.let { d ->
        var t by remember(d) { mutableStateOf(Okul.hak(d.ad).toString()) }
        AlertDialog(onDismissRequest = { duzen = null }, title = { Text(d.ad) }, text = { Field(t, { t = it.filter(Char::isDigit).take(3) }, "Devamsızlık hakkı (saat)", number = true) },
            confirmButton = { TextButton(onClick = { t.toIntOrNull()?.let { h -> Okul.kaydet { it.copy(hak = it.hak + (d.ad to h)) } }; duzen = null }) { Text("Kaydet") } },
            dismissButton = { TextButton(onClick = { Okul.kaydet { it.copy(hak = it.hak - d.ad) }; duzen = null }) { Text("Hesaplanana dön") } })
    }
}

@Composable
fun YemekEkrani() {
    val bugun = simdi().toLocalDate(); val v = Okul.veri; var ek by rememberSaveable { mutableIntStateOf(0) }; val gun = bugun.plusDays(ek.toLong()); val biter = OkulHesap.menuBiter(v, bugun); val ders = OkulHesap.dersler(v, gun).firstOrNull { it.bas >= 12 * 60 }; 
    Sayfa("Yemek", "${gun.dayOfMonth} ${Fmt.month(gun.monthValue)} ${Fmt.dow(gun)}", { YuvarlakDugme(Icons.Rounded.ChevronLeft, "Önceki gün", boy = 44) { ek-- }; Spacer(Modifier.width(8.dp)); YuvarlakDugme(Icons.Rounded.ChevronRight, "Sonraki gün", boy = 44) { ek++ } }) {
        repeat(3) { i -> val l = OkulHesap.yemek(v, gun, i)
            Column(Modifier.padding(bottom = 10.dp).gir(i).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Tz.kart).padding(18.dp, 16.dp)) { Row { Baslik(listOf("Kahvaltı", "Öğle", "Akşam")[i], Modifier.weight(1f), 28); Yazi(if (i != 1) "Yurt" else "Okul" + (ders?.let { ", ${Fmt.time(it.bas)} dersinden önce" } ?: ""), 15, Tz.soluk) }
                Yazi(if (l.isEmpty()) (if (i == 1 && gun.dayOfWeek.value > 5) "Hafta sonu okulda yemek yok" else "Bu günün listesi yok") else l.filter { !it.startsWith("/") }.joinToString(", "), 18, modifier = Modifier.padding(top = 6.dp)); l.filter { it.startsWith("/") }.takeIf { it.isNotEmpty() }?.let { Yazi("ya da " + it.joinToString(", ") { x -> x.drop(1) }, 15, Tz.soluk) } } }
        Kart(Tz.kart, Modifier.gir(4), 22) { Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(10.dp).clip(CircleShape).background(if (biter < 0) Tz.sari else Tz.yesil))
            Column(Modifier.padding(start = 12.dp)) { Yazi(if (biter < 0) "Yeni liste bekleniyor" else "Menü güncel", 18, kalin = true); Yazi(if (biter < 0) "Yeni ayın listesini Claude'a at, buraya kendiliğinden gelir" else bugun.plusDays(biter).let { "Liste ${it.dayOfMonth} ${Fmt.month(it.monthValue)} gününe kadar yüklü" }, 15, Tz.soluk) } } }
    }
}

@Composable
fun HavaEkrani() {
    val h = Hava.veri; val bugun = simdi().toLocalDate()
    if (h == null) { Sayfa("Hava") { Kart(Tz.kart) { Yazi("Hava bilgisi yok. İnternet açıkken Okul sayfasından yenile.", 18, Tz.krem) } }; return }
    val g = h.gun(bugun); val islak = (g?.yagis ?: 0) >= 40; val ilk = OkulHesap.dersler(Okul.veri, bugun).firstOrNull { it.basla > LocalDateTime.now() }; val sonra = h.gunler.filter { it.gun > bugun }
    Column(Modifier.fillMaxSize().background(Tz.zemin).verticalScroll(rememberScrollState()).statusBarsPadding()) {
        Column(Modifier.padding(16.dp, 12.dp)) { Yazi("Diyarbakır", 17, kalin = true)
            BuyukBilgi("${h.simdi}°", Hava.ad(h.kod), (g?.let { ", en düşük ${it.enAz}°, yağış %${it.yagis}" } ?: ""), Modifier.padding(top = 14.dp), 72)
            Column(Modifier.padding(vertical = 10.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Tz.kart).padding(18.dp, 16.dp)) { Yazi(ilk?.let { "${Fmt.time(it.bas)} dersine çıkarken" } ?: "Dışarı çıkarken", 15, Tz.soluk); Baslik(when { h.kod in 71..77 -> "Kalın giyin, kar var"; islak -> "Şemsiyeni al"; (g?.enAz ?: 10) <= 0 -> "Kalın giyin, buz olabilir"; else -> "Şemsiyeye gerek yok" }, boy = 32, renk = if (islak || h.kod in 71..77) Tz.turuncuAcik else Tz.krem); Yazi(sonra.firstOrNull { it.yagis >= 40 }?.let { "${Fmt.day(it.gun.toEpochDay())} yağış ihtimali %${it.yagis}" } ?: "Önümüzdeki günler kuru görünüyor", 16, Tz.soluk) }
            if (sonra.isNotEmpty()) Liste { sonra.take(6).forEach { x -> CizgiSatir(Fmt.dow(x.gun), "${x.enCok}° / ${x.enAz}°", alt = "${Hava.ad(x.kod)}, yağış %${x.yagis}") } }
            Yazi("Kaynak: Open-Meteo", 13, Tz.soluk, modifier = Modifier.padding(4.dp, 12.dp)) }
    }
}
