package com.rota.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

sealed interface Route {
    data object Home : Route; data object Tasks : Route; data object Library : Route; data object Watch : Route; data object Profile : Route
    data class TaskEdit(val id: String? = null, val date: Long? = null, val fromTemplate: String? = null) : Route
    data class TaskDetail(val id: String) : Route
    data class HabitEdit(val id: String? = null) : Route
    data class HabitDetail(val id: String) : Route
    data class GoalEdit(val id: String? = null) : Route
    data class GoalDetail(val id: String) : Route
    data class BookEdit(val id: String? = null) : Route
    data class BookDetail(val id: String) : Route
    data class Reading(val bookId: String) : Route
    data class MediaEdit(val id: String? = null, val type: MediaType? = null) : Route
    data class MediaDetail(val id: String) : Route
    data object Notes : Route
    data class NoteEdit(val id: String? = null, val link: LinkRef? = null) : Route
    data class Search(val tag: String? = null) : Route
    data object Stats : Route
    data object Calendar : Route
    data class Focus(val taskId: String? = null) : Route
    data object DayEnd : Route
    data object Settings : Route
    data object DataMgmt : Route
    data object Tags : Route
    data object Collections : Route
    data class CollectionDetail(val id: String) : Route
    data object ActivityFeed : Route
    data object Trash : Route
    data object Templates : Route
    // 2.0
    data object Ritual : Route
    data object MonthCal : Route
    data class Kanban(val project: String? = null) : Route
    data object Eisen : Route
    data object Projects : Route
    data class ProjectDetail(val id: String) : Route
    data object GoalTree : Route
    data object Growth : Route
    data object WeekReview : Route
    data object Quotes : Route
    data object Story : Route
    data object Connect : Route
    // 2.6
    data object Okul : Route
    // 3.0
    data object Gunluk : Route; data class GunlukYaz(val id: String? = null, val ses: Boolean = false) : Route
    data class Ekle(val tur: String? = null, val ses: Boolean = false) : Route; data object CalismaPlan : Route; data object Ortalama : Route; data object Borclar : Route; data class Secim(val tur: String, val ilk: String = "") : Route
    data object Finaller : Route; data object Yemek : Route; data object HavaDurumu : Route; data object Butce : Route; data object Aliskanlik : Route; data object Pazar : Route
    data object SettingsAll : Route; data object KopruKur : Route; data object Aktar : Route; data object EkranSuresi : Route; data object Program : Route
}

object Nav {
    val stack = mutableStateListOf<Route>(Route.Home)
    val cur: Route get() = stack.last()
    fun go(r: Route) { stack.add(r) }
    fun tab(r: Route) { stack.clear(); stack.add(r) }
    fun back(): Boolean = if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else false
    /** Kayıt türüne göre ayrıntı ekranı. */
    fun open(ref: LinkRef) = when (ref.kind) {
        LinkKind.TASK -> go(Route.TaskDetail(ref.id)); LinkKind.BOOK -> go(Route.BookDetail(ref.id)); LinkKind.MEDIA -> go(Route.MediaDetail(ref.id))
        LinkKind.GOAL -> go(Route.GoalDetail(ref.id)); LinkKind.HABIT -> go(Route.HabitDetail(ref.id)); LinkKind.DAY -> go(Route.Calendar)
    }
}

/** Ekranın altında kısa mesaj + isteğe bağlı "Geri al". */
object Snack {
    var host: SnackbarHostState? = null
    var scope: kotlinx.coroutines.CoroutineScope? = null
    fun show(msg: String, undo: (() -> Unit)? = null) {
        val h = host ?: return
        scope?.launch {
            h.currentSnackbarData?.dismiss()
            val r = h.showSnackbar(msg, actionLabel = if (undo != null) "Geri al" else null, duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) undo?.invoke()
        }
    }
}

class MainActivity : FragmentActivity() {
    private var locked by mutableStateOf(false)
    private var stoppedAt = 0L
    var update by mutableStateOf<Updater.Rel?>(null)

    override fun onResume() { super.onResume(); kopru.sync.Kopru.poke(this, 800) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        Store.init(this)
        locked = Store.s.lock
        EcoTheme.load(this)
        handle(intent)
        setContent {
            val s = Store.data.settings
            RotaTheme(ThemeMode.NIGHT, s.fontScale) {
                Box(Modifier.fillMaxSize().zemin()) {
                    when {
                        locked -> LockScreen { authenticate() }
                        !s.onboarded -> Onboarding()
                        else -> AppShell()
                    }
                    if (!Acildi.bitti && !s.reduceMotion) AcilisEkrani()
                    update?.let { u -> UpdateDialog(u) { update = null } }
                }
            }
        }
        Reminders.rescheduleAll(this)
        Backup.autoBackupIfDue(this)
        lifecycleScope.launch {
            val p = getSharedPreferences("upd", MODE_PRIVATE)
            if (System.currentTimeMillis() - p.getLong("last", 0) < 6 * 3600_000L) return@launch
            val r = Updater.check() ?: return@launch
            p.edit().putLong("last", System.currentTimeMillis()).apply()
            if (Updater.newer(r.version, Updater.current(this@MainActivity)) && p.getString("skip", null) != r.version) update = r
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    /** Bildirim / widget / kısayol yönlendirmeleri. */
    private fun handle(i: Intent?) {
        when (i?.getStringExtra("go")) {
            "task" -> i.getStringExtra("id")?.let { Nav.tab(Route.Tasks); Nav.go(Route.TaskDetail(it)) }
            "tasks" -> Nav.tab(Route.Tasks)
            "book" -> i.getStringExtra("id")?.let { Nav.tab(Route.Library); Nav.go(Route.BookDetail(it)) }
            "add" -> Nav.go(Route.Ekle())
            "gunluk" -> Nav.tab(Route.Gunluk)
            "gunlukyaz" -> { Nav.tab(Route.Gunluk); Nav.go(Route.GunlukYaz(Store.data.gunluk.firstOrNull { it.sil == null && it.day == today() }?.id)) }
            "finaller" -> { Nav.tab(Route.Okul); Nav.go(Route.Finaller) }
            "pazar" -> { Nav.tab(Route.Home); Nav.go(Route.Pazar) }
            "library" -> Nav.tab(Route.Library)
            "habit" -> i.getStringExtra("id")?.let { Nav.go(Route.HabitDetail(it)) }
            "dayend" -> Nav.go(Route.DayEnd)
            "media" -> i.getStringExtra("id")?.let { Nav.tab(Route.Profile); Nav.go(Route.Watch); Nav.go(Route.MediaDetail(it)) }
            "focus" -> Nav.tab(Route.Focus())
            "ritual" -> Nav.go(Route.Ritual)
            "growth" -> Nav.go(Route.Growth)
            "quick" -> { Nav.tab(Route.Home); Nav.go(Route.Ekle()) }
            "ekle_Görev", "ekle_Harcama" -> { Acildi.bitti = true; Nav.tab(Route.Home); Nav.go(Route.Ekle(i.getStringExtra("go")!!.substringAfter('_'))) }
            "review" -> Nav.go(Route.WeekReview)
            "okul" -> Nav.tab(Route.Okul)
            "home" -> Nav.tab(Route.Home)
            "plan" -> { Nav.tab(Route.Okul); Nav.go(Route.CalismaPlan) }
            "calis" -> { Nav.tab(Route.Okul); Nav.go(Route.CalismaPlan); Store.data.calisma.dilimler.firstOrNull { x -> x.id == i.getStringExtra("id") }?.let(::dilimBasla) }
            "borc" -> { Nav.tab(Route.Home); Nav.go(Route.Butce); Nav.go(Route.Borclar) }
            "sesle" -> { Acildi.bitti = true; Nav.tab(Route.Home); Nav.go(Route.Ekle(ses = true)) }
            "yemek" -> { Nav.tab(Route.Okul); Nav.go(Route.Yemek) }
            "hava" -> { Nav.tab(Route.Okul); Nav.go(Route.HavaDurumu) }
        }
    }

    override fun onStart() {
        super.onStart()
        if (Store.s.lock && stoppedAt > 0 && System.currentTimeMillis() - stoppedAt > 60_000 && !Lock.suppress) locked = true
        Lock.suppress = false
        Odak.sayac.geldi(System.currentTimeMillis(), if (Odak.suruyor) FocusState.endAt else Long.MAX_VALUE); Odak.sakla(this)
        if (locked) window.decorView.post { authenticate() }
        Thread { runCatching { StepSync.run(applicationContext) } }.start()
        Thread { runCatching { Okul.yenile(applicationContext); Hava.yenile(applicationContext); Widgets.refreshAll(applicationContext) } }.start()
    }

    /** Günlük kilidi: parmak izi, yüz ya da telefon şifresi. */
    fun dogrula(ad: String, tamam: () -> Unit) {
        val auth = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (BiometricManager.from(this).canAuthenticate(auth) != BiometricManager.BIOMETRIC_SUCCESS) { Snack.show("Önce telefona ekran kilidi tanımla"); return }
        Lock.suppress = true
        runCatching { BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() { override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = tamam() })
            .authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(ad).setSubtitle("Devam etmek için kimliğini doğrula").setAllowedAuthenticators(auth).build()) }
    }

    override fun onStop() {
        super.onStop()
        if (!Lock.suppress && !isChangingConfigurations) Kilit.acik = false
        if (Odak.suruyor && Odak.calisma) { Odak.sayac.cikti(System.currentTimeMillis(), getSystemService(android.os.PowerManager::class.java).isInteractive); Odak.sakla(this) }
        stoppedAt = System.currentTimeMillis()
        Store.writeNow()
        RotaWidget.updateAll(this)
        Backup.autoBackupIfDue(this)
    }

    private val kimlik = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r -> if (r.resultCode == RESULT_OK) locked = false }

    fun authenticate() {
        if (!locked) return
        if (kasa.sdk.KasaSdk.sharedLock(this)) { Lock.suppress = true; runCatching { kimlik.launch(kasa.sdk.KasaSdk.kimlikIntent()) }.onSuccess { return } }
        val bm = BiometricManager.from(this)
        val auth = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (bm.canAuthenticate(auth) != BiometricManager.BIOMETRIC_SUCCESS) { locked = false; return }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { locked = false }
        })
        runCatching { prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("ROTA kilitli").setSubtitle("Devam etmek için kimliğini doğrula").setAllowedAuthenticators(auth).build()) }
    }
}

object Lock { @Volatile var suppress = false }

@Composable
fun LockScreen(unlock: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Image(painterResource(R_drawable.ic_launcher_fg), null, Modifier.size(120.dp))
        Text("ROTA kilitli", fontWeight = FontWeight.Bold, fontSize = 22.sp)
        Text("Parmak izi, yüz ya da telefon şifresiyle aç.", color = Muted, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(24.dp))
        PrimaryButton("Kilidi aç", icon = Icons.Rounded.Fingerprint, onClick = unlock)
    }
}

// R çakışmasın diye kaynak sınıfına takma ad
typealias R_drawable = com.rota.app.R.drawable

@Composable
fun Onboarding() {
    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf("") }
    var theme by remember { mutableStateOf(ThemeMode.NIGHT) }
    val ctx = LocalContext.current
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A3158), LocalPal.current.bg))).systemBarsPadding().padding(24.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(24.dp))
        Image(painterResource(R_drawable.ic_launcher_fg), null, Modifier.size(150.dp))
        Text("ROTA", fontWeight = FontWeight.Black, fontSize = 40.sp, letterSpacing = 4.sp)
        Text("Planla. Takip Et. Başar.", color = RC.BlueSoft, fontSize = 16.sp)
        Spacer(Modifier.height(28.dp))
        when (step) {
            0 -> {
                Feature(Icons.Rounded.TaskAlt, RC.Orange, "Görevler, alışkanlıklar, hedefler", "Bugünün rotası, tekrar eden işler, seriler ve kilometre taşları.")
                Feature(Icons.AutoMirrored_MenuBook, RC.BookBlue, "Kitaplık ve okuma günlüğü", "Sayfa, oturum, not, alıntı ve okuma istatistikleri.")
                Feature(Icons.Rounded.PlayCircle, RC.Purple, "Film ve dizi arşivi", "Sezon-bölüm takibi, puan, yorum ve rastgele seçim.")
                Feature(Icons.Rounded.Bolt, RC.Blue, "Tamamen çevrimdışı", "Verilerin sadece bu telefonda durur. Hesap ya da sunucu yok; yedeği sen alırsın.")
                Spacer(Modifier.height(20.dp))
                PrimaryButton("Başlayalım", Modifier.fillMaxWidth()) { step = 1 }
            }
            1 -> {
                Text("Sana nasıl seslenelim?", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(10.dp))
                Field(name, { name = it.take(30) }, "Adın (isteğe bağlı)")
                Spacer(Modifier.height(20.dp))
                Text("Tema", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { ThemeMode.entries.forEach { Pill(it.label, theme == it) { theme = it } } }
                Spacer(Modifier.height(28.dp))
                PrimaryButton("Rotamı oluştur", Modifier.fillMaxWidth(), icon = Icons.Rounded.Check) {
                    if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS)
                    Store.settings { it.copy(name = name.trim(), theme = theme, onboarded = true) }
                    Nav.tab(Route.Home)
                    Reminders.rescheduleAll(ctx)
                }
                TextButton(onClick = { step = 0 }) { Text("Geri") }
            }
        }
    }
}

@Composable
private fun Feature(icon: ImageVector, c: Color, t: String, s: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, c, 46.dp)
        Column(Modifier.padding(start = 14.dp)) {
            Text(t, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(s, color = Muted, fontSize = 13.sp)
        }
    }
}

/** Alt çubuğun göründüğü ekranlar; yazma, ekleme, seçme ve ayrıntılar tam ekrandır. */
private fun cubuklu(r: Route) = when (r) { Route.Home, Route.Okul, Route.Gunluk, is Route.Focus, Route.Tasks, Route.Library, Route.Watch, Route.Profile, Route.MonthCal, Route.Finaller, Route.Yemek, Route.HavaDurumu, Route.Butce, Route.CalismaPlan, Route.Ortalama, Route.Borclar, Route.Aliskanlik, Route.Pazar, is Route.Search, Route.Settings, Route.Calendar, Route.EkranSuresi, Route.Program, Route.Aktar -> true; else -> false }

@Composable
fun AppShell() {
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { Snack.host = snack; Snack.scope = scope; Store.loadError?.let { Snack.show(it) } }
    val cur = Nav.cur
    BackHandler(Nav.stack.size > 1 || cur != Route.Home) { if (!Nav.back()) Nav.tab(Route.Home) }
    val showBar = cubuklu(cur)
    Scaffold(Modifier.zemin(), containerColor = Color.Transparent, snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            if (showBar) Box(Modifier.background(Tz.zemin.copy(alpha = .92f))) { AltCubuk() }
        }, contentWindowInsets = WindowInsets(0)) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            val reduce = Store.s.reduceMotion
            AnimatedContent(cur, transitionSpec = { if (reduce) fadeIn(androidx.compose.animation.core.snap()) togetherWith fadeOut(androidx.compose.animation.core.snap()) else fadeIn(androidx.compose.animation.core.tween(220)) togetherWith fadeOut(androidx.compose.animation.core.tween(220)) }, label = "nav") { r ->
                Screen(r)
            }
            if (showBar) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(26.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Tz.zemin.copy(alpha = .92f)))))
        }
    }
}

@Composable
fun Screen(r: Route) {
    when (r) {
        Route.Home -> TodayScreen()
        Route.Tasks -> TasksScreen()
        Route.Library -> LibraryScreen()
        Route.Watch -> WatchScreen()
        Route.Profile -> ProfileScreen()
        is Route.TaskEdit -> TaskEditScreen(r.id, r.date, r.fromTemplate)
        is Route.TaskDetail -> TaskDetailScreen(r.id)
        is Route.HabitEdit -> HabitEditScreen(r.id)
        is Route.HabitDetail -> HabitDetailScreen(r.id)
        is Route.GoalEdit -> GoalEditScreen(r.id)
        is Route.GoalDetail -> GoalDetailScreen(r.id)
        is Route.BookEdit -> BookEditScreen(r.id)
        is Route.BookDetail -> BookDetailScreen(r.id)
        is Route.Reading -> ReadingScreen(r.bookId)
        is Route.MediaEdit -> MediaEditScreen(r.id, r.type)
        is Route.MediaDetail -> MediaDetailScreen(r.id)
        Route.Notes -> NotesScreen()
        is Route.NoteEdit -> NoteEditScreen(r.id, r.link)
        is Route.Search -> AraEkrani(r.tag)
        Route.Stats -> StatsScreen()
        Route.Calendar -> PlanScreen()
        is Route.Focus -> OdakEkrani(r.taskId)
        Route.DayEnd -> DayEndScreen()
        Route.Settings -> AyarEkrani()
        Route.SettingsAll -> SettingsScreen()
        Route.KopruKur -> KopruKurEkrani()
        Route.Aktar -> AktarEkrani()
        Route.EkranSuresi -> EkranEkrani()
        Route.Program -> ProgramEkrani()
        Route.DataMgmt -> DataScreen()
        Route.Tags -> TagsScreen()
        Route.Collections -> CollectionsScreen()
        is Route.CollectionDetail -> CollectionDetailScreen(r.id)
        Route.ActivityFeed -> ActivityScreen()
        Route.Trash -> TrashScreen()
        Route.Templates -> TemplatesScreen()
        Route.Ritual -> RitualScreen()
        Route.MonthCal -> TakvimEkrani()
        is Route.Kanban -> KanbanScreen(r.project)
        Route.Eisen -> EisenScreen()
        Route.Projects -> ProjectsScreen()
        is Route.ProjectDetail -> ProjectDetailScreen(r.id)
        Route.GoalTree -> GoalTreeScreen()
        Route.Growth -> GrowthScreen()
        Route.WeekReview -> WeekReviewScreen()
        Route.Quotes -> QuotesScreen()
        Route.Story -> StoryScreen()
        Route.Connect -> ConnectScreen()
        Route.Okul -> OkulScreen()
        Route.Gunluk -> GunlukEkrani()
        is Route.GunlukYaz -> GunlukYazEkrani(r.id, r.ses)
        is Route.Ekle -> EkleEkrani(r.tur, r.ses)
        Route.CalismaPlan -> CalismaEkrani()
        Route.Ortalama -> OrtalamaEkrani()
        Route.Borclar -> BorcEkrani()
        is Route.Secim -> SecimEkrani(r.tur, r.ilk)
        Route.Finaller -> FinalEkrani()
        Route.Yemek -> YemekEkrani()
        Route.HavaDurumu -> HavaEkrani()
        Route.Butce -> ButceEkrani()
        Route.Aliskanlik -> AliskanlikEkrani()
        Route.Pazar -> PazarEkrani()
    }
}

/** Bulunamayan kayıt için güvenli boş ekran (çökme yerine). */
@Composable
fun Missing(what: String) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(what, back = { Nav.back() })
        Empty(Icons.Rounded.SearchOff, "Kayıt bulunamadı", "Silinmiş ya da taşınmış olabilir.", "Geri dön") { Nav.back() }
    }
}

val Icons.AutoMirrored_MenuBook: ImageVector get() = Icons.AutoMirrored.Rounded.MenuBook

object QuickState { var open by mutableStateOf(false) }

/** Kasa ekosistem teması: Kasa'da açıksa mod ve vurgu rengi oradan gelir. */
object EcoTheme {
    var mode by mutableStateOf<ThemeMode?>(null)
    fun load(ctx: android.content.Context) {
        if (!Store.s.ecoFollow) { mode = null; RC.accent = RC.Default; return }
        val t = runCatching { kasa.sdk.KasaSdk.theme(ctx) }.getOrNull()
        if (t == null) { mode = null; RC.accent = RC.Default; return }
        mode = when (t.mode) { "dark" -> ThemeMode.NIGHT; "light" -> ThemeMode.LIGHT; else -> ThemeMode.SYSTEM }
        RC.accent = if (t.accent != 0L) androidx.compose.ui.graphics.Color(t.accent) else RC.Default
    }
}
