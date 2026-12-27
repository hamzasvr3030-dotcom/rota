package com.rota.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.drawscope.Stroke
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

private val Turuncu = Color(0xFFFF7A45)
private val Gok = Color(0xFF8CC7E8)
private val Krem = Color(0xFFEDF3EE)
private val Koyu = Color(0xFF10201F)
private val Kiremit = Color(0xFFA83A10)

/** Dakikada bir tazelenen saat. */
@Composable
fun simdi(): LocalDateTime {
    var n by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000L - System.currentTimeMillis() % 60_000L + 50); n = LocalDateTime.now() } }
    return n
}

/** Yolun akma hareketi; hareket azaltma açıksa durur. */
@Composable
private fun akis(): Float {
    if (Store.s.reduceMotion) return 0f
    val t = rememberInfiniteTransition(label = "yol")
    val x by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "akis")
    return x
}

/** Bir durağın yol parçası: üstten alta kıvrılır, ortasında durak vardır. durum: -1 geçti, 0 sürüyor, 1 gelecek. */
@Composable
private fun YolParcasi(sira: Int, durum: Int, renk: Color, faz: Float, modifier: Modifier) {
    val zemin = LocalPal.current.line; val bg = LocalPal.current.bg; val soluk = LocalPal.current.muted
    Canvas(modifier) {
        val a = size.width * if (sira % 2 == 0) 0.32f else 0.68f; val b = size.width - a; val h = size.height
        val p = Path().apply { moveTo(size.width / 2, 0f); cubicTo(size.width / 2, h * .2f, a, h * .25f, a, h / 2); cubicTo(a, h * .75f, size.width / 2, h * .8f, size.width / 2, h) }
        val dolu = durum < 0
        drawPath(p, if (dolu) renk else zemin, style = Stroke(12.dp.toPx(), cap = StrokeCap.Round))
        val c = 8.dp.toPx()
        drawPath(p, if (dolu) Color.White.copy(alpha = .55f) else soluk, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(c, c), -faz * c * 2)))
        val m = Offset(a, h / 2)
        if (durum == 0) drawCircle(renk.copy(alpha = .28f), 20.dp.toPx(), m)
        drawCircle(if (durum == 0) renk else bg, 10.dp.toPx(), m)
        drawCircle(if (durum <= 0) renk else soluk, 10.dp.toPx(), m, style = Stroke(3.dp.toPx()))
    }
}

private data class Durak(val bas: Int, val bit: Int, val ust: String, val ad: String, val ders: Boolean, val ac: () -> Unit)

/** Bugün ekranının başı: dersler, öğünler ve saatli işler tek yolun durakları. */
@Composable
fun GunYolu() {
    val n = simdi(); val dk = n.hour * 60 + n.minute; val v = Okul.veri; val gun = n.toLocalDate()
    val d = Store.data
    val duraklar = remember(v, d.tasks, d.blocks, gun) {
        val okul = { Nav.tab(Route.Okul) }
        val y = listOf(Triple(0, 8 * 60, "Kahvaltı"), Triple(1, 12 * 60, "Öğle"), Triple(2, 18 * 60, "Akşam")).mapNotNull { (i, s, ad) ->
            OkulHesap.ana(OkulHesap.yemek(v, gun, i)).takeIf { it.isNotBlank() }?.let { Durak(s, s + 60, ad, it, false, okul) }
        }
        val ders = OkulHesap.dersler(v, gun).map { Durak(it.bas, it.bit, "${Fmt.time(it.bas)} – ${Fmt.time(it.bit)}", it.ders, true, okul) }
        val isler = dayItems(gun.toEpochDay(), d).filter { it.task?.status != TaskStatus.DONE }.map { x -> Durak(x.start, x.end, Fmt.time(x.start), x.title, false) { x.task?.let { Nav.go(Route.TaskDetail(it.id)) } ?: Nav.tab(Route.Calendar) } }
        (y + ders + isler).sortedBy { it.bas }
    }
    val h = Hava.veri; val faz = akis()
    Column(Modifier.fillMaxWidth()) {
        if (h != null) Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable { Nav.tab(Route.Okul) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Hava.simge(h.kod), fontSize = 18.sp)
            Text("  ${h.simdi}°, " + (h.gun(gun)?.let { if (it.yagis >= 40) "yağış %${it.yagis}, şemsiyeni al" else "yağış %${it.yagis}" } ?: Hava.ad(h.kod)), color = Muted, fontSize = 15.sp)
        }
        if (duraklar.isEmpty()) Text("Bugün yol boş. Üstteki satıra yazarak durak ekle.", color = Muted, fontSize = 15.sp, modifier = Modifier.padding(vertical = 10.dp))
        duraklar.forEachIndexed { i, x ->
            val durum = when { dk >= x.bit -> -1; dk >= x.bas -> 0; else -> 1 }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 64.dp).clickable(onClick = x.ac), verticalAlignment = Alignment.CenterVertically) {
                YolParcasi(i, durum, Turuncu, faz, Modifier.width(56.dp).fillMaxHeight())
                if (durum == 0 && x.ders) Column(Modifier.weight(1f).padding(vertical = 6.dp).clip(RoundedCornerShape(20.dp)).background(Krem).padding(16.dp)) {
                    Row { Text(x.ust, color = Koyu, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)); Text("${x.bit - dk} dk kaldı", color = Kiremit, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                    Text(x.ad, color = Koyu, fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 30.sp)
                    Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(7.dp).clip(CircleShape).background(Color(0xFFC9D6CF))) { Box(Modifier.fillMaxWidth((dk - x.bas).toFloat() / (x.bit - x.bas)).fillMaxHeight().clip(CircleShape).background(Color(0xFFE85F28))) }
                } else Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(x.ust + if (durum == 0) ", şimdi" else "", color = if (durum == 0) RC.BlueSoft else Muted, fontSize = 13.sp)
                    Text(x.ad, color = if (durum < 0) Muted else Ink, fontSize = 17.sp, fontWeight = if (x.ders) FontWeight.Bold else FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private val sekmeler = listOf("Finaller", "Not", "Devamsızlık", "Yemek", "Hava")

@Composable
fun OkulScreen(ilk: String = "Finaller") {
    var s by rememberSaveable { mutableStateOf(ilk) }
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); var yuk by remember { mutableStateOf(false) }
    val n = simdi()
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Okul") {
            IconButton(enabled = !yuk, onClick = { yuk = true; scope.launch {
                val ok = withContext(Dispatchers.IO) { val a = Okul.yenile(ctx, true); val b = Hava.yenile(ctx, 0); Widgets.refreshAll(ctx); a || b }
                yuk = false; Snack.show(if (ok) "Güncellendi" else "Bağlanılamadı, eldeki bilgiler duruyor")
            } }) { if (yuk) CircularProgressIndicator(Modifier.size(20.dp), color = RC.Blue, strokeWidth = 2.dp) else Icon(Icons.Rounded.Refresh, "Yenile", tint = Muted) }
        }
        PillRow(sekmeler, s, { it }) { s = it }
        Spacer(Modifier.height(8.dp))
        when (s) { "Finaller" -> Finaller(n); "Not" -> NotHesabi(); "Devamsızlık" -> Devamsizlik(); "Yemek" -> Yemek(n.toLocalDate()); else -> HavaEkrani(n.toLocalDate()) }
    }
}

@Composable
private fun Finaller(n: LocalDateTime) {
    val v = Okul.veri; val k = Store.data.okul; val l = OkulHesap.sinavlar(v, n, k.gecti); val faz = akis()
    if (l.isEmpty()) { Empty(Icons.Rounded.Flag, "Sınav kalmadı", "Yeni dönemin sınavları eklenince burada görünür."); return }
    val f = l.filter { !it.but }; val b = l.filter { it.but }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 16.dp, bottom = 28.dp)) {
        val yaz: @Composable (Int, SinavAn, Color) -> Unit = { i, x, c ->
            val g = OkulHesap.gunKaldi(x.at, n)
            Row(Modifier.fillMaxWidth().height(62.dp), verticalAlignment = Alignment.CenterVertically) {
                YolParcasi(i, if (i == 0 && x == l.first()) 0 else 1, c, faz, Modifier.width(60.dp).fillMaxHeight())
                Column(Modifier.weight(1f)) {
                    Text(x.ders, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${x.at.dayOfMonth} ${Fmt.month(x.at.monthValue)} ${Fmt.dow(x.at.toLocalDate(), true)} ${Fmt.time(x.at.hour * 60 + x.at.minute)}, salon ${x.salon}", color = Muted, fontSize = 13.sp, maxLines = 1)
                }
                if (x.but) TextButton(onClick = { Okul.kaydet { it.copy(gecti = it.gecti + x.ders) }; Snack.show("${v.kisa(x.ders)} geçildi") { Okul.kaydet { it.copy(gecti = it.gecti - x.ders) } } }) { Text("Geçtim", color = c) }
                Text(if (g == 0L) "bugün" else "$g gün", fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = if (x == l.first()) RC.BlueSoft else Ink)
            }
        }
        if (f.isNotEmpty()) item { SectionHead("${f.size} final") }
        itemsIndexed(f, key = { _, x -> "f" + x.ders }) { i, x -> yaz(i, x, Turuncu) }
        if (b.isNotEmpty()) item { SectionHead("Bütünlemeler"); Text("Geçtiğin dersi işaretle, listeden ve widget'tan kalksın.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp)) }
        itemsIndexed(b, key = { _, x -> "b" + x.ders }) { i, x -> yaz(i, x, Gok) }
    }
}

@Composable
private fun NotHesabi() {
    val v = Okul.veri; val k = Store.data.okul
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Vize %${k.vizeYuzde}, geçme notu ${k.gecme}", color = Muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { Okul.kaydet { it.copy(vizeYuzde = when (it.vizeYuzde) { 30 -> 40; 40 -> 50; else -> 30 }) } }) { Text("Oran") }
                TextButton(onClick = { Okul.kaydet { it.copy(gecme = when (it.gecme) { 45 -> 50; 50 -> 60; else -> 45 }) } }) { Text("Geçme") }
            }
        }
        items(v.dersler, key = { it.ad }) { d ->
            val vize = k.vize[d.ad]; var x by remember(d.ad, vize) { mutableFloatStateOf((vize ?: 50).toFloat()) }
            val g = OkulHesap.gereken(x.toInt(), k.vizeYuzde, k.gecme)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Krem).padding(horizontal = 18.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(d.ad, color = Koyu, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(if (vize == null) "Vizeni kaydırarak gir" else if (g > 100) "Vize ${x.toInt()}, final tek başına yetmiyor" else "Vize ${x.toInt()}, finalden en az", color = Color(0xFF48605A), fontSize = 14.sp)
                    }
                    Text(if (vize == null) "–" else if (g > 100) "100+" else "$g", fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 48.sp, color = when { vize == null -> Color(0xFF7F9A92); g >= 70 -> Color(0xFFB3261E); g >= 50 -> Kiremit; else -> Color(0xFF1C6B4A) })
                }
                Slider(x, { x = it }, valueRange = 0f..100f, onValueChangeFinished = { Okul.kaydet { it.copy(vize = it.vize + (d.ad to x.toInt())) } },
                    colors = SliderDefaults.colors(thumbColor = Color(0xFFC6491A), activeTrackColor = Color(0xFFC6491A), inactiveTrackColor = Color(0xFFC9D6CF)))
            }
        }
    }
}

@Composable
private fun Devamsizlik() {
    val v = Okul.veri; val k = Store.data.okul; var duzen by remember { mutableStateOf<Ders?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Hak, 14 haftada %30 kabul edilerek hesaplandı. Dersin hakkı farklıysa adına dokunup düzelt.", color = Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp)) }
        items(v.dersler, key = { it.ad }) { d ->
            val yok = k.yok[d.ad] ?: 0; val hak = Okul.hak(d.ad); val kal = hak - yok
            val c = when { kal <= 0 -> RC.Red; kal <= d.saat -> RC.BlueSoft; else -> Gok }
            RCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable { duzen = d }) {
                        Text(d.ad, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(when { kal < 0 -> "Hakkını ${-kal} saat aştın"; kal == 0 -> "Hakkın bitti"; else -> "$kal saat hakkın var" }, color = c, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    FilledTonalIconButton(colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = LocalPal.current.line, contentColor = Ink), onClick = { Okul.yokEkle(d.ad, -1) }, enabled = yok > 0) { Icon(Icons.Rounded.Remove, "${d.ad} bir saat azalt") }
                    Text("$yok", fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 26.sp, modifier = Modifier.padding(horizontal = 10.dp))
                    FilledTonalIconButton(colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = LocalPal.current.line, contentColor = Ink), onClick = { Okul.yokEkle(d.ad, 1) }) { Icon(Icons.Rounded.Add, "${d.ad} bir saat ekle") }
                }
                Bar(if (hak <= 0) 1f else yok.toFloat() / hak, c, Modifier.padding(top = 10.dp), 9.dp)
            }
        }
    }
    duzen?.let { d ->
        var t by remember(d) { mutableStateOf(Okul.hak(d.ad).toString()) }
        AlertDialog(onDismissRequest = { duzen = null }, title = { Text(d.ad) }, text = { Field(t, { t = it.filter(Char::isDigit).take(3) }, "Devamsızlık hakkı (saat)", number = true) },
            confirmButton = { TextButton(onClick = { t.toIntOrNull()?.let { h -> Okul.kaydet { it.copy(hak = it.hak + (d.ad to h)) } }; duzen = null }) { Text("Kaydet") } },
            dismissButton = { TextButton(onClick = { Okul.kaydet { it.copy(hak = it.hak - d.ad) }; duzen = null }) { Text("Hesaplanana dön") } })
    }
}

@Composable
private fun Yemek(bugun: LocalDate) {
    val v = Okul.veri; var ek by rememberSaveable { mutableIntStateOf(0) }; val gun = bugun.plusDays(ek.toLong())
    val biter = OkulHesap.menuBiter(v, bugun); val faz = akis()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { ek-- }) { Icon(Icons.Rounded.ChevronLeft, "Önceki gün") }
                Text("${Fmt.day(gun.toEpochDay())}, ${Fmt.dow(gun)}", fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconButton(onClick = { ek++ }) { Icon(Icons.Rounded.ChevronRight, "Sonraki gün") }
            }
        }
        items(3) { i ->
            val l = OkulHesap.yemek(v, gun, i)
            val (bg, fg) = listOf(LocalPal.current.surface2 to Ink, Turuncu to Koyu, Krem to Koyu)[i]
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(bg).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(listOf("Yurt", "Okul", "Yurt")[i], color = fg, fontSize = 14.sp)
                    Text(listOf("Kahvaltı", "Öğle", "Akşam")[i], color = fg, fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 28.sp)
                    if (l.isEmpty()) Text(if (i == 1 && gun.dayOfWeek.value > 5) "Hafta sonu okulda yemek yok" else "Bu günün listesi yok", color = fg, fontSize = 15.sp)
                    l.forEach { y -> val s = y.startsWith("/"); Text(if (s) "ya da ${y.drop(1)}" else y, color = if (s) fg.copy(alpha = .78f) else fg, fontSize = 15.sp, lineHeight = 21.sp) }
                }
                Kase(faz, fg, listOf(Color(0xFFFFD23F), Color(0xFFFFE3B0), Color(0xFFE2572B))[i], listOf(Gok, Kiremit, Color(0xFF3E7D86))[i])
            }
        }
        item { Text(when { biter < 0 -> "Bugünün listesi yok. Yeni ayın listesini Claude'a at, buraya kendiliğinden gelir."; biter <= 3 -> "Liste $biter gün sonra bitiyor. Yeni ayın listesini Claude'a at."; else -> "Liste $biter gün daha yeterli." }, color = if (biter <= 3) RC.BlueSoft else Muted, fontSize = 14.sp) }
    }
}

@Composable
private fun Kase(faz: Float, buhar: Color, ic: Color, dis: Color) = Canvas(Modifier.size(88.dp, 78.dp)) {
    val w = size.width; val h = size.height; val oy = kotlin.math.sin(faz * 2 * Math.PI).toFloat() * 4.dp.toPx()
    listOf(.34f, .5f, .66f).forEach { x -> drawPath(Path().apply { moveTo(w * x, h * .36f + oy); quadraticTo(w * (x - .07f), h * .24f + oy, w * x, h * .1f + oy) }, buhar.copy(alpha = .7f), style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round)) }
    drawArc(dis, 0f, 180f, true, topLeft = Offset(0f, h * .06f), size = androidx.compose.ui.geometry.Size(w, h * .92f))
    drawOval(ic, topLeft = Offset(0f, h * .42f), size = androidx.compose.ui.geometry.Size(w, h * .2f))
}

@Composable
private fun HavaEkrani(bugun: LocalDate) {
    val h = Hava.veri
    if (h == null) { Empty(Icons.Rounded.CloudOff, "Hava bilgisi yok", "İnternet açıkken sağ üstten yenile."); return }
    val g = h.gun(bugun); val faz = akis(); val yagmur = (g?.yagis ?: 0) >= 40
    val ilk = OkulHesap.dersler(Okul.veri, bugun).firstOrNull()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Box(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF2B4A5C))) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width; val y = size.height; val k = kotlin.math.sin(faz * 2 * Math.PI).toFloat() * 6.dp.toPx()
                    fun bulut(x: Float, t: Float, r: Float, c: Color) { drawCircle(c, r, Offset(x, t)); drawCircle(c, r * 1.35f, Offset(x + r * 1.3f, t - r * .5f)); drawCircle(c, r * .95f, Offset(x + r * 2.6f, t)); drawRect(c, Offset(x, t), androidx.compose.ui.geometry.Size(r * 2.6f, r)) }
                    if (h.kod <= 2) drawCircle(Color(0xFFFFC247), 34.dp.toPx(), Offset(w * .78f, y * .28f + k))
                    if (h.kod >= 2) bulut(w * .58f + k, y * .34f, 22.dp.toPx(), Color(0xFFC9D9DF))
                    if (yagmur) repeat(16) { i -> val f = (faz * 2 + i * .23f) % 1f; val x = w * (.45f + (i * 37 % 55) / 100f); val t = y * (.45f + f * .5f); drawLine(Gok.copy(alpha = 1f - f), Offset(x - f * 14f, t), Offset(x - f * 14f - 5.dp.toPx(), t + 16.dp.toPx()), 3.dp.toPx(), StrokeCap.Round) }
                }
                Column(Modifier.padding(20.dp)) {
                    Text("Diyarbakır", color = Krem, fontSize = 16.sp)
                    Text("${h.simdi}°", color = Krem, fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 86.sp, lineHeight = 88.sp)
                    Text(Hava.ad(h.kod) + (g?.let { ", ${it.enCok}° / ${it.enAz}°" } ?: ""), color = Krem, fontSize = 17.sp)
                    g?.let { Text("Yağış ihtimali %${it.yagis}", color = Color(0xFFBFE3F5), fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Krem).padding(18.dp)) {
                Text(ilk?.let { "${Fmt.time(it.bas)} dersine çıkarken" } ?: "Bugün", color = Kiremit, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(when { yagmur -> "Şemsiyeni al"; (g?.enAz ?: 10) <= 0 -> "Kalın giyin, buz olabilir"; else -> "Şemsiyeye gerek yok" }, color = Koyu, fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 28.sp)
            }
        }
        items(h.gunler.filter { it.gun > bugun }, key = { it.gun.toString() }) { x ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(LocalPal.current.surface).padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(Fmt.dow(x.gun), fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Text(Hava.simge(x.kod), fontSize = 20.sp); Text("%${x.yagis}", color = Gok, fontSize = 15.sp, modifier = Modifier.width(58.dp).padding(start = 10.dp))
                Text("${x.enCok}° / ${x.enAz}°", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            }
        }
        item { Text("Kaynak: Open-Meteo", color = Muted, fontSize = 12.sp) }
    }
}
