package fr.gabinsimond.waterline.launcher.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import org.jetbrains.skia.Image

/** Les couleurs du site et du jeu, sans leurs matières : la nuit, la toile, l'or, et rien d'autre. */
object Ink {
    val Night = Color(0xFF08130F)
    val Sail = Color(0xFFF6ECD9)
    val Mist = Color(0xFFB9C2B6)
    val Gold = Color(0xFFF2BE5C)
    val Glow = Color(0xFFFFD88A)
    val Bark = Color(0xFF24160A)
    val Green = Color(0xFF8FDC78)
    val Coral = Color(0xFFFF9A6B)
    val Line = Color(0x33F6ECD9)
    val Glass = Color(0xB8101F19)
    val Veil = Color(0x14F6ECD9)
}

private fun resource(path: String): ByteArray =
    Ink::class.java.getResourceAsStream("/$path")!!.use { it.readBytes() }

object Picture {
    val Fleet by lazy { Image.makeFromEncoded(resource("img/flotte.webp")).toComposeImageBitmap() }
    val Icon by lazy { Image.makeFromEncoded(IconBytes).toComposeImageBitmap() }
    val IconBytes by lazy { resource("img/icone.png") }
}

private val Hanken = FontFamily(
    Font("fonts/hanken-grotesk-regular.ttf", FontWeight.Medium),
    Font("fonts/hanken-grotesk-bold.ttf", FontWeight.Bold))

private val Gothic = FontFamily(Font("fonts/grenze-gotisch-bold.ttf", FontWeight.Bold))

fun text(size: Int, color: Color = Ink.Sail, bold: Boolean = false, line: TextUnit = (size * 1.35f).sp) =
    TextStyle(
        color = color, fontSize = size.sp, lineHeight = line, fontFamily = Hanken,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)

fun gothic(size: Int, color: Color = Ink.Sail) =
    TextStyle(color = color, fontSize = size.sp, lineHeight = (size * 1.05f).sp, fontFamily = Gothic, fontWeight = FontWeight.Bold)

/** Un titre. Deux à quatre mots, pas plus. */
@Composable
fun Title(words: String, size: Int, color: Color = Ink.Sail, modifier: Modifier = Modifier) =
    BasicText(words, modifier.semantics { heading() }, style = gothic(size, color))
