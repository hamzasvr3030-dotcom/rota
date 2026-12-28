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

/** Tasarımın sabit renkleri: arazi haritası, gece. */
object Tz {
    val zemin = Color(0xFF10201F); val nav = Color(0xFF172B29); val kart = Color(0xFF1D3532); val cizgi = Color(0xFF2A4A46); val izohips = Color(0xFF1D3633)
    val krem = Color(0xFFEDF3EE); val soluk = Color(0xFFA9BDB6); val yosun = Color(0xFF7F9A92); val kremKoyu = Color(0xFFD3DFD8); val kremCizgi = Color(0xFFC9D6CF); val kremYazi = Color(0xFF48605A)
    val turuncu = Color(0xFFFF7A45); val turuncuAcik = Color(0xFFFF8A5B); val kor = Color(0xFFE85F28); val kiremit = Color(0xFFA83A10); val gok = Color(0xFF8CC7E8); val yesil = Color(0xFF5FD3A0)
    val orman = Color(0xFF1C6B4A); val sari = Color(0xFFFFD23F); val kirmizi = Color(0xFFB3261E); val tepe1 = Color(0xFF3E7D86); val tepe2 = Color(0xFF1F4A48); val gece = Color(0xFF0D2230)
    val aliskanlik = listOf(gok, turuncu, yesil, sari, Color(0xFFE79AC0), Color(0xFFB9A4F0))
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

private const val IZOHIPS = "M190 -20C260 30 330 20 410 70M150 -20C230 60 320 50 410 110M110 -20C200 90 310 84 410 150M-20 560C70 540 90 640 180 650S330 720 410 690M-20 600C60 585 80 680 170 690S320 760 410 735M-20 520C80 495 110 600 200 610S340 680 410 645M300 330C350 300 400 350 372 400S270 430 262 385S270 345 300 330ZM312 350C345 332 374 362 356 392S294 410 288 382S296 358 312 350Z"
fun Modifier.arazi() = background(Tz.zemin).drawBehind { val k = size.width / 390f; scale(k, k, Offset.Zero) { drawPath(yol(IZOHIPS), Tz.izohips, style = Stroke(1.5f)) } }

@Composable
fun Baslik(t: String, modifier: Modifier = Modifier, boy: Int = 46, renk: Color = Tz.krem) =
    Text(t, modifier.semantics { heading() }, color = renk, fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = boy.sp, lineHeight = (boy + 3).sp)

@Composable
fun Yazi(t: String, boy: Int = 17, renk: Color = Tz.krem, kalin: Boolean = false, modifier: Modifier = Modifier, satir: Int = Int.MAX_VALUE, hiza: TextAlign? = null) =
    Text(t, modifier, color = renk, fontSize = boy.sp, lineHeight = (boy * 1.35f).sp, fontWeight = if (kalin) FontWeight.SemiBold else FontWeight.Normal, maxLines = satir, overflow = TextOverflow.Ellipsis, textAlign = hiza)

@Composable
fun Kart(renk: Color = Tz.kart, modifier: Modifier = Modifier, kose: Int = 24, yatay: Int = 18, dikey: Int = 14, tikla: (() -> Unit)? = null, ic: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(kose.dp)).background(renk).then(if (tikla != null) Modifier.clickable(onClick = tikla) else Modifier).padding(yatay.dp, dikey.dp), content = ic)

@Composable
fun YuvarlakDugme(ikon: ImageVector, ad: String, renk: Color = Tz.kart, yazi: Color = Tz.krem, boy: Int = 48, tikla: () -> Unit) =
    Box(Modifier.size(boy.dp).clip(CircleShape).background(renk).clickable(role = Role.Button, onClickLabel = ad, onClick = tikla), contentAlignment = Alignment.Center) { Icon(ikon, ad, Modifier.size((boy * .46f).dp), tint = yazi) }

@Composable
fun GenisDugme(t: String, modifier: Modifier = Modifier, renk: Color = Tz.turuncu, yazi: Color = Tz.zemin, boy: Int = 56, acik: Boolean = true, tikla: () -> Unit) =
    Box(modifier.heightIn(min = boy.dp).clip(RoundedCornerShape((boy / 2).dp)).background(if (acik) renk else renk.copy(alpha = .35f)).clickable(enabled = acik, role = Role.Button, onClick = tikla).padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Yazi(t, if (boy >= 50) 18 else 16, yazi, true, satir = 1) }

@Composable
fun Etiket(t: String, renk: Color = Tz.kremKoyu, yazi: Color = Tz.zemin, tikla: (() -> Unit)? = null) =
    Box(Modifier.clip(RoundedCornerShape(18.dp)).background(renk).then(if (tikla != null) Modifier.clickable(onClick = tikla).heightIn(min = 44.dp) else Modifier).padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) { Yazi(t, 15, yazi, true, satir = 1) }

@Composable
fun Cubuk(oran: Float, renk: Color, zemin: Color = Tz.cizgi, boy: Int = 10) {
    val a = acilis(1100); Canvas(Modifier.fillMaxWidth().height(boy.dp).clip(CircleShape)) { drawRect(zemin); val w = size.width * oran.coerceIn(0f, 1f) * a.value; if (w > 0) drawRoundRect(renk, size = Size(w, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)) }
}

/** Tasarımdaki tarzda anahtar. */
@Composable
fun AnahtarKart(ad: String, alt: String, acik: Boolean, modifier: Modifier = Modifier, degis: (Boolean) -> Unit) {
    val x by animateDpAsState(if (acik) 24.dp else 0.dp, if (Store.s.reduceMotion) snap() else tween(200), label = "a")
    Row(modifier.fillMaxWidth().heightIn(min = 72.dp).clip(RoundedCornerShape(20.dp)).background(Tz.kart).toggleable(acik, role = Role.Switch, onValueChange = degis).padding(18.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Yazi(ad, 18, kalin = true); Yazi(alt, 15, Tz.soluk) }
        Spacer(Modifier.width(14.dp))
        Box(Modifier.size(56.dp, 32.dp).clip(CircleShape).background(if (acik) Tz.turuncu else Color(0xFF4A6660)).padding(4.dp)) { Box(Modifier.offset(x = x).size(24.dp).clip(CircleShape).background(Color.White)) }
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

/** Turuncu yol yukarıdan iner, sonra ad belirir. Uygulama ilk açıldığında bir kez oynar. */
@Composable
fun AcilisEkrani() {
    val a = remember { Animatable(0f) }; val son = remember { Animatable(1f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(1800, easing = LinearEasing)); delay(250); son.animateTo(0f, tween(260)); Acildi.bitti = true }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = son.value }.background(Tz.zemin).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { Acildi.bitti = true }) {
        Canvas(Modifier.fillMaxSize()) { val k = size.width / 250f; val f = CubicBezierEasing(.3f, .1f, .2f, 1f).transform((a.value * 1.8f / 1.4f).coerceAtMost(1f))
            scale(k, k, Offset.Zero) { kismi(yol("M125 -10C125 64 190 60 190 120S60 184 60 246S125 310 125 366"), 0f, f, Tz.turuncu, 26f) } }
        Baslik("Rota", Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 64.dp).graphicsLayer { val g = FastOutSlowInEasing.transform(((a.value * 1.8f - 1.1f) / .7f).coerceIn(0f, 1f)); alpha = g; translationY = (1 - g) * 40.dp.toPx() }, 92)
    }
}

// ============================ Alt çubuk ============================
@Composable
fun AltCubuk() {
    val kok = Nav.stack.first()
    Row(Modifier.fillMaxWidth().background(Tz.nav).navigationBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val b: @Composable RowScope.(String, Route) -> Unit = { ad, r -> val sec = kok::class == r::class
            Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(18.dp)).selectableTab(sec) { Nav.tab(r) }, contentAlignment = Alignment.Center) { Yazi(ad, 15, if (sec) Tz.turuncuAcik else Color(0xFFB7C8C2), true, satir = 1) } }
        b("Bugün", Route.Home); b("Okul", Route.Okul)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { YuvarlakDugme(Icons.Rounded.Add, "Yeni ekle", Tz.turuncu, Tz.zemin, 58) { Nav.go(Route.Ekle()) } }
        b("Günlük", Route.Gunluk); b("Odak", Route.Focus())
    }
}
private fun Modifier.selectableTab(sec: Boolean, t: () -> Unit) = this.then(Modifier.clickable(role = Role.Tab, onClick = t).semantics { selected = sec })
