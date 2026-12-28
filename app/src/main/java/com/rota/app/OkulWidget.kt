package com.rota.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDateTime

private fun gunSay(k: Long) = if (k == 0L) "bugün" else "$k gün"
private fun saat(t: LocalDateTime) = Fmt.time(t.hour * 60 + t.minute)

/** Büyük widget: ders ve geri sayım, günün yolu, altında kaydırılan sınav listesi. */
class OkulWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        Store.init(ctx); Okul.init(ctx)
        val v = RemoteViews(ctx.packageName, R.layout.widget_okul)
        val n = LocalDateTime.now(); val veri = Okul.veri; val d = OkulHesap.siradaki(veri, n)
        val hepsi = OkulHesap.sinavlar(veri, n, Store.data.okul.gecti); val f = hepsi.filter { !it.but }; val b = hepsi.filter { it.but }
        if (d != null) {
            val suruyor = d.basla <= n; val hedef = if (suruyor) d.bitir else d.basla; val kalan = hedef.ms() - System.currentTimeMillis()
            v.setTextViewText(R.id.wo_when, (if (suruyor) "Şu an derste" else Fmt.day(d.gun.toEpochDay())) + " ${Fmt.time(d.bas)} – ${Fmt.time(d.bit)}")
            v.setTextViewText(R.id.wo_ders, d.ders)
            if (kalan in 1..86_400_000L) { v.setViewVisibility(R.id.wo_say, View.VISIBLE); v.setChronometerCountDown(R.id.wo_say, true); v.setChronometer(R.id.wo_say, SystemClock.elapsedRealtime() + kalan, null, true) } else v.setViewVisibility(R.id.wo_say, View.GONE)
            v.setTextViewText(R.id.wo_alt, OkulHesap.siradaki(veri, d.bitir)?.let { "Sonra ${if (it.gun == d.gun) "" else Fmt.day(it.gun.toEpochDay()) + " "}${Fmt.time(it.bas)} ${veri.kisa(it.ders)}" } ?: "Dönemin son dersi")
        } else {
            v.setTextViewText(R.id.wo_when, if (hepsi.isEmpty()) "Dönem bitti" else "Dersler bitti"); v.setTextViewText(R.id.wo_ders, if (hepsi.isEmpty()) "Sınav kalmadı" else if (f.isEmpty()) "Bütünlemeler" else "Finaller")
            v.setViewVisibility(R.id.wo_say, View.GONE); v.setTextViewText(R.id.wo_alt, "${f.size} final, ${b.size} bütünleme")
        }
        v.setTextViewText(R.id.wo_baslik, if (f.isEmpty() && b.isNotEmpty()) "Bütünlemeler" else "Finaller"); v.setTextViewText(R.id.wo_adet, "${(f.ifEmpty { b }).size} sınav")
        v.setTextViewText(R.id.wo_but, if (f.isNotEmpty() && b.isNotEmpty()) "Bütünlemeler ${b.first().at.dayOfMonth} – ${b.last().at.dayOfMonth} ${Fmt.month(b.last().at.monthValue)}" else "")
        v.setOnClickPendingIntent(R.id.wo_ust, openApp(ctx, 8104, "okul"))
        v.setOnClickPendingIntent(R.id.wo_liste, openApp(ctx, 8106, "finaller"))
        // yüksekliğe sığan kadar sınav: yarım satır görünmez
        ids.forEach { id -> val h = mgr.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT); val k = if (h <= 0) 6 else ((h - 205) / 30).coerceIn(0, 22)
            v.removeAllViews(R.id.wo_liste); hepsi.take(k).forEachIndexed { i, x -> v.addView(R.id.wo_liste, satir(ctx, x, n, veri, i == 0)) }; mgr.updateAppWidget(id, v) }
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, o: android.os.Bundle) = onUpdate(ctx, mgr, intArrayOf(id))

    private fun satir(ctx: Context, x: SinavAn, n: LocalDateTime, veri: OkulVeri, ilk: Boolean) = RemoteViews(ctx.packageName, R.layout.widget_sinav_satir).apply {
        setTextViewText(R.id.ws_t, "${x.at.dayOfMonth} ${Fmt.month(x.at.monthValue).take(3)} ${Fmt.dow(x.at.toLocalDate(), true)}"); setTextColor(R.id.ws_t, if (ilk) 0xFFFF8A5B.toInt() else if (x.but) 0xFF8CC7E8.toInt() else 0xFFA9BDB6.toInt())
        setTextViewText(R.id.ws_n, veri.kisa(x.ders)); setTextViewText(R.id.ws_s, x.salon); setTextViewText(R.id.ws_g, gunSay(OkulHesap.gunKaldi(x.at, n)))
    }
}

/** Küçük turuncu widget: en yakın sınava kalan gün. */
class SinavWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        Store.init(ctx); Okul.init(ctx); val n = LocalDateTime.now(); val s = OkulHesap.sinavlar(Okul.veri, n, Store.data.okul.gecti).firstOrNull(); val v = RemoteViews(ctx.packageName, R.layout.widget_sinav)
        v.setTextViewText(R.id.wf_a, s?.let { "${Okul.veri.kisa(it.ders)} ${if (it.but) "bütünlemesine" else "finaline"}" } ?: "Finaller"); v.setTextViewText(R.id.wf_b, s?.let { gunSay(OkulHesap.gunKaldi(it.at, n)) } ?: "bitti")
        v.setTextViewText(R.id.wf_c, s?.let { "${it.at.dayOfMonth} ${Fmt.month(it.at.monthValue)} ${saat(it.at)}" } ?: "Sınav kalmadı"); v.setOnClickPendingIntent(R.id.wf_kok, openApp(ctx, 8107, "finaller")); ids.forEach { mgr.updateAppWidget(it, v) }
    }
}

/** Küçük krem widget: bugünkü yolun özeti ve hızlı ekle. */
class YolWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        Store.init(ctx); Okul.init(ctx); val n = LocalDateTime.now(); val d = Store.data; val v = RemoteViews(ctx.packageName, R.layout.widget_yol)
        val ders = OkulHesap.dersler(Okul.veri, n.toLocalDate()).count { it.bitir > n }; val g = Tasks.inView(TaskView.TODAY, d.tasks).count { it.status == TaskStatus.OPEN }; val yaz = d.gunluk.none { it.sil == null && it.day == today() }
        v.setTextViewText(R.id.wy_b, listOfNotNull(if (ders > 0) "$ders ders" else null, if (g > 0) "$g görev" else null, if (yaz) "günlük" else null).joinToString("\n").ifBlank { "Yol bitti" })
        v.setOnClickPendingIntent(R.id.wy_kok, openApp(ctx, 8108, null)); v.setOnClickPendingIntent(R.id.wy_c, openApp(ctx, 8109, "quick")); ids.forEach { mgr.updateAppWidget(it, v) }
    }
}
