package com.rota.app

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.View
import android.widget.RemoteViews
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

lateinit var appCtx: Context

class RotaApp : Application() {
    override fun onCreate() {
        super.onCreate(); appCtx = this; Store.init(this)
        Okul.init(this); Hava.init(this)
        kopru.sync.Kopru.init(this) { listOf(KopruRota, KopruRotaCats, KopruGunluk, KopruTeslim, KopruDefter, KopruProgram, KopruEkran) }
        Odak.yukle(this)
        // odak sürerken ekranın kapalı kaldığı süre "telefonda" sayılmaz
        ContextCompat.registerReceiver(this, object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { if (Odak.suruyor && Odak.calisma) { Odak.sayac.ekran(System.currentTimeMillis(), i.action == Intent.ACTION_USER_PRESENT, FocusState.endAt); Odak.sakla(c) } }
        }, android.content.IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_USER_PRESENT) }, ContextCompat.RECEIVER_NOT_EXPORTED)
        kasa.sdk.KasaSdk.init(this,
            backup = { out -> Store.writeNow(); out.write(Store.exportJson().toByteArray()) },
            restore = { inp -> Store.replaceAll(RJson.decodeFromString(RotaData.serializer(), inp.readBytes().decodeToString())) })
        runCatching { EcoWorker.schedule(this); Ritual.schedule(this) }
    }
}

// ============================ Paylaşım ============================
object Share {
    fun text(s: String) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, s)
        Lock.suppress = true
        appCtx.startActivity(Intent.createChooser(i, "Paylaş").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun file(ctx: Context, name: String, content: String) {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val f = File(dir, name).apply { writeText(content) }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        val i = Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        Lock.suppress = true
        ctx.startActivity(Intent.createChooser(i, "Yedeği paylaş").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

// ============================ Hatırlatmalar ============================
object Reminders {
    const val CH_TASK = "tasks"; const val CH_HABIT = "habits"; const val CH_OTHER = "other"; const val CH_FOCUS = "focus"
    private const val PREF = "alarms"

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_TASK, "Görev hatırlatmaları", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_HABIT, "Alışkanlıklar", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_OTHER, "Okuma ve izleme önerileri", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_FOCUS, "Odak zamanlayıcısı", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun at(day: Long, minute: Int): Long = LocalDate.ofEpochDay(day).atStartOfDay().plusMinutes(minute.toLong()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Bugün ya da yarın, verilen dakikanın bir sonraki gerçekleşmesi. */
    private fun nextDaily(minute: Int): Long { val t = at(today(), minute); return if (t > System.currentTimeMillis()) t else at(today() + 1, minute) }

    private fun pi(ctx: Context, code: Int, kind: String, id: String): PendingIntent =
        PendingIntent.getBroadcast(ctx, code, Intent(ctx, ReminderReceiver::class.java).putExtra("kind", kind).putExtra("id", id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun set(ctx: Context, whenMs: Long, kind: String, id: String): Int {
        val code = (kind + id).hashCode()
        val am = ctx.getSystemService(AlarmManager::class.java)
        val p = pi(ctx, code, kind, id)
        runCatching {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, p)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, p)
        }
        return code
    }

    /** Tek görev değiştiğinde: tümünü yeniden kur (sayı küçük, basit ve tutarlı). */
    fun schedule(ctx: Context, @Suppress("UNUSED_PARAMETER") t: Task) = rescheduleAll(ctx)

    fun rescheduleAll(ctx: Context) {
        runCatching { channels(ctx) }
        runCatching { Geo.sync(ctx) }
        val am = ctx.getSystemService(AlarmManager::class.java)
        val prefs = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        // eskileri iptal et
        prefs.getStringSet("set", emptySet())!!.forEach { e ->
            val (code, kind, id) = e.split('|', limit = 3).let { Triple(it[0].toInt(), it.getOrElse(1) { "" }, it.getOrElse(2) { "" }) }
            am.cancel(pi(ctx, code, kind, id))
        }
        val s = Store.s; val d = Store.data; val nowMs = System.currentTimeMillis()
        val out = mutableSetOf<String>()
        fun add(ms: Long, kind: String, id: String) { if (ms > nowMs) out += "${set(ctx, ms, kind, id)}|$kind|$id" }
        if (s.notifTasks) d.tasks.filter { it.status == TaskStatus.OPEN && it.date != null && it.time != null && it.remindBefore != null }
            .forEach { t -> add(at(t.date!!, t.time!!) - t.remindBefore!! * 60_000L, "task", t.id) }
        if (s.notifHabits) d.habits.filter { !it.archived && it.remindAt != null }.forEach { h -> add(nextDaily(h.remindAt!!), "habit", h.id) }
        if (s.notifReading) add(nextDaily(s.readingRemindAt), "read", "")
        if (s.notifWatch) add(nextDaily(20 * 60 + 30), "watch", "")
        Okul.init(ctx)
        s.sabahAt?.let { add(nextDaily(it), "sabah", "") }
        val ldt = LocalDateTime.now()
        Hava.init(ctx); YeniUyari.kur(d, ldt, ::add)
        // günün ilk dersinde çıkış uyarısı varsa 15 dakika uyarısı tekrarlanmaz
        if (s.dersUyari) Uyari.dersler(Okul.veri, ldt, atla = s.yolDk != null)?.let { (z, x) -> add(z.ms(), "ders", "${x.gun}~${x.bas}") }
        if (s.sinavUyari) Uyari.sinavlar(Okul.veri, ldt, d.okul.gecti).forEach { (z, x) -> add(z.ms(), "sinav", "${x.ders}~${x.at}~${z.toLocalDate()}") }
        if (s.pazarOzeti) add(Uyari.pazar(ldt).ms(), "pazar", "")
        // ders ve sınav widget'ı sıradaki derse kendiliğinden geçsin
        OkulHesap.siradaki(Okul.veri, LocalDateTime.now())?.let { x -> add((if (x.basla.ms() > nowMs) x.basla.ms() else x.bitir.ms()) + 1000, "okulw", "") }
        // yemek widget'ı öğün bitince sıradakine geçsin
        OkulHesap.siradakiOgun(Okul.veri, LocalDateTime.now())?.let { (g, i) -> add(OkulHesap.ogunBiter(g, i).ms() + 1000, "okulw", "y") }
        prefs.edit().putStringSet("set", out).apply()
    }

    fun quiet(minute: Int): Boolean { val s = Store.s; return if (s.quietFrom <= s.quietTo) minute in s.quietFrom until s.quietTo else minute >= s.quietFrom || minute < s.quietTo }

    fun notify(ctx: Context, id: Int, ch: String, title: String, text: String, open: Intent) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val hide = Store.s.hideNotifContent
        val p = PendingIntent.getActivity(ctx, id, open.setClass(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, ch).setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(if (hide) "ROTA" else title).setContentText(if (hide) "Hatırlatman var" else text)
            .apply { if (!hide && '\n' in text) setStyle(NotificationCompat.BigTextStyle().bigText(text)) }
            .setVisibility(if (hide) NotificationCompat.VISIBILITY_SECRET else NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(NotificationCompat.Builder(ctx, ch).setSmallIcon(R.drawable.ic_notif).setContentTitle("ROTA").setContentText("Hatırlatman var").build())
            .setContentIntent(p).setAutoCancel(true).setColor(0xFFD69A83.toInt()).build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx)
        val kind = intent.getStringExtra("kind") ?: return; val id = intent.getStringExtra("id") ?: ""
        if (kind == "sabah") {   // saati kullanıcı seçti: sessiz saatlere takılmaz
            Reminders.rescheduleAll(ctx)
            val p = goAsync(); val app = ctx.applicationContext
            Thread { try { SabahKarti.goster(app); Widgets.refreshAll(app) } catch (_: Exception) { } finally { p.finish() } }.start()
            return
        }
        if (kind == "okulw") { Widgets.refreshAll(ctx); Reminders.rescheduleAll(ctx); return }
        val nowMin = LocalDateTime.now().let { it.hour * 60 + it.minute }
        val d = Store.data
        if (YeniUyari.geldi(ctx, kind, id)) { Reminders.rescheduleAll(ctx); return }
        if (!Reminders.quiet(nowMin) || kind == "focus") when (kind) {
            "task" -> Store.task(id)?.takeIf { it.status == TaskStatus.OPEN }?.let { t ->
                Reminders.notify(ctx, id.hashCode(), Reminders.CH_TASK, t.title, listOfNotNull(t.time?.let { "Saat ${Fmt.time(it)}" }, t.category.ifBlank { null }).joinToString(" · ").ifBlank { "Görev zamanı" }, Intent().putExtra("go", "task").putExtra("id", id))
            }
            "habit" -> d.habits.firstOrNull { it.id == id && !it.archived }?.takeIf { Store.habitMark(it.id, today()) == null }?.let { h ->
                Reminders.notify(ctx, id.hashCode(), Reminders.CH_HABIT, h.name, "🔥 ${Store.streak(h.id)} günlük seri — bugün de devam?", Intent().putExtra("go", "habit").putExtra("id", id))
            }
            "read" -> {
                val b = d.books.filter { it.status == BookStatus.READING }.maxByOrNull { it.updated }
                val left = (d.settings.dailyPageGoal - Store.pagesOn(today())).coerceAtLeast(0)
                if (b != null && (d.settings.dailyPageGoal == 0 || left > 0)) Reminders.notify(ctx, 7001, Reminders.CH_OTHER, "Okuma zamanı 📖", "${b.title} — " + (if (left > 0) "bugünkü hedefe $left sayfa" else "sayfa ${b.currentPage}"), Intent().putExtra("go", "book").putExtra("id", b.id))
            }
            "watch" -> d.media.filter { it.status == MediaStatus.TO_WATCH || it.status == MediaStatus.WATCHING }.randomOrNull()?.let { m ->
                Reminders.notify(ctx, 7002, Reminders.CH_OTHER, "Bu akşam ne izlesek?", m.title + (m.nextEpisode?.let { (s, e) -> " · S$s B$e" } ?: ""), Intent().putExtra("go", "media").putExtra("id", m.id))
            }
            "ders" -> { Okul.init(ctx); val (g, b) = id.split('~'); OkulHesap.dersler(Okul.veri, LocalDate.parse(g)).firstOrNull { it.bas == b.toInt() }?.let { x ->
                Reminders.notify(ctx, 7202, Reminders.CH_TASK, "${x.ders} 15 dakika sonra", "${Fmt.time(x.bas)} – ${Fmt.time(x.bit)}", Intent().putExtra("go", "okul")) } }
            "sinav" -> { Okul.init(ctx); val (a, z) = id.split('~'); OkulHesap.sinavlar(Okul.veri, LocalDateTime.now(), d.okul.gecti).firstOrNull { it.ders == a && it.at.toString() == z }?.let { x ->
                val k = OkulHesap.gunKaldi(x.at, LocalDateTime.now()); Reminders.notify(ctx, id.hashCode(), Reminders.CH_TASK, "${Okul.veri.kisa(a)} ${if (x.but) "bütünlemesi" else "finali"} ${if (k == 1L) "yarın" else "$k gün sonra"}", "${Fmt.time(x.at.hour * 60 + x.at.minute)}, salon ${x.salon}", Intent().putExtra("go", "okul")) } }
            "pazar" -> { Okul.init(ctx); val o = Hafta.ozet(Fmt.weekStart(), d, Okul.veri); Reminders.notify(ctx, 7203, Reminders.CH_HABIT, "Haftanın özeti hazır", "${o.bitti} görev bitti, ${Fmt.dur(o.odakDk)} odak", Intent().putExtra("go", "pazar")) }
            "focus" -> Reminders.notify(ctx, 7003, Reminders.CH_FOCUS, if (id == "focus") "Odak bitti ⏱" else "Mola bitti", if (id == "focus") "Mola zamanı. Güzel iş!" else "Yeni tura hazır mısın?", Intent().putExtra("go", "focus"))
        }
        if (kind != "focus") Reminders.rescheduleAll(ctx)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) { Store.init(ctx); Reminders.rescheduleAll(ctx); RotaWidget.updateAll(ctx) }
}

/** Uygulama arka plandayken de odak bitişini haber verir. */
object FocusAlarm {
    private fun pi(ctx: Context, focus: Boolean) = PendingIntent.getBroadcast(ctx, 7003, Intent(ctx, ReminderReceiver::class.java).putExtra("kind", "focus").putExtra("id", if (focus) "focus" else "break"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    fun set(ctx: Context, at: Long, focus: Boolean) {
        runCatching { Reminders.channels(ctx) }
        val am = ctx.getSystemService(AlarmManager::class.java)
        runCatching { if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(ctx, focus)) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(ctx, focus)) }
    }
    fun cancel(ctx: Context) { val am = ctx.getSystemService(AlarmManager::class.java); am.cancel(pi(ctx, true)); am.cancel(pi(ctx, false)) }
}

// ============================ Widget ============================
class RotaWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) { Store.init(ctx); ids.forEach { mgr.updateAppWidget(it, views(ctx)) } }

    companion object {
        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, RotaWidget::class.java))
            if (ids.isNotEmpty()) { val v = views(ctx); ids.forEach { mgr.updateAppWidget(it, v) } }
        }

        private fun open(ctx: Context, code: Int, go: String?, id: String? = null) = PendingIntent.getActivity(ctx, code,
            Intent(ctx, MainActivity::class.java).apply { go?.let { putExtra("go", it) }; id?.let { putExtra("id", it) } }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        fun views(ctx: Context): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget)
            val p = Stats.progress()
            val t = today()
            val tasks = Store.data.tasks.filter { it.status == TaskStatus.OPEN && it.date != null && it.date <= t }.sortedWith(compareBy<Task> { it.time ?: Int.MAX_VALUE }.thenBy { it.priority.ordinal }).take(4)
            v.setTextViewText(R.id.w_title, Fmt.date(t).let { "Bugün · ${it.dayOfMonth} ${it.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale("tr"))} ${Fmt.dow(it)}" })
            v.setTextViewText(R.id.w_progress, if (p.tasksTotal > 0) "${p.tasksDone}/${p.tasksTotal} görev" else "Görev yok")
            v.setProgressBar(R.id.w_bar, 100, if (p.tasksTotal > 0) p.tasksDone * 100 / p.tasksTotal else 0, false)
            val rows = listOf(R.id.w_t1, R.id.w_t2, R.id.w_t3, R.id.w_t4)
            rows.forEachIndexed { i, rid ->
                val tk = tasks.getOrNull(i)
                if (tk == null) v.setViewVisibility(rid, View.GONE) else {
                    v.setViewVisibility(rid, View.VISIBLE)
                    v.setTextViewText(rid, "○  " + (tk.time?.let { Fmt.time(it) + "  " } ?: "") + tk.title)
                    v.setOnClickPendingIntent(rid, open(ctx, 100 + i, "task", tk.id))
                }
            }
            v.setViewVisibility(R.id.w_empty, if (tasks.isEmpty()) View.VISIBLE else View.GONE)
            val b = Store.data.books.filter { it.status == BookStatus.READING }.maxByOrNull { it.updated }
            if (b == null) v.setViewVisibility(R.id.w_book, View.GONE) else {
                v.setViewVisibility(R.id.w_book, View.VISIBLE)
                v.setTextViewText(R.id.w_book, "📖  ${b.title} · %${b.percent}")
                v.setOnClickPendingIntent(R.id.w_book, open(ctx, 110, "book", b.id))
            }
            v.setOnClickPendingIntent(R.id.w_root, open(ctx, 120, "tasks"))
            v.setOnClickPendingIntent(R.id.w_add, open(ctx, 121, "add"))
            return v
        }
    }
}

// ============================ Güncelleme ============================
object Updater {
    const val REPO = "hamzasvr3030-dotcom/rota"
    data class Rel(val version: String, val notes: String, val apkUrl: String, val size: Long)
    @Volatile var lastError: String? = null

    fun current(ctx: Context): String = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "0" } catch (_: Exception) { "0" }

    fun newer(a: String, b: String): Boolean {
        val x = a.split('.').map { it.toIntOrNull() ?: 0 }; val y = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) { val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }; if (d != 0) return d > 0 }
        return false
    }

    suspend fun check(): Rel? = withContext(Dispatchers.IO) {
        lastError = null
        // Kasa kuruluysa GitHub'a gitme: Kasa zaten denetliyor ve güncelleme bildirimi atıyor.
        kasa.sdk.KasaSdk.appContext()?.let { kasa.sdk.KasaSdk.latest(it) }?.let { k ->
            if (!k.known) { lastError = "Kasa henüz denetlemedi — Kasa'yı açınca güncellemeler görünür"; return@withContext null }
            if (k.version.isBlank()) return@withContext null
            if (k.url.isBlank()) { lastError = "Bu sürüm Kasa'dan kurulur"; return@withContext null }
            return@withContext Rel(k.version, k.notes, k.url, k.size)
        }
        try {
            val c = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
            c.setRequestProperty("Accept", "application/vnd.github+json"); c.setRequestProperty("User-Agent", "Rota-Android")
            c.connectTimeout = 10000; c.readTimeout = 10000
            val code = c.responseCode
            if (code != 200) { lastError = when (code) { 404 -> "Henüz yayımlanmış sürüm yok"; 403, 429 -> "GitHub geçici olarak sınırladı, sonra dene"; else -> "Sunucu yanıtı: HTTP $code" }; return@withContext null }
            val o = JSONObject(c.inputStream.bufferedReader().readText())
            val assets = o.getJSONArray("assets")
            var url = ""; var size = 0L
            for (i in 0 until assets.length()) { val a = assets.getJSONObject(i); if (a.getString("name").endsWith(".apk")) { url = a.getString("browser_download_url"); size = a.optLong("size") } }
            if (url.isEmpty()) { lastError = "Sürümde APK dosyası yok"; null } else Rel(o.getString("tag_name").removePrefix("v"), o.optString("body"), url, size)
        } catch (e: Exception) { lastError = "İnternete bağlanılamadı (${e.javaClass.simpleName})"; null }
    }

    suspend fun download(ctx: Context, r: Rel, progress: (Float) -> Unit): File? = withContext(Dispatchers.IO) {
        lastError = null
        val f = File(ctx.cacheDir, "update/Rota-${r.version}.apk"); f.parentFile?.mkdirs()
        if (f.exists() && r.size > 0 && f.length() == r.size) { progress(1f); return@withContext f }
        val part = File(f.path + ".part")
        try {
            var url = r.apkUrl; var c: HttpURLConnection; var hops = 0
            while (true) {
                c = URL(url).openConnection() as HttpURLConnection
                c.instanceFollowRedirects = false; c.setRequestProperty("User-Agent", "Rota-Android")
                c.connectTimeout = 15000; c.readTimeout = 30000
                val code = c.responseCode
                if (code in 300..399 && hops++ < 6) { url = c.getHeaderField("Location") ?: break; c.disconnect(); continue }
                if (code != 200) { lastError = "İndirme hatası: HTTP $code"; return@withContext null }
                break
            }
            val total = c.contentLengthLong.takeIf { it > 0 } ?: r.size
            c.inputStream.use { i -> FileOutputStream(part).use { o ->
                val buf = ByteArray(64 * 1024); var done = 0L
                while (true) { val n = i.read(buf); if (n < 0) break; o.write(buf, 0, n); done += n; if (total > 0) progress(done.toFloat() / total) }
            } }
            if (r.size > 0 && part.length() != r.size) { lastError = "İndirme yarım kaldı, tekrar dene"; part.delete(); return@withContext null }
            f.delete(); part.renameTo(f)
            f.parentFile?.listFiles()?.filter { it.name != f.name }?.forEach { it.delete() }
            f
        } catch (e: Exception) { lastError = "İndirme kesildi (${e.javaClass.simpleName})"; part.delete(); null }
    }

    fun install(ctx: Context, f: File): Boolean {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            Lock.suppress = true
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return false
        }
        lastError = null
        runCatching { Store.writeNow() }
        try {
            val pi = ctx.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(ctx.packageName) }
            val id = pi.createSession(params)
            pi.openSession(id).use { s ->
                s.openWrite("base.apk", 0, f.length()).use { out -> f.inputStream().use { it.copyTo(out, 1 shl 16) }; s.fsync(out) }
                val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                s.commit(PendingIntent.getBroadcast(ctx, id, Intent(ctx, InstallReceiver::class.java).setPackage(ctx.packageName), flags or PendingIntent.FLAG_UPDATE_CURRENT).intentSender)
            }
        } catch (_: Exception) {
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
            ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        return true
    }
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION") val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { try { Lock.suppress = true; context.startActivity(it) } catch (_: Exception) { Updater.lastError = "Kurulum ekranı açılamadı" } }
            }
            PackageInstaller.STATUS_SUCCESS -> Updater.lastError = null
            else -> Updater.lastError = "Kurulum başarısız: " + (intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "bilinmeyen hata")
        }
    }
}

@Composable
fun UpdateDialog(r: Updater.Rel, dismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var prog by remember { mutableStateOf<Float?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    val mb = if (r.size > 0) " · %.1f MB".format(r.size / 1048576.0) else ""
    AlertDialog(onDismissRequest = { if (prog == null) dismiss() }, shape = RoundedCornerShape(28.dp),
        title = { Text("Yeni sürüm: ${r.version}") },
        text = { Column {
            Text("Şu an: ${Updater.current(ctx)}$mb", color = Muted)
            if (r.notes.isNotBlank()) { Spacer(Modifier.height(10.dp)); Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) { Text(r.notes.trim()) } }
            prog?.let { Spacer(Modifier.height(14.dp)); LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth(), color = RC.Blue) }
            err?.let { Spacer(Modifier.height(10.dp)); Text(it, color = RC.Red) }
        } },
        confirmButton = { TextButton(enabled = prog == null || err != null || prog == 1f, onClick = {
            err = null; prog = 0f
            scope.launch {
                val f = Updater.download(ctx, r) { p -> prog = p }
                if (f == null) { err = Updater.lastError ?: "İndirilemedi"; prog = null }
                else if (!Updater.install(ctx, f)) { err = "Bilinmeyen kaynaklardan yükleme iznini verip tekrar dokun."; prog = 1f }
            }
        }) { Text(if (prog == 1f) "Kur" else "Güncelle") } },
        dismissButton = { if (prog == null || err != null) TextButton(onClick = {
            ctx.getSharedPreferences("upd", Context.MODE_PRIVATE).edit().putString("skip", r.version).apply(); dismiss()
        }) { Text("Bu sürümü atla") } })
}
