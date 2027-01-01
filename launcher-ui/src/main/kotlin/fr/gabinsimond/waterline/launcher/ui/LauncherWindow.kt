package fr.gabinsimond.waterline.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import fr.gabinsimond.waterline.launcher.manifest.SitePage
import fr.gabinsimond.waterline.launcher.server.Skin
import fr.gabinsimond.waterline.launcher.state.Graphics
import fr.gabinsimond.waterline.launcher.state.Settings
import fr.gabinsimond.waterline.launcher.state.Tint

val DESIGN_WIDTH = 1280.dp
val DESIGN_HEIGHT = 720.dp
private val HEADER = 80.dp

/** Nos onglets à nous, parmi les adresses des pages du site. */
const val ACCOUNT = "compte"
const val SETTINGS = "réglages"

/** Ce que les boutons de la fenêtre déclenchent. */
class Actions(
    val play: () -> Unit = {},
    val copy: (Problem) -> Unit = {},
    val changeSkin: () -> Unit = {},
    val signIn: () -> Unit = {},
    val signOut: () -> Unit = {},
    val link: () -> Unit = {},
    val change: (Settings) -> Unit = {},
    val dye: (Tint) -> Unit = {},
    val draw: (Graphics) -> Unit = {},
    val openFolder: (Folder) -> Unit = {},
    val repair: () -> Unit = {},
    val leaveMicrosoft: () -> Unit = {},
    val minimize: () -> Unit = {},
    val close: () -> Unit = {},
)

/**
 * Le contenu de la fenêtre. Il se dessine pour 1280 sur 720 et grandit avec elle : agrandir rend
 * tout plus lisible, au lieu d'ajouter du vide.
 *
 * @param titleBar enveloppe la bande du haut, pour que l'on puisse y saisir la fenêtre
 */
@Composable
fun LauncherWindow(
    game: Game,
    sea: Sea,
    pages: List<SitePage>,
    actions: Actions,
    options: Options,
    notes: String? = null,
    skin: Skin? = null,
    identity: Identity = Identity.Unknown,
    photo: Photo? = null,
    startOn: String? = null,
    rounded: Boolean = true,
    titleBar: @Composable (@Composable () -> Unit) -> Unit = { it() },
) = BoxWithConstraints(
    Modifier.fillMaxSize().clip(if (rounded) RoundedCornerShape(4) else RectangleShape).background(Ink.Night),
) {
    val scale = minOf(maxWidth / DESIGN_WIDTH, maxHeight / DESIGN_HEIGHT)
    val density = LocalDensity.current
    var current by remember { mutableStateOf(startOn) }
    val page = pages.find { it.url == current }
    val account = current == ACCOUNT && identity != Identity.Unknown
    val settings = current == SETTINGS
    val home = page == null && !account && !settings

    CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
        if (page == null) Backdrop(quiet = !home)
        // Nos écrans passent sous la bande du haut ; une page du site commence après elle.
        when {
            // En retrait : une page web ne sait pas suivre les coins de la fenêtre.
            page != null -> Box(Modifier.fillMaxSize().padding(start = 22.dp, end = 22.dp, top = HEADER, bottom = 22.dp)) { SitePageView(page) }
            account -> AccountScreen(identity, skin, actions)
            settings -> SettingsScreen(options, game, actions)
            else -> HomeScreen(game, sea, notes, skin, photo, actions)
        }
        titleBar {
            Row(
                Modifier.fillMaxWidth().height(HEADER).padding(horizontal = 24.dp),
                Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
            ) {
                Row(Modifier.background(Ink.Glass, CircleShape).padding(5.dp)) {
                    Tab("Jouer", home) { current = null }
                    for (tab in pages) Tab(tab.title, page == tab) { current = tab.url }
                    Tab("Réglages", settings) { current = SETTINGS }
                }
                Spacer(Modifier.weight(1f))
                if (identity != Identity.Unknown) {
                    if (skin != null && identity is Identity.In) {
                        Portrait(skin, Modifier.size(26.dp).clip(CircleShape))
                    }
                    Tab((identity as? Identity.In)?.member?.nom ?: "Se connecter", account) { current = ACCOUNT }
                }
                Spacer(Modifier.width(10.dp))
                WindowButton(Glyph.MINIMIZE, actions.minimize)
                WindowButton(Glyph.CLOSE, actions.close)
            }
        }
    }
}
