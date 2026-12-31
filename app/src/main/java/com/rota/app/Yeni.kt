package com.rota.app

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.hardware.*
import android.os.Build
import android.service.quicksettings.TileService
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate
import java.time.LocalDateTime

/** Ders bitince gelen soru: bildirimden cevaplanır. */
object YoklamaBildirim {
    private fun kod(id: String) = ("yk$id").hashCode()
    fun goster(ctx: Context, x: DersAn) {
        if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        val a = Yoklama.anahtar(x); fun p(g: Boolean) = PendingIntent.getBroadcast(ctx, kod(a) + if (g) 1 else 2, Intent(ctx, YoklamaAlici::class.java).setAction(if (g) "GIRDI" else "GIRMEDI").putExtra("id", a), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val ac = PendingIntent.getActivity(ctx, kod(a), Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, Reminders.CH_HABIT).setSmallIcon(R.drawable.ic_notif).setColor(0xFF4A84EA.toInt()).setContentTitle("${Okul.veri.kisa(x.ders)} dersine girdin mi?").setContentText("Devamsızlığını ben işlerim").setContentIntent(ac).setAutoCancel(true)
            .addAction(0, "Girdim", p(true)).addAction(0, "Girmedim", p(false)).build()
        runCatching { NotificationManagerCompat.from(ctx).notify(kod(a), n) }
    }
    fun kapat(ctx: Context, id: String) = NotificationManagerCompat.from(ctx).cancel(kod(id))
}
class YoklamaAlici : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val id = i.getStringExtra("id") ?: return; Store.init(ctx); Okul.init(ctx); val (g, b) = id.split('~')
        OkulHesap.dersler(Okul.veri, LocalDate.parse(g)).firstOrNull { it.bas == b.toInt() }?.let { x -> Okul.kaydet { Yoklama.isle(it, Okul.veri, x, i.action == "GIRDI") }; Store.writeNow() }
        YoklamaBildirim.kapat(ctx, id); Widgets.refreshAll(ctx)
    }
}

/** Hızlı ayarlar kutucuğu: basınca doğrudan dinlemeye başlar. */
class SesKutucugu : TileService() {
    override fun onClick() {
        val i = Intent(this, MainActivity::class.java).putExtra("go", "sesle").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 8120, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)) else @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated") startActivityAndCollapse(i)
    }
}

/** Yüzüstü duruş algısı: bir saniye boyunca ters kalınca true, belirgin kaldırınca false verir. Yan etkisiz. */
class TersAlgi {
    private var bas = 0L; var ters = false; private set
    /** Durum değiştiyse yeni durumu, değişmediyse null döner. */
    fun olc(x: Float, y: Float, z: Float, ms: Long): Boolean? {
        val yatik = kotlin.math.abs(x) < 3f && kotlin.math.abs(y) < 3f
        if (!ters) { if (z < -8.5f && yatik) { if (bas == 0L) bas = ms; if (ms - bas >= 1000) { ters = true; bas = 0; return true } } else bas = 0 }
        else { if (z > -6f) { if (bas == 0L) bas = ms; if (ms - bas >= 500) { ters = false; bas = 0; return false } } else bas = 0 }
        return null
    }
}
/** Odak ekranı açıkken telefonu ters koyunca başlar, kaldırınca duraklar. */
@Composable
fun TersCevir() {
    val ctx = LocalContext.current
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(SensorManager::class.java); val s = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER); val a = TersAlgi()
        val l = object : SensorEventListener { override fun onAccuracyChanged(s: Sensor?, i: Int) {}
            override fun onSensorChanged(e: SensorEvent) { when (a.olc(e.values[0], e.values[1], e.values[2], System.currentTimeMillis())) {
                true -> if (!Odak.suruyor && Odak.calisma) { Odak.basla(ctx); titre(ctx) }
                false -> if (Odak.suruyor && Odak.calisma) { Odak.duraklat(ctx); titre(ctx) }
                null -> {} } } }
        if (s != null) sm.registerListener(l, s, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm?.unregisterListener(l) }
    }
}
private fun titre(ctx: Context) { runCatching { ctx.getSystemService(android.os.Vibrator::class.java)?.vibrate(android.os.VibrationEffect.createOneShot(60, android.os.VibrationEffect.DEFAULT_AMPLITUDE)) } }

/** 3.4 bildirimleri: çıkış saati, yoklama, boş saat, çalışma dilimi, borç günü. */
object YeniUyari {
    fun kur(d: RotaData, n: LocalDateTime, add: (Long, String, String) -> Unit) {
        val s = d.settings; val v = Okul.veri
        s.yolDk?.let { y -> Yol.siradaki(v, n, y, Hava.veri)?.let { (z, x) -> add(z.ms(), "cikis", Yoklama.anahtar(x)) } }
        if (s.yoklama) Yoklama.siradaki(v, d.okul, n)?.let { add(it.bitir.ms(), "yoklama", Yoklama.anahtar(it)) }
        if (s.bosSaat) BosSaat.siradaki(v, n)?.let { add(it.ms(), "bosluk", "") }
        CalismaPlani.siradaki(d.calisma, n)?.let { add(CalismaPlani.an(it).ms(), "calis", it.id) }
        BorcHesap.acik(d.borc).filter { it.vade != null }.forEach { b -> add(LocalDate.ofEpochDay(b.vade!!).atTime(10, 0).ms(), "borc", b.id) }
    }
    /** true: işlendi. */
    fun geldi(ctx: Context, kind: String, id: String): Boolean {
        val d = Store.data; Okul.init(ctx); Hava.init(ctx); val v = Okul.veri; val n = LocalDateTime.now()
        fun ders() = id.split('~').let { (g, b) -> OkulHesap.dersler(v, LocalDate.parse(g)).firstOrNull { it.bas == b.toInt() } }
        when (kind) {
            "cikis" -> ders()?.let { x -> val i = Yol.islak(Hava.veri, x.gun); Reminders.notify(ctx, 7204, Reminders.CH_TASK, "Şimdi çık: ${v.kisa(x.ders)} ${Fmt.time(x.bas)}", if (i) (if (Hava.veri?.gun(x.gun)?.kod in 71..77) "Kar bekleniyor, 10 dakika erken haber verdim" else "Yağmur bekleniyor, şemsiyeni al") else "Yol ${d.settings.yolDk} dakika", Intent().putExtra("go", "okul")) }
            "yoklama" -> ders()?.let { x -> if (Yoklama.anahtar(x) !in d.okul.yoklama) YoklamaBildirim.goster(ctx, x) }
            "bosluk" -> BosSaat.bul(d, v, n)?.let { o -> Reminders.notify(ctx, 7205, Reminders.CH_OTHER, "${Fmt.dur(o.bit - o.bas)} boşsun", o.dilim?.let { "${v.kisa(it.ders)}: ${it.konu}" } ?: o.gorev!!.title, Intent().putExtra("go", "home")) }
            "calis" -> d.calisma.dilimler.firstOrNull { it.id == id && !it.bitti }?.let { x -> Reminders.notify(ctx, 7206, Reminders.CH_TASK, "${v.kisa(x.ders)} zamanı, ${x.dk} dakika", x.konu, Intent().putExtra("go", "calis").putExtra("id", id)) }
            "borc" -> BorcHesap.acik(d.borc).firstOrNull { it.id == id }?.let { b -> Reminders.notify(ctx, id.hashCode(), Reminders.CH_TASK, if (b.ver) "${b.kisi} bugün ${ButceHesap.tl(b.tutar)} verecek" else "${b.kisi} için ${ButceHesap.tl(b.tutar)} ödeme günü", b.not.ifBlank { "Kapanınca Rota'da işaretle" }, Intent().putExtra("go", "borc")) }
            else -> return false
        }
        return true
    }
}
