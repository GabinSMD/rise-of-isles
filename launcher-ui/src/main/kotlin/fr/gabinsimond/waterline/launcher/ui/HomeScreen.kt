package fr.gabinsimond.waterline.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import fr.gabinsimond.waterline.launcher.server.LogEntry
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.max
import kotlin.math.roundToInt

/** L'onglet « Jouer ». Il ne montre que ce qui est vrai maintenant. */
@Composable
fun HomeScreen(game: Game, sea: Sea, onPlay: () -> Unit, onCopy: (Problem) -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Backdrop()
        Column(
            Modifier.fillMaxSize().padding(start = 56.dp, end = 56.dp, top = 40.dp, bottom = 16.dp),
        ) {
            Title(SERVER_NAME, 44)
            Spacer(Modifier.size(12.dp))
            SeaLine(sea)
            Spacer(Modifier.size(34.dp))
            News(sea)
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                Plank(game.button(), enabled = !game.isBusy(), Modifier.width(430.dp), onPlay)
                Beside(game, onCopy)
            }
            Spacer(Modifier.size(22.dp))
            BasicText(
                "NOT AN OFFICIAL MINECRAFT SERVICE. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.",
                style = text(13, Ink.Sail))
        }
    }
}

/** La flotte au crépuscule, assombrie sous le texte. */
@Composable
fun Backdrop() {
    val fleet = Material.Fleet
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        val scale = max(size.width / fleet.width, size.height / fleet.height)
        val width = (fleet.width * scale).roundToInt()
        val height = (fleet.height * scale).roundToInt()
        drawImage(
            fleet, dstOffset = IntOffset(((size.width - width) * .75f).roundToInt(), ((size.height - height) / 2).roundToInt()),
            dstSize = IntSize(width, height), filterQuality = FilterQuality.High)
        drawRect(Brush.horizontalGradient(0f to Ink.Night.copy(alpha = .93f), .38f to Ink.Night.copy(alpha = .62f), .62f to Color.Transparent))
        drawRect(Brush.verticalGradient(.62f to Color.Transparent, 1f to Ink.Night.copy(alpha = .94f)))
    }
}

@Composable
private fun SeaLine(sea: Sea) {
    val (color, words) = when {
        sea.maintenance -> Ink.Amber to "Port fermé, travaux en cours"
        sea.open == null -> return Spacer(Modifier.size(30.dp))
        sea.open -> Ink.Green to when (sea.players) {
            null -> "Le serveur est ouvert"
            0 -> "Le serveur est ouvert"
            1 -> "Un joueur en mer"
            else -> "${sea.players} joueurs en mer"
        }
        else -> Ink.Amber to "Le serveur ne répond pas"
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(13.dp).background(color))
        BasicText(words, style = text(22))
    }
}

/** Rien à raconter : pas de feuille. Une feuille vide n'apprend rien à personne. */
@Composable
private fun News(sea: Sea) {
    if (sea.announcement == null && sea.log.isEmpty()) return
    Sheet(Modifier.width(520.dp)) {
        sea.announcement?.let {
            BasicText(it, style = text(23, Ink.Red, bold = true), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (sea.log.isNotEmpty()) {
            Title("Journal", 20, Engraving.BURNT)
            for (entry in sea.log.take(if (sea.announcement == null) 3 else 2)) LogLine(entry)
        }
    }
}

@Composable
private fun LogLine(entry: LogEntry) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
        BasicText(entry.quand?.let { shortDate(it) } ?: "", Modifier.width(64.dp), style = text(18, Ink.Faded, bold = true))
        BasicText(entry.texte, style = text(18, Ink.Brown), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** L'heure aujourd'hui, le jour sinon. */
fun shortDate(
    millis: Long, zone: ZoneId = ZoneId.systemDefault(), today: LocalDate = LocalDate.now(zone),
): String {
    val moment = Instant.ofEpochMilli(millis).atZone(zone)
    return moment.format(DateTimeFormatter.ofPattern(if (moment.toLocalDate() == today) "HH:mm" else "dd/MM"))
}

/** À droite de la planche : l'état du jeu, en une ou deux lignes. */
@Composable
private fun Beside(game: Game, onCopy: (Problem) -> Unit) {
    Column(
        Modifier.widthIn(max = 620.dp).semantics { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(4.dp),
    ) {
        when (game) {
            Game.Checking -> BasicText("Un instant…", style = text(22))
            Game.UpToDate -> BasicText("Jeu à jour", style = text(22, Ink.Green))
            Game.UpdateReady -> BasicText("Une mise à jour t'attend", style = text(22, Ink.Gold))
            Game.NotInstalled -> {
                BasicText("Première traversée", style = text(22, Ink.Gold, bold = true))
                BasicText("Le jeu s'installe tout seul.", style = text(19))
            }
            is Game.Working -> {
                BasicText(
                    if (game.total > 1) "${game.label} : ${game.done} sur ${game.total}" else game.label, style = text(22))
                Spacer(Modifier.size(6.dp))
                Progress(game.done, game.total, Modifier.width(360.dp))
            }
            Game.HandedOver -> {
                BasicText("Le lanceur Minecraft s'ouvre", style = text(22, Ink.Green, bold = true))
                BasicText("Choisis $SERVER_NAME, puis Jouer.", style = text(19))
                // Déjà ouvert, il ne relit pas la liste de ses installations.
                BasicText("Pas dans la liste ? Quitte-le et recommence.", style = text(17))
            }
            is Game.Blocked -> {
                BasicText(game.problem.title, style = text(22, Ink.Amber, bold = true))
                BasicText(game.problem.remedy, style = text(19))
                Link("Copier le détail") { onCopy(game.problem) }
            }
        }
    }
}

private fun Game.isBusy() = this is Game.Checking || this is Game.Working

private fun Game.button() = if (this is Game.Blocked) "Réessayer" else "Prendre la mer"
