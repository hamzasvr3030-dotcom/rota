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

/** Taş tasarımı: gri zemin, açık karolar, koyu panel. Renk yalnız anlam taşıdığında kullanılır. */
object Tz {
    val zemin = Color(0xFFD9DDDE); val nav = Color(0xFFEFF1F1); val kart = Color(0xFFEFF1F1); val cizgi = Color(0xFFCFD6D8)
    val krem = Color(0xFF1E2326); val soluk = Color(0xFF50585C); val yosun = Color(0xFF5D666B); val kremKoyu = cizgi; val kremCizgi = Color(0xFFC3CBCE); val kremYazi = soluk
    val turuncu = Color(0xFF2A3034); val turuncuAcik = Color(0xFF2A3034); val kor = turuncu; val kiremit = turuncu; val gok = Color(0xFF4A5C68); val yesil = Color(0xFF3B6B58)
    val orman = yesil; val sari = Color(0xFF76571D); val kirmizi = Color(0xFFA3392C); val tepe1 = Color(0xFF4A5C68); val gece = zemin
    val panel = Color(0xFF2A3034); val panelYazi = Color(0xFFF1F3F3); val panelSoluk = Color(0xFFB4BCC0)
    val aliskanlik = listOf(turuncu, gok, yesil, sari, Color(0xFF86496A), Color(0xFF6A557F))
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

fun Modifier.arazi() = background(Tz.zemin)

@Composable
fun Baslik(t: String, modifier: Modifier = Modifier, boy: Int = 46, renk: Color = Tz.krem) =
    Text(t, modifier.semantics { heading() }, color = renk, fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = (boy * if (boy >= 56) .7f else .74f).sp, lineHeight = (boy * .92f).sp, letterSpacing = if (boy >= 56) (-.04).em else (-.02).em)

@Composable
fun Yazi(t: String, boy: Int = 17, renk: Color = Tz.krem, kalin: Boolean = false, modifier: Modifier = Modifier, satir: Int = Int.MAX_VALUE, hiza: TextAlign? = null) =
    Text(t, modifier, color = renk, fontSize = boy.sp, lineHeight = (boy * 1.35f).sp, fontWeight = if (kalin) FontWeight.SemiBold else FontWeight.Normal, maxLines = satir, overflow = TextOverflow.Ellipsis, textAlign = hiza)

@Composable
fun Kart(renk: Color = Tz.kart, modifier: Modifier = Modifier, kose: Int = 22, yatay: Int = 18, dikey: Int = 14, tikla: (() -> Unit)? = null, ic: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(kose.dp)).background(renk).then(if (tikla != null) Modifier.clickable(onClick = tikla) else Modifier).padding(yatay.dp, dikey.dp), content = ic)

@Composable
fun YuvarlakDugme(ikon: ImageVector, ad: String, renk: Color = Tz.kart, yazi: Color = Tz.krem, boy: Int = 48, tikla: () -> Unit) =
    Box(Modifier.size(boy.dp).clip(RoundedCornerShape((boy / 3).dp)).background(renk).clickable(role = Role.Button, onClickLabel = ad, onClick = tikla), contentAlignment = Alignment.Center) { Icon(ikon, ad, Modifier.size((boy * .46f).dp), tint = yazi) }

@Composable
fun GenisDugme(t: String, modifier: Modifier = Modifier, renk: Color = Tz.turuncu, yazi: Color = Tz.zemin, boy: Int = 56, acik: Boolean = true, tikla: () -> Unit) =
    Box(modifier.heightIn(min = boy.dp).clip(RoundedCornerShape(if (boy >= 50) 20.dp else 16.dp)).background(if (acik) renk else renk.copy(alpha = .35f)).clickable(enabled = acik, role = Role.Button, onClick = tikla).padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Yazi(t, if (boy >= 50) 18 else 16, yazi, true, satir = 1) }

@Composable
fun Etiket(t: String, renk: Color = Tz.kremKoyu, yazi: Color = if (renk == Tz.turuncu) Tz.zemin else Tz.krem, tikla: (() -> Unit)? = null) =
    Box(Modifier.clip(RoundedCornerShape(18.dp)).background(renk).then(if (tikla != null) Modifier.clickable(onClick = tikla).heightIn(min = 44.dp) else Modifier).padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) { Yazi(t, 15, yazi, true, satir = 1) }

@Composable
fun Cubuk(oran: Float, renk: Color, zemin: Color = Tz.cizgi, boy: Int = 10) {
    val a = acilis(1100); Canvas(Modifier.fillMaxWidth().height(boy.dp).clip(CircleShape)) { drawRect(zemin); val w = size.width * oran.coerceIn(0f, 1f) * a.value; if (w > 0) drawRoundRect(renk, size = Size(w, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)) }
}

/** Tasarımdaki tarzda anahtar. */
@Composable
fun AnahtarKart(ad: String, alt: String, acik: Boolean, modifier: Modifier = Modifier, degis: (Boolean) -> Unit) {
    val x by animateDpAsState(if (acik) 24.dp else 0.dp, if (Store.s.reduceMotion) snap() else tween(200), label = "a")
    Row(modifier.fillMaxWidth().heightIn(min = 72.dp).clip(RoundedCornerShape(22.dp)).background(Tz.kart).toggleable(acik, role = Role.Switch, onValueChange = degis).padding(18.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Yazi(ad, 18, kalin = true); Yazi(alt, 15, Tz.soluk) }
        Spacer(Modifier.width(14.dp))
        Box(Modifier.size(56.dp, 32.dp).clip(CircleShape).background(if (acik) Tz.turuncu else Color(0xFF98A2A7)).padding(4.dp)) { Box(Modifier.offset(x = x).size(24.dp).clip(CircleShape).background(Color.White)) }
    }
}

/** Kaydırmalı sayfa: arazi zemini, büyük başlık. */
@Composable
fun Sayfa(ad: String, alt: String? = null, sag: @Composable RowScope.() -> Unit = {}, zemin: Modifier = Modifier.arazi(), ic: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().then(zemin).verticalScroll(rememberScrollState()).statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) { Baslik(ad, Modifier.weight(1f), 44); sag() }
        if (alt != null) Yazi(alt, 17, Tz.soluk, modifier = Modifier.padding(horizontal = 4.dp))
        Spacer(Modifier.height(16.dp)); ic()
    }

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

/** Ad belirir, altından ince bir çizgi açılır. Uygulama ilk açıldığında bir kez oynar. */
@Composable
fun AcilisEkrani() {
    val a = remember { Animatable(0f) }; val son = remember { Animatable(1f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(900, easing = CubicBezierEasing(.2f, .8f, .2f, 1f))); delay(150); son.animateTo(0f, tween(220)); Acildi.bitti = true }
    Column(Modifier.fillMaxSize().graphicsLayer { alpha = son.value }.background(Tz.zemin).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { Acildi.bitti = true }, Arrangement.Center, Alignment.CenterHorizontally) {
        Baslik("Rota", Modifier.graphicsLayer { alpha = a.value }, 72); Spacer(Modifier.height(18.dp)); Canvas(Modifier.size(120.dp, 2.dp)) { drawRect(Tz.turuncu, size = Size(size.width * a.value, size.height)) }
    }
}

// ============================ Alt çubuk ============================
@Composable
fun AltCubuk() = Column {
    val kok = Nav.stack.first()
    Row(Modifier.fillMaxWidth().background(Tz.zemin).navigationBarsPadding().padding(16.dp, 8.dp, 16.dp, 12.dp).clip(RoundedCornerShape(24.dp)).background(Tz.panel).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
        val b: @Composable RowScope.(String, Route) -> Unit = { ad, r -> val sec = kok::class == r::class
            Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(18.dp)).background(if (sec) Tz.kart else Color.Transparent).selectableTab(sec) { Nav.tab(r) }, contentAlignment = Alignment.Center) { Yazi(ad, 14, if (sec) Tz.krem else Tz.panelSoluk, sec, satir = 1) } }
        b("Bugün", Route.Home); b("Okul", Route.Okul)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { YuvarlakDugme(Icons.Rounded.Add, "Yeni ekle", Color(0xFF444C51), Tz.panelYazi, 46) { Nav.go(Route.Ekle()) } }
        b("Günlük", Route.Gunluk); b("Odak", Route.Focus())
    }
}
private fun Modifier.selectableTab(sec: Boolean, t: () -> Unit) = this.then(Modifier.clickable(role = Role.Tab, onClick = t).semantics { selected = sec })
