package com.rota.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val Kenar = Brush.verticalGradient(0f to Color.White.copy(alpha = .15f), .4f to Color.White.copy(alpha = .03f), 1f to Color.Transparent)

/** Derinliği olan yuvarlak yüzey: üst kenarı ışık alır, altına yumuşak gölge düşer. */
fun Modifier.cam(sekil: Shape = RoundedCornerShape(28.dp), ust: Color = Tz.kart, alt: Color = Tz.kart2, golge: Dp = 8.dp, secili: Boolean = false) =
    shadow(golge, sekil, clip = false, ambientColor = Color.Black, spotColor = Color.Black).clip(sekil)
        .background(Brush.verticalGradient(if (secili) listOf(Color(0xFF2B4778), Color(0xFF1B2F54)) else listOf(ust, alt))).border(1.dp, Kenar, sekil)

/** Ekran zemini: yukarıdan gelen tek ışık. */
fun Modifier.zemin() = drawBehind {
    drawRect(Tz.zemin); drawRect(Brush.radialGradient(0f to Color(0xFF1A3158), .46f to Color(0xFF0C1424), 1f to Tz.zemin, center = Offset(size.width / 2, size.height * .04f), radius = size.height * .72f))
}
