package com.rota.app

import android.graphics.*
import kotlin.math.sin

/** Widget'ların resimleri: gün kadranı, halka, su küresi, gün noktaları, yuvarlak simge. */
object WCiz {
    private fun bos(w: Int, h: Int = w) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    private fun firca(renk: Int, kalin: Float = 0f) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = renk; if (kalin > 0) { style = Paint.Style.STROKE; strokeWidth = kalin; strokeCap = Paint.Cap.ROUND } }
    private const val YOL = 0xFF3A3A3D.toInt(); const val MAVI = 0xFFF2F2F3.toInt(); const val TURKUAZ = 0xFF9A9A9F.toInt()
    fun halka(oran: Float, b: Int = 300, kalin: Float = .075f, renk: Int = MAVI, yazi: String? = null): Bitmap = bos(b).also { bm -> val c = Canvas(bm); val w = b * kalin; val r = RectF(w, w, b - w, b - w); c.drawArc(r, 0f, 360f, false, firca(YOL, w)); if (oran > 0) c.drawArc(r, -90f, 360 * oran.coerceIn(.01f, 1f), false, firca(renk, w))
        if (yazi != null) { val p = firca(0xFFF5F5F6.toInt()); p.textAlign = Paint.Align.CENTER; p.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); p.textSize = b * .36f; c.drawText(yazi, b / 2f, b / 2f - (p.ascent() + p.descent()) / 2, p) } }
    fun kadran(l: List<Yay>, dk: Int, b: Int = 420): Bitmap = bos(b).also { bm -> val c = Canvas(bm); val w = b * .105f; val r = RectF(w * .7f, w * .7f + b * .03f, b - w * .7f, b - w * .7f + b * .03f); fun a(d: Int) = -230f + 280f * (d.coerceIn(480, 1380) - 480) / 900f
        c.drawArc(r, -230f, 280f, false, firca(YOL, w)); l.filter { it.bit > 480 && it.bas < 1380 }.forEach { val s = a(it.bas); val e = a(it.bit); val o = if (e - s > 13) 6.5f else (e - s) / 2 - .1f; c.drawArc(r, s + o, e - s - 2 * o, false, firca(if (it.tur == 0) MAVI else if (it.tur == 1) TURKUAZ else 0xFF6A6A6F.toInt(), w)) }
        if (dk in 480..1380) { val t = Math.toRadians(a(dk).toDouble()); val x = r.centerX() + r.width() / 2 * Math.cos(t).toFloat(); val y = r.centerY() + r.width() / 2 * Math.sin(t).toFloat(); c.drawCircle(x, y, w * .72f, firca(0xFF0E0E0F.toInt())); c.drawCircle(x, y, w * .44f, firca(-1)) } }
    fun kure(oran: Float, b: Int = 400): Bitmap = bos(b).also { bm -> val c = Canvas(bm); val o = b / 2f; val r = o - 4; c.drawCircle(o, o, r, firca(0xFF0E0E0F.toInt())); c.save(); c.clipPath(Path().apply { addCircle(o, o, r, Path.Direction.CW) }); val y = b * (1 - oran); val p = Path().apply { moveTo(0f, b.toFloat()); var x = 0f; while (x <= b) { lineTo(x, y + b * .035f * sin(x / b * 2 * Math.PI.toFloat())); x += 6 }; lineTo(b.toFloat(), b.toFloat()); close() }
        c.drawPath(p, firca(-1).apply { shader = LinearGradient(0f, y, 0f, b.toFloat(), intArrayOf(0xFF8A8A8F.toInt(), 0xFF5A5A5F.toInt(), 0xFF2A2A2D.toInt()), floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP) }); c.restore(); c.drawCircle(o, o, r, firca(0x33FFFFFF, 3f)) }
    fun gunler(l: List<Boolean>, renk: Int): Bitmap = bos(60 * l.size, 60).also { bm -> val c = Canvas(bm); l.forEachIndexed { i, x -> c.drawCircle(60f * i + 30, 30f, 24f, firca(if (x) renk else YOL)) } }
    fun simge(ctx: android.content.Context, id: Int): Bitmap = bos(132).also { bm -> val c = Canvas(bm); c.drawCircle(66f, 66f, 66f, firca(YOL)); ctx.getDrawable(id)?.apply { setBounds(34, 34, 98, 98); draw(c) } }
}
