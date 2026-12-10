package com.aistudio.govinto.vendor.ui.theme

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
    base = Color(0xFFF7F9FE),
    layers = listOf(
        Layer(bottom = false,
              d = "M424,0 C428,34 438,64 468,90 C500,114 548,126 598,128 C618,128 634,127 644,126 L644,0 Z",
              brush = Brush.linearGradient(colorStops = arrayOf(0f to Color(0xFFEEF4FE), 0.5f to Color(0xFFE6F0FE), 1f to Color(0xFFDCE9FD)), start = Offset(424f, 0f), end = Offset(644f, 126f))),
        Layer(bottom = true,
              d = "M170,800 C230,792 270,790 300,778 C330,764 362,752 402,744 C442,732 486,718 526,711 C570,704 610,708 644,719 L644,974 L170,974 Z",
              brush = Brush.linearGradient(colorStops = arrayOf(0f to Color(0xFFEEF4FE), 0.45f to Color(0xFFE1ECFD), 1f to Color(0xFFD1E3FD)), start = Offset(170f, 0f), end = Offset(644f, 0f))),
        Layer(bottom = true,
              d = "M32,764 L32,737 Q32,729 40,729 L57,729 Q65,729 65,737 L65,790 L32,790 Z",
              brush = SolidColor(Color(0xFFE3EDFE))),
        Layer(bottom = true,
              d = "M145,771 L145,757 Q145,749 153,749 L164,749 Q172,749 172,757 L172,790 L145,790 Z",
              brush = SolidColor(Color(0xFFE3EDFE))),
        Layer(bottom = true,
              d = "M180,779 L180,769 Q180,761 188,761 L199,761 Q207,761 207,769 L207,790 L180,790 Z",
              brush = SolidColor(Color(0xFFE3EDFE))),
        Layer(bottom = true,
              d = "M60,800 C80,770 120,762 160,780 C190,792 215,792 215,800 Z",
              brush = SolidColor(Color(0xFFE3EDFE))),
        Layer(bottom = true,
              d = "M12,790 C12,776 24,768 34,772 C44,774 48,784 48,790 Z",
              brush = SolidColor(Color(0xFFE3ECFE))),
        Layer(bottom = true,
              d = "M212,784 C214,774 232,768 242,776 C248,780 246,784 244,786 Z",
              brush = SolidColor(Color(0xFFE3ECFE))),
        Layer(bottom = true,
              d = "M0,790 C30,776 72,772 112,779 C160,787 205,800 262,806 L262,974 L0,974 Z",
              brush = Brush.linearGradient(colorStops = arrayOf(0f to Color(0xFFC9DEFC), 0.6f to Color(0xFFDCE8FD), 1f to Color(0x00E6EEFD)), start = Offset(0f, 0f), end = Offset(262f, 0f))),
        Layer(bottom = true,
              d = "M400,796 C396,782 408,772 421,775 C424,764 442,760 450,770 C462,768 474,778 470,796 Z",
              brush = Brush.linearGradient(colorStops = arrayOf(0f to Color(0xFFB4D3FD), 1f to Color(0xFF9CC6FC)), start = Offset(400f, 760f), end = Offset(470f, 796f))),
        Layer(bottom = true,
              d = "M497,721 L592,721 L592,729 L497,729 Z",
              brush = SolidColor(Color(0xFF5E9FF6))),
        Layer(bottom = true,
              d = "M492,752 L600,752 L600,800 L492,800 Z",
              brush = SolidColor(Color(0xFFBCD7FD))),
        Layer(bottom = true,
              d = "M492,752 L497,752 L497,800 L492,800 Z",
              brush = SolidColor(Color(0xFF6AA6F8))),
        Layer(bottom = true,
              d = "M595,752 L600,752 L600,800 L595,800 Z",
              brush = SolidColor(Color(0xFF6AA6F8))),
        Layer(bottom = true,
              d = "M502,764 L538,764 L538,800 L502,800 Z",
              brush = SolidColor(Color(0xFF5E9FF6))),
        Layer(bottom = true,
              d = "M550,764 L588,764 L588,800 L550,800 Z",
              brush = SolidColor(Color(0xFF5E9FF6))),
        Layer(bottom = true,
              d = "M484.0,729 L499.2,729 L499.2,750 Q491.6,761 484.0,750 Z",
              brush = SolidColor(Color(0xFF6AA6F8))),
        Layer(bottom = true,
              d = "M499.2,729 L514.5,729 L514.5,750 Q506.9,761 499.2,750 Z",
              brush = SolidColor(Color(0xFF9CC4FC))),
        Layer(bottom = true,
              d = "M514.5,729 L529.8,729 L529.8,750 Q522.1,761 514.5,750 Z",
              brush = SolidColor(Color(0xFF6AA6F8))),
        Layer(bottom = true,
              d = "M529.8,729 L545.0,729 L545.0,750 Q537.4,761 529.8,750 Z",
              brush = SolidColor(Color(0xFF9CC4FC))),
        Layer(bottom = true,
              d = "M545.0,729 L560.2,729 L560.2,750 Q552.6,761 545.0,750 Z",
              brush = SolidColor(Color(0xFF6AA6F8))),
        Layer(bottom = true,
              d = "M560.2,729 L575.5,729 L575.5,750 Q567.9,761 560.2,750 Z",
              brush = SolidColor(Color(0xFF9CC4FC))),
        Layer(bottom = true,
              d = "M575.5,729 L590.8,729 L590.8,750 Q583.1,761 575.5,750 Z",
              brush = SolidColor(Color(0xFF6AA6F8))),
        Layer(bottom = true,
              d = "M590.8,729 L606.0,729 L606.0,750 Q598.4,761 590.8,750 Z",
              brush = SolidColor(Color(0xFF9CC4FC))),
    )
)
