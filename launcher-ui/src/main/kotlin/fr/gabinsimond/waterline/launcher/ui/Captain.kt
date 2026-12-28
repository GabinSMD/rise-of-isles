package fr.gabinsimond.waterline.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import fr.gabinsimond.waterline.launcher.server.Skin
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas as SkiaCanvas
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.Image
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode

internal data class Vec(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec) = Vec(x + o.x, y + o.y, z + o.z)
    operator fun times(k: Float) = Vec(x * k, y * k, z * k)
    fun aroundX(a: Float) = Vec(x, y * cos(a) - z * sin(a), y * sin(a) + z * cos(a))
    fun aroundY(a: Float) = Vec(x * cos(a) + z * sin(a), y, -x * sin(a) + z * cos(a))
}

/** Un morceau du corps, en points de skin. (u, v) : où il commence sur l'image ; la surcouche est à part. */
internal class Limb(
    val center: Vec, val w: Int, val h: Int, val d: Int, val u: Int, val v: Int, val outerU: Int, val outerV: Int,
    /** Penche autour de son attache, en haut. */
    val swing: Float = 0f, val mirrored: Boolean = false,
)

/** Une face : son coin haut gauche, ses deux bords, et le morceau d'image qu'elle porte. */
internal class Face(val corner: Vec, val right: Vec, val down: Vec, val normal: Vec, val u: Int, val v: Int, val w: Int, val h: Int)

internal fun faces(w: Int, h: Int, d: Int, u: Int, v: Int): List<Face> {
    val (x, y, z) = Triple(w / 2f, h / 2f, d / 2f)
    val east = Vec(1f, 0f, 0f)
    val up = Vec(0f, 1f, 0f)
    val south = Vec(0f, 0f, 1f)
    return listOf(
        Face(Vec(-x, y, z), east, up * -1f, south, u + d, v + d, w, h),
        Face(Vec(x, y, -z), east * -1f, up * -1f, south * -1f, u + 2 * d + w, v + d, w, h),
        Face(Vec(-x, y, -z), south, up * -1f, east * -1f, u, v + d, d, h),
        Face(Vec(x, y, z), south * -1f, up * -1f, east, u + d + w, v + d, d, h),
        Face(Vec(-x, y, -z), east, south, up, u + d, v, w, d),
        Face(Vec(-x, -y, -z), east, south, up * -1f, u + d + w, v, w, d))
}

/** Le personnage, bras à peine balancés. Les skins d'avant 2014 n'ont que la moitié droite : on la retourne. */
internal fun body(slim: Boolean, old: Boolean, sway: Float): List<Limb> {
    val arm = if (slim) 3 else 4
    val side = 4 + arm / 2f
    val left = if (old) Limb(Vec(side, 18f, 0f), arm, 12, 4, 40, 16, -1, -1, -sway, true)
    else Limb(Vec(side, 18f, 0f), arm, 12, 4, 32, 48, 48, 48, -sway)
    val leftLeg = if (old) Limb(Vec(2f, 6f, 0f), 4, 12, 4, 0, 16, -1, -1, 0f, true)
    else Limb(Vec(2f, 6f, 0f), 4, 12, 4, 16, 48, 0, 48)
    val outer = { u: Int, v: Int -> if (old) -1 to -1 else u to v }
    return listOf(
        outer(0, 32).let { (u, v) -> Limb(Vec(-2f, 6f, 0f), 4, 12, 4, 0, 16, u, v) },
        leftLeg,
        outer(40, 32).let { (u, v) -> Limb(Vec(-side, 18f, 0f), arm, 12, 4, 40, 16, u, v, sway) },
        left,
        outer(16, 32).let { (u, v) -> Limb(Vec(0f, 18f, 0f), 8, 12, 4, 16, 16, u, v) },
        Limb(Vec(0f, 28f, 0f), 8, 8, 8, 0, 0, 32, 0))
}

private const val TALL = 33f
private const val BREATH_MILLIS = 66L

/** Le joueur en pied, avec son skin. Il se tourne à la souris. */
@Composable
fun Captain(skin: Skin, modifier: Modifier = Modifier) {
    val image = remember(skin) { runCatching { Image.makeFromEncoded(skin.png) }.getOrNull() }
        ?.takeIf { it.width == 64 && it.height in listOf(32, 64) } ?: return
    var turn by remember { mutableStateOf(-.48f) }
    var breath by remember { mutableStateOf(0f) }
    // Seulement quand on le regarde, et sans se presser : une fenêtre d'attente ne doit pas faire
    // chauffer la machine, encore moins pendant la partie.
    val watched = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(watched) {
        while (watched) {
            delay(BREATH_MILLIS)
            breath = (breath + (2 * PI * BREATH_MILLIS / 5200).toFloat()) % (2 * PI).toFloat()
        }
    }
    Canvas(
        modifier.semantics { contentDescription = "Le personnage de ${skin.name}" }
            .pointerInput(Unit) { detectHorizontalDragGestures { _, move -> turn += move / 160f } },
    ) { captain(image, skin.slim, turn, sin(breath) * .035f) }
}

private fun DrawScope.captain(image: Image, slim: Boolean, turn: Float, sway: Float) = drawIntoCanvas { canvas ->
    val pixel = size.height / TALL
    val pitch = .13f
    fun view(v: Vec) = v.aroundY(turn).aroundX(pitch)
    val limbs = body(slim, image.height == 32, .06f + sway)
    // De l'arrière vers l'avant, jambes d'abord et tête en dernier : assez pour un corps debout.
    val order = limbs.take(2).sortedBy { view(it.center).z } +
        limbs.subList(2, 5).sortedBy { view(it.center).z } + limbs.last()
    val skia = canvas.nativeCanvas
    skia.save()
    skia.translate(size.width / 2, size.height)
    skia.scale(pixel, pixel)
    for (limb in order) {
        val top = Vec(0f, limb.h / 2f, 0f)
        fun place(v: Vec) = view((v + top * -1f).aroundX(limb.swing) + top + limb.center)
        fun aim(v: Vec) = view(v.aroundX(limb.swing))
        skia.box(image, faces(limb.w, limb.h, limb.d, limb.u, limb.v), 1f, limb.mirrored, ::place, ::aim)
        if (limb.outerU >= 0) {
            val grown = if (limb.h == 8) 1.125f else 1.0625f
            skia.box(image, faces(limb.w, limb.h, limb.d, limb.outerU, limb.outerV), grown, false, ::place, ::aim)
        }
    }
    skia.restore()
}

/** Vu de loin, sans perspective, chaque face est un parallélogramme : l'image y est posée telle quelle. */
private fun SkiaCanvas.box(
    image: Image, faces: List<Face>, grown: Float, mirrored: Boolean, place: (Vec) -> Vec, aim: (Vec) -> Vec,
) {
    for (face in faces) {
        val normal = aim(face.normal)
        if (normal.z <= 0.001f) continue
        // La feuille du bras droit, retournée, habille le gauche.
        val across = if (mirrored) face.right * -1f else face.right
        val start = if (mirrored) face.corner + face.right * face.w.toFloat() else face.corner
        val o = place(start * grown)
        val r = aim(across) * grown
        val s = aim(face.down) * grown
        val paint = Paint().apply {
            isAntiAlias = true
            colorFilter = ColorFilter.makeBlend(light(normal), BlendMode.MODULATE)
        }
        save()
        concat(Matrix33(r.x, s.x, o.x, -r.y, -s.y, -o.y, 0f, 0f, 1f))
        drawImageRect(
            image, Rect.makeXYWH(face.u.toFloat(), face.v.toFloat(), face.w.toFloat(), face.h.toFloat()),
            Rect.makeWH(face.w + .03f, face.h + .03f), SamplingMode.DEFAULT, paint, true)
        restore()
    }
}

/** Le soleil couchant de l'image est à droite : ce qui le regarde est chaud, le reste bleuit. */
private fun light(normal: Vec): Int {
    val sun = (normal.x * .75f + normal.y * .35f + normal.z * .45f).coerceIn(0f, 1f)
    fun channel(shade: Float, bright: Float) = ((shade + (bright - shade) * sun).coerceIn(0f, 1f) * 255).toInt()
    return (255 shl 24) or (channel(.62f, 1.1f) shl 16) or (channel(.63f, 1.02f) shl 8) or channel(.70f, .92f)
}

/** Le visage seul, pour le coin de la fenêtre. */
@Composable
fun Portrait(skin: Skin, modifier: Modifier = Modifier) {
    val image = remember(skin) { runCatching { Image.makeFromEncoded(skin.png) }.getOrNull() } ?: return
    Canvas(modifier) {
        drawIntoCanvas {
            val whole = Rect.makeWH(size.width, size.height)
            for (u in listOf(8f, 40f)) {
                it.nativeCanvas.drawImageRect(image, Rect.makeXYWH(u, 8f, 8f, 8f), whole, SamplingMode.DEFAULT, null, true)
            }
        }
    }
}
