package fr.gabinsimond.waterline.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import fr.gabinsimond.waterline.launcher.manifest.SitePage

val DESIGN_WIDTH = 1280.dp
val DESIGN_HEIGHT = 720.dp

/** L'onglet du compte, parmi les adresses des pages du site. */
const val ACCOUNT = "compte"

/**
 * Le contenu de la fenêtre. Il se dessine pour 1280 sur 720 et grandit avec elle, textures
 * comprises : agrandir rend tout plus lisible, au lieu d'ajouter du vide.
 *
 * @param titleBar enveloppe la planche du haut, pour que l'on puisse y saisir la fenêtre
 */
@Composable
fun LauncherWindow(
    game: Game,
    sea: Sea,
    pages: List<SitePage>,
    onPlay: () -> Unit,
    onCopy: (Problem) -> Unit,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    identity: Identity = Identity.Unknown,
    onSignIn: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onLink: () -> Unit = {},
    startOn: String? = null,
    titleBar: @Composable (@Composable () -> Unit) -> Unit = { it() },
) = BoxWithConstraints(Modifier.fillMaxSize().background(Ink.Night)) {
    val scale = minOf(maxWidth / DESIGN_WIDTH, maxHeight / DESIGN_HEIGHT)
    val density = LocalDensity.current
    var current by remember { mutableStateOf(startOn) }
    val page = pages.find { it.url == current }
    val account = current == ACCOUNT && identity != Identity.Unknown

    CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
        Column(Modifier.fillMaxSize()) {
            titleBar {
                Row(
                    Modifier.fillMaxWidth().height(56.dp).material(Material.LightWood).padding(start = 22.dp, end = 6.dp),
                    Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
                ) {
                    Title(SERVER_NAME, 17, Engraving.BURNT)
                    Spacer(Modifier.width(26.dp))
                    Tab("Jouer", page == null && !account) { current = null }
                    for (tab in pages) Tab(tab.title, page == tab) { current = tab.url }
                    Spacer(Modifier.weight(1f))
                    if (identity != Identity.Unknown) {
                        Tab((identity as? Identity.In)?.member?.nom ?: "Se connecter", account) { current = ACCOUNT }
                    }
                    WindowButton(Glyph.MINIMIZE, onMinimize)
                    WindowButton(Glyph.CLOSE, onClose)
                }
            }
            Box(Modifier.fillMaxWidth().height(10.dp).material(Material.Rope))
            Box(Modifier.fillMaxWidth().weight(1f)) {
                when {
                    account -> AccountScreen(identity, onSignIn, onSignOut, onLink)
                    page == null -> HomeScreen(game, sea, onPlay, onCopy)
                    else -> SitePageView(page)
                }
            }
        }
    }
}
