package fr.gabinsimond.waterline.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.unit.dp
import fr.gabinsimond.waterline.launcher.manifest.SitePage
import fr.gabinsimond.waterline.launcher.state.Tint
import java.awt.Desktop
import java.net.URI
import javafx.application.Platform
import javafx.concurrent.Worker
import javafx.embed.swing.JFXPanel
import javafx.scene.Scene
import javafx.scene.paint.Color as FxColor
import javafx.scene.web.WebView
import javax.swing.SwingUtilities

/**
 * Une page du site, telle quelle. C'est ce qui évite de refaire la page d'équipage ici.
 *
 * La page ne reçoit aucun pouvoir sur le launcher : ni pont JavaScript, ni fichiers. Et l'on ne
 * quitte pas le site dans cette vue : un lien vers ailleurs s'ouvre dans le navigateur du joueur,
 * où il voit l'adresse.
 */
@Composable
fun SitePageView(page: SitePage) {
    var failed by remember(page) { mutableStateOf(false) }
    var attempt by remember(page) { mutableStateOf(0) }

    Box(Modifier.fillMaxSize().background(Ink.Night), Alignment.Center) {
        if (failed) {
            Column(Modifier.width(520.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                Title("Page hors de vue", 44)
                BasicText("Le site ne répond pas. Vous pouvez jouer quand même.", style = text(20))
                Link("Réessayer") { failed = false; attempt++ }
            }
        } else {
            val browser = remember(page, attempt) {
                SiteBrowser(URI(page.url), Ink.tint) { SwingUtilities.invokeLater { failed = true } }
            }
            DisposableEffect(browser) { onDispose { browser.close() } }
            SwingPanel(Ink.Night, factory = { browser.panel }, modifier = Modifier.fillMaxSize())
        }
    }
}

private class SiteBrowser(private val home: URI, private val tint: Tint, private val onFailure: () -> Unit) {

    val panel = JFXPanel()
    private var view: WebView? = null

    init {
        // Sans cela, JavaFX s'arrête avec sa première vue et le deuxième onglet reste vide.
        Platform.setImplicitExit(false)
        Platform.runLater {
            view = WebView().also { web ->
                web.isContextMenuEnabled = false
                web.pageFill = FxColor.web("#%06x".format(tint.ground))
                web.engine.setCreatePopupHandler { null }
                // Vrai une fois une page du site affichée : seul un clic peut alors mener ailleurs.
                var shown = false
                web.engine.locationProperty().addListener { _, before, after ->
                    // Une vue qu'on vide passe par « about:blank » : ce n'est pas un départ.
                    if (!after.isNullOrBlank() && !after.startsWith("about:") && !staysOnSite(home, after)) {
                        // Hors de l'écouteur : changer d'adresse pendant qu'elle change bloque WebKit.
                        if (shown) {
                            shown = false
                            Platform.runLater { web.engine.load(before ?: address(home, tint)) }
                            openOutside(after)
                        } else {
                            // Le site lui-même renvoie ailleurs. Y revenir tournerait en rond.
                            Platform.runLater { web.engine.load(null) }
                            onFailure()
                        }
                    }
                }
                web.engine.loadWorker.stateProperty().addListener { _, _, state ->
                    if (state == Worker.State.SUCCEEDED) shown = true
                    if (state == Worker.State.FAILED) onFailure()
                }
                web.engine.load(address(home, tint))
                panel.scene = Scene(web)
            }
        }
    }

    fun close() = Platform.runLater { view?.engine?.load(null) }

    private fun openOutside(url: String) {
        val uri = runCatching { URI(url) }.getOrNull() ?: return
        if (uri.scheme == "https" && Desktop.isDesktopSupported()) {
            SwingUtilities.invokeLater { runCatching { Desktop.getDesktop().browse(uri) } }
        }
    }
}

/** Dit à la page où elle s'affiche, pour qu'elle retire l'en-tête que la fenêtre a déjà et prenne sa couleur. */
fun address(home: URI, tint: Tint): String {
    val (page, fragment) = home.toString().split('#', limit = 2).let { it[0] to it.getOrNull(1) }
    val mark = if ('?' in page) '&' else '?'
    return page + mark + "dans=launcher&couleur=${tint.name.lowercase()}" + (fragment?.let { "#$it" } ?: "")
}

fun staysOnSite(home: URI, url: String): Boolean {
    val target = runCatching { URI(url) }.getOrNull() ?: return false
    return target.scheme == home.scheme && target.host.equals(home.host, ignoreCase = true) &&
        target.port == home.port
}
