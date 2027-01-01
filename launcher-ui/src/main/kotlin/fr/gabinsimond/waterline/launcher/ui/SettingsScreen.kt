package fr.gabinsimond.waterline.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import fr.gabinsimond.waterline.launcher.state.Graphics
import fr.gabinsimond.waterline.launcher.state.Settings
import fr.gabinsimond.waterline.launcher.state.Tint

/** Les réglages du launcher. Ceux du jeu restent dans le jeu. */
@Composable
fun SettingsScreen(options: Options, game: Game, actions: Actions) {
    val settings = options.settings
    val busy = game is Game.Working || game == Game.Playing || game == Game.SigningIn || game == Game.Checking
    Column(
        Modifier.fillMaxSize().padding(start = 56.dp, end = 56.dp, top = 104.dp, bottom = 32.dp),
        Arrangement.spacedBy(if (options.direct) 15.dp else 26.dp),
    ) {
        Title("Réglages", 64)
        if (options.direct) {
            Line("Compte Minecraft") {
                BasicText(options.microsoft ?: "Demandé au premier départ", style = text(18, bold = options.microsoft != null))
                if (options.microsoft != null) SmallButton("Changer de compte", !busy, actions.leaveMicrosoft)
            }
        }
        Line("Image du jeu") {
            for (level in Graphics.values()) {
                Choice(level.label, level == settings.graphics, !busy) { actions.draw(level) }
            }
            BasicText(
                when {
                    game == Game.Playing -> "Fermez le jeu pour la changer."
                    settings.graphics == null -> "Conseillé ici : ${options.suited.label}"
                    settings.graphics == Graphics.LEGER -> "Pour les petits ordinateurs : on voit moins loin."
                    settings.graphics == options.suited -> "Conseillé pour cet ordinateur"
                    else -> "Conseillé ici : ${options.suited.label}"
                }, style = text(16, Ink.Mist))
        }
        Line("Mémoire du jeu") {
            val memory = settings.memory ?: options.advised
            Stepper(memory, Settings.LEAST_MEMORY..options.most, "Go") {
                actions.change(settings.copy(memory = it.takeIf { it != options.advised }))
            }
            BasicText(
                if (memory == options.advised) "Conseillé" else "Conseillé : ${options.advised} Go", style = text(16, Ink.Mist))
        }
        if (options.direct) {
            Line("Au départ") {
                Column {
                    Toggle("Arriver directement sur le serveur", settings.joinServer) {
                        actions.change(settings.copy(joinServer = it))
                    }
                    Toggle("Ranger cette fenêtre pendant la partie", settings.hideWhilePlaying) {
                        actions.change(settings.copy(hideWhilePlaying = it))
                    }
                }
            }
        }
        Line("Couleur") {
            // Le jeu lit la sienne à son ouverture, et l'écrit pendant la partie : elle se change alors là-bas.
            for (tint in Tint.values()) Swatch(tint, tint == Ink.tint, game != Game.Playing) { actions.dye(tint) }
            BasicText(
                if (game == Game.Playing) "Pendant la partie, elle se change dans le menu pause." else "${Ink.tint.label}, ici et en jeu",
                style = text(16, Ink.Mist))
        }
        Line("Vos fichiers") {
            for (folder in Folder.values()) SmallButton(folder.label) { actions.openFolder(folder) }
        }
        Line("Le jeu va mal ?") {
            SmallButton("Réparer le jeu", !busy, actions.repair)
            BasicText(
                when (game) {
                    is Game.Working -> if (game.total > 1) "${game.label} : ${game.done} sur ${game.total}" else game.label
                    is Game.Blocked -> game.problem.title
                    else -> "Vos mondes et vos réglages restent."
                }, style = text(16, Ink.Mist))
        }
        Spacer(Modifier.weight(1f))
        BasicText(options.versions, style = text(14, Ink.Mist))
    }
}

@Composable
private fun Line(label: String, content: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BasicText(label, Modifier.width(210.dp), style = text(18, Ink.Mist))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) { content() }
    }
}
