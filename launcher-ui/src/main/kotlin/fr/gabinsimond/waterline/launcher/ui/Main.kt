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
import fr.gabinsimond.waterline.launcher.launch.DirectGame
import fr.gabinsimond.waterline.launcher.manifest.PackManifest
import fr.gabinsimond.waterline.launcher.microsoft.MicrosoftAccount
import fr.gabinsimond.waterline.launcher.mojang.Os
import fr.gabinsimond.waterline.launcher.net.Downloader
import fr.gabinsimond.waterline.launcher.official.OfficialLauncher
import fr.gabinsimond.waterline.launcher.server.Skins
import fr.gabinsimond.waterline.launcher.state.Graphics
import fr.gabinsimond.waterline.launcher.update.LauncherUpdate
import java.awt.Color
import java.awt.Component
import java.awt.Container
import java.awt.Desktop
import java.awt.Dimension
import java.awt.GraphicsDevice
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.desktop.AppForegroundEvent
import java.awt.desktop.AppForegroundListener
import java.lang.management.ManagementFactory
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64
import javax.swing.JComponent
import javax.swing.JFrame
import kotlin.system.exitProcess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Le pack choisi à la construction (`-PpackUrl=…`). `-Dwaterline.manifeste=…` en désigne un autre ;
 * il doit être signé.
 */
internal fun packUrlOrNull(): String? =
    System.getProperty("waterline.manifeste")
        ?: Picture::class.java.getResource("/pack-url.txt")?.readText()?.trim()?.ifEmpty { null }

private fun packUrl(): String = packUrlOrNull()
    ?: error("aucune adresse de pack : construire avec -PpackUrl=… ou lancer avec -Dwaterline.manifeste=…")

private const val LOOK_EVERY_MILLIS = 30_000L
private const val HOLDS_MILLIS = 5_000L
private const val GAME_SHOWS_MILLIS = 10_000L
private val SKIN_PAGE = URI.create("https://www.minecraft.net/fr-fr/msaprofile/mygames/editskin")
private const val FOLLOW_EVERY_MILLIS = 2_000L

fun main() = run { scope ->
    val downloader = Downloader()
    loadedVersion()?.let {
        scope.launch(Dispatchers.IO) {
            delay(HOLDS_MILLIS)
            runCatching { LauncherUpdate.confirm(updateDirectory(), it) }
        }
    }
    createModel(scope, gameDirectory(), OfficialLauncher.forThisMachine(), downloader) {
        PackSource(packUrl(), downloader).read()
    }
}

/**
 * Notre application chez Microsoft (`-PmicrosoftClientId=…`). Tant que Mojang ne l'a pas admise, on
 * construit sans elle, et le jeu s'ouvre par le lanceur officiel.
 */
private fun microsoftClientId(): String? =
    (System.getProperty("waterline.microsoft")
        ?: Picture::class.java.getResource("/microsoft-client-id.txt")?.readText())?.trim()?.ifEmpty { null }

/** La taille prévue ou, sur un petit écran, la plus grande de même forme qui y tienne. */
internal fun windowSize(screen: Rectangle): DpSize {
    val scale = minOf(1f, screen.width / DESIGN_WIDTH.value, screen.height / DESIGN_HEIGHT.value)
    return DpSize(DESIGN_WIDTH * scale, DESIGN_HEIGHT * scale)
}

/** L'écran, sans la barre des tâches. */
private fun availableScreen() = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds

/** Faux quand le système ne sait pas rendre un coin transparent : la fenêtre garde alors ses angles. */
private val roundable by lazy {
    GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice
        .isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT)
}

/**
 * Une fenêtre transparente sur Mac, sans l'option de Compose 1.6 : elle change l'ombre de la fenêtre
 * hors du fil principal, et macOS 15 arrête alors le programme. Ici, Java s'en charge, sur le bon fil.
 * Compose dessine déjà sur un fond transparent : il reste à effacer ce qu'il y a derrière.
 */
private fun seeThrough(window: JFrame) {
    val clear = Color(0, 0, 0, 0)
    fun clean(component: Component) {
        if (component is JComponent) component.isOpaque = false
        component.background = clear
        if (component is Container) component.components.forEach(::clean)
    }
    // Sinon l'ombre garde la forme du rectangle de départ.
    window.rootPane.putClientProperty("Window.shadow", false)
    window.background = clear
    clean(window.rootPane)
}

/** Ouvre la fenêtre sur le modèle donné. Les essais y branchent un pack et un dossier à eux. */
fun run(model: (CoroutineScope) -> LauncherModel) = singleWindowApplication(
    state = WindowState(position = WindowPosition(Alignment.Center), size = windowSize(availableScreen())),
    title = SERVER_NAME,
    icon = BitmapPainter(Picture.Icon),
    undecorated = true,
    transparent = roundable && Os.current() != Os.MACOS,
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

    if (roundable && Os.current() == Os.MACOS) remember { seeThrough(window) }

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
    LaunchedEffect(Unit) {
        while (true) {
            launcher.lookAtPlayer()
            launcher.lookAtPhotos()
            launcher.lookAtTint()
            delay(LOOK_EVERY_MILLIS)
        }
    }
    // Le jeu s'ouvre par-dessus : on se range une fois qu'il est là, et l'on revient avec le joueur.
    LaunchedEffect(launcher.game == Game.Playing) {
        if (launcher.game == Game.Playing) {
            delay(GAME_SHOWS_MILLIS)
            if (launcher.settings.hideWhilePlaying) window.isMinimized = true
        } else if (!closing) {
            window.isMinimized = false
        }
    }
    LauncherWindow(
        launcher.game, launcher.sea, launcher.pack?.links?.pages.orEmpty(),
        Actions(
            play = { launcher.act() },
            copy = { clipboard.setText(AnnotatedString(it.details)) },
            changeSkin = { runCatching { Desktop.getDesktop().browse(SKIN_PAGE) } },
            signIn = { launcher.signIn() },
            signOut = { launcher.signOut() },
            link = { launcher.openSite() },
            change = { launcher.change(it) },
            dye = { launcher.dye(it) },
            draw = { launcher.draw(it) },
            openFolder = { runCatching { Desktop.getDesktop().open(launcher.folder(it).toFile()) } },
            repair = { launcher.repair() },
            leaveMicrosoft = { launcher.leaveMicrosoft() },
            minimize = { window.isMinimized = true },
            close = close),
        launcher.options, launcher.pack?.pack?.notes, launcher.skin, launcher.identity, launcher.photo,
        rounded = roundable,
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
    val icon = "data:image/png;base64," + Base64.getEncoder().encodeToString(Picture.IconBytes)
    val engine = OwnEngine(DirectGame(gameDir.resolve("moteur"), gameDir, downloader))
    val direct = microsoftClientId()?.let {
        MicrosoftDirectPlay(MicrosoftAccount(it, gameDir.resolve("compte-minecraft")), engine)
    }
    return LauncherModel(
        scope, gameDir, readPack, PackInstaller(gameDir, downloader), forge, official, icon, direct,
        Skins(gameDir.resolve("launcher")), machineMemory(), engine,
        Graphics.advised(machineMemory(), Runtime.getRuntime().availableProcessors())) { Desktop.getDesktop().browse(it) }
}

/** La mémoire de la machine, en gigaoctets. */
private fun machineMemory(): Int =
    (ManagementFactory.getOperatingSystemMXBean() as? com.sun.management.OperatingSystemMXBean)
        ?.let { ((it.totalMemorySize + (1L shl 29)) shr 30).toInt() } ?: 8

/** Le jeu du serveur vit à part : les mondes et les mods habituels du joueur n'y sont pas mêlés. */
internal fun gameDirectory(): Path {
    val home = Path.of(System.getProperty("user.home"))
    return when (Os.current()) {
        Os.MACOS -> home.resolve("Library/Application Support/waterline")
        Os.WINDOWS -> Path.of(System.getenv("APPDATA") ?: "$home\\AppData\\Roaming", ".waterline")
        Os.LINUX -> home.resolve(".local/share/waterline")
    }
}
