package com.rota.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.LocalDateTime

/** Ağdan tazeleyip yeniden çizer; ağ yoksa eldekiyle kalır. */
private fun AppWidgetProvider.tazele(ctx: Context, mgr: AppWidgetManager, ids: IntArray, ag: () -> Unit, kur: () -> RemoteViews) {
    mgr.updateAppWidget(ids, kur()); val p = goAsync()
    Thread { try { ag(); mgr.updateAppWidget(ids, kur()) } catch (_: Exception) { } finally { runCatching { p?.finish() } } }.start()
}

/** Sıradaki öğün: saatine göre kahvaltı, öğle ya da akşam; altında sonraki. */
class YemekWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) { Store.init(ctx); Okul.init(ctx); tazele(ctx, mgr, ids, { Okul.yenile(ctx) }) { kur(ctx) } }
    companion object {
        private val AD = listOf("Kahvaltı", "Öğle yemeği", "Akşam yemeği")
        private fun gun(g: LocalDate, b: LocalDate) = when (g) { b -> "Bugün"; b.plusDays(1) -> "Yarın"; else -> Fmt.day(g.toEpochDay()) }
        fun kur(ctx: Context, n: LocalDateTime = LocalDateTime.now(), veri: OkulVeri = Okul.veri) = RemoteViews(ctx.packageName, R.layout.widget_yemek).apply {
            val o = OkulHesap.siradakiOgun(veri, n)
            if (o == null) { setTextViewText(R.id.yk_ust, "Yemekhane"); setTextViewText(R.id.yk_ad, "Menü bekleniyor"); setTextViewText(R.id.yk_liste, "${Fmt.month(n.monthValue)} listesini Claude'a at, buraya kendiliğinden gelir."); setTextViewText(R.id.yk_sonra, "") }
            else { val (g, i) = o; val l = OkulHesap.yemek(veri, g, i); val b = n.toLocalDate()
                setTextViewText(R.id.yk_ust, "${gun(g, b)} ${listOf("08.00", "12.00", "18.00")[i]}"); setTextViewText(R.id.yk_ad, AD[i] + if (i == 1) ", kampüs" else ", yurt")
                setTextViewText(R.id.yk_liste, l.filter { !it.startsWith("/") }.joinToString(", ") + l.filter { it.startsWith("/") }.let { s -> if (s.isEmpty()) "" else ", ya da " + s.joinToString(", ") { it.drop(1) } })
                setTextViewText(R.id.yk_sonra, OkulHesap.siradakiOgun(veri, OkulHesap.ogunBiter(g, i))?.let { (g2, i2) -> "Sonra ${AD[i2].lowercase(TR)}: ${OkulHesap.ana(OkulHesap.yemek(veri, g2, i2))}" } ?: "Listenin son öğünü") }
            setOnClickPendingIntent(R.id.yk, openApp(ctx, 8111, "yemek"))
        }
    }
}

/** Şimdiki hava, dışarı çıkarken ne gerektiği ve sonraki dört gün. */
class HavaWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) { Hava.init(ctx); tazele(ctx, mgr, ids, { Hava.yenile(ctx, 45 * 60_000L) }) { kur(ctx) } }
    companion object {
        fun simge(k: Int) = when (k) { 0, 1 -> R.drawable.hv_acik; 2 -> R.drawable.hv_parcali; 45, 48 -> R.drawable.hv_sis; in 51..67, in 80..82 -> R.drawable.hv_yagmur; in 71..77, 85, 86 -> R.drawable.hv_kar; in 95..99 -> R.drawable.hv_firtina; else -> R.drawable.hv_bulut }
        fun kur(ctx: Context, h: HavaVeri? = Hava.veri, bugun: LocalDate = LocalDate.now()) = RemoteViews(ctx.packageName, R.layout.widget_hava).apply {
            val g = h?.gun(bugun)
            if (h != null) { setTextViewText(R.id.hv_s, "${h.simdi}°"); setImageViewResource(R.id.hv_i, simge(h.kod)) }
            setTextViewText(R.id.hv_alt, if (h == null) "İnternet bekleniyor" else Hava.ad(h.kod) + (g?.let { ", ${it.enCok}° / ${it.enAz}°" } ?: ""))
            setTextViewText(R.id.hv_ne, when { h == null -> ""; h.kod in 71..77 || h.kod in 85..86 -> "Kalın giyin"; (g?.yagis ?: 0) >= 40 -> "Şemsiye al, %${g!!.yagis}"; (g?.enAz ?: 10) <= 0 -> "Buz olabilir"; else -> "Yağış %${g?.yagis ?: 0}" })
            val s = h?.gunler.orEmpty().filter { it.gun > bugun }
            listOf(listOf(R.id.hv_g0, R.id.hv_a0, R.id.hv_i0, R.id.hv_d0, R.id.hv_y0), listOf(R.id.hv_g1, R.id.hv_a1, R.id.hv_i1, R.id.hv_d1, R.id.hv_y1), listOf(R.id.hv_g2, R.id.hv_a2, R.id.hv_i2, R.id.hv_d2, R.id.hv_y2), listOf(R.id.hv_g3, R.id.hv_a3, R.id.hv_i3, R.id.hv_d3, R.id.hv_y3)).forEachIndexed { i, r ->
                val x = s.getOrNull(i); setViewVisibility(r[0], if (x == null) View.INVISIBLE else View.VISIBLE)
                if (x != null) { setTextViewText(r[1], Fmt.dow(x.gun, true)); setImageViewResource(r[2], simge(x.kod)); setTextViewText(r[3], "${x.enCok}° ${x.enAz}°"); setTextViewText(r[4], "%${x.yagis}") } }
            setOnClickPendingIntent(R.id.hv, openApp(ctx, 8112, "hava"))
        }
    }
}
