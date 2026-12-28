package fr.gabinsimond.waterline.launcher.ui

import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.singleWindowApplication
import fr.gabinsimond.waterline.launcher.install.ForgeInstaller
import fr.gabinsimond.waterline.launcher.install.JavaRuntimeLocator
import fr.gabinsimond.waterline.launcher.install.PackInstaller
import fr.gabinsimond.waterline.launcher.install.PackSource
import fr.gabinsimond.waterline.launcher.manifest.PackManifest
import fr.gabinsimond.waterline.launcher.mojang.Os
import fr.gabinsimond.waterline.launcher.net.Downloader
import fr.gabinsimond.waterline.launcher.official.OfficialLauncher
import java.awt.Desktop
import java.awt.Dimension
import java.awt.desktop.AppForegroundEvent
import java.awt.desktop.AppForegroundListener
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64
import kotlin.system.exitProcess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Le pack choisi à la construction (`-PpackUrl=…`). `-Dwaterline.manifeste=…` en désigne un autre ;
 * il doit être signé.
 */
private fun packUrl(): String =
    System.getProperty("waterline.manifeste")
        ?: Material::class.java.getResource("/pack-url.txt")?.readText()?.trim()?.ifEmpty { null }
        ?: error("aucune adresse de pack : construire avec -PpackUrl=… ou lancer avec -Dwaterline.manifeste=…")

private const val LOOK_EVERY_MILLIS = 30_000L
private const val FOLLOW_EVERY_MILLIS = 2_000L

fun main() = run { scope ->
    val downloader = Downloader()
    createModel(scope, gameDirectory(), OfficialLauncher.forThisMachine(), downloader) {
        PackSource(packUrl(), downloader).read()
    }
}

/** Ouvre la fenêtre sur le modèle donné. Les essais y branchent un pack et un dossier à eux. */
fun run(model: (CoroutineScope) -> LauncherModel) = singleWindowApplication(
    state = WindowState(position = WindowPosition(Alignment.Center), size = DpSize(DESIGN_WIDTH, DESIGN_HEIGHT)),
    title = SERVER_NAME,
    icon = BitmapPainter(Material.Icon),
    undecorated = true,
) {
    val scope = rememberCoroutineScope()
    val launcher = remember { model(scope) }
    val clipboard = LocalClipboardManager.current
    var closing by remember { mutableStateOf(false) }
    // JavaFX garde un fil en vie : fermer la fenêtre ne suffirait pas à finir le programme.
    // Pendant une partie sur Mac, elle se range seulement et finit avec le jeu.
    val close = {
        if (!launcher.isPlaying()) exitProcess(0)
        closing = true
        window.isMinimized = true
    }

    LaunchedEffect(Unit) {
        window.minimumSize = Dimension(960, 540)
        launcher.check()
    }
    LaunchedEffect(Unit) {
        onForeground {
            // Le jeu se ferme, macOS nous ramène devant : ce n'est pas le joueur qui revient.
            if (closing && !launcher.isPlaying()) exitProcess(0)
            window.isMinimized = false
            closing = false
        }
        onQuit(close)
        while (true) {
            val playing = withContext(Dispatchers.IO) { launcher.isPlaying() }
            if (closing && !playing) exitProcess(0)
            delay(FOLLOW_EVERY_MILLIS)
        }
    }
    LaunchedEffect(launcher.pack?.pack?.version) {
        while (launcher.pack != null) {
            launcher.lookAtSea()
            launcher.lookAtAccount()
            delay(LOOK_EVERY_MILLIS)
        }
    }
    LauncherWindow(
        launcher.game, launcher.sea, launcher.pack?.links?.pages.orEmpty(),
        onPlay = { launcher.act() },
        onCopy = { clipboard.setText(AnnotatedString(it.details)) },
        onMinimize = { window.isMinimized = true },
        onClose = close,
        identity = launcher.identity,
        onSignIn = { launcher.signIn() },
        onSignOut = { launcher.signOut() },
        onLink = { launcher.openSite() },
        titleBar = { bar -> WindowDraggableArea { bar() } })
}

/** Sur Mac, rouvrir l'application ne fait que la ramener devant : la fenêtre rangée doit suivre. */
private fun onForeground(action: () -> Unit) {
    if (!Desktop.isDesktopSupported()) return
    val desktop = Desktop.getDesktop()
    if (!desktop.isSupported(Desktop.Action.APP_EVENT_FOREGROUND)) return
    desktop.addAppEventListener(object : AppForegroundListener {
        override fun appRaisedToForeground(event: AppForegroundEvent) = action()
        override fun appMovedToBackground(event: AppForegroundEvent) = Unit
    })
}

/** Cmd+Q et « Quitter » du Dock passent par le même chemin que la croix. */
private fun onQuit(close: () -> Unit) {
    if (!Desktop.isDesktopSupported()) return
    val desktop = Desktop.getDesktop()
    if (!desktop.isSupported(Desktop.Action.APP_QUIT_HANDLER)) return
    desktop.setQuitHandler { _, response ->
        close()
        response.cancelQuit()
    }
}

fun createModel(
    scope: CoroutineScope,
    gameDir: Path,
    official: OfficialLauncher,
    downloader: Downloader,
    readPack: () -> PackManifest,
): LauncherModel {
    Files.createDirectories(gameDir)
    val installer = ForgeInstaller(official.dir, downloader, gameDir.resolve("installers"))
    val forge = object : Forge {
        override fun isInstalled(manifest: PackManifest) =
            installer.isInstalled(manifest.minecraft.version, manifest.minecraft.forge)

        override fun install(manifest: PackManifest) = official.keepingInstallations {
            installer.install(
                manifest.minecraft.version, manifest.minecraft.forge, JavaRuntimeLocator.current(), again = true)
        }
    }
    val icon = "data:image/png;base64," + Base64.getEncoder().encodeToString(Material.IconBytes)
    return LauncherModel(scope, gameDir, readPack, PackInstaller(gameDir, downloader), forge, official, icon) {
        Desktop.getDesktop().browse(it)
    }
}

/** Le jeu du serveur vit à part : les mondes et les mods habituels du joueur n'y sont pas mêlés. */
private fun gameDirectory(): Path {
    val home = Path.of(System.getProperty("user.home"))
    return when (Os.current()) {
        Os.MACOS -> home.resolve("Library/Application Support/waterline")
        Os.WINDOWS -> Path.of(System.getenv("APPDATA") ?: "$home\\AppData\\Roaming", ".waterline")
        Os.LINUX -> home.resolve(".local/share/waterline")
    }
}
