package com.rota.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import kotlin.math.cos
import kotlin.math.sin

// ============================ Ortak parçalar ============================
val Parlak = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFCFDDF5)))
val MaviCubuk = Brush.linearGradient(listOf(Color(0xFF9CC3FF), Color(0xFF3F78E0)))

/** Öne çıkan mavi yüzey. */
@Composable
fun MaviKart(modifier: Modifier = Modifier, ust: Color = Color(0xFF2F62C4), alt: Color = Color(0xFF1F418A), tikla: (() -> Unit)? = null, ic: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().cam(RoundedCornerShape(32.dp), ust, alt, 14.dp).then(if (tikla != null) Modifier.clickable(onClick = tikla) else Modifier).padding(22.dp, 18.dp), content = ic)

/** Yuvarlak zeminde simge ya da harf. */
@Composable
fun Hale(i: ImageVector?, renk: Color = Tz.turuncu, boy: Int = 44, harf: String = "") = Box(Modifier.size(boy.dp).clip(CircleShape).background(Tz.cizgi), contentAlignment = Alignment.Center) { if (i != null) Icon(i, null, Modifier.size((boy * .5f).dp), tint = renk) else Yazi(harf, (boy * .4f).toInt(), renk, true) }

/** Listenin satırı: solda simge, ortada ad ve altı, sağda bilgi. */
@Composable
fun Satirlik(ad: String, alt: String = "", ikon: ImageVector? = null, renk: Color = Tz.turuncu, modifier: Modifier = Modifier, bas: (@Composable () -> Unit)? = null, sonuk: Boolean = false, tikla: (() -> Unit)? = null, sag: @Composable RowScope.() -> Unit = {}) =
    Row(modifier.fillMaxWidth().then(if (tikla != null) Modifier.clickable(onClick = tikla) else Modifier).heightIn(min = 62.dp).padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        if (bas != null) bas() else if (ikon != null) Hale(ikon, renk)
        Column(Modifier.weight(1f).padding(start = if (bas != null || ikon != null) 14.dp else 0.dp, end = 10.dp)) { Yazi(ad, 17, if (sonuk) Tz.yosun else Tz.krem, true, satir = 2); if (alt.isNotBlank()) Yazi(alt, 15, if (sonuk) Tz.yosun else Tz.soluk, satir = 2) }; sag() }
@Composable fun Ileri() = Icon(Icons.Rounded.ChevronRight, null, tint = Tz.soluk)

/** Dolan halka. */
@Composable
fun Halka(oran: Float, boy: Int, kalin: Int, modifier: Modifier = Modifier, renk: Color = Tz.turuncu, anahtar: Any? = Unit, ic: @Composable ColumnScope.() -> Unit) { val a = acilis(1000, anahtar = anahtar)
    Box(modifier.size(boy.dp), contentAlignment = Alignment.Center) { Canvas(Modifier.fillMaxSize()) { val w = kalin.dp.toPx(); val s = Size(size.width - w, size.height - w); drawArc(Tz.cizgi, 0f, 360f, false, Offset(w / 2, w / 2), s, style = Stroke(w)); if (oran > 0) drawArc(renk, -90f, 360f * oran.coerceIn(.01f, 1f) * a.value, false, Offset(w / 2, w / 2), s, style = Stroke(w, cap = StrokeCap.Round)) }; Column(horizontalAlignment = Alignment.CenterHorizontally, content = ic) } }

/** Yuvarlak uçlu dik çubuklar; öne çıkan parlak. */
@Composable
fun Cubuklar(v: List<Float>, ad: List<String>, on: Int, modifier: Modifier = Modifier, boy: Int = 92, sec: ((Int) -> Unit)? = null, renk: Color = Tz.cizgi) { val a = acilis(900, anahtar = v.size); val m = (v.maxOrNull() ?: 0f).coerceAtLeast(.0001f)
    Row(modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) { v.forEachIndexed { i, x -> Column(Modifier.clip(RoundedCornerShape(16.dp)).then(if (sec != null) Modifier.clickable { sec(i) } else Modifier).padding(horizontal = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.width(28.dp).height((boy * x / m * a.value).coerceAtLeast(8f).dp).clip(RoundedCornerShape(14.dp)).background(if (i == on) Parlak else SolidColor(renk))); if (ad.isNotEmpty()) Yazi(ad[i], 14, if (i == on) Tz.krem else Tz.soluk, i == on, Modifier.padding(top = 8.dp), 1) } } } }

private fun saatYazi(dk: Int) = "%d.%02d".format(dk / 60, dk % 60)

// ============================ Gün kadranı ============================
data class Yay(val bas: Int, val bit: Int, val tur: Int)
/** 08.00 ile 23.00 arası tek yayda; dersler mavi, planlar gri, çalışma turkuaz. Beyaz nokta şu an. */
@Composable
fun GunKadrani(l: List<Yay>, dk: Int, modifier: Modifier = Modifier, ic: @Composable ColumnScope.() -> Unit) { val a = acilis(1100); val et = l.filter { it.tur == 0 }.flatMap { listOf(it.bas, it.bit) }.filter { it % 60 == 0 }.map { it / 60 }.distinct().let { x -> (if (x.size < 2) x + listOf(8, 12, 16, 20, 23) else x + 23).distinct().filter { it in 8..23 } }
    val y = androidx.compose.ui.text.rememberTextMeasurer(); val st = androidx.compose.ui.text.TextStyle(color = Tz.soluk, fontFamily = Inter, fontSize = 14.sp / androidx.compose.ui.platform.LocalDensity.current.fontScale)
    Box(modifier.widthIn(max = 390.dp).fillMaxWidth().aspectRatio(390f / 300f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { val k = size.width / 390f; val m = Offset(size.width / 2, 160 * k); val r = 128 * k; val w = 26 * k; fun aci(d: Int) = -140f + 280f * (d.coerceIn(480, 1380) - 480) / 900f
            fun yay(b: Float, s: Float, f: Brush) { if (s > b) drawArc(f, b - 90, (s - b) * a.value, false, m - Offset(r, r), Size(2 * r, 2 * r), style = Stroke(w, cap = StrokeCap.Round)) }
            drawArc(Color(0xFF121A29), -230f, 280f, false, m - Offset(r, r), Size(2 * r, 2 * r), style = Stroke(w, cap = StrokeCap.Round))
            l.filter { it.bit > 480 && it.bas < 1380 }.forEach { val b = aci(it.bas); val s = aci(it.bit); val o = if (s - b > 11) 5.5f else (s - b) / 2 - .1f; yay(b + o, s - o, when (it.tur) { 0 -> MaviCubuk; 1 -> Brush.linearGradient(listOf(Color(0xFF63DACB), Color(0xFF2BA596))); else -> Brush.linearGradient(listOf(Color(0xFF566782), Color(0xFF3A4863))) }) }
            et.forEach { h -> val t = Math.toRadians(aci(h * 60) - 90.0); val o = y.measure("$h", st); drawText(o, topLeft = m + Offset((cos(t) * 160 * k).toFloat(), (sin(t) * 160 * k).toFloat()) - Offset(o.size.width / 2f, o.size.height / 2f)) }
            if (dk in 480..1380) { val t = Math.toRadians(aci(dk) - 90.0); val o = m + Offset((cos(t) * r).toFloat(), (sin(t) * r).toFloat()); drawCircle(Color(0xFF0B1220), 19 * k, o); drawCircle(Color.White, 12 * k, o) } }
        Column(Modifier.padding(top = 26.dp).width(190.dp), horizontalAlignment = Alignment.CenterHorizontally, content = ic) } }

private data class Durak(val bas: Int, val bit: Int, val ust: String, val ad: String, val tur: Int, val gorev: String? = null, val odak: Boolean = false, val bitti: Boolean = false, val calis: (() -> Unit)? = null, val ik: ImageVector = Icons.Rounded.Check, val ac: () -> Unit)

/** Bugün: kadranda günün yeri, altında sıradaki ders ve saat sırasıyla kalanlar. */
@Composable
fun GunYolu() {
    val n = simdi(); val dk = n.hour * 60 + n.minute; val v = Okul.veri; val gun = n.toLocalDate(); val d = Store.data
    val dersler = remember(v, gun) { OkulHesap.dersler(v, gun) }
    val duraklar = remember(v, d.tasks, d.blocks, d.gunluk, d.program, d.calisma, d.settings.yolDk, Hava.veri, gun) {
        val y = listOf(Triple(0, 8 * 60, "yurtta kahvaltı"), Triple(1, 12 * 60, "okulda öğle"), Triple(2, 18 * 60, "yurtta akşam")).mapNotNull { (i, s, ad) ->
            OkulHesap.ana(OkulHesap.yemek(v, gun, i)).takeIf { it.isNotBlank() }?.let { Durak(s, s + 60, "${Fmt.time(s)}, $ad", it, 0, ik = Icons.Rounded.Restaurant) { Nav.go(Route.Yemek) } } }
        val ders = dersler.map { Durak(it.bas, it.bit, "${Fmt.time(it.bas)} – ${Fmt.time(it.bit)}", it.ders, 1, ik = Icons.Rounded.School) { Nav.tab(Route.Okul) } }
        val isler = dayItems(gun.toEpochDay(), d).map { x -> Durak(x.start, x.end, "${Fmt.time(x.start)}, ${if (x.task == null) "plan" else if (Aktar.ETKINLIK in x.task.tags) "etkinlik" else "görev"}", x.title, 2, x.task?.id, x.task != null && Aktar.ETKINLIK !in x.task.tags, x.task?.status == TaskStatus.DONE) { x.task?.let { Nav.go(Route.TaskDetail(it.id)) } ?: Nav.go(Route.Calendar) } }
        val plan = d.program.filter { it.gun == gun.dayOfWeek.value }.map { Durak(it.bas, it.bit, "${Fmt.time(it.bas)} – ${Fmt.time(it.bit)}" + if (it.calisma) ", çalışma" else "", it.ad, if (it.calisma) 4 else 2, null, it.calisma, ik = Icons.Rounded.ViewWeek) { Nav.go(Route.Program) } }
        val calisma = if (!d.calisma.acik) emptyList() else d.calisma.dilimler.filter { it.gun == gun.toEpochDay() }.map { x -> Durak(x.bas, x.bas + x.dk, "${Fmt.time(x.bas)}, ${x.konu}", "${v.kisa(x.ders)} çalış", 4, null, true, x.bitti, { dilimBasla(x) }, Icons.Rounded.Timer) { Nav.go(Route.CalismaPlan) } }
        val cikis = d.settings.yolDk?.let { y -> Yol.cikis(v, gun, y, Hava.veri) }?.let { (z, x) -> val b = z.hour * 60 + z.minute; listOf(Durak(b, x.bas, "${Fmt.time(b)}, ${if (Yol.islak(Hava.veri, gun)) "yağış var, erken çık" else "çıkış saati"}", "Okula çık", 5, ik = Icons.Rounded.DirectionsWalk) { Nav.go(Route.HavaDurumu) }) }.orEmpty()
        val yazi = d.gunluk.firstOrNull { it.sil == null && it.day == gun.toEpochDay() }
        (y + ders + isler + plan + calisma + cikis).sortedBy { it.bas } + Durak(22 * 60 + 30, 24 * 60, "22:30, günün sonu", if (yazi == null) "Günlüğünü yaz" else "Günlüğün yazıldı", 3, bitti = yazi != null, ik = Icons.Rounded.MenuBook) { Nav.go(Route.GunlukYaz(yazi?.id)) } }
    val ok = duraklar.indexOfFirst { dk < it.bit }; var hep by rememberSaveable { mutableStateOf(false) }
    val ders = duraklar.firstOrNull { it.tur == 1 && dk < it.bit }; val ana = ders ?: duraklar.getOrNull(ok)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val icinde = ana != null && dk >= ana.bas; val m = if (ana == null) 0 else if (icinde) ana.bit - dk else ana.bas - dk
        GunKadrani(duraklar.filter { it.tur in listOf(1, 2, 4) }.map { Yay(it.bas, it.bit, when (it.tur) { 1 -> 0; 4 -> 1; else -> 2 }) }, dk, Modifier.padding(top = 18.dp).gir()) {
            Yazi(if (ana == null) "Gün bitti" else if (ana.tur == 1) (if (icinde) "Dersin bitmesine" else "Derse kalan") else if (icinde) "${ana.ad} bitmesine" else ana.ad, 16, Tz.soluk, hiza = TextAlign.Center, satir = 2)
            Text(if (ana == null) saatYazi(dk) else saatYazi(m), color = Tz.krem, fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = (64 / androidx.compose.ui.platform.LocalDensity.current.fontScale).sp, lineHeight = (72 / androidx.compose.ui.platform.LocalDensity.current.fontScale).sp, letterSpacing = (-.05).em, maxLines = 1, softWrap = false)
            Yazi("saat ${Fmt.time(dk).replace(':', '.')}", 16, Tz.turuncu, true) }
        val an = dersler.firstOrNull { dk < it.bit }
        if (an != null) { val sorulur = icinde && d.settings.yoklama && Yoklama.sayilir(v, d.okul, an.ders) && Yoklama.anahtar(an) !in d.okul.yoklama; val burada = d.okul.yoklama[Yoklama.anahtar(an)] == true
            MaviKart(Modifier.padding(top = 4.dp).gir(1), tikla = { Nav.tab(Route.Okul) }) { Yazi(an.ders, 21, kalin = true); Yazi(if (icinde) "${Fmt.time(an.bit)}'e kadar" + if (burada) ", girdin" else "" else "${Fmt.time(an.bas)} – ${Fmt.time(an.bit)}, sıradaki dersin", 16, Tz.maviYazi)
                if (sorulur) GenisDugme("Buradayım", Modifier.fillMaxWidth().padding(top = 14.dp), boy = 50) { Okul.kaydet { Yoklama.isle(it, v, an, true) }; Snack.show("Yoklaman yazıldı") } }; Spacer(Modifier.height(12.dp)) }
        val biten = duraklar.take(if (ok < 0) duraklar.size else ok); val kalan = if (ok < 0) emptyList() else duraklar.drop(ok)
        val gosterilen = ((if (hep) biten else emptyList()) + kalan).filter { hep || an == null || !(it.tur == 1 && it.bas == an.bas) }
        if (biten.isNotEmpty() || gosterilen.isNotEmpty()) Liste { gosterilen.forEach { x -> val gecti = dk >= x.bit; val simdi = !gecti && dk >= x.bas
            Satirlik(x.ad, x.ust, x.ik, if (gecti || x.bitti) Tz.yosun else if (x.tur == 4) Tz.yesil else Tz.turuncu, sonuk = gecti || x.bitti, tikla = x.ac) {
                if (gecti || x.bitti) Icon(Icons.Rounded.Check, "Bitti", Modifier.size(22.dp), tint = Tz.yosun)
                else { if (simdi) Yazi("${x.bit - dk} dk", 16, Tz.turuncu, true); if (x.odak) YuvarlakDugme(Icons.Rounded.PlayArrow, "Odak", Tz.cizgi, boy = 44) { x.calis?.invoke() ?: Nav.tab(Route.Focus(x.gorev)) } } } }
            if (biten.isNotEmpty()) Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { hep = !hep }, contentAlignment = Alignment.CenterStart) { Yazi(if (hep) "Geçenleri gizle" else "Geçen ${biten.size}", 15, Tz.soluk, true) } }
    }
}

// ============================ Su küreli odak sayacı ============================
/** Kalan süre kadar su; su yüzeyi yavaşça dalgalanır. */
@Composable
fun SuKuresi(oran: Float, akar: Boolean, modifier: Modifier = Modifier, ic: @Composable ColumnScope.() -> Unit) { val d = dongu(5200); val s by androidx.compose.animation.core.animateFloatAsState(oran.coerceIn(0f, 1f), androidx.compose.animation.core.tween(if (Store.s.reduceMotion) 0 else 900), label = "su")
    Box(modifier.widthIn(max = 330.dp).fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { val r = size.width * .46f; val m = center; val f = if (akar) d.value else .15f
            scale(1f, .26f, Offset(m.x, m.y + r * 1.04f)) { drawCircle(Brush.radialGradient(listOf(Color(0x804C86EA), Color.Transparent), Offset(m.x, m.y + r * 1.04f), r), r, Offset(m.x, m.y + r * 1.04f)) }
            drawCircle(Brush.radialGradient(listOf(Color(0xFF24344F), Color(0xFF0B111C)), Offset(m.x - r * .3f, m.y - r * .5f), r * 1.7f), r, m)
            val ust = m.y + r * .96f - 2 * r * .92f * s; val h = r * .085f * (if (s in .02f..0.98f) 1f else 0f)
            fun dalga(faz: Float) = Path().apply { moveTo(m.x - r, m.y + r); var x = -r; while (x <= r) { lineTo(m.x + x, ust + h * sin((x / r * 1.1f + faz) * Math.PI.toFloat() * 1.6f)); x += r / 24 }; lineTo(m.x + r, m.y + r); close() }
            clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(m, r * .96f)) }) { drawPath(dalga(f * 1.25f), Color(0xFF6FA3F7).copy(alpha = .4f)); drawPath(dalga(.9f - f * 1.25f), Brush.verticalGradient(0f to Color(0xFF9CC3FF), .3f to Color(0xFF4A84EA), 1f to Color(0xFF1C3F8C), startY = ust - h, endY = m.y + r)) }
            drawCircle(Color.White.copy(alpha = .16f), r, m, style = Stroke(1.5.dp.toPx())); drawArc(Color.White.copy(alpha = .35f), 215f, 38f, false, Offset(m.x - r * .87f, m.y - r * .87f), Size(r * 1.74f, r * 1.74f), style = Stroke(r * .045f, cap = StrokeCap.Round)) }
        Column(horizontalAlignment = Alignment.CenterHorizontally, content = ic) } }

// ============================ Okul ============================
@Composable
fun OkulScreen() {
    val n = simdi(); val v = Okul.veri; val k = Store.data.okul; val o = Store.data.ort; val ctx = androidx.compose.ui.platform.LocalContext.current; val scope = rememberCoroutineScope(); var yuk by remember { mutableStateOf(false) }; var ad by rememberSaveable { mutableStateOf("") }
    val hep = OkulHesap.sinavlar(v, n, k.gecti); val sinav = hep.filter { !it.but }.ifEmpty { hep }; val d = v.dersler.firstOrNull { it.ad == ad }
    if (d != null) { DersSayfasi(d, hep.firstOrNull { it.ders == d.ad }, n) { ad = "" }; return }
    val donem = Ortalama.donem(k, o, v.dersler); val odak = remember(Store.data.focus, n.toLocalDate()) { val t = n.toLocalDate().toEpochDay(); (13L downTo 0L).map { g -> Store.data.focus.filter { it.kind == "focus" && Fmt.dayOf(it.start) == t - g }.sumOf { it.minutes - it.phone }.toFloat() } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(top = 12.dp, bottom = 26.dp)) {
        Row(Modifier.padding(start = 24.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f).clickable { Nav.go(Route.Ortalama) }) { Yazi(if (donem != null) "Dönem ortalaman" else if (sinav.isNotEmpty()) "İlk sınava" else "Okul", 16, Tz.soluk); Baslik(donem?.let { String.format(TR, "%.2f", it) } ?: sinav.firstOrNull()?.let { x -> OkulHesap.gunKaldi(x.at, n).let { if (it == 0L) "bugün" else "$it gün" } } ?: "Dersler", boy = 74) }
            YuvarlakDugme(Icons.Rounded.Refresh, "Yenile", yazi = if (yuk) Tz.turuncu else Tz.krem) { if (!yuk) { yuk = true; scope.launch { val s = withContext(Dispatchers.IO) { val a = Okul.yenile(ctx, true); val b = Hava.yenile(ctx, 0); Widgets.refreshAll(ctx); a || b }; yuk = false; Snack.show(if (s) "Güncellendi" else "Bağlanılamadı, eldeki bilgiler duruyor") } } } }
        Egri(odak); Yazi(odak.sum().toInt().let { if (it == 0) "Odak yaptıkça son iki haftan burada çizilir" else "Son iki hafta ${Fmt.dur(it)} odak" }, 15, Tz.soluk, modifier = Modifier.padding(horizontal = 24.dp))
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (sinav.isNotEmpty()) Liste(Modifier.gir()) { Row(Modifier.fillMaxWidth().clickable { Nav.go(Route.Finaller) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { Yazi(if (sinav[0].but) "Bütünlemeler" else "Finaller", 19, kalin = true, modifier = Modifier.weight(1f)); Yazi("hazırlık", 15, Tz.soluk) }
                sinav.take(6).forEach { x -> val g = OkulHesap.gunKaldi(x.at, n); val h = hazirlik(x.ders); Satirlik(v.kisa(x.ders), gerekenYazi(x.ders, k), tikla = { ad = x.ders }, bas = { Halka(h / 100f, 48, 4, renk = if (h >= 90) Tz.yesil else Tz.turuncu) { Yazi("$h", 14, kalin = true) } }) { Column(horizontalAlignment = Alignment.End) { Yazi(if (g == 0L) "bugün" else "$g", 19, kalin = true); if (g > 0) Yazi("gün", 14, Tz.soluk) } } } }
            val risk = v.dersler.filter { !it.alttan || it.ad in k.hak }.map { it to Okul.hak(it.ad) - (k.yok[it.ad] ?: 0) }.minByOrNull { it.second }
            Liste(Modifier.gir(1)) { if (risk != null) Satirlik("Devamsızlık", if (risk.second < 0) "${risk.first.kisa} hakkını aştı" else "En riskli ${risk.first.kisa}", Icons.Rounded.EventBusy, if (risk.second <= risk.first.saat) Tz.kirmizi else Tz.turuncu, tikla = { ad = risk.first.ad }) { Yazi(if (risk.second < 0) "aşıldı" else "${risk.second} saat kaldı", 16, if (risk.second <= risk.first.saat) Tz.kirmizi else Tz.turuncu, true) }
                Satirlik("Çalışma planı", if (Store.data.calisma.acik) "${Store.data.calisma.dilimler.count { it.bitti }} / ${Store.data.calisma.dilimler.size} çalışma bitti" else "Finallere gün gün hazırlan", Icons.Rounded.EventNote, tikla = { Nav.go(Route.CalismaPlan) }) { Ileri() }
                Satirlik("Ortalama tahmini", "Notları kaydır, sonucu gör", Icons.Rounded.QueryStats, tikla = { Nav.go(Route.Ortalama) }) { Ileri() }
                Satirlik("Haftalık plan", "Dersler ve çalışma saatleri", Icons.Rounded.ViewWeek, tikla = { Nav.go(Route.Program) }) { Ileri() } }
            Liste(Modifier.gir(2)) { Yazi("Dersler", 19, kalin = true, modifier = Modifier.padding(vertical = 10.dp)); v.dersler.forEach { x -> DersSatiri(x, k, false) { ad = x.ad } } }
            Devamsizlik() }
    }
}
/** Bir dersin sınava hazırlık yüzdesi: konular yazıldıysa konulardan, yoksa çalışma planından. */
fun hazirlik(ders: String): Int { val c = Store.data.calisma; val k = c.konular[ders].orEmpty(); if (k.isNotEmpty()) return k.count { it.bitti } * 100 / k.size; val l = c.dilimler.filter { it.ders == ders }; return if (l.isEmpty()) 0 else l.count { it.bitti } * 100 / l.size }
private fun gerekenYazi(ders: String, k: OkulKayit): String { val n = OkulHesap.not(k, ders); if (n.vize == null) return "Vize notu yazılmadı"; val g = if (k.bagil) Okul.bagil(ders).let { it.can ?: it.kesin } else OkulHesap.gereken(n, k.gecme, k.baraj); return if (g == null) "Vize ${n.vize}" else if (g > 100) "Final tek başına yetmiyor" else "Finalden $g ${if (g < 55) "yeter" else "gerek"}" }

/** Son günlerin yumuşak eğrisi. */
@Composable
private fun Egri(v: List<Float>) { val a = acilis(1200); val m = v.max().coerceAtLeast(1f)
    Canvas(Modifier.fillMaxWidth().height(96.dp).semantics { contentDescription = "Son iki haftanın odak süreleri" }) { val sag = size.width - 26.dp.toPx(); val n = v.mapIndexed { i, x -> Offset(sag * i / (v.size - 1), size.height * (.84f - .6f * x / m * a.value)) }
        val p = Path().apply { moveTo(n[0].x, n[0].y); for (i in 1 until n.size) { val x = (n[i - 1].x + n[i].x) / 2; cubicTo(x, n[i - 1].y, x, n[i].y, n[i].x, n[i].y) } }
        drawPath(Path().apply { addPath(p); lineTo(sag, size.height); lineTo(0f, size.height); close() }, Brush.verticalGradient(listOf(Color(0x593F78E0), Color.Transparent))); drawPath(p, Tz.turuncu, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round)); drawCircle(Color(0xFF0B1220), 10.dp.toPx(), n.last()); drawCircle(Color.White, 6.dp.toPx(), n.last()) } }

@Composable
private fun DersSayfasi(d: Ders, s: SinavAn?, n: LocalDateTime, geri: () -> Unit) { BackHandler(onBack = geri); val k = Store.data.okul
    Sayfa(d.kisa, geri = geri) { NotKarti(d.ad); Spacer(Modifier.height(12.dp))
        val g = n.toLocalDate(); val ders = remember(d) { (0L..6L).flatMap { OkulHesap.dersler(Okul.veri, g.plusDays(it)) }.firstOrNull { it.ders == d.ad } }
        Liste { if (s != null) Satirlik(if (s.but) "Bütünleme" else "Final", "${s.at.dayOfMonth} ${Fmt.month(s.at.monthValue)} ${Fmt.dow(s.at.toLocalDate())}, ${Fmt.time(s.at.hour * 60 + s.at.minute)}, salon ${s.salon}", Icons.Rounded.Event) { Yazi(OkulHesap.gunKaldi(s.at, n).let { if (it == 0L) "bugün" else "$it gün" }, 17, Tz.turuncu, true) }
            if (ders != null) Satirlik("Sıradaki ders", "${Fmt.day(ders.gun.toEpochDay())} ${Fmt.time(ders.bas)}", Icons.Rounded.School); val h = hazirlik(d.ad); Satirlik("Hazırlık", "Konuları ve çalışmaları gör", Icons.Rounded.EventNote, tikla = { Nav.go(Route.CalismaPlan) }) { Yazi("%$h", 17, if (h >= 90) Tz.yesil else Tz.turuncu, true) } }
        if (!d.alttan || d.ad in k.hak) { Spacer(Modifier.height(12.dp)); val yok = k.yok[d.ad] ?: 0; val hak = Okul.hak(d.ad); Kart(yatay = 20, dikey = 16) { Row(verticalAlignment = Alignment.CenterVertically) { Yazi("Devamsızlık", 18, kalin = true, modifier = Modifier.weight(1f)); Yazi(if (hak - yok < 0) "${yok - hak} saat aştın" else "${hak - yok} saat hakkın var", 16, if (hak - yok <= d.saat) Tz.kirmizi else Tz.turuncu, true) }
            Spacer(Modifier.height(12.dp)); Cubuk(if (hak <= 0) 1f else yok.toFloat() / hak, if (hak - yok <= d.saat) Tz.kirmizi else Tz.turuncu); Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) { Yazi("$yok saat kullandın, sınır $hak saat", 15, Tz.soluk, modifier = Modifier.weight(1f)); YuvarlakDugme(Icons.Rounded.Remove, "Bir saat azalt", Tz.cizgi, boy = 44) { if (yok > 0) Okul.yokEkle(d.ad, -1) }; Spacer(Modifier.width(8.dp)); YuvarlakDugme(Icons.Rounded.Add, "Bir saat ekle", Tz.cizgi, boy = 44) { Okul.yokEkle(d.ad, 1) } } } } } }

// ============================ Hava ============================
@Composable
private fun GokResmi(kod: Int, modifier: Modifier) { val d = dongu(7000, true); Canvas(modifier) { val k = size.width / 390f; val x = d.value * 8 * k; val acik = kod in 0..2; val y = kod in 51..67 || kod in 80..82 || kod >= 95; val kar = kod in 71..77 || kod in 85..86
    drawCircle(Brush.radialGradient(listOf(Color(0x738DB7FF), Color.Transparent), Offset(270 * k, 170 * k), 150 * k), 150 * k, Offset(270 * k, 170 * k))
    if (acik || kod == 3) drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFCFE1FF), Color(0xFF8DB7FF)), Offset(255 * k, 150 * k), 90 * k), 58 * k, Offset(270 * k, 170 * k))
    if (kod !in 0..1) translate(x, 0f) { scale(k, k, Offset.Zero) { drawPath(yol("M210 260a34 34 0 0 1 4 -68a54 54 0 0 1 100 12a30 30 0 0 1 14 56z"), Brush.verticalGradient(listOf(Color(0xFF5A79AD), Color(0xFF1B2C4C)), 150f, 260f)); if (y || kar) listOf(226f, 256f, 286f, 316f).forEachIndexed { i, a -> if (kar) drawCircle(Color.White, 3.5f, Offset(a, 280f + i % 2 * 14)) else drawLine(Tz.turuncu, Offset(a, 274f + i % 2 * 8), Offset(a - 6, 292f + i % 2 * 8), 4f, StrokeCap.Round) } } } } }
private fun havaIkon(k: Int) = when (k) { 0, 1 -> Icons.Rounded.WbSunny; 2, 3, 45, 48 -> Icons.Rounded.Cloud; in 71..77, 85, 86 -> Icons.Rounded.AcUnit; in 95..99 -> Icons.Rounded.Thunderstorm; else -> Icons.Rounded.WaterDrop }
@Composable
fun HavaEkrani() { val h = Hava.veri; val bugun = simdi().toLocalDate()
    if (h == null) { Sayfa("Hava") { Kart { Yazi("Hava bilgisi yok. İnternet açıkken Okul sayfasından yenile.", 18) } }; return }
    val g = h.gun(bugun); val islak = (g?.yagis ?: 0) >= 40; val ilk = OkulHesap.dersler(Okul.veri, bugun).firstOrNull { it.basla > LocalDateTime.now() }; val sonra = h.gunler.filter { it.gun > bugun }
    Box { GokResmi(h.kod, Modifier.fillMaxWidth().statusBarsPadding().aspectRatio(390f / 340f))
        Sayfa("Hava") { Spacer(Modifier.height(34.dp)); Text("${h.simdi}°", color = Tz.krem, fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 112.sp, lineHeight = 120.sp, letterSpacing = (-.06).em); Yazi("Diyarbakır, ${Hava.ad(h.kod).lowercase(TR)}", 20, kalin = true); if (g != null) Yazi("En düşük ${g.enAz}°, yağış %${g.yagis}", 17, Tz.soluk); Spacer(Modifier.height(26.dp))
            MaviKart(ust = Color(0xFF23406F), alt = Color(0xFF152848)) { Yazi(ilk?.let { "${Fmt.time(it.bas)} dersine çıkarken" } ?: "Dışarı çıkarken", 16, Tz.maviYazi); Yazi(when { h.kod in 71..77 -> "Kalın giyin, kar var"; islak -> "Şemsiyeni al"; (g?.enAz ?: 10) <= 0 -> "Kalın giyin, buz olabilir"; else -> "Şemsiyeye gerek yok" }, 22, kalin = true); Yazi(sonra.firstOrNull { it.yagis >= 40 }?.let { "${Fmt.day(it.gun.toEpochDay())} yağış ihtimali %${it.yagis}" } ?: "Önümüzdeki günler kuru görünüyor", 16, Tz.maviYazi) }
            if (sonra.isNotEmpty()) { Spacer(Modifier.height(12.dp)); val a = sonra.minOf { it.enAz }; val b = sonra.maxOf { it.enCok }.coerceAtLeast(a + 1); Liste { sonra.take(6).forEach { x -> Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).semantics(true) {}, verticalAlignment = Alignment.CenterVertically) { Yazi(Fmt.dow(x.gun), 17, modifier = Modifier.width(98.dp), satir = 1); Icon(havaIkon(x.kod), Hava.ad(x.kod), Modifier.size(22.dp), tint = Tz.turuncu); Yazi("%${x.yagis}", 14, Tz.soluk, modifier = Modifier.width(48.dp), hiza = TextAlign.End, satir = 1); Yazi("${x.enAz}°", 16, Tz.soluk, modifier = Modifier.width(42.dp), hiza = TextAlign.End, satir = 1)
                Canvas(Modifier.weight(1f).padding(horizontal = 10.dp).height(7.dp)) { val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2); drawRoundRect(Tz.cizgi, cornerRadius = r); val s = size.width * (x.enAz - a) / (b - a); val e = size.width * (x.enCok - a) / (b - a); drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF4A84EA), Color(0xFFA9CBFF))), Offset(s, 0f), Size((e - s).coerceAtLeast(size.height), size.height), r) }; Yazi("${x.enCok}°", 16, kalin = true, satir = 1) } } } }
            Yazi("Kaynak: Open-Meteo", 14, Tz.soluk, modifier = Modifier.padding(6.dp, 12.dp)) } } }

// ============================ Yemek ============================
@Composable
fun YemekEkrani() { val n = simdi(); val bugun = n.toLocalDate(); val v = Okul.veri; var ek by rememberSaveable { mutableIntStateOf(0) }; val gun = bugun.plusDays(ek.toLong()); val biter = OkulHesap.menuBiter(v, bugun)
    val ad = listOf("Kahvaltı, yurt", "Öğle, kampüs", "Akşam, yurt"); val saat = listOf("08.00", "12.00", "18.00"); val ik = listOf(Icons.Rounded.WbSunny, Icons.Rounded.Restaurant, Icons.Rounded.Bedtime); val dk = n.hour * 60 + n.minute
    val on = if (ek != 0) 1 else if (dk < 540) 0 else if (dk < 840) 1 else 2
    Sayfa("Yemek", "${gun.dayOfMonth} ${Fmt.month(gun.monthValue)} ${Fmt.dow(gun)}") { Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { (-1..6).forEach { i -> val x = bugun.plusDays(i.toLong()); Etiket(if (i == 0) "Bugün" else "${Fmt.dow(x, true)} ${x.dayOfMonth}", if (ek == i) Tz.turuncu else Tz.cizgi) { ek = i } } }
        fun liste(i: Int) = OkulHesap.yemek(v, gun, i)
        fun bos(i: Int) = if (i == 1 && gun.dayOfWeek.value > 5) "Hafta sonu okulda yemek yok" else "Bu günün listesi yok"
        val l = liste(on); MaviKart(Modifier.gir()) { Row { Yazi(ad[on], 18, Tz.maviYazi, true, Modifier.weight(1f)); Yazi(saat[on], 16, Tz.maviYazi) }; Spacer(Modifier.height(8.dp)); if (l.isEmpty()) Yazi(bos(on), 20, kalin = true) else l.filter { !it.startsWith("/") }.forEach { Yazi(it, 23, kalin = true) }; l.filter { it.startsWith("/") }.takeIf { it.isNotEmpty() }?.let { Yazi("ya da " + it.joinToString(", ") { x -> x.drop(1) }, 16, Tz.maviYazi, modifier = Modifier.padding(top = 8.dp)) } }
        Spacer(Modifier.height(12.dp)); Liste(Modifier.gir(1)) { (0..2).filter { it != on }.forEach { i -> val x = liste(i); Satirlik(ad[i], if (x.isEmpty()) bos(i) else x.joinToString(", ") { it.removePrefix("/") }, ik[i]) { Yazi(if (ek == 0 && dk >= listOf(600, 840, 1200)[i]) "bitti" else saat[i], 15, Tz.soluk) } } }
        Spacer(Modifier.height(12.dp)); Liste(Modifier.gir(2)) { Satirlik(if (biter < 0) "Yeni liste bekleniyor" else "Menü güncel", if (biter < 0) "Yeni ayın listesini Claude'a at, buraya kendiliğinden gelir" else bugun.plusDays(biter).let { "Liste ${it.dayOfMonth} ${Fmt.month(it.monthValue)} gününe kadar yüklü" }, Icons.Rounded.CalendarMonth, if (biter < 0) Tz.sari else Tz.yesil) } } }

// ============================ Haftalık plan ============================
/** Haftanın ders ve blokları saat saat; bloğa dokununca seçilir. */
@Composable
fun HaftaIzgarasi(p: List<Blok>) { val v = Okul.veri; val bas = LocalDate.ofEpochDay(Fmt.weekStart()); val bugun = LocalDate.now(); class G(val gun: Int, val b: Int, val s: Int, val ad: String, val r: List<Color>, val tik: (() -> Unit)?)
    val l = v.program.map { G(it.gun, it.bas, it.bit, v.kisa(it.ders), if (it.gun == bugun.dayOfWeek.value) listOf(Color(0xFF4A84EA), Color(0xFF2F62C4)) else listOf(Color(0xFF34548F), Color(0xFF24406F))) { Nav.tab(Route.Okul) } } + p.map { b -> G(b.gun, b.bas, b.bit, b.ad, if (b.calisma) listOf(Color(0xFF2B7A70), Color(0xFF17504A)) else listOf(Color(0xFF465572), Color(0xFF303D57))) { Nav.go(Route.Secim("program", b.id)) } }
    if (l.isEmpty()) return; val son = l.maxOf { it.gun }.coerceAtLeast(5); val a = l.minOf { it.b } / 60; val z = (l.maxOf { it.s } + 59) / 60; val h = if (z - a > 10) 46 else 58
    Row { Spacer(Modifier.width(26.dp)); (1..son).forEach { g -> val x = g == bugun.dayOfWeek.value; Yazi(Fmt.dow(bas.plusDays(g - 1L), true), 15, if (x) Tz.krem else Tz.soluk, x, Modifier.weight(1f), 1, TextAlign.Center) } }
    Row(Modifier.padding(top = 10.dp).height((h * (z - a)).dp)) { Column(Modifier.width(26.dp)) { (a until z).forEach { Box(Modifier.height(h.dp)) { Yazi("$it", 14, Tz.soluk, satir = 1) } } }
        (1..son).forEach { g -> Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 2.dp)) { l.filter { it.gun == g }.sortedBy { it.b }.forEach { x -> val y = h * (x.s - x.b) / 60f - 3; Column(Modifier.offset(y = (h * (x.b - a * 60) / 60f).dp).fillMaxWidth().height(y.dp).cam(RoundedCornerShape(16.dp), x.r[0], x.r[1], 4.dp).then(if (x.tik != null) Modifier.clickable(onClickLabel = "${x.ad} aç", onClick = x.tik) else Modifier).padding(3.dp, 8.dp), horizontalAlignment = Alignment.CenterHorizontally) { Yazi(x.ad, (if (son > 5) 12 else 13).let { b -> if (x.ad.split(" ").maxOf { it.length } > (if (son > 5) 6 else 7)) b - 2 else b }, kalin = true, hiza = TextAlign.Center, satir = if (y > 70) 3 else 2); if (y > 80) Yazi(Fmt.time(x.b), 13, Tz.maviYazi, satir = 1) } } } } } }

// ============================ Günlük takvimi ============================
/** Ayın yazılan günleri; mavinin koyuluğu ruh hâli. */
@Composable
fun GunlukTakvimi(l: List<Gunluk>) { val b = LocalDate.now(); var ay by remember { mutableStateOf(YearMonth.from(b)) }; val g = l.filter { YearMonth.from(LocalDate.ofEpochDay(it.day)) == ay }.associateBy { LocalDate.ofEpochDay(it.day).dayOfMonth }; val bos = ay.atDay(1).dayOfWeek.value - 1
    Kart(yatay = 16, dikey = 12) { Row(verticalAlignment = Alignment.CenterVertically) { Yazi("${Fmt.month(ay.monthValue)}, ${g.size} gün yazdın", 16, kalin = true, modifier = Modifier.weight(1f).padding(start = 6.dp)); YuvarlakDugme(Icons.Rounded.ChevronLeft, "Önceki ay", Color.Transparent, boy = 44) { ay = ay.minusMonths(1) }; YuvarlakDugme(Icons.Rounded.ChevronRight, "Sonraki ay", Color.Transparent, boy = 44) { if (ay < YearMonth.from(b)) ay = ay.plusMonths(1) } }
        Row { listOf("P", "S", "Ç", "P", "C", "C", "P").forEach { Yazi(it, 14, Tz.soluk, modifier = Modifier.weight(1f), hiza = TextAlign.Center) } }
        (0 until (bos + ay.lengthOfMonth() + 6) / 7).forEach { h -> Row(Modifier.padding(top = 4.dp)) { (0..6).forEach { i -> val n = h * 7 + i - bos + 1; Box(Modifier.weight(1f).height(38.dp), contentAlignment = Alignment.Center) { if (n in 1..ay.lengthOfMonth()) { val x = g[n]; val p = x?.let { Ruh.puan(it.mood) ?: 3 }; val bg = ay.atDay(n) == b
            Box(Modifier.size(36.dp).clip(CircleShape).then(if (bg) Modifier.background(Parlak) else Modifier.background(if (p == null) Color.Transparent else listOf(0xFF1B2538, 0xFF22304A, 0xFF2B4778, 0xFF3A66B4, 0xFF4A84EA).map { Color(it) }[p - 1])).clickable(enabled = x != null || bg) { Nav.go(Route.GunlukYaz(x?.id)) }.semantics { contentDescription = "$n ${Fmt.month(ay.monthValue)}" + if (x == null) "" else ", ${Ruh.ad(x.mood)}" }, contentAlignment = Alignment.Center) { Yazi("$n", 15, if (bg) Tz.zemin else if (p == null) Tz.soluk else Tz.krem, bg) } } } } } } } }

/** Ruh hâli yüzü: ağzı 1 – 5 arası gülümser. */
@Composable
fun Yuz(p: Int, boy: Int, sec: Boolean) = Canvas(Modifier.size(boy.dp).clip(CircleShape).then(if (sec) Modifier.background(Parlak) else Modifier.background(Tz.cizgi))) { val k = size.width / 58f; val c = if (sec) Tz.zemin else Tz.krem; val e = listOf(-6f, -2.5f, 0f, 3.5f, 7f)[p - 1] * k
    drawCircle(c, 2.6f * k, Offset(20 * k, 24 * k)); drawCircle(c, 2.6f * k, Offset(38 * k, 24 * k)); drawPath(Path().apply { moveTo(18 * k, 36 * k - e * .5f); quadraticTo(29 * k, 36 * k + e * 1.4f, 40 * k, 36 * k - e * .5f) }, c, style = Stroke(3 * k, cap = StrokeCap.Round)) }

/** Ses küresi: basınca dinler. */
@Composable
fun SesKuresi(tikla: () -> Unit) { val d = dongu(2600, true); Box(Modifier.fillMaxWidth().height(250.dp), contentAlignment = Alignment.Center) {
    Canvas(Modifier.fillMaxSize()) { val r = 78.dp.toPx(); drawCircle(Brush.radialGradient(listOf(Color(0x804A84EA), Color.Transparent), center, r * 1.7f), r * 1.7f); drawCircle(Tz.turuncu.copy(alpha = .3f - .18f * d.value), r * (1.26f + .1f * d.value), style = Stroke(1.5.dp.toPx())) }
    Box(Modifier.size(156.dp).shadow(20.dp, CircleShape, ambientColor = Color(0xFF4A84EA), spotColor = Color(0xFF4A84EA)).clip(CircleShape).background(Brush.radialGradient(0f to Color(0xFFE3EEFF), .4f to Color(0xFF7FAEFF), 1f to Color(0xFF1F46A0), center = Offset(150f, 100f), radius = 420f)).clickable(role = Role.Button, onClick = tikla), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Mic, "Konuş", Modifier.size(50.dp), tint = Color.White) } } }
