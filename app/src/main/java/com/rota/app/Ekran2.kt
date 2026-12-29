package com.rota.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalDateTime

private val renkler = listOf(Tz.turuncu, Tz.gok, Tz.yesil, Tz.sari, Color(0xFFE79AC0), Color(0xFFB9A4F0))
fun dersRengi(ad: String): Color = renkler[Okul.veri.dersler.indexOfFirst { it.ad == ad }.coerceAtLeast(0) % renkler.size]
private fun ond(d: Double) = String.format(TR, "%.2f", d)

/** Dilimi başlatır: odak ekranı 50 dakikaya ayarlı açılır. */
fun dilimBasla(x: Dilim) { if (!Odak.suruyor && FocusState.paused == 0L) { FocusState.taskId = null; FocusState.planned = x.dk; FocusState.phase = "focus" }; Nav.tab(Route.Focus()) }

@Composable
fun CalismaEkrani() {
    val c = Store.data.calisma; val v = Okul.veri; val n = simdi(); val g = n.toLocalDate().toEpochDay(); val ctx = LocalContext.current
    var konu by remember { mutableStateOf<String?>(null) }; var sure by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { CalismaPlani.kontrol() }
    val sinavlar = remember(v, n.toLocalDate(), Store.data.okul.gecti) { OkulHesap.sinavlar(v, n, Store.data.okul.gecti).distinctBy { it.ders } }
    fun kur(f: (Calisma) -> Calisma = { it }) { Store.update { it.copy(calisma = f(it.calisma)) }; CalismaPlani.yenile(); Reminders.rescheduleAll(ctx) }
    Sayfa("Çalışma planı", if (c.acik) "Günde en çok ${Fmt.dur(c.gunluk)}" else null, { if (c.acik) YuvarlakDugme(Icons.Rounded.Tune, "Günlük süre", boy = 44) { sure = true } }) {
        if (sinavlar.isEmpty()) { Yazi("Önünde sınav yok. Yeni sınavlar gelince plan buradan kurulur.", 18, Tz.soluk); return@Sayfa }
        if (!c.acik) {
            Kart(Tz.krem, Modifier.gir(), yatay = 22, dikey = 20) { Baslik("${sinavlar.size} sınav, ${OkulHesap.gunKaldi(sinavlar.first().at, n)} gün", boy = 38, renk = Tz.zemin)
                Yazi("Derslerin, işlerin ve öğünler dışındaki boş saatlere 50 dakikalık çalışmalar yerleştiririm. Notu zayıf ve sınavı yakın ders öne geçer. Kaçırdığın gün kalan günlere yayılır.", 17, Tz.zemin, modifier = Modifier.padding(vertical = 10.dp))
                GenisDugme("Planı kur", Modifier.fillMaxWidth(), Tz.zemin, Tz.krem) { kur { it.copy(acik = true) } } }
            return@Sayfa
        }
        val top = c.dilimler.size; val bit = c.dilimler.count { it.bitti }
        Kart(Tz.krem, Modifier.gir(), yatay = 20, dikey = 16) { Row(verticalAlignment = Alignment.Bottom) { Yazi("Tamamlanan", 17, Tz.zemin, true, Modifier.weight(1f).padding(bottom = 8.dp)); Baslik("%${if (top == 0) 0 else bit * 100 / top}", boy = 58, renk = Tz.zemin) }
            Cubuk(if (top == 0) 0f else bit.toFloat() / top, Tz.kor, Tz.kremCizgi, 14); Yazi("$bit / $top çalışma", 15, Tz.kremYazi, modifier = Modifier.padding(top = 6.dp)) }
        Row(Modifier.padding(vertical = 14.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) { sinavlar.forEachIndexed { i, s -> val l = c.dilimler.filter { it.ders == s.ders }; val haric = s.ders in c.haric
            Column(Modifier.width(148.dp).gir(i.coerceAtMost(4)).clip(RoundedCornerShape(20.dp)).background(Tz.kart).clickable(onClickLabel = "Konuları yaz") { konu = s.ders }.padding(14.dp, 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(12.dp).clip(CircleShape).background(dersRengi(s.ders))); Yazi(v.kisa(s.ders), 16, kalin = true, satir = 1, modifier = Modifier.padding(start = 8.dp)) }
                Yazi(OkulHesap.gunKaldi(s.at, n).let { if (it == 0L) "Bugün" else "$it gün sonra" }, 14, Tz.soluk); Yazi(if (haric) "Planda yok" else Fmt.dur(l.sumOf { it.dk }), 16, dersRengi(s.ders), true)
                Yazi(c.konular[s.ders].orEmpty().let { k -> if (k.isEmpty()) "Konu ekle" else "${k.count { it.bitti }} / ${k.size} konu" }, 14, Tz.soluk) } } }
        var gosterilen by rememberSaveable { mutableIntStateOf(5) }; val gunler = c.dilimler.filter { it.gun >= g }.groupBy { it.gun }.toSortedMap()
        if (gunler[g] == null) Yazi("Bugüne çalışma düşmedi.", 17, Tz.soluk, modifier = Modifier.padding(4.dp))
        gunler.entries.take(gosterilen).forEach { (gun, l) -> val d = LocalDate.ofEpochDay(gun); val s = sinavlar.filter { it.at.toLocalDate() == d }
            Row(Modifier.padding(4.dp, 14.dp, 4.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) { Baslik(if (gun == g) "Bugün" else if (gun == g + 1) "Yarın" else "${Fmt.dow(d)}, ${d.dayOfMonth} ${Fmt.month(d.monthValue)}", Modifier.weight(1f), 27); if (s.isNotEmpty()) Etiket(s.joinToString { v.kisa(it.ders) } + " sınavı", Tz.turuncu) }
            l.forEach { x -> DilimSatiri(x, gun == g) } }
        if (gunler.size > gosterilen) GenisDugme("Sonraki günler", Modifier.fillMaxWidth().padding(top = 12.dp), Tz.kart, Tz.krem, 48) { gosterilen += 7 }
        GenisDugme("Planı baştan dağıt", Modifier.fillMaxWidth().padding(top = 12.dp), Tz.kart, Tz.krem, 48) { kur(); Snack.show("Plan yeniden dağıtıldı") }
        GenisDugme("Planı kapat", Modifier.fillMaxWidth().padding(top = 8.dp), Color.Transparent, Tz.soluk, 48) { val eski = Store.data.calisma; Store.update { it.copy(calisma = it.calisma.copy(acik = false)) }; Reminders.rescheduleAll(ctx); Snack.show("Plan kapandı") { Store.update { it.copy(calisma = eski) } } }
    }
    if (sure) Alttan({ sure = false }) { Baslik("Günde en çok", boy = 30); Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(2, 3, 4, 5, 6, 8).forEach { x -> val sec = c.gunluk == x * 50; GenisDugme("$x", Modifier.weight(1f), if (sec) Tz.turuncu else Tz.cizgi, if (sec) Tz.zemin else Tz.krem, 52) { kur { it.copy(gunluk = x * 50) } } } }; Yazi("50 dakikalık ${c.gunluk / 50} çalışma, toplam ${Fmt.dur(c.gunluk)}. Aralarda 10 dakika mola var.", 16, Tz.soluk); GenisDugme("Tamam", Modifier.fillMaxWidth().padding(top = 14.dp)) { sure = false } }
    konu?.let { ders -> Alttan({ konu = null }) { val l = c.konular[ders].orEmpty(); var yeni by remember(ders) { mutableStateOf("") }; val haric = ders in c.haric
        fun yaz(x: List<Konu>) = kur { it.copy(konular = it.konular + (ders to x)) }
        fun ekle() { val e = yeni.split(',', '\n').map { it.trim() }.filter { it.isNotBlank() }; if (e.isNotEmpty()) { yaz(l + e.map { Konu(it.take(60)) }); yeni = "" } }
        Baslik(ders, boy = 30); Yazi("Sınavda çıkacak konuları sırayla yaz, virgülle ayırabilirsin.", 16, Tz.soluk, modifier = Modifier.padding(vertical = 6.dp))
        l.forEachIndexed { i, k -> Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { Checkbox(k.bitti, { b -> yaz(l.mapIndexed { j, x -> if (j == i) x.copy(bitti = b) else x }) }); Text(k.ad, Modifier.weight(1f), color = if (k.bitti) Tz.soluk else Tz.krem, textDecoration = if (k.bitti) TextDecoration.LineThrough else null); IconButton({ yaz(l.filterIndexed { j, _ -> j != i }) }) { Icon(Icons.Rounded.Close, "${k.ad} konusunu sil", tint = Tz.soluk) } } }
        Field(yeni, { yeni = it }, "Konular", singleLine = false); GenisDugme("Konu ekle", Modifier.fillMaxWidth().padding(top = 10.dp), acik = yeni.isNotBlank()) { ekle() }
        GenisDugme(if (haric) "Bu dersi plana al" else "Bu derse çalışmayacağım", Modifier.fillMaxWidth().padding(top = 8.dp), Tz.cizgi, Tz.krem, 48) { kur { it.copy(haric = if (haric) it.haric - ders else it.haric + ders) }; konu = null } } }
}

@Composable
private fun DilimSatiri(x: Dilim, bugun: Boolean) = Row(Modifier.padding(vertical = 4.dp).fillMaxWidth().heightIn(min = 68.dp).clip(RoundedCornerShape(20.dp)).background(Tz.kart), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.width(8.dp).height(68.dp).background(dersRengi(x.ders)))
    if (bugun) Box(Modifier.size(52.dp).clip(CircleShape).clickable(role = Role.Checkbox, onClickLabel = if (x.bitti) "Geri al" else "Bitti") { CalismaPlani.bitir(x.id, !x.bitti) }, contentAlignment = Alignment.Center) { Box(Modifier.size(26.dp).then(if (x.bitti) Modifier.background(Tz.turuncu, CircleShape) else Modifier.border(2.5.dp, Tz.yosun, CircleShape)), contentAlignment = Alignment.Center) { if (x.bitti) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = Tz.zemin) } } else Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f).padding(vertical = 8.dp)) { Yazi("${Fmt.time(x.bas)} – ${Fmt.time(x.bas + x.dk)}", 14, Tz.soluk); Yazi(Okul.veri.kisa(x.ders), 18, if (x.bitti) Tz.soluk else Tz.krem, true, satir = 1); Yazi(x.konu, 15, Tz.soluk, satir = 2) }
    if (bugun && !x.bitti) { GenisDugme("Başla", renk = Tz.gok, yazi = Tz.gece, boy = 44) { dilimBasla(x) }; Spacer(Modifier.width(14.dp)) }
}

// ============================ Dönem ortalaması ============================
@Composable
fun OrtalamaEkrani() {
    val k = Store.data.okul; val o = Store.data.ort; val l = Okul.veri.dersler; var kredi by remember { mutableStateOf(false) }
    fun yaz(f: (OrtKayit) -> OrtKayit) = Store.update { it.copy(ort = f(it.ort)) }
    val donem = Ortalama.donem(k, o, l); val genel = Ortalama.genel(k, o, l); val ger = Ortalama.gereken(k, o, l); val acik = l.any { !Ortalama.kesin(k, it) }
    Sayfa("Ortalama", "Notları kaydır, sonucu gör") {
        Kart(Tz.krem, Modifier.gir(), yatay = 20, dikey = 18) {
            Row(verticalAlignment = Alignment.Bottom) { Yazi("Dönem ortalaman", 17, Tz.zemin, true, Modifier.weight(1f).padding(bottom = 14.dp)); Baslik(donem?.let(::ond) ?: "–", boy = 84, renk = when { donem == null -> Tz.yosun; donem >= o.hedef -> Tz.orman; donem >= 2 -> Tz.kiremit; else -> Tz.kirmizi }) }
            Canvas(Modifier.fillMaxWidth().height(22.dp).padding(vertical = 3.dp)) { val h = size.height; drawRoundRect(Tz.kremCizgi, cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2)); if (donem != null) drawRoundRect(Tz.kor, size = Size((size.width * donem / 4).toFloat().coerceAtLeast(h), h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2)); val x = (size.width * o.hedef / 4).toFloat(); drawLine(Tz.zemin, Offset(x, -4f), Offset(x, h + 4f), 4.dp.toPx()) }
            if (genel != null) Yazi("Genel ortalaman ${ond(genel)} olur", 17, Tz.zemin, true, Modifier.padding(top = 6.dp)) }
        Row(Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Tz.kart).padding(18.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Yazi("Hedefin", 18, kalin = true)
            Yazi(when { !acik -> if ((donem ?: 0.0) >= o.hedef) "Hedefe ulaştın" else "Bütün notlar belli, hedef tutmadı"; ger == null -> "Kalan derslerin hepsi AA olsa da yetmiyor"; else -> "Kalan her dersten en az ${ger.second} (${ger.first})" }, 15, Tz.soluk) }
            YuvarlakDugme(Icons.Rounded.Remove, "Hedefi azalt", Tz.cizgi, boy = 44) { yaz { it.copy(hedef = (it.hedef - .1).coerceAtLeast(1.0)) } }; Baslik(ond(o.hedef), Modifier.padding(horizontal = 10.dp), 30); YuvarlakDugme(Icons.Rounded.Add, "Hedefi artır", Tz.cizgi, boy = 44) { yaz { it.copy(hedef = (it.hedef + .1).coerceAtMost(4.0)) } } }
        Spacer(Modifier.height(14.dp))
        l.forEach { d -> val kesin = Ortalama.kesin(k, d); val x = Ortalama.not(k, o, d); val h = x?.let(Ortalama::harf); val f = if (kesin || x == null) null else Ortalama.final(k, d, x)
            Column(Modifier.padding(vertical = 5.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Tz.kart).padding(18.dp, 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Yazi(d.kisa, 18, kalin = true, satir = 1); Yazi("Kredi ${Ortalama.kredi(o, d)}" + when { kesin -> ", not belli"; x == null -> ", tahminini kaydır"; f == null -> ""; f > 100 -> ", finalle ulaşılmıyor"; else -> ", finalden $f" }, 15, if ((f ?: 0) > 100) RC.Red else Tz.soluk) }
                    if (x != null) { Yazi("$x", 18, Tz.soluk, modifier = Modifier.padding(end = 12.dp)); Baslik(h!!.second, boy = 30, renk = if (h.third == 0.0) RC.Red else Tz.turuncuAcik) } }
                if (!kesin) Slider((x ?: 60).toFloat(), { y -> yaz { it.copy(tahmin = it.tahmin + (d.ad to y.toInt())) } }, valueRange = 30f..100f, colors = SliderDefaults.colors(thumbColor = Tz.turuncu, activeTrackColor = Tz.turuncu, inactiveTrackColor = Tz.cizgi)) } }
        GenisDugme("Krediler ve önceki dönemler", Modifier.fillMaxWidth().padding(top = 12.dp), Tz.kart, Tz.krem, 52) { kredi = true }
        Yazi("Katsayılar mutlak tabloya göre: AA 4, BA 3,5, BB 3, CB 2,5, CC 2. Kaldığın ders 0 sayılır. Çan harfini yükseltirse ortalaman bundan iyi çıkar.", 14, Tz.soluk, modifier = Modifier.padding(4.dp, 12.dp))
    }
    if (kredi) Alttan({ kredi = false }) { Baslik("Krediler", boy = 30); Yazi("Başta haftalık ders saatini yazdım. Transkriptinde farklıysa düzelt.", 15, Tz.soluk, modifier = Modifier.padding(vertical = 6.dp))
        l.forEach { d -> val x = Ortalama.kredi(o, d); Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) { Yazi(d.kisa, 17, kalin = true, modifier = Modifier.weight(1f)); YuvarlakDugme(Icons.Rounded.Remove, "${d.kisa} kredisini azalt", Tz.cizgi, boy = 44) { yaz { it.copy(kredi = it.kredi + (d.ad to (x - 1).coerceAtLeast(0))) } }; Baslik("$x", Modifier.widthIn(min = 48.dp).wrapContentWidth(), 26); YuvarlakDugme(Icons.Rounded.Add, "${d.kisa} kredisini artır", Tz.cizgi, boy = 44) { yaz { it.copy(kredi = it.kredi + (d.ad to (x + 1).coerceAtMost(15))) } } } }
        Baslik("Önceki dönemler", Modifier.padding(top = 14.dp, bottom = 8.dp), 30); var a by remember { mutableStateOf(if (o.oncekiKredi > 0) "${o.oncekiKredi}" else "") }; var b by remember { mutableStateOf(if (o.oncekiOrt > 0) ond(o.oncekiOrt) else "") }
        Field(a, { y -> a = y.filter(Char::isDigit).take(3); yaz { it.copy(oncekiKredi = a.toIntOrNull() ?: 0) } }, "Toplam kredi", number = true); Spacer(Modifier.height(8.dp))
        Field(b, { y -> val t = y.replace('.', ',').filter { it.isDigit() || it == ',' }.take(4); val s = t.replace(',', '.').toDoubleOrNull(); if (t.isEmpty() || (s != null && s <= 4)) { b = t; yaz { it.copy(oncekiOrt = s ?: 0.0) } } }, "Genel ortalama (0–4)", number = true)
        GenisDugme("Tamam", Modifier.fillMaxWidth().padding(top = 14.dp)) { kredi = false } }
}

// ============================ Borç defteri ============================
@Composable
fun BorcEkrani() {
    val hep = Store.data.borc; val (al, ver) = BorcHesap.toplam(hep); val a = acilis(1100); val ctx = LocalContext.current; var yeni by remember { mutableStateOf<Borc?>(null) }; var form by remember { mutableStateOf(false) }
    val acik = BorcHesap.acik(hep).sortedWith(compareBy({ it.vade ?: Long.MAX_VALUE }, { it.day })); val biten = hep.filter { it.sil == null && it.odendi != null }.sortedByDescending { it.odendi }.take(20)
    Sayfa("Borçlar", sag = { YuvarlakDugme(Icons.Rounded.Add, "Borç ekle", Tz.turuncu, Tz.zemin) { yeni = null; form = true } }) {
        Kart(Tz.krem, Modifier.gir(), yatay = 20, dikey = 18) { Cizim(302f, 116f, Modifier.fillMaxWidth(), "Terazi: alacağın ${ButceHesap.tl(al)}, borcun ${ButceHesap.tl(ver)}") {
                val t = if (al + ver == 0.0) 0f else ((al - ver) / (al + ver)).toFloat() * a.value; val e = t * 20f; drawLine(Tz.zemin, Offset(151f, 22f), Offset(151f, 110f), 6f, StrokeCap.Round); drawLine(Tz.zemin, Offset(118f, 112f), Offset(184f, 112f), 6f, StrokeCap.Round); drawLine(Tz.zemin, Offset(56f, 30f + e), Offset(246f, 30f - e), 6f, StrokeCap.Round); drawCircle(Tz.zemin, 8f, Offset(151f, 28f))
                listOf(Triple(56f, 30f + e, Tz.orman), Triple(246f, 30f - e, Tz.kor)).forEach { (x, y, r) -> drawLine(Tz.zemin, Offset(x, y), Offset(x - 28f, y + 34f), 2.5f); drawLine(Tz.zemin, Offset(x, y), Offset(x + 28f, y + 34f), 2.5f); drawArc(r, 0f, 180f, true, Offset(x - 34f, y + 14f), Size(68f, 40f)) } }
            Row(Modifier.padding(top = 8.dp)) { Column(Modifier.weight(1f)) { Yazi("Alacağın", 15, Tz.orman, true); Baslik(ButceHesap.tl(al), boy = 34, renk = Tz.zemin) }; Column(horizontalAlignment = Alignment.End) { Yazi("Borcun", 15, Tz.kiremit, true); Baslik(ButceHesap.tl(ver), boy = 34, renk = Tz.zemin) } } }
        Spacer(Modifier.height(14.dp)); if (acik.isEmpty()) Yazi("Açık borç yok. Artıya bas ya da söyle: “Robin'e 200 TL borç verdim”", 17, Tz.soluk, modifier = Modifier.padding(4.dp))
        acik.forEachIndexed { i, b -> val gec = b.vade != null && b.vade < today()
            Row(Modifier.padding(vertical = 4.dp).gir(i.coerceAtMost(6)).fillMaxWidth().heightIn(min = 68.dp).clip(RoundedCornerShape(20.dp)).background(Tz.kart).combinedClickable(onLongClickLabel = "Seç", onLongClick = { Nav.go(Route.Secim("borc", b.id)) }) { yeni = b; form = true }.padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Yazi(b.kisi, 18, kalin = true, satir = 1); Yazi((if (b.ver) "Sana borçlu" else "Sen borçlusun") + (b.vade?.let { ", ${Fmt.day(it)}" } ?: "") + (if (b.not.isBlank()) "" else ", ${b.not}"), 15, if (gec) Tz.turuncuAcik else Tz.soluk, satir = 2) }
                Yazi(ButceHesap.tl(b.tutar), 18, if (b.ver) Tz.yesil else Tz.turuncuAcik, true, Modifier.padding(horizontal = 10.dp)); GenisDugme(if (b.ver) "Aldım" else "Ödedim", renk = Tz.gok, yazi = Tz.gece, boy = 44) { BorcHesap.degis(b.id) { it.copy(odendi = now()) }; Reminders.rescheduleAll(ctx); Snack.show("${b.kisi}: kapandı") { BorcHesap.degis(b.id) { it.copy(odendi = null) } } } } }
        if (biten.isNotEmpty()) { Baslik("Kapananlar", Modifier.padding(4.dp, 16.dp, 4.dp, 4.dp), 27); biten.forEach { b -> Row(Modifier.fillMaxWidth().clickable { Nav.go(Route.Secim("borc", b.id)) }.padding(4.dp, 10.dp)) { Yazi("${b.kisi}, " + if (b.ver) "aldın" else "ödedin", 17, Tz.soluk, modifier = Modifier.weight(1f)); Yazi(ButceHesap.tl(b.tutar), 17, Tz.soluk) } } }
    }
    if (form) BorcFormu(yeni) { form = false; Reminders.rescheduleAll(ctx) }
}

@Composable
private fun BorcFormu(b: Borc?, kapat: () -> Unit) = Alttan(kapat) {
    var kisi by remember { mutableStateOf(b?.kisi ?: "") }; var tutar by remember { mutableStateOf(b?.tutar?.let { Math.round(it).toString() } ?: "") }; var ver by remember { mutableStateOf(b?.ver ?: true) }; var vade by remember { mutableStateOf(b?.vade) }; var not by remember { mutableStateOf(b?.not ?: "") }; var sec by remember { mutableStateOf(false) }
    Baslik(if (b == null) "Yeni borç" else "Borcu düzenle", boy = 30)
    Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(true to "Ben verdim", false to "Ben aldım").forEach { (x, ad) -> GenisDugme(ad, Modifier.weight(1f), if (ver == x) Tz.turuncu else Tz.cizgi, if (ver == x) Tz.zemin else Tz.krem, 48) { ver = x } } }
    Field(kisi, { kisi = it.take(40) }, if (ver) "Kime" else "Kimden"); Spacer(Modifier.height(8.dp)); Field(tutar, { tutar = it.filter(Char::isDigit).take(7) }, "Tutar (TL)", number = true); Spacer(Modifier.height(8.dp)); Field(not, { not = it.take(80) }, "Not (istersen)")
    GenisDugme(vade?.let { "Ödeme günü: ${Fmt.day(it)}" } ?: "Ödeme günü seç", Modifier.fillMaxWidth().padding(top = 12.dp), Tz.cizgi, Tz.krem, 48) { sec = true }
    GenisDugme("Kaydet", Modifier.fillMaxWidth().padding(top = 10.dp), acik = kisi.isNotBlank() && (tutar.toIntOrNull() ?: 0) > 0) { val y = (b ?: Borc(kisi = "", tutar = 0.0, ver = true)).copy(kisi = kisi.trim(), tutar = tutar.toDouble(), ver = ver, vade = vade, not = not.trim()); if (b == null) BorcHesap.ekle(y) else BorcHesap.degis(b.id) { y }; kapat() }
    if (sec) DatePick(vade ?: (today() + 7), { sec = false }) { vade = it }
}

// ============================ Bugün kartları ============================
/** Bugün ekranının üstünde yalnızca gerektiğinde çıkan kartlar. */
@Composable
fun AnlikKartlar(n: LocalDateTime) {
    val d = Store.data; val v = Okul.veri; val ctx = LocalContext.current
    if (d.settings.yoklama) Yoklama.bekleyen(v, d.okul, n).forEach { x -> Kart(Tz.krem, Modifier.padding(16.dp, 6.dp).gir(), yatay = 18) { Yazi("${v.kisa(x.ders)} dersine girdin mi?", 19, Tz.zemin, true)
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { GenisDugme("Girdim", Modifier.weight(1f), Tz.orman, Color.White, 48) { Okul.kaydet { Yoklama.isle(it, v, x, true) } }
            GenisDugme("Girmedim", Modifier.weight(1f), Tz.kremKoyu, Tz.zemin, 48) { val eski = Store.data.okul; Okul.kaydet { Yoklama.isle(it, v, x, false) }; Snack.show("${Yoklama.saat(v, x)} saat devamsızlık yazıldı") { Okul.kaydet { eski } }; Reminders.rescheduleAll(ctx) } } } }
    BosSaat.bul(d, v, n)?.let { o -> Kart(Tz.gok, Modifier.padding(16.dp, 6.dp).gir(), yatay = 18) { Yazi("Saat ${Fmt.time(o.bit)} olana kadar ${Fmt.dur(o.bit - o.bas)} boşsun", 15, Tz.gece, true)
        Row(verticalAlignment = Alignment.CenterVertically) { Yazi(o.dilim?.let { "${v.kisa(it.ders)}: ${it.konu}" } ?: o.gorev!!.title, 20, Tz.gece, true, Modifier.weight(1f).padding(end = 10.dp), 2); GenisDugme("Başla", renk = Tz.gece, yazi = Tz.krem, boy = 48) { o.dilim?.let(::dilimBasla) ?: Nav.tab(Route.Focus(o.gorev!!.id)) } } } }
}
