package fr.gabinsimond.waterline.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.gabinsimond.waterline.launcher.server.Captain as Sailor
import fr.gabinsimond.waterline.launcher.server.Deed
import fr.gabinsimond.waterline.launcher.server.Repute
import fr.gabinsimond.waterline.launcher.server.Skin
import java.text.NumberFormat
import java.util.Locale

private const val MOST_DEEDS = 6
private const val MOST_ACTS = 3

private fun number(value: Number): String = NumberFormat.getInstance(Locale.FRANCE).format(value)

internal fun playtime(minutes: Long): String = when {
    minutes < 60 -> "$minutes min"
    minutes >= 6000 || minutes % 60 == 0L -> "${number(minutes / 60)} h"
    else -> "${minutes / 60} h ${"%02d".format(minutes % 60)}"
}

internal fun way(blocks: Long): String = if (blocks < 1000) "$blocks m" else "${number(Math.round(blocks / 100.0) / 10.0)} km"

internal fun signed(points: Int): String = if (points > 0) "+$points" else "$points".replace('-', '−')

/** Les chiffres que l'on connaît, chacun avec son mot. Ce que le jeu n'envoie pas encore n'y est pas. */
internal fun figures(captain: Sailor): List<Pair<String, String>> {
    val secret = captain.prive
    return listOfNotNull(
        secret?.minutes?.let { playtime(it) to "en jeu" },
        secret?.route?.let { way(it) to "à la voile" },
        captain.contratsHonores?.let { number(it) to if (it > 1) "contrats honorés" else "contrat honoré" },
        secret?.navires?.let { number(it) to if (it > 1) "navires" else "navire" },
        secret?.perdus?.let { number(it) to if (it > 1) "navires perdus" else "navire perdu" })
}

/** L'espace du joueur : les mêmes chiffres que sa page du site. */
@Composable
internal fun LogbookScreen(account: String, captain: Sailor, skin: Skin?, actions: Actions) =
    Row(Modifier.fillMaxSize().padding(start = 56.dp, end = 56.dp, top = 96.dp, bottom = 32.dp), Arrangement.spacedBy(44.dp)) {
        if (skin != null) {
            Column(Modifier.width(250.dp).align(Alignment.CenterVertically)) { Captain(skin, Modifier.fillMaxWidth().height(440.dp)) }
        }
        Column(Modifier.weight(1f)) {
            Title(captain.nom, 60)
            BasicText(crewLine(captain.equipageNom, captain.role) ?: "Sans équipage", style = text(20))
            captain.rang?.let { rank ->
                Spacer(Modifier.size(12.dp))
                Entry("${rank.titre}, saison ${rank.saison}", Ink.Gold, rank.suivant?.let { "${number(rank.experience)} sur ${number(it)}" } ?: number(rank.experience), Ink.Mist)
                Spacer(Modifier.size(6.dp))
                Progress(if (rank.suivant == null) 1 else rank.experience, rank.suivant ?: 1, Modifier.fillMaxWidth())
            }
            Spacer(Modifier.size(18.dp))
            figures(captain).takeIf { it.isNotEmpty() }?.let { all ->
                Card { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { all.forEach { (value, word) -> Figure(value, word) } } }
                Spacer(Modifier.size(14.dp))
            }
            Row(Modifier.weight(1f), Arrangement.spacedBy(14.dp)) {
                Deeds(captain.exploits, Modifier.weight(1f))
                val repute = captain.prive?.reputation
                if (repute != null) Standing(captain.renommee, repute, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(28.dp), Alignment.CenterVertically) {
                Link("Tout voir sur le site", actions.link)
                Link("Se déconnecter", actions.signOut)
                BasicText("Discord : $account", style = text(15, Ink.Mist), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

@Composable
private fun Figure(value: String, word: String) = Column {
    BasicText(value, style = text(25, Ink.Gold, bold = true), maxLines = 1)
    BasicText(word, style = text(15, Ink.Mist), maxLines = 1)
}

@Composable
private fun Entry(name: String, nameInk: Color, value: String, valueInk: Color) =
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        BasicText(name, Modifier.weight(1f), style = text(17, nameInk, bold = nameInk == Ink.Gold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(value, style = text(17, valueInk, bold = true), maxLines = 1)
    }

@Composable
private fun Deeds(deeds: List<Deed>, modifier: Modifier) = Card(modifier) {
    BasicText("Exploits", style = text(18, bold = true))
    Spacer(Modifier.size(4.dp))
    if (deeds.isEmpty()) BasicText("Votre prochaine sortie en mer s'écrira ici.", style = text(16, Ink.Mist))
    deeds.sortedByDescending { it.nombre }.take(MOST_DEEDS).forEach { Entry(it.titre, Ink.Sail, number(it.nombre), Ink.Gold) }
}

@Composable
private fun Standing(name: String?, repute: Repute, modifier: Modifier) = Card(modifier) {
    BasicText("Réputation", style = text(18, bold = true))
    Spacer(Modifier.size(4.dp))
    Entry(name ?: "Marin libre", Ink.Gold, signed(repute.points), Ink.Gold)
    Spacer(Modifier.size(8.dp))
    val (bad, middle, good) = Triple(Ink.Coral, Ink.Line, Ink.Green)
    Canvas(Modifier.fillMaxWidth().height(16.dp)) {
        val bar = 6.dp.toPx()
        drawRoundRect(
            Brush.horizontalGradient(0f to bad, .4f to middle, .6f to middle, 1f to good), Offset(0f, (size.height - bar) / 2),
            size.copy(height = bar), CornerRadius(bar / 2))
        val radius = size.height / 2
        drawCircle(Ink.Sail, radius, Offset(radius + (size.width - 2 * radius) * (repute.points + 100).coerceIn(0, 200) / 200f, radius))
    }
    Spacer(Modifier.size(6.dp))
    repute.actes.take(MOST_ACTS).forEach { Entry(it.titre, Ink.Sail, signed(it.points), if (it.points < 0) Ink.Coral else Ink.Gold) }
}
