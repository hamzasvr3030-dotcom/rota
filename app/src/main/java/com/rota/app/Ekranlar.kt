package com.rota.app

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import kotlin.math.sin

private const val PI2 = (2 * Math.PI).toFloat()
private fun gunAy(d: LocalDate) = "${d.dayOfMonth} ${Fmt.month(d.monthValue)}"

/** Sade metin kutusu: zemini yoktur, bulunduğu kartın üstüne yazar. */
@Composable
fun SadeAlan(v: String, d: (String) -> Unit, ipucu: String, modifier: Modifier = Modifier, boy: Int = 21, renk: Color = Tz.zemin, tekSatir: Boolean = false, sayi: Boolean = false, kalin: Boolean = false) =
    BasicTextField(v, d, modifier.semantics { contentDescription = ipucu }, singleLine = tekSatir, cursorBrush = SolidColor(Tz.kor), textStyle = TextStyle(color = renk, fontSize = boy.sp, lineHeight = (boy * 1.5f).sp, fontFamily = MaterialTheme.typography.bodyLarge.fontFamily, fontWeight = if (kalin) FontWeight.SemiBold else FontWeight.Normal),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, keyboardType = if (sayi) KeyboardType.Number else KeyboardType.Text),
        decorationBox = { ic -> Box { if (v.isEmpty()) Yazi(ipucu, boy, renk.copy(alpha = .62f)); ic() } })

// ============================ Günlük ============================
/** Kayıtsız günler alçak, sakin tepelerdir; turuncu çizgi yalnızca kayıtlı aralıkta gider. */
private fun dagNoktalari(v: List<Float?>): List<Offset> { val l = v.mapIndexedNotNull { i, x -> x?.let { i to it } }; val dogal = listOf(2.1f, 2.7f, 1.9f, 2.6f, 2f, 2.8f, 2.2f)
    return v.indices.map { i -> val a = l.lastOrNull { it.first < i }; val b = l.firstOrNull { it.first > i }; val y = v[i] ?: if (a != null && b != null) a.second + (b.second - a.second) * (i - a.first) / (b.first - a.first) else dogal[i]; Offset(27f + i * 56f, 176f - (y - 1) * 32f) } }
private fun dagYolu(n: List<Offset>, ezme: Float, kay: Float, kapali: Boolean) = Path().apply { fun y(o: Offset) = 200f - (200f - o.y) * ezme + kay
    moveTo(0f, y(n[0]) + 6f); var p = Offset(0f, y(n[0]) + 6f)
    (n.map { Offset(it.x, y(it)) } + Offset(390f, y(n.last()) + 6f)).forEach { q -> val m = (p.x + q.x) / 2; cubicTo(m, p.y, m, q.y, q.x, q.y); p = q }
    if (kapali) { lineTo(390f, 230f); lineTo(0f, 230f); close() } }

@Composable
fun GunlukEkrani() {
    if (Store.s.gunlukKilit && !Kilit.acik) { KilitliGunluk(); return }
    val d = Store.data; val t = today(); val bas = Fmt.weekStart(); val hepsi = GunlukDepo.hepsi; val ctx = LocalContext.current
    val v = Ruh.hafta(d.gunluk, bas); val dolu = v.any { it != null }; val n = remember(v) { dagNoktalari(v) }; val zirve = v.indices.filter { v[it] != null }.maxByOrNull { v[it]!! }
    val gecen = hepsi.firstOrNull { it.day == LocalDate.ofEpochDay(t).minusYears(1).toEpochDay() }; val bugun = hepsi.firstOrNull { it.day == t }
    val odak = d.focus.filter { it.kind == "focus" && Fmt.dayOf(it.start) == t }.sumOf { it.minutes - it.phone }
    val cipler = listOf(OkulHesap.dersler(Okul.veri, LocalDate.ofEpochDay(t)).size to "ders", d.tasks.count { x -> x.doneAt?.let { Fmt.dayOf(it) } == t } to "görev bitti", odak to "dk odak").filter { it.first > 0 }.map { "${it.first} ${it.second}" }
    val c = acilis(2000, anahtar = v); val nab = dongu(2000)
    val yaz = { s: Boolean -> Nav.go(Route.GunlukYaz(if (s) null else bugun?.id, ses = s)) }
    LazyColumn(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Tz.zemin, .5f to Tz.zemin, .5f to Tz.krem, 1f to Tz.krem))) {
        item {
            Column(Modifier.background(Tz.zemin).statusBarsPadding().padding(top = 12.dp)) {
                Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) { Baslik("Günlük", Modifier.weight(1f))
                    YuvarlakDugme(if (Store.s.gunlukKilit) Icons.Rounded.Lock else Icons.Rounded.LockOpen, "Günlüğü kilitle") { if (Store.s.gunlukKilit) Kilit.acik = false else Kilit.ac(ctx) { Store.settings { it.copy(gunlukKilit = true) }; Kilit.acik = false } } }
                Yazi(if (dolu) "Haftanın yükseltisi: iyi günler tepe, zor günler vadi" else "Yazdıkça haftanın tepeleri burada yükselir", 16, Tz.soluk, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                Box {
                    Cizim(390f, 230f, Modifier.fillMaxWidth(), if (zirve != null) "Haftalık ruh hâli, en yüksek gün ${Fmt.dow(LocalDate.ofEpochDay(bas + zirve))}" else "Bu hafta kayıt yok") {
                        listOf(Triple(1f, 0f, Color(0xFF1D3A37)), Triple(.78f, 16f, Color(0xFF26504A)), Triple(.45f, 18f, Color(0xFF33675E))).forEach { (e, k, r) -> drawPath(dagYolu(n, e, k, true), r) }
                        if (dolu) { val a = v.indexOfFirst { it != null }; val b = v.indexOfLast { it != null }; clipRect(if (a == 0) 0f else n[a].x, 0f, 27f + b * 56f + 1f, 230f) { kismi(dagYolu(n, 1f, 0f, false), 0f, c.value, Tz.turuncu, 5f) }; zirve?.let { val p = n[it]; val f = (sin(nab.value * PI2) + 1) / 2; drawCircle(Tz.krem.copy(alpha = .35f), 9f + f * 7f, p); drawCircle(Tz.krem, 9f, p) } }
                    }
                    if (zirve != null) BoxWithConstraints(Modifier.matchParentSize()) { val k = maxWidth / 390f; Yazi(Fmt.dow(LocalDate.ofEpochDay(bas + zirve)), 15, kalin = true, hiza = TextAlign.Center, modifier = Modifier.width(110.dp).offset((k * n[zirve].x - 55.dp).coerceIn(4.dp, maxWidth - 114.dp), (k * (n[zirve].y - 16f) - 22.dp).coerceAtLeast(0.dp))) }
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().background(Tz.krem).padding(24.dp, 22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Baslik(if (bugun == null) "Bugün nasıl geçti?" else "Bugünü yazdın", boy = 31, renk = Tz.zemin)
                Yazi(bugun?.body?.take(140)?.ifBlank { null } ?: "Yaz ya da mikrofona basıp anlat.", 18, Tz.kremYazi, satir = 3)
                if (cipler.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { cipler.forEach { Etiket(it) } }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { GenisDugme(if (bugun == null) "Yazmaya başla" else "Devam et", Modifier.weight(1f), Tz.zemin, Tz.krem) { yaz(false) }; YuvarlakDugme(Icons.Rounded.Mic, "Sesle anlat", Tz.turuncu, Tz.zemin, 56) { yaz(true) } }
                if (gecen != null) Column(Modifier.fillMaxWidth().clickable { Nav.go(Route.GunlukYaz(gecen.id)) }) { HorizontalDivider(color = Color(0xFFB9C9C1)); Yazi("Geçen yıl bugün", 15, Tz.kiremit, true, Modifier.padding(top = 14.dp)); Yazi(gecen.body.ifBlank { gecen.title }, 17, Tz.zemin, satir = 2) }
                if (hepsi.isNotEmpty()) { HorizontalDivider(color = Color(0xFFB9C9C1)); Yazi("Yazdıkların, ${hepsi.size}", 15, Tz.kiremit, true) }
            }
        }
        items(hepsi, key = { it.id }) { g -> val p = Ruh.puan(g.mood)
            Row(Modifier.fillMaxWidth().background(Tz.krem).combinedClickable(onLongClickLabel = "Seç", onLongClick = { Nav.go(Route.Secim("gunluk", g.id)) }) { Nav.go(Route.GunlukYaz(g.id)) }.padding(24.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Dag(p ?: 0, 44, p == null); Column(Modifier.padding(start = 14.dp).weight(1f)) { Yazi(Fmt.longDay(g.day), 15, Tz.kremYazi); Yazi(g.title.ifBlank { g.body.ifBlank { Ruh.ad(g.mood).ifBlank { "Boş kayıt" } } }, 17, Tz.zemin, true, satir = 1) }
            }
        }
    }
}

private val dagRenk = listOf(Color(0xFF7F9A92), Color(0xFF5E8A84), Color(0xFF3E7D86), Color(0xFFE07A4A), Color(0xFFFF7A45))
/** Ruh hâli dağı: 1 alçak tepe … 5 zirve. */
@Composable
private fun Dag(p: Int, en: Int, bos: Boolean = false) = Cizim(62f, 70f, Modifier.width(en.dp)) { val i = (p - 1).coerceIn(0, 4); val y = listOf(60f, 47f, 34f, 21f, 8f)[i]; drawPath(Path().apply { moveTo(2f, 70f); lineTo(31f, if (bos) 62f else y); lineTo(60f, 70f); close() }, if (bos) Tz.kremCizgi else dagRenk[i]) }

object Kilit {
    var acik by mutableStateOf(false)
    fun ac(ctx: android.content.Context, tamam: () -> Unit) { (ctx as? MainActivity)?.dogrula("Günlük", tamam) }
}

@Composable
private fun KilitliGunluk() {
    val ctx = LocalContext.current; val ac = { Kilit.ac(ctx) { Kilit.acik = true } }
    LaunchedEffect(Unit) { ac() }
    Column(Modifier.fillMaxSize().arazi().statusBarsPadding().padding(24.dp, 12.dp)) { Baslik("Günlük")
        Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(Icons.Rounded.Lock, null, Modifier.size(64.dp), tint = Tz.turuncu); Spacer(Modifier.height(16.dp)); Baslik("Kilitli", boy = 34); Spacer(Modifier.height(20.dp)); GenisDugme("Parmak iziyle aç", Modifier.fillMaxWidth(), tikla = ac) } }
}

@Composable
fun GunlukYazEkrani(id: String?, sesle: Boolean) {
    if (Store.s.gunlukKilit && !Kilit.acik) { KilitliGunluk(); return }
    val ilk = remember { Store.data.gunluk.firstOrNull { it.id == id } ?: Gunluk(time = java.time.LocalTime.now().let { "%02d:%02d".format(it.hour, it.minute) }) }
    var metin by rememberSaveable { mutableStateOf(ilk.body) }; var ruh by rememberSaveable { mutableStateOf(ilk.mood) }; var silindi by remember { mutableStateOf(false) }
    val dinle = sesle("Bugünü anlat") { metin = (metin.trimEnd() + " " + it).trim() }
    var basladi by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (sesle && !basladi) { basladi = true; dinle() } }
    val kaydet = { if (!silindi && (metin != ilk.body || ruh != ilk.mood) && (metin.isNotBlank() || ruh != null)) GunlukDepo.kaydet(ilk.copy(body = metin.trim(), mood = ruh)) }
    DisposableEffect(Unit) { onDispose { kaydet() } }
    val sal = dongu(2500, true); val g = LocalDate.ofEpochDay(ilk.day)
    Column(Modifier.fillMaxSize().background(Tz.krem).imePadding().navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Box { Cizim(390f, 210f, Modifier.fillMaxWidth()) { drawRect(Tz.gok, size = Size(390f, 210f)); drawCircle(Tz.turuncu, 34f, Offset(300f, 92f - sal.value * 9f)); drawPath(yol("M0 160C60 110 90 120 140 146S230 90 270 120S350 150 390 126V211H0Z"), Tz.tepe1); drawPath(yol("M0 188C70 160 140 176 200 166S320 160 390 180V211H0Z"), Tz.tepe2) }
                Row(Modifier.statusBarsPadding().fillMaxWidth().padding(18.dp, 6.dp)) { YuvarlakDugme(Icons.Rounded.ChevronLeft, "Geri", Tz.zemin) { Nav.back() }; Spacer(Modifier.weight(1f))
                    if (Store.data.gunluk.any { it.id == ilk.id }) YuvarlakDugme(Icons.Rounded.DeleteOutline, "Sil", Tz.zemin) { silindi = true; GunlukDepo.sil(setOf(ilk.id)); Nav.back(); Snack.show("Çöp kutusuna taşındı") { GunlukDepo.geriAl(setOf(ilk.id)) } } } }
            Column(Modifier.padding(24.dp, 20.dp)) {
                Baslik("${Fmt.dow(g)}, ${gunAy(g)}", boy = 36, renk = Tz.zemin)
                if (ilk.title.isNotBlank()) Yazi(ilk.title, 20, Tz.zemin, true, Modifier.padding(top = 4.dp))
                Yazi("Bugünü anlat", 16, Tz.kiremit, true, Modifier.padding(top = 12.dp, bottom = 6.dp))
                SadeAlan(metin, { metin = it }, "Bugün en çok ne aklında kaldı?", Modifier.fillMaxWidth().heightIn(min = 190.dp))
                Yazi("Gün nasıldı?", 18, Tz.zemin, true, Modifier.padding(top = 16.dp, bottom = 8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) { Ruh.secenek.forEachIndexed { i, (k, ad) -> val sec = Ruh.puan(ruh) == i + 1
                    Column(Modifier.weight(1f).gir(i).clip(RoundedCornerShape(16.dp)).background(if (sec) Tz.kremKoyu else Color.Transparent).clickable(role = Role.RadioButton) { ruh = if (sec) null else k }.semantics { selected = sec }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) { Dag(i + 1, 54); Yazi(ad, 15, Tz.zemin, true, satir = 1) } } }
            }
        }
        Row(Modifier.fillMaxWidth().padding(24.dp, 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { GenisDugme("Kaydet", Modifier.weight(1f), Tz.zemin, Tz.krem, 60) { Nav.back() }; YuvarlakDugme(Icons.Rounded.Mic, "Sesle ekle", Tz.turuncu, Tz.zemin, 60, dinle) }
    }
}

// ============================ Odak ============================
@Composable
fun OdakEkrani(gorev: String?) {
    val ctx = LocalContext.current
    LaunchedEffect(gorev) { if (!Odak.suruyor && FocusState.paused == 0L) { if (gorev != null) { FocusState.taskId = gorev; Store.task(gorev)?.estMin?.takeIf { it in 5..180 }?.let { FocusState.planned = it } } } }
    var t by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { t = System.currentTimeMillis(); if (Odak.kontrol(ctx)) Snack.show(if (Odak.calisma) "Mola bitti" else "Yol bitti, mola zamanı"); delay(250) } }
    val sur = Odak.suruyor; val dur = FocusState.paused > 0; val cal = Odak.calisma; val s = Store.s
    val kalan = when { sur -> (FocusState.endAt - t).coerceAtLeast(0); dur -> FocusState.paused; else -> (if (cal) FocusState.planned else s.pomodoroBreak) * 60_000L }
    val is_ = FocusState.taskId?.let { Store.task(it) }; var sec by remember { mutableStateOf(false) }; var ses by remember { mutableStateOf(false) }
    val sal = dongu(2500, true); val ak = dongu(if (sur) 1200 else 6000)
    Box(Modifier.fillMaxSize().background(Tz.gok)) {
        Canvas(Modifier.fillMaxSize()) { val kx = size.width / 390f; val ky = size.height / 752f
            drawCircle(Tz.turuncu, 62f * kx, Offset(195f * kx, (356f - sal.value * 9f) * ky))
            scale(kx, ky, Offset.Zero) { drawPath(yol("M0 372C50 330 90 344 130 362S190 340 230 356S320 316 390 350V760H0Z"), Tz.tepe1); drawPath(yol("M0 412C70 384 140 398 195 392S320 380 390 408V760H0Z"), Tz.tepe2); drawPath(yol("M188 392H202L372 752H18Z"), Tz.zemin)
                drawLine(Tz.krem, Offset(195f, 400f), Offset(195f, 752f), 7f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(34f, 34f), if (dur) 0f else -ak.value * 68f)) } }
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp, 12.dp)) {
            Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = !sur && !dur) { sec = true }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Yazi(if (!cal) "Mola" else is_?.title ?: if (sur || dur) "Odak" else "Neye odaklanacaksın?", 20, Tz.gece, true, satir = 1, modifier = Modifier.weight(1f, false)); if (!sur && !dur && cal) Icon(Icons.Rounded.ExpandMore, null, tint = Tz.gece) }
            Text("%02d:%02d".format(kalan / 60_000, kalan / 1000 % 60), color = Tz.gece, fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = if (kalan >= 6_000_000) 112.sp else 136.sp, lineHeight = 136.sp, style = TextStyle(fontFeatureSettings = "tnum"), maxLines = 1, softWrap = false)
            Yazi(when { !cal -> "${s.pomodoroBreak} dakikalık mola"; dur -> "Mola verdin, yol seni bekliyor"; sur -> "${FocusState.planned} dakikalık yolun kalanı"; else -> if (Store.s.tersCevir) "Başlat ya da telefonu ters koy" else "Yolun uzunluğunu seç" }, 18, Tz.gece)
            Spacer(Modifier.weight(1f))
            Kart(Tz.krem, yatay = 20, dikey = 16) {
                if ((sur || dur) && cal) {
                    val g = Odak.gecen(t); val gm = (g / 60_000).toInt(); val dis = (Odak.sayac.ms / 60_000).toInt().coerceAtMost(gm); val top = FocusState.planned * 60_000f
                    Row { Yazi("Geçen süre", 17, Tz.zemin, true, Modifier.weight(1f)); Yazi("$gm dk", 17, Tz.zemin, true) }
                    Canvas(Modifier.padding(vertical = 12.dp).fillMaxWidth().height(14.dp).clip(CircleShape)) { drawRect(Tz.kremCizgi); val x = size.width * g / top; val y = size.width * Odak.sayac.ms.coerceAtMost(g) / top; drawRect(Tz.orman, size = Size(x - y, size.height)); drawRect(Tz.turuncu, Offset(x - y, 0f), Size(y, size.height)) }
                    Row { Yazi("${gm - dis} dk gerçek çalışma", 15, Tz.orman, true, Modifier.weight(1f)); Yazi("$dis dk telefon", 15, Tz.kiremit, true) }
                } else if (cal) {
                    val b = Store.data.focus.filter { it.kind == "focus" && Fmt.dayOf(it.start) == today() }.sumOf { it.minutes - it.phone }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf(25, 45, 60, 75, 90).forEach { m -> val x = FocusState.planned == m; Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(18.dp)).background(if (x) Tz.zemin else Tz.kremKoyu).clickable { FocusState.planned = m }, contentAlignment = Alignment.Center) { Yazi("$m", 18, if (x) Tz.krem else Tz.zemin, true) } } }
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) { Yazi("Bugün ${Fmt.dur(b)} odak", 16, Tz.kremYazi, modifier = Modifier.weight(1f)); Etiket(Ambient.kinds.firstOrNull { it.first == Ambient.playing }?.second ?: "Ortam sesi") { ses = true } }
                } else Yazi("Kalk, su iç, pencereden bak.", 18, Tz.zemin, true)
            }
            Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                when { sur && cal -> { GenisDugme("Mola ver", Modifier.weight(1f)) { Odak.duraklat(ctx) }; GenisDugme("Bitir", Modifier.weight(1f), Tz.cizgi, Tz.krem) { Odak.bitir(ctx) } }
                    dur -> { GenisDugme("Devam et", Modifier.weight(1f)) { Odak.basla(ctx) }; GenisDugme("Bitir", Modifier.weight(1f), Tz.cizgi, Tz.krem) { Odak.bitir(ctx) } }
                    !cal -> { if (!sur) GenisDugme("Molayı başlat", Modifier.weight(1f)) { Odak.basla(ctx) }; GenisDugme(if (sur) "Molayı bitir" else "Geç", Modifier.weight(1f), Tz.cizgi, Tz.krem) { Odak.bitir(ctx) } }
                    else -> GenisDugme("Yola çık", Modifier.weight(1f)) { Odak.basla(ctx) } } }
        }
    }
    if (sur) KeepScreenOn()
    if (Store.s.tersCevir) TersCevir()
    if (sec) Alttan({ sec = false }) { Baslik("Neye odaklanacaksın?", boy = 30); Spacer(Modifier.height(10.dp))
        (listOf<Task?>(null) + Store.data.tasks.filter { it.status == TaskStatus.OPEN }.sortedBy { it.date ?: Long.MAX_VALUE }.take(20)).forEach { x -> Yazi(x?.title ?: "Göreve bağlama", 18, kalin = x?.id == FocusState.taskId, satir = 1, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { FocusState.taskId = x?.id; sec = false }.padding(vertical = 12.dp)) } }
    if (ses) Alttan({ ses = false }) { Baslik("Ortam sesi", boy = 30); Ambient.kinds.forEach { (k, l) -> Yazi(l, 18, if (Ambient.playing == k) Tz.turuncuAcik else Tz.krem, true, Modifier.fillMaxWidth().clickable { Ambient.toggle(k) }.padding(vertical = 12.dp)) }
        if (Ambient.playing.isNotBlank()) Slider(Store.s.ambientVol, { v -> Store.settings { it.copy(ambientVol = v) } }) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Alttan(kapat: () -> Unit, ic: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(onDismissRequest = kapat, containerColor = Tz.nav) { Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 28.dp), content = ic) }

// ============================ Hızlı ekle ============================
object Ekleme {
    val turler: List<Pair<String, ImageVector>> = listOf("Görev" to Icons.Rounded.Check, "Ders" to Icons.Rounded.School, "Alışkanlık" to Icons.Rounded.Autorenew, "Harcama" to Icons.Rounded.CreditCard, "Borç" to Icons.Rounded.SyncAlt, "Not" to Icons.Rounded.StickyNote2, "Hedef" to Icons.Rounded.Flag)
    private val para = Regex("""\d\s*(tl|lira|₺)""", RegexOption.IGNORE_CASE)
    fun tahmin(s: String) = if (BorcHesap.mi(s)) "Borç" else if (para.containsMatchIn(s)) "Harcama" else "Görev"
    fun ders(s: String): Ders? { val f = Fmt.fold(s); return Okul.veri.dersler.firstOrNull { f.contains(Fmt.fold(it.ad)) || f.contains(Fmt.fold(it.kisa)) } }

    private val sayi = listOf("bir", "iki", "üç", "dört", "beş", "altı", "yedi", "sekiz", "dokuz", "on bir", "on iki", "on")
    private val deger = mapOf("on" to 10, "on bir" to 11, "on iki" to 12) + sayi.take(9).mapIndexed { i, x -> x to i + 1 }
    private val saat = Regex("""(?<![\p{L}\d])(?:(sabah|öğleden sonra|öğlen|öğle|akşam|gece)\s+)?(saat\s+)?(\d{1,2}(?:[.:]\d{2})?|on bir|on iki|bir|iki|üç|dört|beş|altı|yedi|sekiz|dokuz|on)(\s*buçuk)?('?\s?(?:y|n)?[dt][ae]|(?:y|n)?[dt][ae])?(?![\p{L}\d])""", RegexOption.IGNORE_CASE)

    /** Konuşmadaki saati rakama çevirir: "akşam altıda" → "18:00". Saat olduğu belli değilse dokunmaz. */
    fun saatler(s: String): String = saat.replace(s) { m ->
        val (dilim, sz, n, bucuk, ek) = m.destructured
        if (dilim.isBlank() && sz.isBlank() && ek.isBlank()) return@replace m.value
        val p = n.lowercase(TR).split('.', ':'); var h = deger[p[0]] ?: p[0].toIntOrNull() ?: return@replace m.value; val dk = if (bucuk.isNotBlank()) 30 else p.getOrNull(1)?.toInt() ?: 0
        if (h > 23 || dk > 59) return@replace m.value
        when (dilim.lowercase(TR)) { "akşam", "öğleden sonra" -> if (h < 12) h += 12; "öğle", "öğlen" -> if (h in 1..5) h += 12; "gece" -> if (h in 8..11) h += 12 else if (h == 12) h = 0; "" -> if (h in 1..6 && !p[0].startsWith("0")) h += 12 }
        "%02d:%02d".format(h, dk)
    }

    /** Kaydeder; geri alma işini döndürür. */
    fun kaydet(tur: String, s: String): (() -> Unit)? = when (tur) {
        "Harcama" -> ButceHesap.coz(s)?.let { h -> ButceHesap.ekle(h); { ButceHesap.sil(setOf(h.id)) } }
        "Borç" -> (BorcHesap.coz(s) ?: ButceHesap.coz(s)?.let { h -> Borc(kisi = h.not.ifBlank { "Birisi" }, tutar = h.tutar, ver = true) })?.let { b -> BorcHesap.ekle(b); { BorcHesap.sil(setOf(b.id)) } }
        "Alışkanlık" -> Habit(name = s.trim(), color = Store.data.habits.size).let { h -> Store.saveHabit(h); { Store.deleteHabit(h.id) } }
        "Not" -> Note(title = s.trim().lineSequence().first().take(60), body = if (s.length > 60) s.trim() else "").let { n -> Store.saveNote(n); { Store.deleteNote(n.id) } }
        "Hedef" -> Goal(title = s.trim()).let { g -> Store.saveGoal(g); { Store.deleteGoal(g.id) } }
        else -> { val d = ders(s); val t = Nlp.parse(saatler(s)).toTask().let { t -> if (tur == "Ders" || d != null) t.copy(category = d?.kisa ?: "Ders", tags = (t.tags + "ders").distinct()) else t }; Store.saveTask(t); { Store.deleteTask(t.id) } }
    }
    /** Birden çok cümle varsa hepsini ayrı ayrı kaydeder; tür seçiliyse hepsi o türdür. */
    fun hepsini(tur: String?, l: List<String>): Pair<Int, () -> Unit>? { val g = l.map { kaydet(tur ?: tahmin(it), it) }; val v = g.filterNotNull(); return if (v.isEmpty()) null else v.size to { v.forEach { it() } } }
    fun cipler(tur: String, s: String): List<String> = listOf(tur) + when (tur) { "Borç" -> BorcHesap.coz(s)?.let { listOfNotNull(it.kisi, ButceHesap.tl(it.tutar), if (it.ver) "sen verdin" else "sen aldın", it.vade?.let(Fmt::day)) } ?: listOf("Tutar yok"); "Harcama" -> ButceHesap.coz(s)?.let { listOf(ButceHesap.tl(it.tutar), it.kat) } ?: listOf("Tutar yok"); "Görev", "Ders" -> Nlp.parse(saatler(s)).chips() + listOfNotNull(ders(s)?.kisa); else -> emptyList() }
}

@Composable
fun EkleEkrani(ilkTur: String?, hemen: Boolean = false) {
    var s by rememberSaveable { mutableStateOf("") }; var tur by rememberSaveable { mutableStateOf(ilkTur) }
    val dinle = sesle("Söyle, ekleyeyim") { s = it }; val nab = dongu(2000); val ctx = LocalContext.current; val t = tur ?: Ekleme.tahmin(s); val parca = cumleler(s)
    var basladi by rememberSaveable { mutableStateOf(false) }; LaunchedEffect(Unit) { if (hemen && !basladi) { basladi = true; dinle() } }
    Column(Modifier.fillMaxSize().arazi().verticalScroll(rememberScrollState()).statusBarsPadding().imePadding().padding(24.dp, 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Baslik("Söyle, ekleyeyim", Modifier.weight(1f), 44); YuvarlakDugme(Icons.Rounded.Close, "Kapat") { Nav.back() } }
        Box(Modifier.fillMaxWidth().height(210.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize()) { listOf(58, 78, 98).forEachIndexed { i, r -> val f = (sin((nab.value - i * .15f) * PI2) + 1) / 2; drawCircle(Tz.turuncu.copy(alpha = 1f - f * .5f), (r + f * 6).dp.toPx(), style = Stroke(3.dp.toPx())) } }
            YuvarlakDugme(Icons.Rounded.Mic, "Konuş", Tz.turuncu, Tz.zemin, 96, dinle) }
        Kart(Tz.krem, Modifier.gir(), yatay = 20, dikey = 18) {
            Yazi(if (s.isBlank()) "Bas ve söyle ya da yaz" else "Duyduğum", 15, Tz.kiremit, true); Spacer(Modifier.height(8.dp))
            SadeAlan(s, { s = it }, when (t) { "Harcama" -> "45 TL dolmuş"; "Borç" -> "Robin'e 200 TL borç verdim"; "Alışkanlık" -> "Her gün 20 sayfa oku"; "Hedef" -> "Dönemi 3 ortalamayla bitir"; "Not" -> "Aklına geleni yaz"; else -> "Yarın akşam altıda Isı Transferi ödevine başla" }, Modifier.fillMaxWidth(), 23, kalin = true)
            if (s.isNotBlank()) { FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { if (parca.size > 1) parca.forEach { p -> Etiket(Ekleme.cipler(tur ?: Ekleme.tahmin(p), p).drop(1).take(2).let { c -> (listOf(p.take(28)) + c).joinToString(", ") }) } else Ekleme.cipler(t, s).forEach { Etiket(it) } }
                GenisDugme(if (parca.size > 1) "${parca.size} kaydı ekle" else "Ekle", Modifier.fillMaxWidth().padding(top = 14.dp), Tz.zemin, Tz.krem) { val cok = Ekleme.hepsini(tur, parca.ifEmpty { listOf(s) }); val geri = cok?.second; if (geri == null) Snack.show("Tutarı da söyle: 45 TL dolmuş") else { Reminders.rescheduleAll(ctx); s = ""; Nav.back(); Snack.show(if (cok.first > 1) "${cok.first} kayıt eklendi" else "$t eklendi", geri) } } } }
        Spacer(Modifier.height(16.dp))
        Ekleme.turler.chunked(3).forEachIndexed { r, l -> Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { l.forEachIndexed { i, (ad, ik) -> Karo(ad, ik, Modifier.weight(1f).gir(r * 3 + i), t == ad && (tur != null || s.isNotBlank())) { tur = if (tur == ad) null else ad } }; repeat(3 - l.size) { Spacer(Modifier.weight(1f)) } } }
        Yazi("Ayrıntılı form", 16, Tz.turuncuAcik, true, Modifier.heightIn(min = 48.dp).clickable { Nav.back(); Nav.go(when (t) { "Alışkanlık" -> Route.HabitEdit(); "Not" -> Route.NoteEdit(); "Hedef" -> Route.GoalEdit(); "Harcama" -> Route.Butce; "Borç" -> Route.Borclar; else -> Route.TaskEdit(date = today()) }) }.padding(vertical = 12.dp))
    }
}

@Composable
fun Karo(ad: String, ik: ImageVector, modifier: Modifier, sec: Boolean = false, boy: Int = 88, tikla: () -> Unit) =
    Column(modifier.heightIn(min = boy.dp).clip(RoundedCornerShape(20.dp)).background(if (sec) Tz.turuncu else Tz.kart).clickable(role = Role.Button, onClick = tikla).semantics { selected = sec }.padding(4.dp, 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(ik, null, Modifier.size(26.dp), tint = if (sec) Tz.zemin else Tz.turuncuAcik); Yazi(ad, 16, if (sec) Tz.zemin else Tz.krem, true, Modifier.padding(top = 6.dp), 1, TextAlign.Center) }

// ============================ Çoklu seçme ============================
private data class Oge(val id: String, val ad: String, val alt: String)

@Composable
fun SecimEkrani(tur: String, ilk: String) {
    var sec by rememberSaveable(saver = androidx.compose.runtime.saveable.listSaver<MutableState<Set<String>>, String>({ it.value.toList() }, { mutableStateOf(it.toSet()) })) { mutableStateOf(setOf(ilk).filter { it.isNotBlank() }.toSet()) }
    val d = Store.data; val ctx = LocalContext.current; var tarih by remember { mutableStateOf(false) }; var etiket by remember { mutableStateOf(false) }
    val l = when (tur) {
        "gorev" -> d.tasks.filter { it.status == TaskStatus.OPEN }.sortedWith(compareBy({ it.date ?: Long.MAX_VALUE }, { it.time ?: 9999 })).map { Oge(it.id, it.title, (it.date?.let(Fmt::day) ?: "Tarihsiz") + (it.time?.let { x -> " " + Fmt.time(x) } ?: "") + if (it.repeat != Repeat.NONE) ", ${it.repeat.label.lowercase(TR)}" else "") }
        "aliskanlik" -> d.habits.filter { !it.archived }.map { Oge(it.id, it.name, it.freq.label) }
        "gunluk" -> GunlukDepo.hepsi.map { Oge(it.id, it.title.ifBlank { it.body.take(80) }.ifBlank { Ruh.ad(it.mood) }, Fmt.longDay(it.day)) }
        "harcama" -> d.butce.kalem.filter { it.sil == null }.sortedByDescending { it.at }.map { Oge(it.id, ButceHesap.tl(it.tutar) + " " + it.not, "${it.kat}, ${Fmt.day(it.day)}") }
        "borc" -> d.borc.filter { it.sil == null }.sortedByDescending { it.day }.map { Oge(it.id, "${it.kisi}, ${ButceHesap.tl(it.tutar)}", (if (it.ver) "Sen verdin" else "Sen aldın") + if (it.odendi != null) ", kapandı" else "") }
        "program" -> d.program.sortedWith(compareBy({ it.gun }, { it.bas })).map { Oge(it.id, it.ad, "${listOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")[it.gun - 1]} ${Fmt.time(it.bas)} – ${Fmt.time(it.bit)}") }
        "not" -> d.notes.sortedByDescending { it.updated }.map { Oge(it.id, it.title, it.body.take(60)) }
        "kitap" -> d.books.map { Oge(it.id, it.title, it.author) }
        else -> d.media.map { Oge(it.id, it.title, it.type.label) }
    }
    sec = sec.filter { id -> l.any { it.id == id } }.toSet().let { if (it.size == sec.size) sec else it }
    val hep = l.isNotEmpty() && sec.size == l.size
    fun bitti(m: String, geri: (() -> Unit)? = null) { sec = emptySet(); Nav.back(); Reminders.rescheduleAll(ctx); Snack.show(m, geri) }
    fun sil() { val ids = sec; val n = ids.size; val cop0 = d.trash.map { it.id }.toSet()
        when (tur) { "gorev" -> ids.forEach(Store::deleteTask); "aliskanlik" -> ids.forEach(Store::deleteHabit); "gunluk" -> GunlukDepo.sil(ids); "harcama" -> ButceHesap.sil(ids); "borc" -> BorcHesap.sil(ids); "program" -> Store.update { x -> x.copy(program = x.program.filter { it.id !in ids }) }; "not" -> ids.forEach(Store::deleteNote); "kitap" -> ids.forEach { Store.deleteBook(it, true) }; else -> ids.forEach(Store::deleteMedia) }
        bitti(if (tur == "program") "$n blok silindi" else "$n kayıt çöp kutusunda") { when (tur) { "program" -> Store.update { x -> x.copy(program = x.program + d.program.filter { it.id in ids }) }; "gunluk" -> GunlukDepo.geriAl(ids); "harcama" -> ButceHesap.sil(ids, true); "borc" -> BorcHesap.sil(ids, true); else -> Store.data.trash.filter { it.id !in cop0 }.forEach(Store::restoreTrash) } } }
    Column(Modifier.fillMaxSize().background(Tz.zemin).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) { Baslik(if (sec.isEmpty()) "Seç" else "${sec.size} seçildi", Modifier.weight(1f)); GenisDugme(if (hep) "Bırak" else "Tümünü seç", renk = Tz.kart, yazi = Tz.krem, boy = 48) { sec = if (hep) emptySet() else l.map { it.id }.toSet() } }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { items(l, key = { it.id }) { o -> val x = o.id in sec
            Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(RoundedCornerShape(20.dp)).background(if (x) Tz.krem else Tz.kart).clickable(role = Role.Checkbox) { sec = if (x) sec - o.id else sec + o.id }.semantics { selected = x }.padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(30.dp)) { val k = size.width / 30f; scale(k, k, Offset.Zero) { if (x) drawCircle(Tz.turuncu, 13f, Offset(15f, 15f)); drawCircle(if (x) Tz.turuncu else Tz.yosun, 13f, Offset(15f, 15f), style = Stroke(2.5f)); if (x) drawPath(yol("M9 15.5L13 19.5L21 10.5"), Tz.zemin, style = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
                Column(Modifier.padding(start = 14.dp)) { Yazi(o.ad, 18, if (x) Tz.zemin else Tz.krem, true, satir = 1); if (o.alt.isNotBlank()) Yazi(o.alt, 14, if (x) Tz.kremYazi else Tz.soluk, satir = 1) } } } }
        Kart(Tz.krem, Modifier.padding(16.dp, 8.dp), 28, 14, 14) { val v = sec.isNotEmpty()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { val b: @Composable RowScope.(String, Boolean, () -> Unit) -> Unit = { ad, tehlike, f -> Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(20.dp)).background((if (tehlike) Tz.kirmizi else Tz.kremKoyu).copy(alpha = if (v) 1f else .45f)).clickable(enabled = v, role = Role.Button, onClick = f), contentAlignment = Alignment.Center) { Yazi(ad, 16, if (tehlike) Color.White else Tz.zemin, true, satir = 1) } }
                if (tur == "gorev") { b("Bitir", false) { val i = sec; i.forEach(Store::toggleDone); bitti("${i.size} görev bitti") }; b("Taşı", false) { tarih = true } }
                if (tur == "aliskanlik") b("Bugün yaptım", false) { val i = sec; i.forEach { Store.markHabit(it, today(), HabitMark.DONE) }; bitti("${i.size} alışkanlık işaretlendi") }
                if (tur == "gorev" || tur == "gunluk") b("Etiketle", false) { etiket = true }
                b("Sil", true, ::sil) }
            Yazi("Silinen her yerden kalkar, 30 gün çöp kutusunda bekler", 14, Color(0xFF3E554F), hiza = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) }
    }
    if (tarih) DatePick(today() + 1, { tarih = false }) { g -> if (g != null) { val i = sec; i.forEach { Store.postpone(it, g) }; bitti("${i.size} görev ${Fmt.day(g)} gününe taşındı") } }
    if (etiket) { var e by remember { mutableStateOf("") }; AlertDialog({ etiket = false }, title = { Text("Etiket") }, text = { Field(e, { e = it.trim().removePrefix("#") }, "Örnek: okul") }, confirmButton = { TextButton(enabled = e.isNotBlank(), onClick = { etiket = false; val i = sec
        Store.update { x -> if (tur == "gorev") x.copy(tasks = x.tasks.map { if (it.id in i) it.copy(tags = (it.tags + e).distinct(), updated = now()) else it }) else x.copy(gunluk = x.gunluk.map { if (it.id in i) it.copy(tags = (it.tags + e).distinct(), updated = now()) else it }) }; bitti("${i.size} kayıt etiketlendi") }) { Text("Etiketle") } }) }
}

// ============================ Alışkanlıklar ============================
@Composable
fun AliskanlikEkrani() {
    val d = Store.data; val t = today(); val bas = Fmt.weekStart(); val l = d.habits.filter { !it.archived }; val nab = dongu(2000)
    val y = yol("M8 58C60 58 60 20 110 26S180 56 220 40S270 14 292 14"); val nok = listOf(10f to 58f, 62f to 44f, 108f to 26f, 152f to 38f, 196f to 49f, 242f to 29f, 290f to 14f).map { Offset(it.first, it.second) }
    Sayfa("Alışkanlıklar", "Her gün bir adım, bayrak pazar günü") {
        l.forEachIndexed { i, h -> val r = Tz.aliskanlik[h.color.mod(Tz.aliskanlik.size)]; val gun = (0..6).map { Store.habitMark(h.id, bas + it)?.mark?.let { m -> m != HabitMark.SKIPPED } == true }; val yap = { g: Int -> val gn = bas + g; if (gn <= t) { val v = gun[g]; Store.markHabit(h.id, gn, if (v) null else HabitMark.DONE, if (v) 0.0 else h.target) } }
            Column(Modifier.padding(bottom = 10.dp).gir(i).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Tz.nav).combinedClickable(onLongClickLabel = "Seç", onLongClick = { Nav.go(Route.Secim("aliskanlik", h.id)) }) { Nav.go(Route.HabitDetail(h.id)) }.padding(20.dp, 14.dp)) {
                Row { Yazi((h.emoji + " " + h.name).trim(), 20, kalin = true, modifier = Modifier.weight(1f), satir = 1); Yazi("${gun.count { it }} / 7", 17, r, true) }
                BoxWithConstraints(Modifier.padding(top = 8.dp)) { val k = maxWidth / 302f
                    Cizim(302f, 74f, Modifier.fillMaxWidth()) { drawPath(y, Tz.cizgi, style = Stroke(10f, cap = StrokeCap.Round)); nok.forEachIndexed { g, o -> val bg = bas + g == t; if (bg) drawCircle(r.copy(alpha = .35f), 13f + (sin(nab.value * PI2) + 1) * 3f, o); drawCircle(if (gun[g]) r else Tz.zemin, 10f, o); drawCircle(if (bas + g > t) r.copy(alpha = .45f) else r, 10f, o, style = Stroke(3f)) }
                        if (gun[6]) { drawLine(Tz.sari, Offset(290f, 14f), Offset(290f, -14f), 3f); drawPath(yol("M290 -14L306 -8L290 -2Z"), Tz.sari) } }
                    nok.forEachIndexed { g, o -> if (bas + g <= t) Box(Modifier.offset(k * o.x - 21.dp, k * o.y - 21.dp).size(42.dp).clip(CircleShape).toggleable42(gun[g], "${listOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")[g]}, ${h.name}") { yap(g) }) } }
            } }
        if (l.isEmpty()) Kart(Tz.krem, Modifier.padding(bottom = 10.dp)) { Baslik("Yol boş", boy = 28, renk = Tz.zemin); Yazi("İlk alışkanlığını ekle, her günü bir taş olsun.", 17, Tz.zemin) }
        GenisDugme("Alışkanlık ekle", Modifier.fillMaxWidth(), Tz.kart, Tz.krem) { Nav.go(Route.Ekle("Alışkanlık")) }
    }
}
private fun Modifier.toggleable42(v: Boolean, ad: String, f: () -> Unit) = this.then(Modifier.clickable(role = Role.Checkbox, onClick = f).semantics { contentDescription = ad; selected = v })

// ============================ Bütçe ============================
@Composable
fun ButceEkrani() {
    val b = Store.data.butce; val g = LocalDate.now(); val o = ButceHesap.ozet(b, g); val dal = dongu(3200); var duzen by remember { mutableStateOf(false) }
    val dolu = if (b.aylik > 0) (o.kalan / b.aylik).toFloat().coerceIn(0f, 1f) else 0f; val a = acilis(1400)
    Sayfa("Bütçe", Fmt.month(g.monthValue), { YuvarlakDugme(Icons.Rounded.Add, "Harcama ekle", Tz.turuncu, Tz.zemin) { Nav.go(Route.Ekle("Harcama")) } }) {
        Kart(Tz.krem, Modifier.gir(), yatay = 20, dikey = 18, tikla = { duzen = true }) {
            Row { Yazi(if (b.aylik == 0) "Bu ay harcanan" else if (o.kalan < 0) "Aşılan" else "Kalan", 18, Tz.zemin, true, Modifier.weight(1f)); Yazi("${o.gun} gün kaldı", 16, Tz.zemin) }
            Baslik(ButceHesap.tl(if (b.aylik == 0) o.harcanan else kotlin.math.abs(o.kalan)), boy = 64, renk = if (b.aylik > 0 && o.kalan < 0) Tz.kirmizi else Tz.zemin)
            Cizim(302f, 150f, Modifier.fillMaxWidth(), "Kavanozda kalan para yüzde ${(dolu * 100).toInt()}") {
                drawRoundRect(Tz.kremKoyu, Offset(96f, 10f), Size(110f, 130f), androidx.compose.ui.geometry.CornerRadius(18f))
                val kav = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(102f, 16f, 200f, 134f, androidx.compose.ui.geometry.CornerRadius(13f))) }
                clipPath(kav) { val t = 134f - 112f * dolu * a.value; if (dolu > 0) drawPath(Path().apply { moveTo(100f, 140f); for (x in 100..202 step 3) lineTo(x.toFloat(), t + sin(x / 16f + dal.value * PI2) * 5f); lineTo(202f, 140f); close() }, Tz.turuncu) }
                drawLine(Tz.zemin, Offset(20f, 140f), Offset(282f, 140f), 3f) }
            Yazi(when { b.aylik == 0 -> "Bu ay için ayırdığın parayı yazmak için dokun"; o.kalan <= 0 -> "Bu ayın parası bitti"; else -> "Günde en fazla ${ButceHesap.tl(o.gunluk)} harcarsan ay sonunu rahat getirirsin" }, 17, Tz.zemin) }
        val (al, ver) = BorcHesap.toplam(Store.data.borc); Kart(Tz.kart, Modifier.padding(top = 12.dp), tikla = { Nav.go(Route.Borclar) }) { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Yazi("Borçlar", 18, kalin = true); Yazi(if (al + ver == 0.0) "Kime verdin, kimden aldın" else "Alacağın ${ButceHesap.tl(al)}, borcun ${ButceHesap.tl(ver)}", 15, Tz.soluk) }; Icon(Icons.Rounded.ChevronRight, null, tint = Tz.soluk) } }
        Spacer(Modifier.height(20.dp)); val enb = o.dagilim.maxOfOrNull { it.second } ?: 1.0
        o.dagilim.forEachIndexed { i, (k, x) -> Column(Modifier.padding(4.dp, 7.dp)) { Row { Yazi(k, 18, kalin = true, modifier = Modifier.weight(1f)); Yazi(ButceHesap.tl(x), 17) }; Spacer(Modifier.height(6.dp)); Cubuk((x / enb).toFloat(), listOf(Tz.turuncu, Tz.gok, Tz.yesil, Tz.sari)[i % 4], boy = 12) } }
        val son = b.kalem.filter { it.sil == null }.sortedByDescending { it.at }.take(30)
        if (son.isNotEmpty()) { Baslik("Son harcamalar", Modifier.padding(4.dp, 14.dp, 4.dp, 4.dp), 27)
            son.forEach { h -> Row(Modifier.fillMaxWidth().combinedClickable(onLongClickLabel = "Seç", onLongClick = { Nav.go(Route.Secim("harcama", h.id)) }) { Nav.go(Route.Secim("harcama", h.id)) }.padding(4.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Yazi(h.not.ifBlank { h.kat }, 17, kalin = true, satir = 1); Yazi("${h.kat}, ${Fmt.day(h.day)}", 14, Tz.soluk) }; Yazi(ButceHesap.tl(h.tutar), 17) } } }
        else Yazi("Harcamayı söyle ya da yaz: 45 TL dolmuş", 17, Tz.soluk, modifier = Modifier.padding(4.dp))
    }
    if (duzen) { var x by remember { mutableStateOf(if (b.aylik > 0) "${b.aylik}" else "") }; AlertDialog({ duzen = false }, title = { Text("Aylık bütçe") }, text = { Field(x, { x = it.filter(Char::isDigit).take(7) }, "Bir ayda harcayabileceğin para (TL)", number = true) }, confirmButton = { TextButton(onClick = { Store.update { it.copy(butce = it.butce.copy(aylik = x.toIntOrNull() ?: 0)) }; duzen = false }) { Text("Kaydet") } }) }
}

// ============================ Takvim ============================
@Composable
fun TakvimEkrani() {
    val n = simdi(); val bg = n.toLocalDate(); var ay by remember { mutableStateOf(YearMonth.from(bg)) }; var sec by remember { mutableStateOf<LocalDate?>(null) }; val ctx = LocalContext.current; val v = Okul.veri; val d = Store.data
    val sin = remember(v, d.okul.gecti) { OkulHesap.sinavlar(v, bg.minusDays(90).atStartOfDay(), d.okul.gecti) }; val etk by produceState(emptyList<Etkinlik>(), ay, Store.s.takvimOku) { value = withContext(Dispatchers.IO) { Takvim.oku(ctx, ay.atDay(1), ay.atEndOfMonth()) } }
    val isler = d.tasks.filter { it.date != null && it.status != TaskStatus.ARCHIVED }.groupBy { it.date }
    Sayfa("${Fmt.month(ay.monthValue)} ${ay.year}", sag = { YuvarlakDugme(Icons.Rounded.ChevronLeft, "Önceki ay", boy = 44) { ay = ay.minusMonths(1); sec = null }; Spacer(Modifier.width(8.dp)); YuvarlakDugme(Icons.Rounded.ChevronRight, "Sonraki ay", boy = 44) { ay = ay.plusMonths(1); sec = null } }) {
        Row { listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz").forEach { Yazi(it, 15, Tz.soluk, hiza = TextAlign.Center, modifier = Modifier.weight(1f)) } }
        val bos = ay.atDay(1).dayOfWeek.value - 1
        key(ay) { (0 until (bos + ay.lengthOfMonth() + 6) / 7).forEach { h -> Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) { (0..6).forEach { i -> val g = h * 7 + i - bos + 1
            if (g !in 1..ay.lengthOfMonth()) Spacer(Modifier.weight(1f)) else { val x = ay.atDay(g); val s = sin.filter { it.at.toLocalDate() == x }; val z = when { s.any { !it.but } -> Tz.turuncu; s.isNotEmpty() -> Tz.gok; else -> Color.Transparent }
                Column(Modifier.weight(1f).height(54.dp).gir(g / 5).clip(RoundedCornerShape(14.dp)).background(z).border(2.dp, if (sec == x) Tz.krem else if (x == bg) Tz.turuncuAcik else Color.Transparent, RoundedCornerShape(14.dp)).clickable { sec = if (sec == x) null else x }, Arrangement.Center, Alignment.CenterHorizontally) {
                    Yazi("$g", 20, if (s.isEmpty()) Tz.krem else Tz.zemin, true); if (isler[x.toEpochDay()] != null || etk.any { it.day == x.toEpochDay() }) Box(Modifier.size(5.dp).clip(CircleShape).background(if (s.isEmpty()) Tz.yesil else Tz.zemin)) } } } } } }
        Spacer(Modifier.height(12.dp))
        listOf(Triple("Finaller", sin.filter { !it.but }, Tz.turuncu), Triple("Bütünlemeler", sin.filter { it.but }, Tz.gok)).forEach { (ad, l, r) -> if (l.isNotEmpty()) Row(Modifier.padding(4.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(18.dp).clip(CircleShape).background(r)); val a = l.first().at.toLocalDate(); val b = l.last().at.toLocalDate(); Yazi("$ad, ${if (a.month == b.month) "${a.dayOfMonth}" else gunAy(a)} – ${gunAy(b)}", 17, kalin = true, modifier = Modifier.padding(start = 10.dp).weight(1f)); Yazi("${l.size} sınav", 16, Tz.soluk) } }
        Spacer(Modifier.height(12.dp)); val sg = sec
        if (sg == null) sin.firstOrNull { it.at > n }?.let { s -> val t = d.tasks.filter { Ekleme.ders(it.title + " " + it.category)?.ad == s.ders }; val k = OkulHesap.gunKaldi(s.at, n)
            Kart(Tz.krem, Modifier.gir(), yatay = 20, dikey = 18, tikla = { Nav.go(Route.Finaller) }) { Yazi("${Fmt.dow(s.at.toLocalDate())} ${gunAy(s.at.toLocalDate())}", 15, Tz.kiremit, true); Baslik("${v.kisa(s.ders)} ${if (s.but) "bütünlemesi" else "finali"}", boy = 30, renk = Tz.zemin)
                Row { Yazi("${Fmt.time(s.at.hour * 60 + s.at.minute)}, salon ${s.salon}", 17, Tz.zemin, modifier = Modifier.weight(1f)); Yazi(if (k == 0L) "bugün" else "$k gün kaldı", 17, Tz.zemin, true) }
                if (t.isNotEmpty()) { val b = t.count { it.status == TaskStatus.DONE }; Spacer(Modifier.height(8.dp)); Cubuk(b.toFloat() / t.size, Tz.kor, Tz.kremCizgi, 8); Yazi("Hazırlık: $b / ${t.size} görev", 15, Tz.zemin, modifier = Modifier.padding(top = 6.dp)) } } }
        else Kart(Tz.krem, yatay = 20, dikey = 18) { Yazi(Fmt.dow(sg), 15, Tz.kiremit, true); Baslik(gunAy(sg), boy = 30, renk = Tz.zemin)
            val l = sin.filter { it.at.toLocalDate() == sg }.map { Triple(it.at.hour * 60 + it.at.minute, "${v.kisa(it.ders)} ${if (it.but) "bütünlemesi" else "finali"}, salon ${it.salon}", null as Task?) } + OkulHesap.dersler(v, sg).map { Triple(it.bas, it.ders, null) } + etk.filter { it.day == sg.toEpochDay() }.map { Triple(it.bas ?: -1, it.ad, null) } + isler[sg.toEpochDay()].orEmpty().map { Triple(it.time ?: -1, it.title, it) }
            if (l.isEmpty()) Yazi("Bu gün boş", 17, Tz.kremYazi); l.sortedBy { it.first }.forEach { (s, ad, t) -> Yazi((if (s >= 0) Fmt.time(s) + "  " else "") + ad, 17, Tz.zemin, modifier = Modifier.fillMaxWidth().then(if (t != null) Modifier.clickable { Nav.go(Route.TaskDetail(t.id)) } else Modifier).padding(vertical = 5.dp)) }
            GenisDugme("Bu güne görev ekle", Modifier.fillMaxWidth().padding(top = 10.dp), Tz.zemin, Tz.krem, 48) { Nav.go(Route.TaskEdit(date = sg.toEpochDay())) } }
    }
}

// ============================ Pazar özeti ============================
@Composable
fun PazarEkrani() {
    val bu = Fmt.weekStart(); var bas by remember { mutableLongStateOf(if (LocalDate.now().dayOfWeek.value == 7) bu else bu - 7) }; val o = remember(bas, Store.data) { Hafta.ozet(bas, Store.data, Okul.veri) }; val a = LocalDate.ofEpochDay(bas); val b = a.plusDays(6)
    val y = o.gunler.map(Hafta::yukselti); val m = (y.maxOrNull() ?: 0f).coerceAtLeast(1f); val nk = y.mapIndexed { i, x -> Offset(27f + i * 56f, 196f - 140f * x / m) }; val c = acilis(1600, anahtar = bas); val sal = dongu(2500, true)
    Column(Modifier.fillMaxSize().background(Tz.zemin).verticalScroll(rememberScrollState()).statusBarsPadding().padding(top = 12.dp, bottom = 24.dp)) {
        Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Baslik("Haftanın özeti"); Yazi("${if (a.month == b.month) "${a.dayOfMonth}" else gunAy(a)} – ${gunAy(b)}", 17, Tz.soluk) }
            YuvarlakDugme(Icons.Rounded.ChevronLeft, "Önceki hafta", boy = 44) { bas -= 7 }; Spacer(Modifier.width(8.dp)); if (bas < bu) YuvarlakDugme(Icons.Rounded.ChevronRight, "Sonraki hafta", boy = 44) { bas += 7 } }
        Cizim(390f, 215f, Modifier.fillMaxWidth(), o.zirve?.let { "Haftanın yükseltisi, zirve ${Fmt.dow(a.plusDays(it.toLong()))}" } ?: "Bu hafta kayıt yok") {
            drawCircle(Tz.turuncu, 34f, Offset(320f, 62f - sal.value * 9f)); val p = Path().apply { moveTo(0f, 200f); nk.forEach { lineTo(it.x, it.y) }; lineTo(390f, 200f) }; drawPath(Path().apply { addPath(p); lineTo(390f, 216f); lineTo(0f, 216f); close() }, Color(0xFF26504A)); kismi(p, 0f, c.value, Tz.krem, 4f)
            o.zirve?.let { val q = nk[it]; drawLine(Tz.sari, q, q.copy(y = q.y - 34f), 3f); drawPath(Path().apply { moveTo(q.x, q.y - 34f); lineTo(q.x + 26f, q.y - 25f); lineTo(q.x, q.y - 16f); close() }, Tz.sari) } }
        Row(Modifier.background(Color(0xFF26504A)).padding(vertical = 6.dp)) { listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz").forEach { Yazi(it, 16, kalin = true, hiza = TextAlign.Center, modifier = Modifier.weight(1f)) } }
        Column(Modifier.padding(20.dp, 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val od = o.odakDk + o.disDk
            listOf(listOf(Dort(Fmt.dur(o.dersDk), "ders", 1f, Tz.gok), Dort(Fmt.dur(o.odakDk), "gerçek odak", if (od == 0) 0f else o.odakDk.toFloat() / od, Tz.turuncu)), listOf(Dort("${o.bitti} / ${o.toplam}", "görev", if (o.toplam == 0) 0f else o.bitti.toFloat() / o.toplam, Tz.yesil), Dort(ButceHesap.tl(o.harcama), "harcama", if (Store.data.butce.aylik > 0) (o.harcama * 4.3 / Store.data.butce.aylik).toFloat() else 0f, Tz.sari)))
                .forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { r.forEach { x -> Kart(modifier = Modifier.weight(1f).gir(), dikey = 13) { Baslik(x.a, boy = 32, renk = x.r); Yazi(x.b, 17); Spacer(Modifier.height(6.dp)); Cubuk(x.o, x.r, boy = 8) } } } }
            Kart(Tz.krem, Modifier.gir(4), yatay = 20) { Yazi("Gelecek hafta", 16, Tz.kiremit, true); Yazi(o.enIyiSaat?.let { "Odak en çok $it:00 ile ${(it + 2) % 24}:00 arasında tuttu. Zor dersi oraya koy." } ?: "Haftada üç odak oturumu yapınca en verimli saatini burada söylerim.", 18, Tz.zemin); GenisDugme("Planı kur", Modifier.fillMaxWidth().padding(top = 10.dp), Tz.zemin, Tz.krem, 48) { Nav.go(Route.Calendar) } } }
    }
}
private class Dort(val a: String, val b: String, val o: Float, val r: Color)

// ============================ Her yerde ara ============================
@Composable
fun AraEkrani(etiket: String?) {
    var q by rememberSaveable { mutableStateOf(etiket?.let { "#$it" } ?: "") }; val n = LocalDateTime.now(); val d = Store.data; val v = Okul.veri
    data class S(val ad: String, val alt: String, val ik: ImageVector, val r: Color, val ac: () -> Unit)
    val l = if (q.length < 2) emptyList() else { val f = Fmt.fold(q.removePrefix("#")); fun u(x: String) = Fmt.fold(x).contains(f)
        OkulHesap.sinavlar(v, n, d.okul.gecti).filter { u(it.ders) || u(v.kisa(it.ders)) }.map { S("${v.kisa(it.ders)} ${if (it.but) "bütünlemesi" else "finali"}", "Sınav, ${gunAy(it.at.toLocalDate())} ${Fmt.time(it.at.hour * 60 + it.at.minute)}", Icons.Rounded.Flag, Tz.turuncu) { Nav.go(Route.Finaller) } } +
        (0L..6L).flatMap { OkulHesap.dersler(v, n.toLocalDate().plusDays(it)) }.filter { u(it.ders) || u(v.kisa(it.ders)) }.map { S("${Fmt.day(it.gun.toEpochDay())} ${Fmt.time(it.bas)} dersi", "Ders programı, ${v.kisa(it.ders)}", Icons.Rounded.School, Tz.gok) { Nav.tab(Route.Okul) } } +
        (if (q.startsWith("#")) Search.run("", tag = q.drop(1)) else Search.run(q)).map { h -> val (ic, c) = kindIcon(h.kind); S(h.title, h.context.ifBlank { h.kind.label }, ic, c) { if (h.noteId != null && h.kind == LinkKind.DAY) Nav.go(Route.NoteEdit(h.noteId)) else Nav.open(LinkRef(h.kind, h.id)) } } +
        (if (Store.s.gunlukKilit) emptyList() else GunlukDepo.hepsi.filter { u(it.title + " " + it.body) || it.tags.any(::u) }.map { S(it.title.ifBlank { it.body.take(60) }, "Günlük, ${Fmt.day(it.day)}", Icons.Rounded.EditNote, Tz.sari) { Nav.go(Route.GunlukYaz(it.id)) } }) +
        d.butce.kalem.filter { it.sil == null && (u(it.not) || u(it.kat)) }.map { S("${ButceHesap.tl(it.tutar)} ${it.not}", "Harcama, ${Fmt.day(it.day)}", Icons.Rounded.CreditCard, Tz.yesil) { Nav.go(Route.Butce) } } }
    Sayfa("Her yerde ara") {
        Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(CircleShape).background(Tz.krem).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Search, null, tint = Tz.zemin); SadeAlan(q, { q = it }, "Ders, görev, not, harcama", Modifier.padding(start = 12.dp).weight(1f), 19, tekSatir = true, kalin = q.isNotEmpty()); if (q.isNotEmpty()) IconButton({ q = "" }) { Icon(Icons.Rounded.Close, "Temizle", tint = Tz.zemin) } }
        Spacer(Modifier.height(16.dp))
        if (q.length >= 2 && l.isEmpty()) Yazi("“$q” için bir şey bulunamadı", 17, Tz.soluk)
        l.take(25).forEachIndexed { i, s -> Row(Modifier.padding(bottom = 8.dp).gir(i.coerceAtMost(6)).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Tz.kart).clickable(onClick = s.ac).padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(44.dp).clip(CircleShape).background(s.r), contentAlignment = Alignment.Center) { Icon(s.ik, null, Modifier.size(22.dp), tint = Tz.zemin) }; Column(Modifier.padding(start = 14.dp)) { Yazi(s.ad, 18, kalin = true, satir = 1); Yazi(s.alt, 15, Tz.soluk, satir = 1) } } }
        val izgara: @Composable (List<Triple<String, ImageVector, Route>>) -> Unit = { x -> x.chunked(3).forEach { r -> Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { r.forEach { (ad, ik, rt) -> Karo(ad, ik, Modifier.weight(1f), boy = 80) { if (rt == Route.Tasks) TasksTab.mode = 0; Nav.go(rt) } }; repeat(3 - r.size) { Spacer(Modifier.weight(1f)) } } } }
        Baslik("Bölümler", Modifier.padding(4.dp, 8.dp), 27)
        izgara(listOf(Triple("Takvim", Icons.Rounded.CalendarMonth, Route.MonthCal), Triple("Finaller", Icons.Rounded.Flag, Route.Finaller), Triple("Alışkanlık", Icons.Rounded.Autorenew, Route.Aliskanlik), Triple("Bütçe", Icons.Rounded.CreditCard, Route.Butce), Triple("Görevler", Icons.Rounded.Check, Route.Tasks), Triple("Yemek", Icons.Rounded.Restaurant, Route.Yemek), Triple("Hava", Icons.Rounded.Umbrella, Route.HavaDurumu), Triple("Pazar özeti", Icons.Rounded.Landscape, Route.Pazar), Triple("Ayarlar", Icons.Rounded.Settings, Route.Settings)))
        Baslik("Diğerleri", Modifier.padding(4.dp, 8.dp), 27)
        izgara(listOf(Triple("Kitaplık", Icons.Rounded.LocalLibrary, Route.Library), Triple("İzleme", Icons.Rounded.PlayCircle, Route.Watch), Triple("Notlar", Icons.Rounded.StickyNote2, Route.Notes), Triple("Haftalık plan", Icons.Rounded.ViewAgenda, Route.Program), Triple("Ekran", Icons.Rounded.PhoneAndroid, Route.EkranSuresi), Triple("Gün planı", Icons.Rounded.CalendarViewDay, Route.Calendar), Triple("Hedefler", Icons.Rounded.TrackChanges, Route.GoalTree), Triple("İstatistik", Icons.Rounded.BarChart, Route.Stats), Triple("Çöp kutusu", Icons.Rounded.DeleteOutline, Route.Trash), Triple("Eskiden taşı", Icons.Rounded.MoveToInbox, Route.Aktar), Triple("Yedek", Icons.Rounded.Save, Route.DataMgmt), Triple("Tümü", Icons.Rounded.GridView, Route.Profile)))
    }
}

// ============================ Ayarlar ============================
@Composable
fun AyarEkrani() {
    val s = Store.s; val ctx = LocalContext.current; val c = acilis(2000); val k = kopru.sync.Kopru
    val izin = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) Store.settings { it.copy(takvimOku = true) } else Snack.show("Takvim izni verilmedi") }
    fun yaz(f: (AppSettings) -> AppSettings) { Store.settings(f); Reminders.rescheduleAll(ctx) }
    Column(Modifier.fillMaxSize().arazi().verticalScroll(rememberScrollState()).statusBarsPadding().padding(20.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Baslik("Ayarlar", boy = 42); Yazi("Rota", 18, Tz.soluk) }; Cizim(112f, 112f, Modifier.size(112.dp)) { kismi(yol("M20 104C20 70 90 80 90 52S40 40 60 8"), 0f, c.value, Tz.turuncu, 18f) } }
        AnahtarKart("Ders hatırlatma", "15 dakika önce", s.dersUyari, Modifier.gir(0)) { v -> yaz { it.copy(dersUyari = v) } }
        AnahtarKart("Çıkış saati", s.yolDk?.let { "Yol $it dakika, yağışta 10 dakika erken" } ?: "İlk derse ne zaman çıkacağını söyler", s.yolDk != null) { v -> yaz { it.copy(yolDk = if (v) 20 else null) } }
        s.yolDk?.let { y -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Tz.nav).padding(18.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) { Yazi("Okula yol", 17, modifier = Modifier.weight(1f)); YuvarlakDugme(Icons.Rounded.Remove, "Yolu azalt", Tz.cizgi, boy = 44) { yaz { it.copy(yolDk = (y - 5).coerceAtLeast(5)) } }; Baslik("$y dk", Modifier.padding(horizontal = 12.dp), 26); YuvarlakDugme(Icons.Rounded.Add, "Yolu artır", Tz.cizgi, boy = 44) { yaz { it.copy(yolDk = (y + 5).coerceAtMost(120)) } } } }
        AnahtarKart("Yoklama sorusu", "Ders bitince “girdin mi” diye sorar", s.yoklama) { v -> yaz { it.copy(yoklama = v) } }
        AnahtarKart("Boş saat önerisi", "Ders arasında kısa bir iş önerir", s.bosSaat) { v -> yaz { it.copy(bosSaat = v) } }
        AnahtarKart("Ters çevirince odak", "Odak ekranında telefonu yüzüstü koy, başlar", s.tersCevir) { v -> Store.settings { it.copy(tersCevir = v) } }
        AnahtarKart("Final hatırlatma", "1 hafta ve 1 gün önce", s.sinavUyari, Modifier.gir(1)) { v -> yaz { it.copy(sinavUyari = v) } }
        AnahtarKart("Günlük kilidi", "Parmak izi", s.gunlukKilit, Modifier.gir(2)) { v -> Kilit.ac(ctx) { Store.settings { it.copy(gunlukKilit = v) }; Kilit.acik = false } }
        AnahtarKart("Köprü eşitlemesi", when { !k.hasToken -> "Açmak için bir kez kurulum ister"; !k.enabled -> "Kapalı, veriler telefonda kalır"; k.status.contains("eşitlendi") -> k.status.substringBefore(" ·"); else -> k.status.ifBlank { "Değişen her şey anında gider" } }, k.enabled && k.hasToken, Modifier.gir(3)) { v -> if (!k.hasToken) Nav.go(Route.KopruKur) else { k.setEnabled(ctx, v); if (v) k.poke(ctx, 300) } }
        AnahtarKart("Pazar özeti", "Pazar 20:00'de bildirim", s.pazarOzeti, Modifier.gir(4)) { v -> yaz { it.copy(pazarOzeti = v) } }
        AnahtarKart("Hareketli arayüz", "Kapatınca ekran sabit kalır", !s.reduceMotion, Modifier.gir(5)) { v -> Store.settings { it.copy(reduceMotion = !v) } }
        AnahtarKart("Google Takvim", "Etkinliklerin takvimde görünür", s.takvimOku, Modifier.gir(6)) { v -> if (!v) Store.settings { it.copy(takvimOku = false) } else if (Takvim.izin(ctx)) Store.settings { it.copy(takvimOku = true) } else izin.launch(Manifest.permission.READ_CALENDAR) }
        listOf(Triple("Eskiden taşı", "İz, Açık Defter ve Seyir", Route.Aktar), Triple("Çöp kutusu", "Silinenler 30 gün bekler", Route.Trash), Triple("Diğer ayarlar", "Bildirim saatleri, kilit, yazı boyutu, kategoriler", Route.SettingsAll)).forEach { (a, b, r) ->
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(RoundedCornerShape(20.dp)).background(Tz.kart).clickable { Nav.go(r) }.padding(18.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Yazi(a, 18, kalin = true); Yazi(b, 15, Tz.soluk) }; Icon(Icons.Rounded.ChevronRight, null, tint = Tz.soluk) } }
    }
}

@Composable
fun KopruKurEkrani() = Column(Modifier.fillMaxSize().background(Tz.zemin)) { ScreenHeader("Köprü kurulumu", back = { Nav.back() }); Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) { kopru.sync.KopruCard(KOPRU_NE) } }
const val KOPRU_NE = "Köprü'ye giden: görevler (başlık, not, tarih, saat, öncelik, kategori, durum), ödev teslimleri, günlük kayıtların (gizliler hariç) ve izin verdiysen günlük ekran süresi ile en çok açtığın 5 uygulama. Günlük, İz ile aynı yeri kullanır; Köprü'yü Claude'a bağladıysan Claude oradan okuyabilir. Bütçe, alışkanlık ve odak telefonda kalır."
