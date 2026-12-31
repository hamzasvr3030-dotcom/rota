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
fun SadeAlan(v: String, d: (String) -> Unit, ipucu: String, modifier: Modifier = Modifier, boy: Int = 21, renk: Color = Tz.krem, tekSatir: Boolean = false, sayi: Boolean = false, kalin: Boolean = false) =
    BasicTextField(v, d, modifier.semantics { contentDescription = ipucu }, singleLine = tekSatir, cursorBrush = SolidColor(Tz.kor), textStyle = TextStyle(color = renk, fontSize = boy.sp, lineHeight = (boy * 1.5f).sp, fontFamily = MaterialTheme.typography.bodyLarge.fontFamily, fontWeight = if (kalin) FontWeight.SemiBold else FontWeight.Normal),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, keyboardType = if (sayi) KeyboardType.Number else KeyboardType.Text),
        decorationBox = { ic -> Box { if (v.isEmpty()) Yazi(ipucu, boy, renk.copy(alpha = .62f)); ic() } })

// ============================ Günlük ============================
@Composable
fun GunlukEkrani() {
    if (Store.s.gunlukKilit && !Kilit.acik) { KilitliGunluk(); return }
    val d = Store.data; val t = today(); val hepsi = GunlukDepo.hepsi; val ctx = LocalContext.current
    val gecen = hepsi.firstOrNull { it.day == LocalDate.ofEpochDay(t).minusYears(1).toEpochDay() }; val bugun = hepsi.firstOrNull { it.day == t }
    val odak = d.focus.filter { it.kind == "focus" && Fmt.dayOf(it.start) == t }.sumOf { it.minutes - it.phone }
    val cipler = listOf(OkulHesap.dersler(Okul.veri, LocalDate.ofEpochDay(t)).size to "ders", d.tasks.count { x -> x.doneAt?.let { Fmt.dayOf(it) } == t } to "görev bitti", odak to "dk odak").filter { it.first > 0 }.map { "${it.first} ${it.second}" }
    val yaz = { s: Boolean -> Nav.go(Route.GunlukYaz(if (s) null else bugun?.id, ses = s)) }
    Box(Modifier.fillMaxSize()) { LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 0.dp, 18.dp, 100.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { BaslikSatiri("Günlük", if (bugun == null) "Bugün henüz yazmadın" else "Bugünü yazdın", Modifier.statusBarsPadding().padding(top = 12.dp)) { YuvarlakDugme(if (Store.s.gunlukKilit) Icons.Rounded.Lock else Icons.Rounded.LockOpen, "Günlüğü kilitle") { if (Store.s.gunlukKilit) Kilit.acik = false else Kilit.ac(ctx) { Store.settings { it.copy(gunlukKilit = true) }; Kilit.acik = false } }; Spacer(Modifier.width(8.dp)); YuvarlakDugme(Icons.Rounded.Search, "Ara") { Nav.go(Route.Search()) } } }
        item { GunlukTakvimi(hepsi) }
        item { MaviKart(ust = Color(0xFF23406F), alt = Color(0xFF152848), tikla = { yaz(false) }) { Yazi(if (bugun == null) "Bugün nasıl geçti?" else "Bugün", 16, Tz.maviYazi, true); Yazi(bugun?.body?.take(180)?.ifBlank { null } ?: "Yaz ya da mikrofona basıp anlat.", 19, satir = 4, modifier = Modifier.padding(top = 4.dp)); if (cipler.isNotEmpty()) Yazi(cipler.joinToString(", "), 15, Tz.maviYazi, modifier = Modifier.padding(top = 8.dp)) } }
        if (gecen != null) item { Liste { Satirlik("Geçen yıl bugün", gecen.body.ifBlank { gecen.title }, Icons.Rounded.History, tikla = { Nav.go(Route.GunlukYaz(gecen.id)) }) { Ileri() } } }
        items(hepsi, key = { it.id }) { g -> val p = Ruh.puan(g.mood)
            Row(Modifier.fillMaxWidth().cam(RoundedCornerShape(26.dp), golge = 4.dp).combinedClickable(onLongClickLabel = "Seç", onLongClick = { Nav.go(Route.Secim("gunluk", g.id)) }) { Nav.go(Route.GunlukYaz(g.id)) }.padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (p == null) Hale(Icons.Rounded.EditNote) else Yuz(p, 44, false); Column(Modifier.padding(start = 14.dp).weight(1f)) { Yazi(g.title.ifBlank { g.body.ifBlank { Ruh.ad(g.mood).ifBlank { "Boş kayıt" } } }, 17, Tz.krem, true, satir = 2); Yazi(Fmt.longDay(g.day), 15, Tz.soluk) }
            }
        }
    }
        Row(Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 22.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { YuvarlakDugme(Icons.Rounded.Mic, "Sesle anlat", boy = 54) { yaz(true) }; YuvarlakDugme(Icons.Rounded.Edit, "Yazmaya başla", Tz.turuncu, Tz.zemin, 64) { yaz(false) } } }
}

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
    val g = LocalDate.ofEpochDay(ilk.day)
    Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
        Row(Modifier.statusBarsPadding().fillMaxWidth().padding(14.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) { YuvarlakDugme(Icons.Rounded.Close, "Kapat", Color.Transparent) { Nav.back() }; Yazi(Fmt.dow(g) + ", " + gunAy(g), 17, kalin = true, modifier = Modifier.weight(1f), hiza = TextAlign.Center, satir = 1); TextButton({ Nav.back() }) { Yazi("Kaydet", 17, Tz.turuncu, true) } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(22.dp, 10.dp)) {
            Baslik(if (ilk.day == today()) "Bugün nasıldı?" else "Nasıl bir gündü?", boy = 40)
            Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), Arrangement.SpaceBetween) { Ruh.secenek.forEachIndexed { i, (k, ad) -> val sec = Ruh.puan(ruh) == i + 1
                Column(Modifier.clip(RoundedCornerShape(26.dp)).clickable(role = Role.RadioButton) { ruh = if (sec) null else k }.semantics { selected = sec }.padding(2.dp), horizontalAlignment = Alignment.CenterHorizontally) { Yuz(i + 1, 56, sec); Yazi(ad, 14, if (sec) Tz.krem else Tz.soluk, sec, Modifier.padding(top = 6.dp), 1) } } }
            if (ilk.title.isNotBlank()) Yazi(ilk.title, 20, Tz.krem, true, Modifier.padding(bottom = 6.dp))
            SadeAlan(metin, { metin = it }, "Bugün en çok ne aklında kaldı?", Modifier.fillMaxWidth().heightIn(min = 260.dp), 20)
        }
        Row(Modifier.fillMaxWidth().padding(20.dp, 10.dp).cam(CircleShape, golge = 12.dp).padding(10.dp, 8.dp), Arrangement.SpaceAround, Alignment.CenterVertically) { YuvarlakDugme(Icons.Rounded.Mic, "Sesle ekle", Tz.turuncu, Tz.zemin, 52, dinle)
            if (Store.data.gunluk.any { it.id == ilk.id }) YuvarlakDugme(Icons.Rounded.DeleteOutline, "Sil", Color.Transparent, boy = 52) { silindi = true; GunlukDepo.sil(setOf(ilk.id)); Nav.back(); Snack.show("Çöp kutusuna taşındı") { GunlukDepo.geriAl(setOf(ilk.id)) } } }
    }
}

// ============================ Odak ============================
@Composable
fun OdakEkrani(gorev: String?) {
    val ctx = LocalContext.current
    LaunchedEffect(gorev) { if (!Odak.suruyor && FocusState.paused == 0L) { if (gorev != null) { FocusState.taskId = gorev; Store.task(gorev)?.estMin?.takeIf { it in 5..180 }?.let { FocusState.planned = it } } } }
    var t by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { t = System.currentTimeMillis(); if (Odak.kontrol(ctx)) Snack.show(if (Odak.calisma) "Mola bitti" else "Süre bitti, mola zamanı"); delay(250) } }
    val sur = Odak.suruyor; val dur = FocusState.paused > 0; val cal = Odak.calisma; val s = Store.s
    val kalan = when { sur -> (FocusState.endAt - t).coerceAtLeast(0); dur -> FocusState.paused; else -> (if (cal) FocusState.planned else s.pomodoroBreak) * 60_000L }
    val is_ = FocusState.taskId?.let { Store.task(it) }; var sec by remember { mutableStateOf(false) }; var ses by remember { mutableStateOf(false) }
    val sureDk = if (cal) FocusState.planned else s.pomodoroBreak
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(18.dp, 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val b = Store.data.focus.filter { it.kind == "focus" && Fmt.dayOf(it.start) == today() }.sumOf { it.minutes - it.phone }
        Row(Modifier.clip(CircleShape).clickable(enabled = !sur && !dur) { sec = true }.heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Yazi(if (!cal) "Mola" else is_?.title ?: if (sur || dur) "Odak" else "Neye odaklanacaksın?", 21, kalin = true, satir = 1); if (!sur && !dur && cal) Icon(Icons.Rounded.ExpandMore, null, tint = Tz.soluk) }
        Yazi(if (b > 0) "Bugün ${Fmt.dur(b)} oldu" else if (Store.s.tersCevir) "Başlat ya da telefonu ters koy" else "Bugün ilk odağın", 16, Tz.soluk)
        SuKuresi(if (sur || dur) kalan / (sureDk * 60_000f) else .54f, sur, Modifier.padding(top = 18.dp)) { SayacYazi(kalan, 76); Yazi(if (!cal) "$sureDk dakikalık mola" else if (dur) "durdu, bekliyor" else if (sur) "$sureDk dakikadan kalan" else "hazır", 16, Color(0xFFEAF2FF), true, Modifier.padding(top = 18.dp)) }
        Spacer(Modifier.height(22.dp))
        if ((sur || dur) && cal) { val gm = (Odak.gecen(t) / 60_000).toInt(); val dis = (Odak.sayac.ms / 60_000).toInt().coerceAtMost(gm); Liste { CizgiSatir("Gerçek çalışma", "${gm - dis} dk", vurgu = true); CizgiSatir("Telefona bakma", "$dis dk", vurgu = dis > 0) } }
        else if (cal) Row(Modifier.fillMaxWidth(), Arrangement.Center) { listOf(25, 45, 60, 75, 90).forEach { m -> val x = FocusState.planned == m; Box(Modifier.size(62.dp, 48.dp).clip(CircleShape).background(if (x) Parlak else SolidColor(Color.Transparent)).clickable(role = Role.RadioButton) { FocusState.planned = m }.semantics { selected = x }, contentAlignment = Alignment.Center) { Yazi("$m", 17, if (x) Tz.zemin else Tz.soluk, true) } } }
        else Yazi("Kalk, su iç, pencereden bak", 17, Tz.soluk)
        Spacer(Modifier.height(24.dp)); val ana: @Composable (ImageVector, String, () -> Unit) -> Unit = { ik, ad, f -> YuvarlakDugme(ik, ad, Tz.turuncu, Tz.zemin, 86, f) }
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) { YuvarlakDugme(Icons.Rounded.VolumeUp, Ambient.kinds.firstOrNull { it.first == Ambient.playing }?.second ?: "Ortam sesi", yazi = if (Ambient.playing.isNullOrBlank()) Tz.krem else Tz.turuncu, boy = 60) { ses = true }
            when { sur && cal -> ana(Icons.Rounded.Pause, "Mola ver") { Odak.duraklat(ctx) }; dur -> ana(Icons.Rounded.PlayArrow, "Devam et") { Odak.basla(ctx) }; !cal && sur -> ana(Icons.Rounded.SkipNext, "Molayı bitir") { Odak.bitir(ctx) }; !cal -> ana(Icons.Rounded.PlayArrow, "Molayı başlat") { Odak.basla(ctx) }; else -> ana(Icons.Rounded.PlayArrow, "Başlat") { Odak.basla(ctx) } }
            if (sur && cal || dur) YuvarlakDugme(Icons.Rounded.Stop, "Bitir", boy = 60) { Odak.bitir(ctx) } else if (!cal && !sur) YuvarlakDugme(Icons.Rounded.SkipNext, "Geç", boy = 60) { Odak.bitir(ctx) } else YuvarlakDugme(Icons.Rounded.Checklist, "Görev seç", boy = 60) { if (!sur) sec = true } }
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
    val dinle = sesle("Söyle, ekleyeyim") { s = it }; val ctx = LocalContext.current; val t = tur ?: Ekleme.tahmin(s); val parca = cumleler(s)
    var basladi by rememberSaveable { mutableStateOf(false) }; LaunchedEffect(Unit) { if (hemen && !basladi) { basladi = true; dinle() } }
    Column(Modifier.fillMaxSize().arazi().verticalScroll(rememberScrollState()).statusBarsPadding().imePadding().padding(24.dp, 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Baslik("Söyle, ekleyeyim", Modifier.weight(1f), 38); YuvarlakDugme(Icons.Rounded.Close, "Kapat") { Nav.back() } }
        SesKuresi(dinle)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Ekleme.turler.forEach { (ad, _) -> Etiket(ad, if (t == ad && (tur != null || s.isNotBlank())) Tz.turuncu else Tz.cizgi) { tur = if (tur == ad) null else ad } } }
        Kart(Tz.kart, Modifier.gir(), yatay = 20, dikey = 18) {
            Yazi(if (s.isBlank()) "Bas ve söyle ya da yaz" else "Duyduğum", 15, Tz.kiremit, true); Spacer(Modifier.height(8.dp))
            SadeAlan(s, { s = it }, when (t) { "Harcama" -> "45 TL dolmuş"; "Borç" -> "Robin'e 200 TL borç verdim"; "Alışkanlık" -> "Her gün 20 sayfa oku"; "Hedef" -> "Dönemi 3 ortalamayla bitir"; "Not" -> "Aklına geleni yaz"; else -> "Yarın akşam altıda Isı Transferi ödevine başla" }, Modifier.fillMaxWidth(), 23, kalin = true)
            if (s.isNotBlank()) { FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { if (parca.size > 1) parca.forEach { p -> Etiket(Ekleme.cipler(tur ?: Ekleme.tahmin(p), p).drop(1).take(2).let { c -> (listOf(p.take(28)) + c).joinToString(", ") }) } else Ekleme.cipler(t, s).forEach { Etiket(it) } }
                GenisDugme(if (parca.size > 1) "${parca.size} kaydı ekle" else "Ekle", Modifier.fillMaxWidth().padding(top = 14.dp), Tz.turuncu, Tz.zemin) { val cok = Ekleme.hepsini(tur, parca.ifEmpty { listOf(s) }); val geri = cok?.second; if (geri == null) Snack.show("Tutarı da söyle: 45 TL dolmuş") else { Reminders.rescheduleAll(ctx); s = ""; Nav.back(); Snack.show(if (cok.first > 1) "${cok.first} kayıt eklendi" else "$t eklendi", geri) } } } }
        Spacer(Modifier.height(16.dp))
        Yazi("Ayrıntılı form", 16, Tz.turuncuAcik, true, Modifier.heightIn(min = 48.dp).clickable { Nav.back(); Nav.go(when (t) { "Alışkanlık" -> Route.HabitEdit(); "Not" -> Route.NoteEdit(); "Hedef" -> Route.GoalEdit(); "Harcama" -> Route.Butce; "Borç" -> Route.Borclar; else -> Route.TaskEdit(date = today()) }) }.padding(vertical = 12.dp))
    }
}

@Composable
fun Karo(ad: String, ik: ImageVector, modifier: Modifier, sec: Boolean = false, boy: Int = 104, tikla: () -> Unit) =
    Column(modifier.heightIn(min = boy.dp).cam(RoundedCornerShape(26.dp), golge = 4.dp, secili = sec).clickable(role = Role.Button, onClick = tikla).semantics { selected = sec }.padding(4.dp, 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Hale(ik, boy = 42); Yazi(ad, 15, Tz.krem, true, Modifier.padding(top = 8.dp), 1, TextAlign.Center) }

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
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(start = 12.dp, end = 18.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) { GeriDugmesi(); Baslik(if (sec.isEmpty()) "Seç" else "${sec.size} seçildi", Modifier.weight(1f), 32); GenisDugme(if (hep) "Bırak" else "Tümünü seç", renk = Tz.kart, yazi = Tz.krem, boy = 48) { sec = if (hep) emptySet() else l.map { it.id }.toSet() } }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { items(l, key = { it.id }) { o -> val x = o.id in sec
            Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).cam(RoundedCornerShape(26.dp), secili = x).clickable(role = Role.Checkbox) { sec = if (x) sec - o.id else sec + o.id }.semantics { selected = x }.padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(30.dp)) { val k = size.width / 30f; scale(k, k, Offset.Zero) { if (x) drawCircle(Tz.turuncu, 13f, Offset(15f, 15f)); drawCircle(if (x) Tz.turuncu else Tz.yosun, 13f, Offset(15f, 15f), style = Stroke(2.5f)); if (x) drawPath(yol("M9 15.5L13 19.5L21 10.5"), Tz.zemin, style = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
                Column(Modifier.padding(start = 14.dp)) { Yazi(o.ad, 18, Tz.krem, true, satir = 1); if (o.alt.isNotBlank()) Yazi(o.alt, 14, if (x) Tz.kremYazi else Tz.soluk, satir = 1) } } } }
        Kart(Tz.kart, Modifier.padding(16.dp, 8.dp), 28, 14, 14) { val v = sec.isNotEmpty()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { val b: @Composable RowScope.(String, Boolean, () -> Unit) -> Unit = { ad, tehlike, f -> Box(Modifier.weight(1f).height(52.dp).clip(CircleShape).background((if (tehlike) Tz.kirmizi else Tz.kremKoyu).copy(alpha = if (v) 1f else .45f)).clickable(enabled = v, role = Role.Button, onClick = f), contentAlignment = Alignment.Center) { Yazi(ad, 16, if (tehlike) Tz.zemin else Tz.krem, true, satir = 1) } }
                if (tur == "gorev") { b("Bitir", false) { val i = sec; i.forEach(Store::toggleDone); bitti("${i.size} görev bitti") }; b("Taşı", false) { tarih = true } }
                if (tur == "aliskanlik") b("Bugün yaptım", false) { val i = sec; i.forEach { Store.markHabit(it, today(), HabitMark.DONE) }; bitti("${i.size} alışkanlık işaretlendi") }
                if (tur == "gorev" || tur == "gunluk") b("Etiketle", false) { etiket = true }
                b("Sil", true, ::sil) }
            Yazi("Silinen her yerden kalkar, 30 gün çöp kutusunda bekler", 14, Tz.soluk, hiza = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) }
    }
    if (tarih) DatePick(today() + 1, { tarih = false }) { g -> if (g != null) { val i = sec; i.forEach { Store.postpone(it, g) }; bitti("${i.size} görev ${Fmt.day(g)} gününe taşındı") } }
    if (etiket) { var e by remember { mutableStateOf("") }; AlertDialog({ etiket = false }, title = { Text("Etiket") }, text = { Field(e, { e = it.trim().removePrefix("#") }, "Örnek: okul") }, confirmButton = { TextButton(enabled = e.isNotBlank(), onClick = { etiket = false; val i = sec
        Store.update { x -> if (tur == "gorev") x.copy(tasks = x.tasks.map { if (it.id in i) it.copy(tags = (it.tags + e).distinct(), updated = now()) else it }) else x.copy(gunluk = x.gunluk.map { if (it.id in i) it.copy(tags = (it.tags + e).distinct(), updated = now()) else it }) }; bitti("${i.size} kayıt etiketlendi") }) { Text("Etiketle") } }) }
}

// ============================ Alışkanlıklar ============================
@Composable
fun AliskanlikEkrani() {
    val d = Store.data; val t = today(); val bas = Fmt.weekStart(); val l = d.habits.filter { !it.archived }
    Sayfa("Alışkanlıklar", "Güne dokun, işaretle", { YuvarlakDugme(Icons.Rounded.Add, "Alışkanlık ekle", Tz.turuncu, Tz.zemin) { Nav.go(Route.Ekle("Alışkanlık")) } }) {
        l.forEachIndexed { i, h -> val r = Tz.aliskanlik[h.color.mod(Tz.aliskanlik.size)]; val gun = (0..6).map { Store.habitMark(h.id, bas + it)?.mark?.let { m -> m != HabitMark.SKIPPED } == true }; val yap = { g: Int -> val gn = bas + g; if (gn <= t) { val v = gun[g]; Store.markHabit(h.id, gn, if (v) null else HabitMark.DONE, if (v) 0.0 else h.target) } }; val bg = (t - bas).toInt().coerceIn(0, 6); val seri = Habits.streak(h, d.habitLogs).value
            Column(Modifier.padding(bottom = 12.dp).gir(i).fillMaxWidth().cam(RoundedCornerShape(28.dp)).combinedClickable(onLongClickLabel = "Seç", onLongClick = { Nav.go(Route.Secim("aliskanlik", h.id)) }) { Nav.go(Route.HabitDetail(h.id)) }.padding(20.dp, 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Yazi((h.emoji + " " + h.name).trim(), 19, kalin = true, satir = 1); Yazi("Bu hafta ${gun.count { it }} / 7" + if (seri > 1) ", $seri gün üst üste" else "", 15, Tz.soluk) }; YuvarlakDugme(Icons.Rounded.Check, if (gun[bg]) "${h.name} geri al" else "${h.name} yapıldı", if (gun[bg]) Tz.turuncu else Tz.cizgi, if (gun[bg]) Tz.zemin else Tz.krem, 50) { yap(bg) } }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.SpaceBetween) { (0..6).forEach { g -> Column(Modifier.clip(RoundedCornerShape(20.dp)).then(if (bas + g <= t) Modifier.toggleable42(gun[g], "${listOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")[g]}, ${h.name}") { yap(g) } else Modifier).padding(3.dp), horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(32.dp).clip(CircleShape).background(if (gun[g]) r else Tz.cizgi.copy(alpha = if (bas + g > t) .5f else 1f)).border(2.dp, if (bas + g == t) Color.White.copy(alpha = .6f) else Color.Transparent, CircleShape)); Yazi(listOf("P", "S", "Ç", "P", "C", "C", "P")[g], 13, Tz.soluk, modifier = Modifier.padding(top = 4.dp)) } } }
            } }
        if (l.isEmpty()) Kart(Tz.kart, Modifier.padding(bottom = 10.dp)) { Baslik("Henüz alışkanlık yok", boy = 28, renk = Tz.krem); Yazi("İlk alışkanlığını ekle, günlerini buradan işaretle.", 17, Tz.soluk) }
    }
}
private fun Modifier.toggleable42(v: Boolean, ad: String, f: () -> Unit) = this.then(Modifier.clickable(role = Role.Checkbox, onClick = f).semantics { contentDescription = ad; selected = v })

// ============================ Bütçe ============================
@Composable
fun ButceEkrani() {
    val b = Store.data.butce; val g = LocalDate.now(); val o = ButceHesap.ozet(b, g); var duzen by remember { mutableStateOf(false) }
    val dolu = if (b.aylik > 0) (o.kalan / b.aylik).toFloat().coerceIn(0f, 1f) else 0f
    Sayfa("Bütçe", Fmt.month(g.monthValue), { YuvarlakDugme(Icons.Rounded.Add, "Harcama ekle", Tz.turuncu, Tz.zemin) { Nav.go(Route.Ekle("Harcama")) } }) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).clickable(onClickLabel = "Aylık bütçeyi değiştir") { duzen = true }.gir().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Yazi(if (b.aylik == 0) "Bu ay harcanan" else if (o.kalan < 0) "Bu ay aşılan" else "${Fmt.month(g.monthValue)} için kalan", 16, Tz.soluk); Baslik(ButceHesap.tl(if (b.aylik == 0) o.harcanan else kotlin.math.abs(o.kalan)), boy = 76, renk = if (b.aylik > 0 && o.kalan < 0) Tz.kirmizi else Tz.krem)
            Yazi(when { b.aylik == 0 -> "Bu ay için ayırdığın parayı yazmak için dokun"; o.kalan <= 0 -> "Bu ayın parası bitti"; else -> "Günde ${ButceHesap.tl(o.gunluk)}, ${o.gun} gün var" }, 16, Tz.soluk, hiza = TextAlign.Center) }
        if (b.aylik > 0) { Spacer(Modifier.height(10.dp)); Cubuk(dolu, Tz.turuncu, boy = 8) }; Spacer(Modifier.height(14.dp))
        val gl = (6L downTo 0L).map { g.minusDays(it) }; Kart { Cubuklar(gl.map { x -> b.kalem.filter { it.sil == null && it.day == x.toEpochDay() }.sumOf { it.tutar }.toFloat() }, gl.map { Fmt.dow(it, true).take(1) }, 6, Modifier.padding(top = 6.dp)) }
        Spacer(Modifier.height(12.dp)); val (al, ver) = BorcHesap.toplam(Store.data.borc)
        Liste(Modifier.gir(1)) { o.dagilim.forEach { (k, x) -> Satirlik(k, "${b.kalem.count { it.sil == null && it.kat == k && YearMonth.from(LocalDate.ofEpochDay(it.day)) == YearMonth.from(g) }} harcama", katIkon(k)) { Yazi(ButceHesap.tl(x), 17, kalin = true) } }
            Satirlik("Borçlar", if (al + ver == 0.0) "Kime verdin, kimden aldın" else "Alacağın ${ButceHesap.tl(al)}, borcun ${ButceHesap.tl(ver)}", Icons.Rounded.SyncAlt, tikla = { Nav.go(Route.Borclar) }) { Ileri() } }
        val son = b.kalem.filter { it.sil == null }.sortedByDescending { it.at }.take(30)
        if (son.isNotEmpty()) { Baslik("Son harcamalar", Modifier.padding(4.dp, 14.dp, 4.dp, 4.dp), 27)
            son.forEach { h -> Row(Modifier.fillMaxWidth().combinedClickable(onLongClickLabel = "Seç", onLongClick = { Nav.go(Route.Secim("harcama", h.id)) }) { Nav.go(Route.Secim("harcama", h.id)) }.padding(4.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Yazi(h.not.ifBlank { h.kat }, 17, kalin = true, satir = 1); Yazi("${h.kat}, ${Fmt.day(h.day)}", 14, Tz.soluk) }; Yazi(ButceHesap.tl(h.tutar), 17) } } }
        else Yazi("Harcamayı söyle ya da yaz: 45 TL dolmuş", 17, Tz.soluk, modifier = Modifier.padding(4.dp))
    }
    if (duzen) { var x by remember { mutableStateOf(if (b.aylik > 0) "${b.aylik}" else "") }; AlertDialog({ duzen = false }, title = { Text("Aylık bütçe") }, text = { Field(x, { x = it.filter(Char::isDigit).take(7) }, "Bir ayda harcayabileceğin para (TL)", number = true) }, confirmButton = { TextButton(onClick = { Store.update { it.copy(butce = it.butce.copy(aylik = x.toIntOrNull() ?: 0)) }; duzen = false }) { Text("Kaydet") } }) }
}

private fun katIkon(k: String): ImageVector = when { k.startsWith("Yeme") || k.startsWith("Market") -> Icons.Rounded.Restaurant; k.startsWith("Ula") -> Icons.Rounded.DirectionsBus; k.startsWith("Kırt") || k.startsWith("Okul") -> Icons.Rounded.School; k.startsWith("Eğ") -> Icons.Rounded.MusicNote; else -> Icons.Rounded.CreditCard }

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
                Column(Modifier.weight(1f).height(54.dp).gir(g / 5).clip(RoundedCornerShape(22.dp)).background(z).border(2.dp, if (sec == x) Tz.krem else if (x == bg) Tz.turuncuAcik else Color.Transparent, RoundedCornerShape(22.dp)).clickable { sec = if (sec == x) null else x }, Arrangement.Center, Alignment.CenterHorizontally) {
                    Yazi("$g", 20, if (s.isEmpty()) Tz.krem else Tz.zemin, true); if (isler[x.toEpochDay()] != null || etk.any { it.day == x.toEpochDay() }) Box(Modifier.size(5.dp).clip(CircleShape).background(if (s.isEmpty()) Tz.yesil else Tz.zemin)) } } } } } }
        Spacer(Modifier.height(12.dp))
        listOf(Triple("Finaller", sin.filter { !it.but }, Tz.turuncu), Triple("Bütünlemeler", sin.filter { it.but }, Tz.gok)).forEach { (ad, l, r) -> if (l.isNotEmpty()) Row(Modifier.padding(4.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(18.dp).clip(CircleShape).background(r)); val a = l.first().at.toLocalDate(); val b = l.last().at.toLocalDate(); Yazi("$ad, ${if (a.month == b.month) "${a.dayOfMonth}" else gunAy(a)} – ${gunAy(b)}", 17, kalin = true, modifier = Modifier.padding(start = 10.dp).weight(1f)); Yazi("${l.size} sınav", 16, Tz.soluk) } }
        Spacer(Modifier.height(12.dp)); val sg = sec
        if (sg == null) sin.firstOrNull { it.at > n }?.let { s -> val t = d.tasks.filter { Ekleme.ders(it.title + " " + it.category)?.ad == s.ders }; val k = OkulHesap.gunKaldi(s.at, n)
            Kart(Tz.kart, Modifier.gir(), yatay = 20, dikey = 18, tikla = { Nav.go(Route.Finaller) }) { Yazi("${Fmt.dow(s.at.toLocalDate())} ${gunAy(s.at.toLocalDate())}", 15, Tz.kiremit, true); Baslik("${v.kisa(s.ders)} ${if (s.but) "bütünlemesi" else "finali"}", boy = 30, renk = Tz.krem)
                Row { Yazi("${Fmt.time(s.at.hour * 60 + s.at.minute)}, salon ${s.salon}", 17, Tz.krem, modifier = Modifier.weight(1f)); Yazi(if (k == 0L) "bugün" else "$k gün kaldı", 17, Tz.krem, true) }
                if (t.isNotEmpty()) { val b = t.count { it.status == TaskStatus.DONE }; Spacer(Modifier.height(8.dp)); Cubuk(b.toFloat() / t.size, Tz.kor, Tz.kremCizgi, 8); Yazi("Hazırlık: $b / ${t.size} görev", 15, Tz.krem, modifier = Modifier.padding(top = 6.dp)) } } }
        else Kart(Tz.kart, yatay = 20, dikey = 18) { Yazi(Fmt.dow(sg), 15, Tz.kiremit, true); Baslik(gunAy(sg), boy = 30, renk = Tz.krem)
            val l = sin.filter { it.at.toLocalDate() == sg }.map { Triple(it.at.hour * 60 + it.at.minute, "${v.kisa(it.ders)} ${if (it.but) "bütünlemesi" else "finali"}, salon ${it.salon}", null as Task?) } + OkulHesap.dersler(v, sg).map { Triple(it.bas, it.ders, null) } + etk.filter { it.day == sg.toEpochDay() }.map { Triple(it.bas ?: -1, it.ad, null) } + isler[sg.toEpochDay()].orEmpty().map { Triple(it.time ?: -1, it.title, it) }
            if (l.isEmpty()) Yazi("Bu gün boş", 17, Tz.kremYazi); l.sortedBy { it.first }.forEach { (s, ad, t) -> Yazi((if (s >= 0) Fmt.time(s) + "  " else "") + ad, 17, Tz.krem, modifier = Modifier.fillMaxWidth().then(if (t != null) Modifier.clickable { Nav.go(Route.TaskDetail(t.id)) } else Modifier).padding(vertical = 5.dp)) }
            GenisDugme("Bu güne görev ekle", Modifier.fillMaxWidth().padding(top = 10.dp), Tz.turuncu, Tz.zemin, 48) { Nav.go(Route.TaskEdit(date = sg.toEpochDay())) } }
    }
}

// ============================ Pazar özeti ============================
@Composable
fun PazarEkrani() {
    val bu = Fmt.weekStart(); var bas by remember { mutableLongStateOf(if (LocalDate.now().dayOfWeek.value == 7) bu else bu - 7) }; val o = remember(bas, Store.data) { Hafta.ozet(bas, Store.data, Okul.veri) }; val a = LocalDate.ofEpochDay(bas); val b = a.plusDays(6)
    val y = o.gunler.map(Hafta::yukselti)
    Sayfa("Haftanın özeti", "${if (a.month == b.month) "${a.dayOfMonth}" else gunAy(a)} – ${gunAy(b)}", { YuvarlakDugme(Icons.Rounded.ChevronLeft, "Önceki hafta", boy = 46) { bas -= 7 }; Spacer(Modifier.width(8.dp)); if (bas < bu) YuvarlakDugme(Icons.Rounded.ChevronRight, "Sonraki hafta", boy = 46) { bas += 7 } }) {
        Baslik(if (o.odakDk >= 600) "Çok iyi bir hafta oldu." else if (o.odakDk >= 240) "İyi bir hafta oldu." else if (y.any { it > 0 }) "Sakin bir hafta oldu." else "Bu hafta kayıt yok.", boy = 42); Spacer(Modifier.height(14.dp))
        MaviKart(Modifier.gir()) { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Baslik("%d.%02d".format(o.odakDk / 60, o.odakDk % 60), boy = 70); Yazi("saat gerçek odak", 16, Tz.maviYazi); if (o.disDk > 0) Yazi("${Fmt.dur(o.disDk)} telefona gitti", 15, Tz.maviYazi) }; Cubuklar(y, emptyList(), o.zirve ?: -1, Modifier.width(150.dp).height(80.dp), 74, renk = Color(0x4DFFFFFF)) } }
        listOf(listOf("${o.bitti} / ${o.toplam}" to "görev bitti", Fmt.dur(o.dersDk) to "ders"), listOf(ButceHesap.tl(o.harcama) to "harcadın", "${o.gunler.count { it.ruh != null }}" to "gün yazdın")).forEach { r -> Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { r.forEach { (x, z) -> Kart(modifier = Modifier.weight(1f).gir(1), dikey = 16) { Baslik(x, boy = 38); Yazi(z, 16, Tz.soluk) } } } }
        Spacer(Modifier.height(12.dp)); Kart(modifier = Modifier.gir(2), yatay = 20) { Yazi("Gelecek hafta", 18, kalin = true); Yazi(o.enIyiSaat?.let { "Odak en çok $it.00 ile ${(it + 2) % 24}.00 arasında tuttu. Zor dersi oraya koy." } ?: "Haftada üç odak oturumu yapınca en verimli saatini burada söylerim.", 17, Tz.soluk); GenisDugme("Planı kur", Modifier.fillMaxWidth().padding(top = 12.dp), boy = 50) { Nav.go(Route.Calendar) } } }
}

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
        Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).cam(CircleShape).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Search, null, tint = Tz.krem); SadeAlan(q, { q = it }, "Ders, görev, not, harcama", Modifier.padding(start = 12.dp).weight(1f), 19, tekSatir = true, kalin = q.isNotEmpty()); if (q.isNotEmpty()) IconButton({ q = "" }) { Icon(Icons.Rounded.Close, "Temizle", tint = Tz.krem) } }
        Spacer(Modifier.height(16.dp))
        if (q.length >= 2 && l.isEmpty()) Yazi("“$q” için bir şey bulunamadı", 17, Tz.soluk)
        l.take(25).forEachIndexed { i, s -> Row(Modifier.padding(bottom = 8.dp).gir(i.coerceAtMost(6)).fillMaxWidth().cam(RoundedCornerShape(26.dp)).clickable(onClick = s.ac).padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(44.dp).clip(CircleShape).background(Tz.cizgi), contentAlignment = Alignment.Center) { Icon(s.ik, null, Modifier.size(22.dp), tint = s.r) }; Column(Modifier.padding(start = 14.dp)) { Yazi(s.ad, 18, kalin = true, satir = 1); Yazi(s.alt, 15, Tz.soluk, satir = 1) } } }
        val izgara: @Composable (List<Triple<String, ImageVector, Route>>) -> Unit = { x -> x.chunked(3).forEach { r -> Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { r.forEach { (ad, ik, rt) -> Karo(ad, ik, Modifier.weight(1f)) { if (rt == Route.Tasks) TasksTab.mode = 0; Nav.go(rt) } }; repeat(3 - r.size) { Spacer(Modifier.weight(1f)) } } } }
        Baslik("Bölümler", Modifier.padding(4.dp, 8.dp), 27)
        izgara(listOf(Triple("Takvim", Icons.Rounded.CalendarMonth, Route.MonthCal), Triple("Finaller", Icons.Rounded.Flag, Route.Finaller), Triple("Alışkanlık", Icons.Rounded.Autorenew, Route.Aliskanlik), Triple("Bütçe", Icons.Rounded.CreditCard, Route.Butce), Triple("Görevler", Icons.Rounded.Check, Route.Tasks), Triple("Yemek", Icons.Rounded.Restaurant, Route.Yemek), Triple("Hava", Icons.Rounded.Umbrella, Route.HavaDurumu), Triple("Pazar özeti", Icons.Rounded.Landscape, Route.Pazar), Triple("Ayarlar", Icons.Rounded.Settings, Route.Settings)))
        Baslik("Diğerleri", Modifier.padding(4.dp, 8.dp), 27)
        izgara(listOf(Triple("Kitaplık", Icons.Rounded.LocalLibrary, Route.Library), Triple("İzleme", Icons.Rounded.PlayCircle, Route.Watch), Triple("Notlar", Icons.Rounded.StickyNote2, Route.Notes), Triple("Haftalık plan", Icons.Rounded.ViewAgenda, Route.Program), Triple("Ekran", Icons.Rounded.PhoneAndroid, Route.EkranSuresi), Triple("Gün planı", Icons.Rounded.CalendarViewDay, Route.Calendar), Triple("Hedefler", Icons.Rounded.TrackChanges, Route.GoalTree), Triple("İstatistik", Icons.Rounded.BarChart, Route.Stats), Triple("Çöp kutusu", Icons.Rounded.DeleteOutline, Route.Trash), Triple("Eskiden taşı", Icons.Rounded.MoveToInbox, Route.Aktar), Triple("Yedek", Icons.Rounded.Save, Route.DataMgmt), Triple("Tümü", Icons.Rounded.GridView, Route.Profile)))
    }
}

// ============================ Ayarlar ============================
@Composable
fun AyarEkrani() {
    val s = Store.s; val ctx = LocalContext.current; val k = kopru.sync.Kopru
    val izin = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) Store.settings { it.copy(takvimOku = true) } else Snack.show("Takvim izni verilmedi") }
    fun yaz(f: (AppSettings) -> AppSettings) { Store.settings(f); Reminders.rescheduleAll(ctx) }
    Sayfa("Ayarlar") {
        MaviKart(ust = Color(0xFF23406F), alt = Color(0xFF152848)) { Yazi(s.name.ifBlank { "Rota" }, 22, kalin = true); Yazi(if (Okul.veri.dersler.isEmpty()) "Okul, günlük, bütçe ve odak" else "${Okul.veri.dersler.size} ders, ${if (Store.data.okul.bagil) "bağıl sistem" else "mutlak sistem"}", 16, Tz.maviYazi) }
        Spacer(Modifier.height(12.dp)); Liste(Modifier.gir()) {
        AnahtarKart("Ders hatırlatma", "15 dakika önce", s.dersUyari, ikon = Icons.Rounded.Notifications) { v -> yaz { it.copy(dersUyari = v) } }
        AnahtarKart("Çıkış saati", s.yolDk?.let { "Yol $it dakika, yağışta 10 dakika erken" } ?: "İlk derse ne zaman çıkacağını söyler", s.yolDk != null, ikon = Icons.Rounded.DirectionsWalk) { v -> yaz { it.copy(yolDk = if (v) 20 else null) } }
        s.yolDk?.let { y -> Row(Modifier.fillMaxWidth().padding(start = 58.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) { Yazi("Okula yol", 17, modifier = Modifier.weight(1f)); YuvarlakDugme(Icons.Rounded.Remove, "Yolu azalt", Tz.cizgi, boy = 44) { yaz { it.copy(yolDk = (y - 5).coerceAtLeast(5)) } }; Baslik("$y dk", Modifier.padding(horizontal = 12.dp), 26); YuvarlakDugme(Icons.Rounded.Add, "Yolu artır", Tz.cizgi, boy = 44) { yaz { it.copy(yolDk = (y + 5).coerceAtMost(120)) } } } }
        AnahtarKart("Yoklama sorusu", "Ders bitince “girdin mi” diye sorar", s.yoklama, ikon = Icons.Rounded.HowToReg) { v -> yaz { it.copy(yoklama = v) } }
        AnahtarKart("Boş saat önerisi", "Ders arasında kısa bir iş önerir", s.bosSaat, ikon = Icons.Rounded.Lightbulb) { v -> yaz { it.copy(bosSaat = v) } }
        AnahtarKart("Final hatırlatma", "1 hafta ve 1 gün önce", s.sinavUyari, ikon = Icons.Rounded.Event) { v -> yaz { it.copy(sinavUyari = v) } }
        AnahtarKart("Pazar özeti", "Pazar 20:00'de bildirim", s.pazarOzeti, ikon = Icons.Rounded.BarChart) { v -> yaz { it.copy(pazarOzeti = v) } }
        }
        Spacer(Modifier.height(12.dp)); Liste(Modifier.gir(1)) {
        AnahtarKart("Ters çevirince odak", "Odak ekranında telefonu yüzüstü koy, başlar", s.tersCevir, ikon = Icons.Rounded.ScreenRotation) { v -> Store.settings { it.copy(tersCevir = v) } }
        AnahtarKart("Günlük kilidi", "Parmak izi", s.gunlukKilit, ikon = Icons.Rounded.Lock) { v -> Kilit.ac(ctx) { Store.settings { it.copy(gunlukKilit = v) }; Kilit.acik = false } }
        AnahtarKart("Köprü eşitlemesi", when { !k.hasToken -> "Açmak için bir kez kurulum ister"; !k.enabled -> "Kapalı, veriler telefonda kalır"; k.status.contains("eşitlendi") -> k.status.substringBefore(" ·"); else -> k.status.ifBlank { "Değişen her şey anında gider" } }, k.enabled && k.hasToken, ikon = Icons.Rounded.Sync) { v -> if (!k.hasToken) Nav.go(Route.KopruKur) else { k.setEnabled(ctx, v); if (v) k.poke(ctx, 300) } }
        AnahtarKart("Google Takvim", "Etkinliklerin takvimde görünür", s.takvimOku, ikon = Icons.Rounded.CalendarMonth) { v -> if (!v) Store.settings { it.copy(takvimOku = false) } else if (Takvim.izin(ctx)) Store.settings { it.copy(takvimOku = true) } else izin.launch(Manifest.permission.READ_CALENDAR) }
        AnahtarKart("Hareketli arayüz", "Kapatınca ekran sabit kalır", !s.reduceMotion, ikon = Icons.Rounded.Animation) { v -> Store.settings { it.copy(reduceMotion = !v) } }
        }
        Spacer(Modifier.height(12.dp)); Liste(Modifier.gir(2)) { Satirlik("Eskiden taşı", "İz, Açık Defter ve Seyir", Icons.Rounded.MoveToInbox, tikla = { Nav.go(Route.Aktar) }) { Ileri() }; Satirlik("Çöp kutusu", "Silinenler 30 gün bekler", Icons.Rounded.Delete, tikla = { Nav.go(Route.Trash) }) { Ileri() }; Satirlik("Diğer ayarlar", "Bildirim saatleri, kilit, yazı boyutu, kategoriler", Icons.Rounded.Tune, tikla = { Nav.go(Route.SettingsAll) }) { Ileri() } }
    }
}

@Composable
fun KopruKurEkrani() = Column(Modifier.fillMaxSize()) { ScreenHeader("Köprü kurulumu", back = { Nav.back() }); Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) { kopru.sync.KopruCard(KOPRU_NE) } }
const val KOPRU_NE = "Köprü'ye giden: görevler (başlık, not, tarih, saat, öncelik, kategori, durum), ödev teslimleri, günlük kayıtların (gizliler hariç) ve izin verdiysen günlük ekran süresi ile en çok açtığın 5 uygulama. Günlük, İz ile aynı yeri kullanır; Köprü'yü Claude'a bağladıysan Claude oradan okuyabilir. Bütçe, alışkanlık ve odak telefonda kalır."
