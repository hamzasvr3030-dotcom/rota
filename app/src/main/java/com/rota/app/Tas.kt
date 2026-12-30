package com.rota.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Sayfanın koyu paneli: tek önemli bilgi burada durur. */
@Composable
fun Panel(modifier: Modifier = Modifier, ic: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Tz.panel).padding(20.dp, 18.dp), content = ic)

/** Ekranın tek büyük bilgisi ve üstündeki açıklama; [koyu] açıklamanın öne çıkan başıdır. */
@Composable
fun BuyukBilgi(sayi: String, koyu: String, geri: String, modifier: Modifier = Modifier, boy: Int = 52) = Panel(modifier) {
    Text(buildAnnotatedString { withStyle(SpanStyle(Tz.panelYazi, fontWeight = FontWeight.SemiBold)) { append(koyu) }; append(geri) }, color = Tz.panelSoluk, fontSize = 16.sp, lineHeight = 22.sp)
    Text(sayi, Modifier.padding(top = 26.dp), color = Tz.panelYazi, fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = boy.sp, lineHeight = (boy * 1.1f).sp, letterSpacing = (-.035).em, maxLines = 1, softWrap = false)
}

/** Rakamlar eşit genişlikte durur, saniye değişince sayaç oynamaz. */
@Composable
fun SayacYazi(ms: Long, boy: Int = 80) { val sn = (ms + 999) / 1000; val y = "%02d:%02d".format(sn / 60, sn % 60)
    Row(Modifier.clearAndSetSemantics { contentDescription = "${sn / 60} dakika ${sn % 60} saniye kaldı" }) { val b = if (y.length > 5) boy * 5 / 6 else boy
        y.forEach { c -> Box(Modifier.width((b * if (c == ':') .28f else .62f).dp), contentAlignment = Alignment.Center) { Text("$c", color = Tz.panelYazi, fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = (b / androidx.compose.ui.platform.LocalDensity.current.fontScale).sp, lineHeight = (b * 1.05f / androidx.compose.ui.platform.LocalDensity.current.fontScale).sp, maxLines = 1, softWrap = false) } } } }

/** Her kare [adim] dakikadır; geçen dakikalar dolar. */
@Composable
fun DakikaKare(dakika: Int, gecen: Float, modifier: Modifier = Modifier, soluk: Boolean = false) { val adim = if (dakika > 120) 5 else if (dakika > 60) 2 else 1; val n = ((dakika + adim - 1) / adim).coerceAtLeast(1); val sut = if (n <= 5) 5 else if (n <= 45) 9 else 12; val sat = (n + sut - 1) / sut
    Column(modifier) { Canvas(Modifier.fillMaxWidth().aspectRatio(sut * 1f / (sat - .25f).coerceAtLeast(.75f)).semantics { contentDescription = "$dakika dakikanın ${gecen.toInt()} dakikası geçti" }) { val h = size.width / (sut - .25f); val k = h * .75f
        for (i in 0 until n) drawRoundRect(if ((i + 1) * adim <= gecen) (if (soluk) Tz.panelSoluk else Color(0xFFE3E7E8)) else Color(0xFF444C51), Offset(i % sut * h, i / sut * h), Size(k, k), CornerRadius(k * .3f)) }
        Yazi(if (adim == 1) "Her kare bir dakika" else "Her kare $adim dakika", 15, Tz.panelSoluk, modifier = Modifier.padding(top = 16.dp)) } }

/** Satırları tek karoda toplar. */
@Composable
fun Liste(modifier: Modifier = Modifier, ic: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Tz.kart).padding(18.dp, 6.dp), content = ic)

/** Liste satırı. */
@Composable
fun CizgiSatir(ad: String, sag: String, modifier: Modifier = Modifier, alt: String? = null, vurgu: Boolean = false, sonuk: Boolean = false, tikla: (() -> Unit)? = null, ek: @Composable RowScope.() -> Unit = {}) = Column(modifier.then(if (tikla != null) Modifier.clickable(onClick = tikla) else Modifier)) {
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { val c = if (sonuk) Tz.yosun else Tz.krem
        Column(Modifier.weight(1f)) { Yazi(ad, 17, c, vurgu, satir = 2); if (!alt.isNullOrBlank()) Yazi(alt, 14, if (sonuk) Tz.yosun else Tz.soluk, satir = 1) }
        if (sag.isNotBlank()) Yazi(sag, 15, if (vurgu) c else Tz.soluk, vurgu, Modifier.padding(start = 14.dp), satir = 1); ek() } }
