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

/** Rakamlar eşit genişlikte durur, saniye değişince sayaç oynamaz. */
@Composable
fun SayacYazi(ms: Long, boy: Int = 80) { val sn = (ms + 999) / 1000; val y = "%02d:%02d".format(sn / 60, sn % 60)
    Row(Modifier.clearAndSetSemantics { contentDescription = "${sn / 60} dakika ${sn % 60} saniye kaldı" }) { val b = if (y.length > 5) boy * 5 / 6 else boy
        y.forEach { c -> Box(Modifier.width((b * if (c == ':') .28f else .62f).dp), contentAlignment = Alignment.Center) { Text("$c", color = Tz.krem, fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = (b / androidx.compose.ui.platform.LocalDensity.current.fontScale).sp, lineHeight = (b * 1.05f / androidx.compose.ui.platform.LocalDensity.current.fontScale).sp, maxLines = 1, softWrap = false) } } } }

/** Satırları tek karoda toplar. */
@Composable
fun Liste(modifier: Modifier = Modifier, ic: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth().cam(RoundedCornerShape(30.dp)).padding(18.dp, 6.dp), content = ic)

/** Liste satırı. */
@Composable
fun CizgiSatir(ad: String, sag: String, modifier: Modifier = Modifier, alt: String? = null, vurgu: Boolean = false, sonuk: Boolean = false, tikla: (() -> Unit)? = null, ek: @Composable RowScope.() -> Unit = {}) = Column(modifier.then(if (tikla != null) Modifier.clickable(onClick = tikla) else Modifier)) {
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { val c = if (sonuk) Tz.yosun else Tz.krem
        Column(Modifier.weight(1f)) { Yazi(ad, 17, c, vurgu, satir = 2); if (!alt.isNullOrBlank()) Yazi(alt, 14, if (sonuk) Tz.yosun else Tz.soluk, satir = 1) }
        if (sag.isNotBlank()) Yazi(sag, 15, if (vurgu) c else Tz.soluk, vurgu, Modifier.padding(start = 14.dp), satir = 1); ek() } }
