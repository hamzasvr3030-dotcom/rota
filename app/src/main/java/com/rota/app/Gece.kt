package com.rota.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

/** Ekranın tek büyük bilgisi ve altındaki açıklama; [koyu] açıklamanın öne çıkan başıdır. */
@Composable
fun BuyukBilgi(sayi: String, koyu: String, geri: String, modifier: Modifier = Modifier, boy: Int = 96) = Column(modifier) {
    Text(sayi, color = Tz.krem, fontFamily = Inter, fontWeight = FontWeight.Light, fontSize = boy.sp, lineHeight = (boy * 1.02f).sp, letterSpacing = (-.045).em, maxLines = 1, softWrap = false)
    Text(buildAnnotatedString { withStyle(SpanStyle(Tz.krem, fontWeight = FontWeight.SemiBold)) { append(koyu) }; append(geri) }, color = Tz.soluk, fontSize = 18.sp, lineHeight = 25.sp, modifier = Modifier.padding(top = 6.dp))
}

/** Rakamlar eşit genişlikte durur, saniye değişince sayaç oynamaz. */
@Composable
fun SayacYazi(ms: Long, boy: Int = 118) { val sn = (ms + 999) / 1000; val y = "%02d:%02d".format(sn / 60, sn % 60)
    Row(Modifier.clearAndSetSemantics { contentDescription = "${sn / 60} dakika ${sn % 60} saniye kaldı" }) { val b = if (y.length > 5) boy * 5 / 6 else boy
        y.forEach { c -> Box(Modifier.width((b * if (c == ':') .26f else .55f).dp), contentAlignment = Alignment.Center) { Text("$c", color = Tz.krem, fontFamily = Inter, fontWeight = FontWeight.Light, fontSize = (b / androidx.compose.ui.platform.LocalDensity.current.fontScale).sp, lineHeight = (b * 1.05f / androidx.compose.ui.platform.LocalDensity.current.fontScale).sp, maxLines = 1, softWrap = false) } } } }

/** Her çizgi bir dakika; beşte bir uzundur. Geçen dakikalar renklenir. */
@Composable
fun DakikaCizgisi(dakika: Int, gecen: Float, modifier: Modifier = Modifier, renk: Color = Tz.turuncu) = Canvas(modifier.fillMaxWidth().height(44.dp).semantics { contentDescription = "$dakika dakikanın ${gecen.toInt()} dakikası geçti" }) {
    val adim = if (dakika > 100) 5 else if (dakika > 60) 2 else 1; val n = (dakika / adim).coerceAtLeast(1); val w = 2.4.dp.toPx(); val ara = (size.width - w) / (n - 1).coerceAtLeast(1)
    for (i in 0 until n) { val uzun = i % 5 == 0; val h = size.height * if (uzun) 1f else .55f; drawRoundRect(if (i * adim < gecen) renk else Color(0xFF3A3F43), Offset(i * ara, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2)) } }

/** Üstünde ince çizgi olan liste satırı. */
@Composable
fun CizgiSatir(ad: String, sag: String, modifier: Modifier = Modifier, alt: String? = null, vurgu: Boolean = false, sonuk: Boolean = false, tikla: (() -> Unit)? = null, ek: @Composable RowScope.() -> Unit = {}) = Column(modifier.then(if (tikla != null) Modifier.clickable(onClick = tikla) else Modifier)) {
    HorizontalDivider(color = Tz.cizgi)
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { val c = if (vurgu) Tz.turuncuAcik else if (sonuk) Tz.yosun else Tz.krem
        Column(Modifier.weight(1f)) { Yazi(ad, 17, c, vurgu, satir = 2); if (!alt.isNullOrBlank()) Yazi(alt, 14, if (sonuk) Tz.yosun else Tz.soluk, satir = 1) }
        if (sag.isNotBlank()) Yazi(sag, 16, if (vurgu) c else Tz.soluk, modifier = Modifier.padding(start = 14.dp), satir = 1); ek() } }
