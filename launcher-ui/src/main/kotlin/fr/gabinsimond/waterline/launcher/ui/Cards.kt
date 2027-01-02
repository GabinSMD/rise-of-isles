package fr.gabinsimond.waterline.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path as Outline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.gabinsimond.waterline.launcher.server.CaptainCard
import fr.gabinsimond.waterline.launcher.server.Isle
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

private val Round = RoundedCornerShape(24.dp)

@Composable
internal fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Column(modifier.fillMaxWidth().background(Ink.Glass, Round).padding(horizontal = 20.dp, vertical = 16.dp)) { content() }

/** Une place sur la carte, de 0 à 1. */
internal data class Spot(val x: Float, val y: Float)

/** Toutes les îles dans le cadre, sans déformer les distances. Le nord (z négatif) est en haut. */
internal fun chart(isles: List<Isle>, ratio: Float): List<Spot> {
    val (west, east) = isles.minOf { it.x } to isles.maxOf { it.x }
    val (north, south) = isles.minOf { it.z } to isles.maxOf { it.z }
    val tall = max(max(south - north, (east - west) / ratio), 1.0)
    val wide = tall * ratio
    return isles.map {
        Spot((.5 + (it.x - (west + east) / 2) / wide).toFloat(), (.5 + (it.z - (north + south) / 2) / tall).toFloat())
    }
}

internal fun islesLine(isles: List<Isle>): String {
    isles.filter { it.conteste }.let { if (it.isNotEmpty()) return "On se bat pour ${it.first().nom}" }
    val free = isles.count { it.equipage == null }
    return when {
        free == isles.size -> if (free == 1) "Une île à prendre" else "$free îles à prendre"
        free == 0 -> "Toutes les îles sont tenues"
        free == 1 -> "Encore une île à prendre"
        else -> "Encore $free îles à prendre"
    }
}

private const val MOST_NAMES = 6

/** La carte des îles : pâle quand elle est libre, corail quand un autre la tient, or quand c'est à nous. */
@Composable
internal fun IslesCard(isles: List<Isle>, crew: String?) = Card {
    val fighting = isles.any { it.conteste }
    BasicText(islesLine(isles), style = text(17, if (fighting) Ink.Coral else Ink.Sail, bold = true), maxLines = 1, overflow = TextOverflow.Ellipsis)
    Spacer(Modifier.size(8.dp))
    BoxWithConstraints(Modifier.fillMaxWidth().height(156.dp)) {
        val margin = 24.dp
        val inner = maxWidth - margin * 2.6f to maxHeight - margin * 2.4f
        val spots = remember(isles) { chart(isles, inner.first / inner.second) }
        fun x(spot: Spot) = margin * 1.3f + inner.first * spot.x
        fun y(spot: Spot) = margin * .7f + inner.second * spot.y
        Canvas(Modifier.fillMaxSize()) {
            for (i in 1..5) (size.width * i / 6).let { drawLine(Ink.Veil, Offset(it, 0f), Offset(it, size.height)) }
            for (i in 1..2) (size.height * i / 3).let { drawLine(Ink.Veil, Offset(0f, it), Offset(size.width, it)) }
            isles.forEachIndexed { i, isle ->
                val center = Offset(x(spots[i]).toPx(), y(spots[i]).toPx())
                val color = when {
                    isle.equipage == null -> Ink.Sail
                    isle.equipage == crew -> Ink.Gold
                    else -> Ink.Coral
                }
                // Les hauts-fonds, puis la côte.
                drawPath(coast(isle.nom, center, 19.dp.toPx()), color.copy(alpha = .10f))
                drawPath(coast(isle.nom, center, 14.dp.toPx()), color.copy(alpha = .16f))
                drawPath(coast(isle.nom, center, 9.dp.toPx()), color)
                if (isle.conteste) drawCircle(Ink.Coral, 18.dp.toPx(), center, style = Stroke(2.dp.toPx()))
            }
        }
        if (isles.size <= MOST_NAMES) isles.forEachIndexed { i, isle ->
            val wide = 120.dp
            // Près du bord, le nom rentre dans la carte au lieu d'en sortir.
            val left = (x(spots[i]) - wide / 2).coerceIn(-(8.dp), maxWidth - wide + 8.dp)
            BasicText(
                isle.nom, Modifier.offset(left, y(spots[i]) + 20.dp).width(wide),
                style = text(13, Ink.Mist, bold = true).copy(textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Une côte irrégulière, toujours la même pour une île donnée. */
private fun coast(name: String, center: Offset, radius: Float): Outline {
    val random = Random(name.hashCode())
    val points = List(9) {
        val angle = 2 * PI * it / 9
        val reach = radius * (.78f + random.nextFloat() * .44f)
        center + Offset((cos(angle) * reach * 1.2).toFloat(), (sin(angle) * reach * .85).toFloat())
    }
    fun middle(a: Offset, b: Offset) = (a + b) / 2f
    return Outline().apply {
        middle(points.last(), points[0]).let { moveTo(it.x, it.y) }
        for (i in points.indices) {
            val to = middle(points[i], points[(i + 1) % points.size])
            quadraticBezierTo(points[i].x, points[i].y, to.x, to.y)
        }
        close()
    }
}

/** Où en est le joueur : son contrat en cours, ou ce qu'il a déjà livré. */
@Composable
internal fun ServiceCard(card: CaptainCard) = Card {
    val crew = crewLine(card.equipageNom, card.role)
    BasicText(crew ?: "Sans équipage", style = text(17, bold = true), maxLines = 1, overflow = TextOverflow.Ellipsis)
    val contract = card.contrat
    if (contract != null) {
        Spacer(Modifier.size(6.dp))
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            BasicText(
                contract.titre, Modifier.weight(1f), style = text(15, Ink.Mist), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (contract.quantite > 1) BasicText("${contract.livre} sur ${contract.quantite}", style = text(15, Ink.Gold, bold = true))
        }
        if (contract.quantite > 1) {
            Spacer(Modifier.size(8.dp))
            Progress(contract.livre, contract.quantite, Modifier.fillMaxWidth())
        }
    } else {
        BasicText(
            when (val done = card.contratsHonores ?: 0) {
                0 -> "Pas encore de contrat honoré"
                1 -> "Un contrat honoré"
                else -> "$done contrats honorés"
            }, style = text(15, Ink.Mist))
    }
}

/** Une capture d'écran du joueur, réduite à la taille où on la montre. */
class Photo(val file: Path, val image: ImageBitmap) {
    companion object {
        private const val WIDTH = 720

        fun last(folder: Path): Path? = runCatching {
            Files.list(folder).use { files ->
                files.filter { it.fileName.toString().endsWith(".png") }
                    .max(compareBy { Files.getLastModifiedTime(it) }).orElse(null)
            }
        }.getOrNull()

        /** `null` si l'image est illisible, par exemple encore en train de s'écrire. */
        fun read(file: Path): Photo? = runCatching {
            val full = ImageIO.read(file.toFile())
            val height = (full.height * WIDTH / full.width).coerceAtLeast(1)
            val small = BufferedImage(WIDTH, height, BufferedImage.TYPE_INT_RGB)
            small.createGraphics().apply {
                setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
                drawImage(full, 0, 0, WIDTH, height, null)
                dispose()
            }
            Photo(file, small.toComposeImageBitmap())
        }.getOrNull()
    }
}

/** Le dernier souvenir de partie. Un clic ouvre le dossier. */
@Composable
internal fun PhotoCard(photo: Photo, onOpen: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(Modifier.fillMaxWidth().height(164.dp).pressable(source, true, Role.Button, Round, onOpen).clip(Round)) {
        Image(photo.image, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.5f to Color.Transparent, 1f to Ink.Night.copy(alpha = .85f))))
        BasicText("Votre dernière capture", Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 14.dp), style = text(16, bold = true))
    }
}
