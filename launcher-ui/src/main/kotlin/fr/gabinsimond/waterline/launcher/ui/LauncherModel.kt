package fr.gabinsimond.waterline.launcher.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import fr.gabinsimond.waterline.launcher.install.PackInstaller
import fr.gabinsimond.waterline.launcher.manifest.PackManifest
import fr.gabinsimond.waterline.launcher.net.DownloadException
import fr.gabinsimond.waterline.launcher.official.GameProfile
import fr.gabinsimond.waterline.launcher.official.OfficialLauncher
import fr.gabinsimond.waterline.launcher.official.OfficialLauncherMissing
import fr.gabinsimond.waterline.launcher.official.ServerList
import fr.gabinsimond.waterline.launcher.plan.hasWork
import fr.gabinsimond.waterline.launcher.server.Account
import fr.gabinsimond.waterline.launcher.server.Harbour
import fr.gabinsimond.waterline.launcher.server.HarbourState
import fr.gabinsimond.waterline.launcher.server.LogEntry
import fr.gabinsimond.waterline.launcher.server.ServerPing
import fr.gabinsimond.waterline.launcher.server.SignInFailed
import fr.gabinsimond.waterline.launcher.server.writePrivately
import java.io.IOException
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val SERVER_NAME = "Rise of Isles"

/** Où en est le jeu sur cette machine. */
sealed interface Game {
    data object Checking : Game
    data object UpToDate : Game
    data object UpdateReady : Game
    data object NotInstalled : Game
    data class Working(val label: String, val done: Int, val total: Int) : Game
    /** Le lanceur Minecraft a la main. */
    data object HandedOver : Game
    data class Blocked(val problem: Problem) : Game
}

/** Ce qu'on sait du serveur. `null` : on ne sait pas, donc on ne dit rien. */
data class Sea(
    val open: Boolean? = null,
    val players: Int? = null,
    val maintenance: Boolean = false,
    val announcement: String? = null,
    val log: List<LogEntry> = emptyList(),
)

/** L'installation de Forge, telle que la fenêtre s'en sert. */
interface Forge {
    fun isInstalled(manifest: PackManifest): Boolean
    fun install(manifest: PackManifest)
}

/**
 * Tout ce que la fenêtre sait faire, sans rien dessiner.
 *
 * Un seul bouton : il installe ce qui manque puis ouvre le jeu, ou réessaie ce qui a échoué. Le
 * joueur n'a pas à savoir laquelle des trois choses est nécessaire.
 */
class LauncherModel(
    private val scope: CoroutineScope,
    private val gameDir: Path,
    private val readPack: () -> PackManifest,
    private val installer: PackInstaller,
    private val forge: Forge,
    private val official: OfficialLauncher,
    private val profileIcon: String,
    private val browse: (URI) -> Unit,
) {
    var game: Game by mutableStateOf(Game.Checking)
        private set
    var sea: Sea by mutableStateOf(Sea())
        private set
    var pack: PackManifest? by mutableStateOf(null)
        private set

    var identity: Identity by mutableStateOf(Identity.Unknown)
        private set

    private var job: Job? = null
    private var signIn: Account.SignIn? = null

    fun check() = work { game = freshness(refreshPack()) }

    fun act() = when (game) {
        is Game.Checking, is Game.Working -> Unit
        is Game.Blocked -> if (pack == null) check() else play()
        else -> play()
    }

    /** Vrai tant que Minecraft descend de nous : finir alors lui couperait le micro. */
    fun isPlaying(): Boolean = official.isPlaying()

    private fun play() = work {
        // Le launcher a pu rester ouvert pendant qu'un pack sortait. Si le serveur ne répond
        // plus, celui qu'on connaît déjà suffit pour partir.
        val manifest = try {
            refreshPack()
        } catch (e: DownloadException) {
            pack ?: throw e
        }

        step = Step.LAUNCH
        if (!io { official.isPresent() }) throw OfficialLauncherMissing()
        io { official.refuseIfOpenElsewhere() }

        step = Step.MODS
        game = Game.Working("Mods", 0, 1)
        io {
            installer.installMods(manifest) { _, done, total -> game = Game.Working("Mods", done, total) }
        }

        step = Step.FORGE
        if (io { !forgeReady(manifest) }) {
            game = Game.Working("Forge, une à trois minutes", 0, 0)
            io {
                forge.install(manifest)
                installer.rememberForge(manifest.forgeVersion)
            }
        }

        step = Step.LAUNCH
        io {
            ServerList.ensure(gameDir, SERVER_NAME, "${manifest.server.host}:${manifest.server.port}")
            official.writeProfile(
                GameProfile(
                    SERVER_NAME, "${manifest.minecraft.version}-forge-${manifest.minecraft.forge}",
                    gameDir, manifest.java.args, profileIcon))
            leavePass(manifest)
            official.open()
        }
        game = Game.HandedOver
    }

    private suspend fun refreshPack(): PackManifest {
        step = Step.PACK
        if (pack == null) game = Game.Checking
        return io { readPack() }.also { pack = it }
    }

    private suspend fun freshness(manifest: PackManifest): Game = io {
        when {
            installer.state.packVersion == 0 -> Game.NotInstalled
            installer.plan(manifest).hasWork() || !forgeReady(manifest) -> Game.UpdateReady
            else -> Game.UpToDate
        }
    }

    private fun forgeReady(manifest: PackManifest) =
        installer.state.forge == manifest.forgeVersion && forge.isInstalled(manifest)

    /** À appeler de temps en temps. La capitainerie d'abord, le serveur lui-même à défaut. */
    suspend fun lookAtSea() {
        val manifest = pack ?: return
        sea = io {
            val harbour = manifest.links.harbour?.let { Harbour(it) }
            val state = harbour?.state() ?: HarbourState()
            // « Fermé » peut vouloir dire que le jeu ne lui parle pas encore : le serveur tranche.
            val ping = if (state.ouvert != true) {
                ServerPing.ask(manifest.server.host, manifest.server.port)
            } else {
                null
            }
            Sea(
                open = state.ouvert == true || ping != null,
                players = if (state.ouvert == true) state.joueurs else ping?.players,
                maintenance = state.maintenance,
                announcement = state.annonce?.texte,
                log = harbour?.log().orEmpty())
        }
    }

    // ---- le compte Discord, jamais nécessaire pour jouer

    private val account: Account?
        get() = pack?.links?.harbour?.let { Account(it, gameDir.resolve("compte")) }

    /** Laisse au jeu de quoi relier Minecraft à ce compte. Rien de tout cela n'empêche de jouer. */
    private fun leavePass(manifest: PackManifest) {
        val file = gameDir.resolve("waterline-passe")
        try {
            Files.deleteIfExists(file)
            account?.pass()?.let { writePrivately(file, "${manifest.server.host}:${manifest.server.port}\n$it\n") }
        } catch (e: IOException) {
            // Capitainerie muette : il restera /lier, ou la prochaine fois.
        }
    }

    /** À appeler de temps en temps : le compte a pu être relié à Minecraft sur le site. */
    suspend fun lookAtAccount() {
        val account = account ?: return
        if (signIn != null) return
        val seen = try {
            io { account.member() }?.let { Identity.In(it) } ?: Identity.Out((identity as? Identity.Out)?.trouble)
        } catch (e: IOException) {
            return // la capitainerie se tait : on garde ce qu'on savait
        }
        if (signIn == null) identity = seen
    }

    /** Ouvre le navigateur et attend son retour. Un second appel abandonne le premier. */
    fun signIn() {
        val account = account ?: return
        signIn?.close()
        val mine = account.SignIn()
        signIn = mine
        identity = Identity.SigningIn
        scope.launch {
            val result = try {
                io {
                    browse(mine.page)
                    Identity.In(mine.use { it.await() })
                }
            } catch (e: SignInFailed) {
                Identity.Out(e.message)
            } catch (e: IOException) {
                Identity.Out("La connexion n'a pas abouti. Recommence.")
            }
            if (signIn === mine) {
                signIn = null
                identity = result
            }
        }
    }

    fun signOut() {
        val account = account ?: return
        identity = Identity.Out()
        scope.launch { io { account.signOut() } }
    }

    /** Relier Minecraft se fait sur le site : c'est la même session Discord. */
    fun openSite() {
        account?.let { account -> scope.launch { io { runCatching { browse(account.sitePage) } } } }
    }

    private var step = Step.PACK

    private fun work(block: suspend () -> Unit) {
        if (job?.isActive == true) return
        job = scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                game = Game.Blocked(Problem.of(e, step))
            }
        }
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    private val PackManifest.forgeVersion get() = "${minecraft.version}-${minecraft.forge}"
}
