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
        v.setOnClickPendingIntent(R.id.wo_ust, openApp(ctx, 8104, "okul"))
        v.setOnClickPendingIntent(R.id.wo_liste, openApp(ctx, 8106, "finaller"))
        // yüksekliğe sığan kadar sınav: yarım satır görünmez
        ids.forEach { id -> val h = mgr.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT); val k = if (h <= 0) 4 else ((h - 118) / 54).coerceIn(0, 12)
            v.removeAllViews(R.id.wo_liste); hepsi.take(k).forEach { x -> v.addView(R.id.wo_liste, satir(ctx, x, n, veri)) }; mgr.updateAppWidget(id, v) }
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, o: android.os.Bundle) = onUpdate(ctx, mgr, intArrayOf(id))

    private fun satir(ctx: Context, x: SinavAn, n: LocalDateTime, veri: OkulVeri) = RemoteViews(ctx.packageName, R.layout.widget_satir).apply { val g = OkulHesap.gunKaldi(x.at, n); val h = hazirlik(x.ders)
        setImageViewBitmap(R.id.st_i, WCiz.halka(h / 100f, 132, .08f, if (h >= 90) WCiz.TURKUAZ else WCiz.MAVI, "$g")); setTextViewText(R.id.st_ad, veri.kisa(x.ders))
        setTextViewText(R.id.st_alt, "${x.at.dayOfMonth} ${Fmt.month(x.at.monthValue)} ${saat(x.at)}" + if (x.but) ", bütünleme" else ""); setTextViewText(R.id.st_sag, x.salon) }
}

/** Küçük turuncu widget: en yakın sınava kalan gün. */
class SinavWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        Store.init(ctx); Okul.init(ctx); val n = LocalDateTime.now(); val s = OkulHesap.sinavlar(Okul.veri, n, Store.data.okul.gecti).firstOrNull(); val v = RemoteViews(ctx.packageName, R.layout.widget_sinav)
        val g = s?.let { OkulHesap.gunKaldi(it.at, n) }; v.setTextViewText(R.id.wf_b, if (g == null) "–" else if (g == 0L) "0" else "$g"); v.setTextViewText(R.id.wf_a, if (s == null) "sınav kalmadı" else Okul.veri.kisa(s.ders)); v.setTextViewText(R.id.wf_c, s?.let { "${it.at.dayOfMonth} ${Fmt.month(it.at.monthValue)}" } ?: "")
        v.setImageViewBitmap(R.id.wf_i, WCiz.halka(if (g == null) 0f else 1 - g.coerceAtMost(30) / 30f)); v.setOnClickPendingIntent(R.id.wf_kok, openApp(ctx, 8107, "finaller")); ids.forEach { mgr.updateAppWidget(it, v) }
    }
}

/** Küçük krem widget: bugünkü yolun özeti ve hızlı ekle. */
class YolWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        Store.init(ctx); Okul.init(ctx); val n = LocalDateTime.now(); val d = Store.data; val v = RemoteViews(ctx.packageName, R.layout.widget_yol)
        val dk = n.hour * 60 + n.minute; val dr = OkulHesap.dersler(Okul.veri, n.toLocalDate()); val x = dr.firstOrNull { it.bit > dk }; val t = today(); val is_ = Tasks.inView(TaskView.TODAY, d.tasks).count { it.status == TaskStatus.OPEN }
        v.setTextViewText(R.id.wy_b, if (x != null) Fmt.time(if (x.bas <= dk) x.bit else x.bas).replace(':', '.') else if (is_ > 0) "$is_" else "Boş"); v.setTextViewText(R.id.wy_c, if (x != null) (if (x.bas <= dk) "ders biter" else Okul.veri.kisa(x.ders)) else if (is_ > 0) "görev var" else "bugün")
        v.setImageViewBitmap(R.id.wy_i, WCiz.kadran(dr.map { Yay(it.bas, it.bit, 0) } + dayItems(t, d).map { Yay(it.start, it.end, 2) } + d.calisma.dilimler.filter { d.calisma.acik && it.gun == t }.map { Yay(it.bas, it.bas + it.dk, 1) }, dk)); v.setOnClickPendingIntent(R.id.wy_kok, openApp(ctx, 8108, null)); ids.forEach { mgr.updateAppWidget(it, v) }
    }
}
