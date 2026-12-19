package com.example.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser

/**
 * GoVinto ki background theme (sirf background, koi UI nahi).
 *
 *  - Orders : upar-right halka blob + bada neela wave  + neeche halki pahadiyan
 *  - Home   : upar-right halka bubble + neeche pahadi, skyline, jhaadi aur dukaan
 *
 * Shapes 644x974 ke reference design par bani hain aur screen width ke hisaab se scale hoti hain.
 * Upar wali shapes screen ke top se, neeche wali bottom se chipki rehti hain,
 * isliye kisi bhi lambai ke phone par theek dikhti hain.
 *
 * Use:
 *   GoVintoBackground(GoVintoBg.Orders) { /* tumhari screen ka content */ }
 */
enum class GoVintoBg { Orders, Home }

@Composable
fun GoVintoBackground(
    variant: GoVintoBg = GoVintoBg.Home,
    modifier: Modifier = Modifier.fillMaxSize(),
    content: @Composable BoxScope.() -> Unit = {}
) {
    val spec = remember(variant) { if (variant == GoVintoBg.Orders) ordersSpec() else homeSpec() }
    Box(
        modifier = modifier.drawBehind {
            drawRect(spec.base)
            val s = size.width / REF_W
            withTransform({ scale(s, s, Offset.Zero) }) {
                spec.layers.filter { !it.bottom }.forEach { drawPath(it.path, it.brush) }
            }
            withTransform({
                translate(0f, size.height - REF_H * s)
                scale(s, s, Offset.Zero)
            }) {
                spec.layers.filter { it.bottom }.forEach { drawPath(it.path, it.brush) }
            }
        },
        content = content
    )
}

private const val REF_W = 644f
private const val REF_H = 974f

private class Spec(val base: Color, val layers: List<LayerPath>)
private class LayerPath(val bottom: Boolean, val path: Path, val brush: Brush)
private class Layer(val bottom: Boolean, val d: String, val brush: Brush)

private fun build(base: Color, layers: List<Layer>) = Spec(
    base,
    layers.map { LayerPath(it.bottom, PathParser().parsePathString(it.d).toPath(), it.brush) }
)

private fun ordersSpec() = build(
    base = Color(0xFFF5F8FE),
    layers = listOf(
        Layer(bottom = false,
              d = "M0,0 L644,0 L644,240 L0,240 Z",
              brush = Brush.linearGradient(colorStops = arrayOf(0f to Color(0xFFFFFFFF), 0.42f to Color(0xFFEEF4FE), 1f to Color(0x00F5F8FE)), start = Offset(0f, 0f), end = Offset(0f, 240f))),
        Layer(bottom = false,
              d = "M380,0 C392,36 420,66 460,76 C510,88 570,88 610,78 C628,74 638,70 644,66 L644,0 Z",
              brush = Brush.radialGradient(colorStops = arrayOf(0f to Color(0xFFCFE1FC), 0.65f to Color(0xFFE0ECFD), 1f to Color(0xFFEDF3FE)), center = Offset(540f, 40f), radius = 200f)),
        Layer(bottom = false,
              d = "M200,280 C290,252 385,212 470,186 C530,168 590,158 644,152 L644,266 C580,270 520,266 460,268 C380,270 280,284 200,280 Z",
              brush = Brush.linearGradient(colorStops = arrayOf(0f to Color(0xB2D8E8FE), 0.3f to Color(0xFFCBE1FD), 0.65f to Color(0xFFB4D2FC), 1f to Color(0xFF8DBBFB)), start = Offset(215f, 0f), end = Offset(644f, 0f))),
        Layer(bottom = false,
              d = "M280,262 C370,230 470,190 540,172 C590,160 620,156 644,154 L644,250 C610,252 570,246 520,246 C450,248 360,262 280,262 Z",
              brush = Brush.linearGradient(colorStops = arrayOf(0f to Color(0x007CB6FB), 0.5f to Color(0x8C8DBFFB), 1f to Color(0xFF6EAEFC)), start = Offset(330f, 0f), end = Offset(644f, 0f))),
        Layer(bottom = true,
              d = "M0,700 L644,700 L644,974 L0,974 Z",
              brush = Brush.linearGradient(colorStops = arrayOf(0f to Color(0x00EEF4FE), 1f to Color(0xFFEDF3FE)), start = Offset(0f, 700f), end = Offset(0f, 974f))),
        Layer(bottom = true,
              d = "M0,774 C15,758 38,746 70,746 C120,748 160,772 210,786 C250,798 300,804 380,806 L380,974 L0,974 Z",
              brush = Brush.linearGradient(colorStops = arrayOf(0f to Color(0xFFD8E7FD), 0.7f to Color(0xFFE0EBFD), 1f to Color(0x00E8F0FD)), start = Offset(0f, 0f), end = Offset(380f, 0f))),
        Layer(bottom = true,
              d = "M380,806 C450,800 530,776 580,761 C610,754 628,751 644,750 L644,974 L380,974 Z",
              brush = Brush.linearGradient(colorStops = arrayOf(0f to Color(0x00EAF1FD), 0.35f to Color(0xFFE1EBFD), 1f to Color(0xFFCEE2FD)), start = Offset(380f, 0f), end = Offset(644f, 0f))),
    )
)

private fun homeSpec() = build(
    // Saaf professional background: halka neela-safed base, upar-dayein
    // bahut halka gol blob aur neeche halki leher. Koi dukaan/skyline
    // wali shapes nahi — wo screen par artifact jaisi lagti thi aur
    // cards ke peeche se jhaankti thi.
    base = Color(0xFFF7F9FE),
    layers = listOf(
        Layer(bottom = false,
              d = "M424,0 C428,34 438,64 468,90 C500,114 548,126 598,128 C618,128 634,127 644,126 L644,0 Z",
              brush = Brush.linearGradient(colorStops = arrayOf(0f to Color(0xFFEEF4FE), 0.5f to Color(0xFFE6F0FE), 1f to Color(0xFFDCE9FD)), start = Offset(424f, 0f), end = Offset(644f, 126f))),
        Layer(bottom = true,
              d = "M0,860 C140,820 300,800 460,820 C540,830 600,845 644,855 L644,974 L0,974 Z",
              brush = Brush.linearGradient(colorStops = arrayOf(0f to Color(0x00E6EEFD), 1f to Color(0xFFE3EDFE)), start = Offset(0f, 800f), end = Offset(0f, 974f))),
    )
)
