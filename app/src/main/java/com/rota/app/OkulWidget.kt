package com.rota.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDateTime

/** Üstte süren ya da sıradaki ders ve geri sayımı, altta en yakın sınavlar. */
class OkulWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        Store.init(ctx); Okul.init(ctx)
        val v = RemoteViews(ctx.packageName, R.layout.widget_okul)
        val n = LocalDateTime.now(); val veri = Okul.veri
        val d = OkulHesap.siradaki(veri, n)
        val sinavlar = OkulHesap.sinavlar(veri, n, Store.data.okul.gecti)
        if (d != null) {
            val suruyor = d.basla <= n
            v.setTextViewText(R.id.wo_when, (if (suruyor) "Şu an derste" else Fmt.day(d.gun.toEpochDay())) + "  ${Fmt.time(d.bas)} – ${Fmt.time(d.bit)}")
            v.setTextViewText(R.id.wo_ders, veri.kisa(d.ders))
            val hedef = if (suruyor) d.bitir else d.basla
            val kalan = hedef.ms() - System.currentTimeMillis()
            if (kalan in 1..86_400_000L) {
                v.setViewVisibility(R.id.wo_say, View.VISIBLE)
                v.setChronometerCountDown(R.id.wo_say, true)
                v.setChronometer(R.id.wo_say, SystemClock.elapsedRealtime() + kalan, null, true)
            } else v.setViewVisibility(R.id.wo_say, View.GONE)
            val sonra = OkulHesap.siradaki(veri, d.bitir)
            v.setTextViewText(R.id.wo_alt, sonra?.let { "Sonra ${Fmt.day(it.gun.toEpochDay())} ${Fmt.time(it.bas)} ${veri.kisa(it.ders)}" } ?: "Dönemin son dersi")
        } else {
            v.setTextViewText(R.id.wo_when, if (sinavlar.isEmpty()) "Dönem bitti" else "Dersler bitti")
            v.setTextViewText(R.id.wo_ders, if (sinavlar.isEmpty()) "Sınav kalmadı" else if (sinavlar.first().but) "Bütünlemeler" else "Finaller")
            v.setViewVisibility(R.id.wo_say, View.GONE)
            v.setTextViewText(R.id.wo_alt, "${sinavlar.count { !it.but }} final, ${sinavlar.count { it.but }} bütünleme")
        }
        val r = listOf(R.id.wo_r1, R.id.wo_r2, R.id.wo_r3, R.id.wo_r4, R.id.wo_r5, R.id.wo_r6)
        val t = listOf(R.id.wo_t1, R.id.wo_t2, R.id.wo_t3, R.id.wo_t4, R.id.wo_t5, R.id.wo_t6)
        val a = listOf(R.id.wo_n1, R.id.wo_n2, R.id.wo_n3, R.id.wo_n4, R.id.wo_n5, R.id.wo_n6)
        val g = listOf(R.id.wo_g1, R.id.wo_g2, R.id.wo_g3, R.id.wo_g4, R.id.wo_g5, R.id.wo_g6)
        r.forEachIndexed { i, id ->
            val s = sinavlar.getOrNull(i)
            v.setViewVisibility(id, if (s == null) View.GONE else View.VISIBLE)
            if (s != null) {
                val k = OkulHesap.gunKaldi(s.at, n)
                v.setTextViewText(t[i], "${s.at.dayOfMonth} ${Fmt.month(s.at.monthValue).take(3)} ${Fmt.dow(s.at.toLocalDate(), true)}")
                v.setTextViewText(a[i], veri.kisa(s.ders) + if (s.but) " (büt)" else "")
                v.setTextViewText(g[i], if (k == 0L) "bugün" else "$k gün")
            }
        }
        v.setOnClickPendingIntent(R.id.wo_root, openApp(ctx, 8104, "okul"))
        ids.forEach { mgr.updateAppWidget(it, v) }
    }
}
