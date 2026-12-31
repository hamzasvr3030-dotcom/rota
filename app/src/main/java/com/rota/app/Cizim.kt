package com.rota.app

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay

/** Gece mavisi tasarım: derin zemin, ışık alan yuvarlak yüzeyler, mavi vurgu; turkuaz çalışma ve olumlu durum. */
object Tz {
    val zemin = Color(0xFF06080D); val nav = Color(0xFF141C2B); val kart = Color(0xFF1C2536); val kart2 = Color(0xFF111827); val cizgi = Color(0xFF22304A)
    val krem = Color(0xFFF6F8FC); val soluk = Color(0xFF98A3B5); val yosun = Color(0xFF7886A0); val kremKoyu = cizgi; val kremCizgi = Color(0xFF2A3852); val kremYazi = soluk; val maviYazi = Color(0xFFD2E1FC)
    val turuncu = Color(0xFF7FAEFF); val turuncuAcik = turuncu; val kor = turuncu; val kiremit = turuncu; val gok = Color(0xFFA9C4F5); val yesil = Color(0xFF63DACB)
    val orman = yesil; val sari = Color(0xFFDCC99A); val kirmizi = Color(0xFFF0A094); val tepe1 = Color(0xFF8FA3BF); val gece = zemin
    val aliskanlik = listOf(turuncu, yesil, gok, Color(0xFFA7A5EA), sari, Color(0xFFD3A3C4))
}

private val yolBellek = HashMap<String, Path>()
/** Tasarımdaki çizim yolu; bir kez çözülür. */
fun yol(d: String): Path = yolBellek.getOrPut(d) { PathParser().parsePathString(d).toPath() }

/** Tasarım birimiyle (genişlik w) çizilen, ekrana orantılı büyüyen tuval. */
@Composable
fun Cizim(w: Float, h: Float, modifier: Modifier = Modifier, anlat: String? = null, ciz: DrawScope.() -> Unit) =
    Canvas(modifier.aspectRatio(w / h).then(if (anlat != null) Modifier.semantics { contentDescription = anlat } else Modifier)) { val k = size.width / w; scale(k, k, Offset.Zero) { ciz() } }

/** 0 → 1 arasında dönen saat. Hareket kapalıysa durur. Değer yalnızca çizimde okunur, ekran yeniden kurulmaz. */
@Composable
fun dongu(ms: Int, geri: Boolean = false): State<Float> {
    if (Store.s.reduceMotion) return remember { mutableFloatStateOf(0f) }
    return rememberInfiniteTransition(label = "d").animateFloat(0f, 1f, infiniteRepeatable(tween(ms, easing = if (geri) FastOutSlowInEasing else LinearEasing), if (geri) RepeatMode.Reverse else RepeatMode.Restart), label = "d")
}

/** Bir kez 0 → 1: yol çizilir, çubuk büyür. */
@Composable
fun acilis(ms: Int, bekle: Int = 0, anahtar: Any? = Unit): State<Float> {
    val sabit = Store.s.reduceMotion; val a = remember(anahtar) { Animatable(if (sabit) 1f else 0f) }
    LaunchedEffect(anahtar) { a.animateTo(1f, tween(ms, bekle, CubicBezierEasing(.2f, .8f, .2f, 1f))) }
    return a.asState()
}

fun Modifier.gir(sira: Int = 0): Modifier = composed { val a = acilis(700, sira * 80); graphicsLayer { alpha = a.value; translationY = (1 - a.value) * 22.dp.toPx() } }

private val olcer = PathMeasure()
fun DrawScope.kismi(p: Path, a: Float, b: Float, renk: Color, kalin: Float, efekt: PathEffect? = null) {
    olcer.setPath(p, false); val l = olcer.length; val o = Path(); if (b > a) { olcer.getSegment(a * l, b * l, o, true); drawPath(o, renk, style = Stroke(kalin, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = efekt)) }
}
fun noktasi(p: Path, f: Float): Offset { olcer.setPath(p, false); return olcer.getPosition(olcer.length * f.coerceIn(0f, 1f)) }

fun Modifier.arazi() = this

@Composable
fun Baslik(t: String, modifier: Modifier = Modifier, boy: Int = 46, renk: Color = Tz.krem) =
    Text(t, modifier.semantics { heading() }, color = renk, fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = (boy * if (boy >= 56) .8f else .74f).sp, lineHeight = (boy * .92f).sp, letterSpacing = if (boy >= 56) (-.04).em else (-.02).em)

@Composable
fun Yazi(t: String, boy: Int = 17, renk: Color = Tz.krem, kalin: Boolean = false, modifier: Modifier = Modifier, satir: Int = Int.MAX_VALUE, hiza: TextAlign? = null) =
    Text(t, modifier, color = renk, fontSize = boy.sp, lineHeight = (boy * 1.35f).sp, fontWeight = if (kalin) FontWeight.SemiBold else FontWeight.Normal, maxLines = satir, overflow = TextOverflow.Ellipsis, textAlign = hiza)

@Composable
fun Kart(renk: Color = Tz.kart, modifier: Modifier = Modifier, kose: Int = 28, yatay: Int = 18, dikey: Int = 14, tikla: (() -> Unit)? = null, ic: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().then(if (renk == Tz.kart) Modifier.cam(RoundedCornerShape(kose.dp)) else Modifier.clip(RoundedCornerShape(kose.dp)).background(renk)).then(if (tikla != null) Modifier.clickable(onClick = tikla) else Modifier).padding(yatay.dp, dikey.dp), content = ic)

@Composable
fun YuvarlakDugme(ikon: ImageVector, ad: String, renk: Color = Tz.kart, yazi: Color = Tz.krem, boy: Int = 48, tikla: () -> Unit) =
    Box(Modifier.size(boy.dp).then(if (renk == Tz.kart) Modifier.cam(CircleShape, golge = 4.dp) else Modifier.clip(CircleShape).background(if (renk == Tz.turuncu) Parlak else SolidColor(renk))).clickable(role = Role.Button, onClickLabel = ad, onClick = tikla), contentAlignment = Alignment.Center) { Icon(ikon, ad, Modifier.size((boy * .46f).dp), tint = yazi) }

@Composable
fun GenisDugme(t: String, modifier: Modifier = Modifier, renk: Color = Tz.turuncu, yazi: Color = Tz.zemin, boy: Int = 56, acik: Boolean = true, tikla: () -> Unit) =
    Box(modifier.heightIn(min = boy.dp).graphicsLayer { alpha = if (acik) 1f else .4f }.clip(CircleShape).background(if (renk == Tz.turuncu) Parlak else SolidColor(if (renk == Tz.kart) Tz.cizgi else renk)).clickable(enabled = acik, role = Role.Button, onClick = tikla).padding(horizontal = 18.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Yazi(t, if (boy >= 50) 17 else 16, yazi, true, satir = 1) }

@Composable
fun Etiket(t: String, renk: Color = Tz.kremKoyu, yazi: Color = if (renk == Tz.turuncu) Tz.zemin else Tz.krem, tikla: (() -> Unit)? = null) =
    Box(Modifier.clip(CircleShape).background(if (renk == Tz.turuncu) Parlak else SolidColor(renk)).then(if (tikla != null) Modifier.clickable(onClick = tikla).heightIn(min = 44.dp) else Modifier).padding(horizontal = 16.dp, vertical = 9.dp), contentAlignment = Alignment.Center) { Yazi(t, 15, yazi, true, satir = 1) }

@Composable
fun Cubuk(oran: Float, renk: Color, zemin: Color = Tz.cizgi, boy: Int = 10) {
    val a = acilis(1100); Canvas(Modifier.fillMaxWidth().height(boy.dp).clip(CircleShape)) { drawRect(zemin); val w = size.width * oran.coerceIn(0f, 1f) * a.value; if (w > 0) drawRoundRect(renk, size = Size(w, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)) }
}

/** Satır içinde anahtar; Liste'nin içinde durur. */
@Composable
fun AnahtarKart(ad: String, alt: String, acik: Boolean, modifier: Modifier = Modifier, ikon: ImageVector? = null, degis: (Boolean) -> Unit) {
    val x by animateDpAsState(if (acik) 22.dp else 0.dp, if (Store.s.reduceMotion) snap() else tween(200), label = "a")
    Row(modifier.fillMaxWidth().heightIn(min = 66.dp).toggleable(acik, role = Role.Switch, onValueChange = degis).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (ikon != null) { Hale(ikon); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) { Yazi(ad, 17, kalin = true); Yazi(alt, 15, Tz.soluk) }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(54.dp, 32.dp).clip(CircleShape).background(if (acik) Parlak else SolidColor(Color(0xFF4A5260))).padding(3.dp)) { Box(Modifier.offset(x = x).size(26.dp).clip(CircleShape).background(if (acik) Tz.zemin else Color.White)) }
    }
}

@Composable
fun GeriDugmesi(tikla: () -> Unit = { Nav.back() }) = Box(Modifier.padding(end = 4.dp).size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = tikla), contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Rounded.ArrowBackIos, "Geri", Modifier.padding(start = 6.dp).size(20.dp), tint = Tz.krem) }
/** Başlık satırı: iç sayfada geri oku, ana sayfada büyük ad. */
@Composable
fun BaslikSatiri(ad: String, alt: String? = null, modifier: Modifier = Modifier, geri: (() -> Unit)? = null, sag: @Composable RowScope.() -> Unit = {}) { val ic = remember { geri != null || Nav.stack.size > 1 }
    Row(modifier.fillMaxWidth().heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) { if (ic) GeriDugmesi { if (geri != null) geri() else Nav.back() } else Spacer(Modifier.width(6.dp)); Column(Modifier.weight(1f)) { Baslik(ad, boy = if (ic) 32 else 41); if (alt != null) Yazi(alt, 15, Tz.soluk) }; sag() } }

/** Kaydırmalı sayfa. */
@Composable
fun Sayfa(ad: String, alt: String? = null, sag: @Composable RowScope.() -> Unit = {}, geri: (() -> Unit)? = null, ic: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 28.dp)) { BaslikSatiri(ad, alt, geri = geri, sag = sag); Spacer(Modifier.height(16.dp)); ic() }

/** Telefonun kendi ses tanıması; Türkçe. */
@Composable
fun sesle(soru: String, sonuc: (String) -> Unit): () -> Unit {
    val son by rememberUpdatedState(sonuc)
    val l = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { son(it.replaceFirstChar { c -> c.titlecase(TR) }) } }
    return { Lock.suppress = true
        runCatching { l.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR").putExtra(RecognizerIntent.EXTRA_PROMPT, soru)) }
            .onFailure { Lock.suppress = false; Snack.show("Bu telefonda ses tanıma bulunamadı") } }
}

// ============================ Açılış ============================
object Acildi { var bitti by mutableStateOf(false) }

/** Logo parlayarak belirir, altında ad. Uygulama ilk açıldığında bir kez oynar. */
@Composable
fun AcilisEkrani() {
    val a = remember { Animatable(0f) }; val son = remember { Animatable(1f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(800, easing = CubicBezierEasing(.2f, .8f, .2f, 1f))); delay(150); son.animateTo(0f, tween(220)); Acildi.bitti = true }
    Column(Modifier.fillMaxSize().graphicsLayer { alpha = son.value }.zemin().clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { Acildi.bitti = true }, Arrangement.Center, Alignment.CenterHorizontally) {
        Canvas(Modifier.graphicsLayer { alpha = a.value; scaleX = .86f + .14f * a.value; scaleY = scaleX }.size(124.dp).cam(RoundedCornerShape(36.dp), Color(0xFF5E95F5), Color(0xFF2146A0), 16.dp)) { val k = size.width * .62f / 31f; val b = size.width * .19f; translate(b, b) { scale(k, k, Offset.Zero) { drawPath(yol("M8 22C8 14 14 9 21 9"), Color.White, style = Stroke(4f, cap = StrokeCap.Round)); drawCircle(Color.White, 3f, Offset(22f, 21f)) } } }
        Spacer(Modifier.height(24.dp)); Baslik("Rota", Modifier.graphicsLayer { alpha = a.value; translationY = (1 - a.value) * 14.dp.toPx() }, 56)
    }
}

// ============================ Alt çubuk ============================
/** Yüzen hap: seçili bölüm adıyla açılır. */
@Composable
fun AltCubuk() { val kok = Nav.stack.first()
    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(18.dp, 4.dp, 18.dp, 14.dp).cam(CircleShape, Color(0xFF1E2636), Color(0xFF121823), 14.dp).padding(8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        val b: @Composable (String, ImageVector, Route) -> Unit = { ad, ik, r -> val sec = kok::class == r::class
            Row(Modifier.height(50.dp).clip(CircleShape).background(if (sec) Parlak else SolidColor(Color.Transparent)).selectableTab(sec) { Nav.tab(r) }.then(if (sec) Modifier.padding(horizontal = 17.dp) else Modifier.width(52.dp)), Arrangement.Center, Alignment.CenterVertically) { Icon(ik, if (sec) null else ad, Modifier.size(24.dp), tint = if (sec) Tz.zemin else Tz.soluk); if (sec) { Spacer(Modifier.width(8.dp)); Yazi(ad, 16, Tz.zemin, true, satir = 1) } } }
        b("Bugün", Icons.Rounded.Home, Route.Home); b("Okul", Icons.Rounded.School, Route.Okul)
        Box(Modifier.size(50.dp).clip(CircleShape).background(Tz.cizgi).clickable(role = Role.Button) { Nav.go(Route.Ekle()) }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Yeni ekle", Modifier.size(26.dp), tint = Tz.krem) }
        b("Günlük", Icons.Rounded.MenuBook, Route.Gunluk); b("Odak", Icons.Rounded.Timer, Route.Focus())
    }
}
private fun Modifier.selectableTab(sec: Boolean, t: () -> Unit) = this.then(Modifier.clickable(role = Role.Tab, onClick = t).semantics { selected = sec })
