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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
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
import fr.gabinsimond.waterline.launcher.server.Skin
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.max
import kotlin.math.roundToInt

private val DOCK = 132.dp

/** L'onglet « Jouer ». Il ne montre que ce qui est vrai maintenant. */
@Composable
fun HomeScreen(game: Game, sea: Sea, notes: String?, skin: Skin?, crew: String?, actions: Actions) {
    Box(Modifier.fillMaxSize()) {
        if (skin != null) {
            // Coupé à mi-jambe par la bande du bas : il est au premier plan, pas posé dans un coin.
            Box(Modifier.align(Alignment.BottomEnd).padding(bottom = DOCK).size(430.dp, 520.dp).clipToBounds()) {
                Captain(skin, Modifier.align(Alignment.TopCenter).offset(x = 40.dp).size(430.dp, 620.dp))
            }
        }
        Column(Modifier.fillMaxSize().padding(start = 56.dp, top = 92.dp, bottom = DOCK)) {
            Title(SERVER_NAME, 104)
            Spacer(Modifier.size(10.dp))
            SeaLine(sea)
            Spacer(Modifier.size(38.dp))
            News(sea)
        }
        Dock(Modifier.align(Alignment.BottomCenter), game, notes, skin, crew, actions)
    }
}

/** La bande du bas : le bouton, où l'on en est, et qui l'on est. */
@Composable
private fun Dock(modifier: Modifier, game: Game, notes: String?, skin: Skin?, crew: String?, actions: Actions) {
    Column(modifier.fillMaxWidth().height(DOCK).background(Ink.Night.copy(alpha = .92f)).padding(horizontal = 56.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(top = 18.dp).height(76.dp),
            Arrangement.spacedBy(28.dp), Alignment.CenterVertically,
        ) {
            BigButton(game.button(), enabled = !game.isBusy(), Modifier.width(330.dp), actions.play)
            Beside(game, notes, actions.copy, Modifier.weight(1f))
            if (skin != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        crew?.let { BasicText(it, style = text(16, Ink.Mist), maxLines = 1) }
                        BasicText(skin.name, style = text(20, bold = true), maxLines = 1)
                    }
                    Link("Changer de skin", actions.changeSkin)
                }
            }
        }
        Spacer(Modifier.size(8.dp))
        BasicText(
            "NOT AN OFFICIAL MINECRAFT SERVICE. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.",
            style = text(12, Ink.Mist))
    }
}

/** La flotte au crépuscule, assombrie là où il y a du texte. */
@Composable
fun Backdrop(quiet: Boolean = false) {
    val fleet = Picture.Fleet
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        // Dessiné un peu plus grand que la fenêtre : le grand navire passe à gauche du personnage.
        val scale = max(size.width / fleet.width, size.height / fleet.height) * 1.17f
        val width = (fleet.width * scale).roundToInt()
        val height = (fleet.height * scale).roundToInt()
        drawImage(
            fleet, dstOffset = IntOffset(((size.width - width) * .92f).roundToInt(), ((size.height - height) * .42f).roundToInt()),
            dstSize = IntSize(width, height), filterQuality = FilterQuality.High)
        val dark = if (quiet) .95f else .80f
        drawRect(Brush.horizontalGradient(
            0f to Ink.Night.copy(alpha = dark), .30f to Ink.Night.copy(alpha = if (quiet) .92f else .52f),
            (if (quiet) .9f else .58f) to if (quiet) Ink.Night.copy(alpha = .78f) else Color.Transparent))
        drawRect(Brush.verticalGradient(0f to Ink.Night.copy(alpha = .62f), .16f to Color.Transparent))
    }
}

@Composable
private fun SeaLine(sea: Sea) {
    val (color, words) = when {
        sea.maintenance -> Ink.Coral to "Port fermé, travaux en cours"
        sea.open == null -> return Spacer(Modifier.size(28.dp))
        sea.open -> Ink.Green to when (sea.players) {
            null, 0 -> "Le serveur est ouvert"
            1 -> "Un joueur en mer"
            else -> "${sea.players} joueurs en mer"
        }
        else -> Ink.Coral to "Le serveur ne répond pas"
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        BasicText(words, style = text(20, bold = true))
    }
}

/** Rien à raconter : rien du tout. Un cadre vide n'apprend rien à personne. */
@Composable
private fun News(sea: Sea) {
    Column(Modifier.width(470.dp), Arrangement.spacedBy(12.dp)) {
        sea.announcement?.let {
            BasicText(it, style = text(24, Ink.Glow, bold = true), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        for (entry in sea.log.take(if (sea.announcement == null) 4 else 3)) LogLine(entry)
    }
}

@Composable
private fun LogLine(entry: LogEntry) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
        BasicText(entry.quand?.let { shortDate(it) } ?: "", Modifier.width(52.dp), style = text(17, Ink.Gold, bold = true))
        BasicText(entry.texte, style = text(17), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** L'heure aujourd'hui, le jour sinon. */
fun shortDate(
    millis: Long, zone: ZoneId = ZoneId.systemDefault(), today: LocalDate = LocalDate.now(zone),
): String {
    val moment = Instant.ofEpochMilli(millis).atZone(zone)
    return moment.format(DateTimeFormatter.ofPattern(if (moment.toLocalDate() == today) "HH:mm" else "dd/MM"))
}

/** À droite du bouton : l'état du jeu, en une ou deux lignes. */
@Composable
private fun Beside(game: Game, notes: String?, onCopy: (Problem) -> Unit, modifier: Modifier) {
    Column(
        modifier.widthIn(max = 560.dp).semantics { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(2.dp),
    ) {
        when (game) {
            Game.Checking -> Words("Un instant…")
            Game.UpToDate -> Words("Prêt à partir", color = Ink.Green)
            Game.UpdateReady -> Words("Une mise à jour t'attend", notes?.ifBlank { null } ?: "Elle se pose toute seule.", Ink.Glow)
            Game.NotInstalled -> Words("Première traversée", "Le jeu s'installe tout seul, puis s'ouvre.", Ink.Glow)
            is Game.Working -> {
                Words(if (game.total > 1) "${game.label} : ${game.done} sur ${game.total}" else game.label)
                Spacer(Modifier.size(8.dp))
                Progress(game.done, game.total, Modifier.width(320.dp))
            }
            Game.SigningIn -> Words("Connecte-toi dans ton navigateur", "Avec le compte Microsoft qui a Minecraft.")
            Game.Playing -> Words("Bon vent !", "Le jeu est ouvert.", Ink.Green)
            // Déjà ouvert, il ne relit pas la liste de ses installations.
            Game.HandedOver -> Words(
                "Dans le lanceur Minecraft, clique sur Jouer", "$SERVER_NAME absent de la liste ? Quitte-le et recommence.", Ink.Green)
            Game.Proving -> Words(
                "Une seule fois : prouve que Minecraft est à toi",
                "Lance le jeu, attends « Compte vérifié », ferme-le, puis reviens ici.", Ink.Glow)
            is Game.Blocked -> Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                Column { Words(game.problem.title, game.problem.remedy, Ink.Coral) }
                Link("Copier le détail") { onCopy(game.problem) }
            }
        }
    }
}

@Composable
private fun Words(first: String, second: String? = null, color: Color = Ink.Sail) {
    BasicText(first, style = text(20, color, bold = true), maxLines = 1, overflow = TextOverflow.Ellipsis)
    second?.let { BasicText(it, style = text(16, Ink.Mist), maxLines = 2, overflow = TextOverflow.Ellipsis) }
}

private fun Game.isBusy() = this is Game.Checking || this is Game.Working || this is Game.Playing

private fun Game.button() = when (this) {
    is Game.Blocked -> "Réessayer"
    Game.SigningIn -> "Annuler"
    Game.Playing -> "En mer"
    else -> "Prendre la mer"
}
