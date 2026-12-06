package app.gynix.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Bảng màu lấy NGUYÊN từ CSS của website (chat.php / index.php):
 * :root (đen + đỏ), [data-theme=light], [data-theme=hacker].
 */
class Pal(
    val dark: Boolean,
    val bg: Color, val sf: Color, val sf2: Color, val sf3: Color,
    val br: Color, val br2: Color, val br3: Color,
    val tx: Color, val tx2: Color, val tx3: Color,
    val userBg: Color, val botBg: Color, val sb: Color, val top: Color,
    val acc: Color, val acc2: Color, val acc3: Color, val vi: Color
)

val DarkPal = Pal(
    true,
    bg = Color(0xFF050304), sf = Color(0xFF0D0607), sf2 = Color(0xFF160A0B), sf3 = Color(0xFF201010),
    br = Color(0xFF2C1113), br2 = Color(0xFF3D161A), br3 = Color(0xFF571E22),
    tx = Color(0xFFFBEEEE), tx2 = Color(0xFFD9B7B8), tx3 = Color(0xFF8A6264),
    userBg = Color(0xFF3D1116), botBg = Color(0xFF0D0607), sb = Color(0xFF040203), top = Color(0xFF070404),
    acc = Color(0xFFFF2D3D), acc2 = Color(0xFFE3182A), acc3 = Color(0xFF8F0D17), vi = Color(0xFFB3121F)
)
val LightPal = Pal(
    false,
    bg = Color(0xFFF4F5F7), sf = Color(0xFFFFFFFF), sf2 = Color(0xFFF0F2F6), sf3 = Color(0xFFE5E8EF),
    br = Color(0xFFDDE2EB), br2 = Color(0xFFC8D0DC), br3 = Color(0xFFAEB9C9),
    tx = Color(0xFF0F1923), tx2 = Color(0xFF3D4F63), tx3 = Color(0xFF8495AA),
    userBg = Color(0xFFDBEAFE), botBg = Color(0xFFFFFFFF), sb = Color(0xFFEEF0F5), top = Color(0xFFFFFFFF),
    acc = Color(0xFFFF2D3D), acc2 = Color(0xFFE3182A), acc3 = Color(0xFF8F0D17), vi = Color(0xFFB3121F)
)
val HackerPal = Pal(
    true,
    bg = Color(0xFF000000), sf = Color(0xFF030803), sf2 = Color(0xFF060E06), sf3 = Color(0xFF0B1A0B),
    br = Color(0xFF0D2B0D), br2 = Color(0xFF154515), br3 = Color(0xFF1E631E),
    tx = Color(0xFF00E535), tx2 = Color(0xFF00B82A), tx3 = Color(0xFF006018),
    userBg = Color(0xFF041504), botBg = Color(0xFF030803), sb = Color(0xFF010301), top = Color(0xFF000000),
    acc = Color(0xFF00E535), acc2 = Color(0xFF00C42F), acc3 = Color(0xFF8F0D17), vi = Color(0xFFB3121F)
)

object ThemeState {
    /** "dark" | "light" | "hacker" — đổi giá trị là toàn bộ UI tự vẽ lại. */
    var key by mutableStateOf("dark")
    val pal: Pal get() = when (key) { "light" -> LightPal; "hacker" -> HackerPal; else -> DarkPal }
}

// ── Tên màu cũ giữ nguyên để các màn hình khác (Admin, Profile...) tự ăn theo giao diện web ──
val Bg: Color get() = ThemeState.pal.bg
val Panel: Color get() = ThemeState.pal.sf
val PanelHi: Color get() = ThemeState.pal.sf2
val Sf3: Color get() = ThemeState.pal.sf3
val Br: Color get() = ThemeState.pal.br
val Br2: Color get() = ThemeState.pal.br2
val Br3: Color get() = ThemeState.pal.br3
val SideBg: Color get() = ThemeState.pal.sb
val TopBg: Color get() = ThemeState.pal.top
val Accent: Color get() = ThemeState.pal.acc
val Accent2: Color get() = ThemeState.pal.acc2
val Accent3: Color get() = ThemeState.pal.acc3
val Vi: Color get() = ThemeState.pal.vi
val Muted: Color get() = ThemeState.pal.tx3
val Tx2: Color get() = ThemeState.pal.tx2
val TextMain: Color get() = ThemeState.pal.tx
val UserBg: Color get() = ThemeState.pal.userBg
val BotBg: Color get() = ThemeState.pal.botBg
val Danger = Color(0xFFFF5C5C)
val Good = Color(0xFF10B981)
val Warn = Color(0xFFF59E0B)
val OnAccent: Color get() = if (ThemeState.key == "hacker") Color.Black else Color.White

/** --grad của web: 135deg, acc → acc2 55% → acc3. */
val Grad: Brush get() = Brush.linearGradient(listOf(Accent, Accent2, Accent3))
/** Avatar / logo: linear-gradient(135deg, acc, vi). */
val BrandGrad: Brush get() = Brush.linearGradient(listOf(Accent, Vi))

// Kính mờ (glass) của web: rgba(255,255,255,.035) + viền rgba(255,255,255,.08)
val Glass: Color get() = if (ThemeState.pal.dark) Color(0x09FFFFFF) else Color(0x0A000000)
val GlassBr: Color get() = if (ThemeState.pal.dark) Color(0x14FFFFFF) else Br
val ComposerBr: Color get() = if (ThemeState.pal.dark) Color(0x24FFFFFF) else Br2
val PillBr: Color get() = if (ThemeState.pal.dark) Color(0x29FFFFFF) else Br2

// ───────────────────────── Icon SVG (cùng path với web) ─────────────────────────
class IcoDef(val paths: List<String>, val fill: Boolean = false)

private fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"
private fun rect(x: Float, y: Float, w: Float, h: Float, r: Float): String {
    val iw = w - 2 * r; val ih = h - 2 * r
    return "M${x + r} ${y}h${iw}a$r $r 0 0 1 $r ${r}v${ih}a$r $r 0 0 1 ${-r} ${r}h${-iw}a$r $r 0 0 1 ${-r} ${-r}v${-ih}a$r $r 0 0 1 $r ${-r}z"
}

object GI {
    val Menu = IcoDef(listOf("M3 6h18", "M3 12h18", "M3 18h18"))
    val Plus = IcoDef(listOf("M12 5v14", "M5 12h14"))
    val Close = IcoDef(listOf("M18 6L6 18", "M6 6l12 12"))
    val Search = IcoDef(listOf(circle(11f, 11f, 8f), "M21 21l-4.35-4.35"))
    val Bell = IcoDef(listOf("M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9", "M13.73 21a2 2 0 0 1-3.46 0"))
    val Bolt = IcoDef(listOf("M13 2L3 14h9l-1 8 10-12h-9l1-8z"))
    val Star = IcoDef(listOf("M12 2l3.09 6.26L22 9.27l-5 4.87 1.18 6.88L12 17.77l-6.18 3.25L7 14.14 2 9.27l6.91-1.01L12 2z"))
    val Gear = IcoDef(listOf(circle(12f, 12f, 3f), "M19.07 4.93l-1.41-1.41M4.93 4.93l1.41 1.41M12 2v2m0 16v2m10-10h-2M4 12H2"))
    val User = IcoDef(listOf(circle(12f, 8f, 4f), "M4 20c0-4 3.6-7 8-7s8 3 8 7"))
    val Shield = IcoDef(listOf("M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"))
    val Image = IcoDef(listOf(rect(3f, 3f, 18f, 18f, 2f), circle(8.5f, 8.5f, 1.5f), "M21 15l-5-5L5 21"))
    val Clip = IcoDef(listOf("M21.44 11.05l-9.19 9.19a6 6 0 0 1-8.49-8.49l9.19-9.19a4 4 0 0 1 5.66 5.66l-9.2 9.19a2 2 0 0 1-2.83-2.83l8.49-8.48"))
    val Globe = IcoDef(listOf(circle(12f, 12f, 10f), "M2 12h20", "M12 2a15.3 15.3 0 0 1 4 10 15.3 15.3 0 0 1-4 10 15.3 15.3 0 0 1-4-10 15.3 15.3 0 0 1 4-10z"))
    val Send = IcoDef(listOf("M12 19V5", "M5 12l7-7 7 7"))
    val Stop = IcoDef(listOf(rect(5f, 5f, 14f, 14f, 2.5f)), fill = true)
    val Copy = IcoDef(listOf(rect(9f, 9f, 13f, 13f, 2f), "M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"))
    val Edit = IcoDef(listOf("M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7", "M18.5 2.5a2.121 2.121 0 0 1 3 3L12 15l-4 1 1-4 9.5-9.5z"))
    val Refresh = IcoDef(listOf("M23 4v6h-6", "M20.49 15a9 9 0 1 1-2.12-9.36L23 10"))
    val Trash = IcoDef(listOf("M3 6h18", "M19 6l-1 14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2L5 6", "M10 11v6M14 11v6", "M9 6V4a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2"))
    val Check = IcoDef(listOf("M20 6L9 17l-5-5"))
    val ChevDown = IcoDef(listOf("M6 9l6 6 6-6"))
    val ChevRight = IcoDef(listOf("M9 18l6-6-6-6"))
    val ChevLeft = IcoDef(listOf("M15 18l-6-6 6-6"))
    val Logout = IcoDef(listOf("M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4", "M16 17l5-5-5-5", "M21 12H9"))
    val Chat = IcoDef(listOf("M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"))
    val Monitor = IcoDef(listOf(rect(2f, 3f, 20f, 14f, 2f), "M8 21h8", "M12 17v4"))
    val Folder = IcoDef(listOf("M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z"))
    val Dots = IcoDef(listOf(circle(5f, 12f, 2f), circle(12f, 12f, 2f), circle(19f, 12f, 2f)), fill = true)
    val Bulb = IcoDef(listOf("M9.663 17h4.673M12 3v1m6.364 1.636l-.707.707M21 12h-1M4 12H3m3.343-5.657l-.707-.707m2.828 9.9a5 5 0 1 1 7.072 0l-.548.547A3.374 3.374 0 0 0 14 18.469V19a2 2 0 1 1-4 0v-.531c0-.895-.356-1.754-.988-2.386l-.548-.547z"))
    val Pin = IcoDef(listOf("M12 17v5", "M9 10.76a2 2 0 0 1-1.11 1.79l-1.78.9A2 2 0 0 0 5 15.24V16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-.76a2 2 0 0 0-1.11-1.79l-1.78-.9A2 2 0 0 1 15 10.76V7a1 1 0 0 1 1-1 2 2 0 0 0 0-4H8a2 2 0 0 0 0 4 1 1 0 0 1 1 1z"))
    val Download = IcoDef(listOf("M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4", "M7 10l5 5 5-5", "M12 15V3"))
    val Mail = IcoDef(listOf(rect(2f, 4f, 20f, 16f, 2f), "M22 7l-10 7L2 7"))
    val Share = IcoDef(listOf(circle(18f, 5f, 3f), circle(6f, 12f, 3f), circle(18f, 19f, 3f), "M8.59 13.51l6.83 3.98", "M15.41 6.51l-6.82 3.98"))
    val Eye = IcoDef(listOf("M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z", circle(12f, 12f, 3f)))
    val EyeOff = IcoDef(listOf("M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24", "M1 1l22 22"))
    val Lock = IcoDef(listOf(rect(3f, 11f, 18f, 11f, 2f), "M7 11V7a5 5 0 0 1 10 0v4"))
}

/** Vẽ icon SVG viền 24x24 (stroke-linecap/linejoin round) với màu và cỡ tùy ý. */
@Composable
fun Ico(icon: IcoDef, size: Dp = 16.dp, tint: Color = TextMain, stroke: Float = 2f, modifier: Modifier = Modifier) {
    val paths = remember(icon) { icon.paths.map { PathParser().parsePathString(it).toPath() } }
    Canvas(modifier.size(size)) {
        val s = this.size.width / 24f
        scale(s, s, pivot = Offset.Zero) {
            paths.forEach { p ->
                if (icon.fill) drawPath(p, tint)
                else drawPath(p, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
