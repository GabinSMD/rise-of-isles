package fr.gabinsimond.waterline.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.roundToInt
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas as SkiaCanvas
import org.jetbrains.skia.Data
import org.jetbrains.skia.Font as SkiaFont
import org.jetbrains.skia.FontEdging
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Typeface

/** Les couleurs et les matières du site et du jeu. Rien n'est propre à cette fenêtre. */
object Ink {
    val Night = Color(0xFF0B1A14)
    val Cloth = Color(0xFF1D3F2E)
    val Edge = Color(0xFF1A1008)
    val Sail = Color(0xFFF6ECD9)
    val Gold = Color(0xFFF6D48A)
    val Green = Color(0xFF8FDC78)
    val Amber = Color(0xFFFFB860)
    val Brown = Color(0xFF2A180A)
    val Faded = Color(0xFF5B3B1A)
    val Red = Color(0xFFA42A16)
}

private fun resource(path: String): ByteArray =
    Ink::class.java.getResourceAsStream("/$path")!!.use { it.readBytes() }

val Hanken = FontFamily(
    Font("fonts/hanken-grotesk-regular.ttf", FontWeight.Medium),
    Font("fonts/hanken-grotesk-bold.ttf", FontWeight.Bold))

fun text(size: Int, color: Color = Ink.Sail, bold: Boolean = false, line: TextUnit = (size * 1.35f).sp) =
    TextStyle(
        color = color, fontSize = size.sp, lineHeight = line, fontFamily = Hanken,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)

object Material {
    val LightWood by lazy { load("bois-clair") }
    val DarkWood by lazy { load("bois-fonce") }
    val Rope by lazy { load("corde") }
    val Parchment by lazy { load("parchemin") }
    val Fleet by lazy { Image.makeFromEncoded(resource("img/flotte.webp")).toComposeImageBitmap() }
    val Icon by lazy { load("icone") }
    val IconBytes by lazy { resource("img/icone.png") }

    private fun load(name: String) =
        Image.makeFromEncoded(resource("img/$name.png")).toComposeImageBitmap()
}

/** Taille d'une case de texture, toujours un nombre entier de pixels d'écran pour rester nette. */
private fun Density.texel(): Int = 2.5.dp.toPx().roundToInt().coerceAtLeast(1)

private fun ImageBitmap.enlarged(factor: Int): ImageBitmap {
    val out = ImageBitmap(width * factor, height * factor)
    androidx.compose.ui.graphics.Canvas(out).drawImageRect(
        this, dstSize = IntSize(out.width, out.height),
        paint = androidx.compose.ui.graphics.Paint().apply { filterQuality = FilterQuality.None })
    return out
}

/** Répète une matière, case par case, puis pose un liseré sombre si on le demande. */
@Composable
fun Modifier.material(image: ImageBitmap, border: Boolean = false, tint: Color? = null): Modifier {
    val density = LocalDensity.current
    val unit = with(density) { texel() }
    val brush = remember(image, unit) {
        ShaderBrush(ImageShader(image.enlarged(unit), TileMode.Repeated, TileMode.Repeated))
    }
    return drawBehind {
        drawRect(brush)
        tint?.let { drawRect(it) }
        if (border) bevel(unit.toFloat())
    }
}

private fun DrawScope.bevel(unit: Float) {
    drawRect(Color.White.copy(alpha = .22f), Offset(unit, unit), Size(size.width - 2 * unit, unit))
    drawRect(Color.Black.copy(alpha = .35f), Offset(unit, size.height - 2 * unit), Size(size.width - 2 * unit, unit))
    drawRect(Ink.Edge, size = Size(size.width, unit))
    drawRect(Ink.Edge, Offset(0f, size.height - unit), Size(size.width, unit))
    drawRect(Ink.Edge, size = Size(unit, size.height))
    drawRect(Ink.Edge, Offset(size.width - unit, 0f), Size(unit, size.height))
}

/** Quatre clous dorés, un par coin. */
fun Modifier.nails(): Modifier = drawBehind {
    val unit = texel().toFloat()
    for (x in listOf(4 * unit, size.width - 7 * unit)) {
        for (y in listOf(4 * unit, size.height - 7 * unit)) {
            drawRect(Ink.Edge.copy(alpha = .6f), Offset(x, y), Size(3 * unit, 3 * unit))
            drawRect(Color(0xFFC08F3C), Offset(x, y), Size(2 * unit, 2 * unit))
            drawRect(Color(0xFFFFE7A8), Offset(x, y), Size(unit, unit))
        }
    }
}

enum class Engraving(val top: Color, val bottom: Color, val outline: Color) {
    GOLD(Color(0xFFFFF0C4), Color(0xFFD79B45), Color(0xFF05090D)),
    BURNT(Color(0xFF3A2511), Color(0xFF2A180A), Color(0x00000000)),
}

private val Gothic by lazy { Typeface.makeFromData(Data.makeFromBytes(resource("fonts/grenze-gotisch-bold.ttf"))) }

/** Un titre gothique taillé dans des cases, comme sur le site. Deux à quatre mots, pas plus. */
@Composable
fun Title(words: String, height: Int, engraving: Engraving = Engraving.GOLD, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val unit = with(density) { texel() }
    val image = remember(words, height, engraving) { engrave(words, height, engraving) }
    val size = with(density) { Pair((image.width * unit).toDp(), (image.height * unit).toDp()) }
    Canvas(modifier.size(size.first, size.second).semantics { contentDescription = words; heading() }) {
        drawImage(
            image, dstOffset = IntOffset.Zero,
            dstSize = IntSize(image.width * unit, image.height * unit), filterQuality = FilterQuality.None)
    }
}

private fun engrave(words: String, height: Int, engraving: Engraving): ImageBitmap {
    val font = SkiaFont(Gothic, height.toFloat()).apply {
        edging = FontEdging.ALIAS
        isSubpixel = false
    }
    val width = ceil(font.measureTextWidth(words)).toInt() + 6
    val rows = (height * 1.3).roundToInt()
    val mask = Bitmap().apply { allocN32Pixels(width, rows) }
    SkiaCanvas(mask).drawString(words, 2f, height * .9f, font, Paint().apply { color = -1 })
    fun inked(x: Int, y: Int) = x in 0 until width && y in 0 until rows && mask.getColor(x, y) != 0

    val used = (0 until rows).filter { y -> (0 until width).any { x -> inked(x, y) } }
    val first = used.first()
    val last = used.last()
    val out = Bitmap().apply { allocN32Pixels(width, last - first + 4) }
    val canvas = SkiaCanvas(out)
    fun dot(x: Int, y: Int, color: Color) = canvas.drawRect(
        org.jetbrains.skia.Rect.makeXYWH(x.toFloat(), y.toFloat(), 1f, 1f),
        Paint().apply { this.color = color.value.shr(32).toInt() })

    if (engraving.outline.alpha > 0f) {
        for (y in first..last) for (x in 0 until width) if (inked(x, y)) {
            for (dx in -1..1) for (dy in -1..2) dot(x + dx, y - first + 1 + dy, engraving.outline)
        }
    }
    for (y in first..last) for (x in 0 until width) if (inked(x, y)) {
        val t = (y - first) / (last - first).coerceAtLeast(1).toFloat()
        dot(x, y - first + 1, androidx.compose.ui.graphics.lerp(engraving.top, engraving.bottom, t))
    }
    return Image.makeFromBitmap(out).toComposeImageBitmap()
}
