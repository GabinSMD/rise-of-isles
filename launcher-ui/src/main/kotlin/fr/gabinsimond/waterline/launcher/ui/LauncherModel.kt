package fr.gabinsimond.waterline.launcher.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import fr.gabinsimond.waterline.launcher.LauncherVersion
import fr.gabinsimond.waterline.launcher.install.PackInstaller
import fr.gabinsimond.waterline.launcher.launch.GameCrashed
import fr.gabinsimond.waterline.launcher.launch.memoryGigabytes
import fr.gabinsimond.waterline.launcher.manifest.PackManifest
import fr.gabinsimond.waterline.launcher.net.DownloadException
import fr.gabinsimond.waterline.launcher.official.GameProfile
import fr.gabinsimond.waterline.launcher.microsoft.Session
import fr.gabinsimond.waterline.launcher.official.OfficialLauncher
import fr.gabinsimond.waterline.launcher.official.OfficialLauncherMissing
import fr.gabinsimond.waterline.launcher.official.ServerList
import fr.gabinsimond.waterline.launcher.plan.hasWork
import fr.gabinsimond.waterline.launcher.server.Account
import fr.gabinsimond.waterline.launcher.server.CaptainCard
import fr.gabinsimond.waterline.launcher.server.Harbour
import fr.gabinsimond.waterline.launcher.server.HarbourState
import fr.gabinsimond.waterline.launcher.server.HousePass
import fr.gabinsimond.waterline.launcher.server.HouseRefused
import fr.gabinsimond.waterline.launcher.server.Isle
import fr.gabinsimond.waterline.launcher.server.LogEntry
import fr.gabinsimond.waterline.launcher.server.ServerPing
import fr.gabinsimond.waterline.launcher.server.SignInFailed
import fr.gabinsimond.waterline.launcher.server.Skin
import fr.gabinsimond.waterline.launcher.server.Skins
import fr.gabinsimond.waterline.launcher.server.writePrivately
import fr.gabinsimond.waterline.launcher.state.Graphics
import fr.gabinsimond.waterline.launcher.state.Settings
import fr.gabinsimond.waterline.launcher.state.Tint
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
    /** Le navigateur est ouvert sur la page de Microsoft. */
    data object SigningIn : Game
    /** Le jeu tourne, ouvert par nous. */
    data object Playing : Game
    /** Le lanceur Minecraft a la main. */
    data object HandedOver : Game
    /** Le jeu s'ouvre avec le vrai compte Minecraft, une fois, pour ouvrir le compte maison. */
    data object Proving : Game
    data class Blocked(val problem: Problem) : Game
}

/** Ce qu'on sait du serveur. `null` : on ne sait pas, donc on ne dit rien. */
data class Sea(
    val open: Boolean? = null,
    val players: Int? = null,
    val maintenance: Boolean = false,
    val announcement: String? = null,
    val log: List<LogEntry> = emptyList(),
    val isles: List<Isle> = emptyList(),
    val captain: CaptainCard? = null,
    /** Le prochain événement qui donne une heure où venir. */
    val meeting: LogEntry? = null,
)

/** L'installation de Forge, telle que la fenêtre s'en sert. */
interface Forge {
    fun isInstalled(manifest: PackManifest): Boolean
    fun install(manifest: PackManifest)
}

/** Les dossiers que le joueur peut avoir envie d'ouvrir. */
enum class Folder(val label: String, val path: String) {
    SCREENSHOTS("Captures d'écran", "screenshots"), GAME("Dossier du jeu", "."), LOGS("Journaux", "logs"),
}

/** Ce que montre l'écran des réglages. [direct] : le launcher ouvre lui-même le jeu. */
data class Options(
    val settings: Settings,
    val advised: Int,
    val most: Int,
    val direct: Boolean = false,
    val microsoft: String? = null,
    val versions: String = "",
    /** Le niveau d'image qui va à cet ordinateur. */
    val suited: Graphics = Graphics.EQUILIBRE,
)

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
    private val direct: DirectPlay? = null,
    private val skins: Skins? = null,
    private val machineMemory: Int = 8,
    private val engine: Engine? = direct,
    private val suited: Graphics = Graphics.EQUILIBRE,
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

    var skin: Skin? by mutableStateOf(null)
        private set

    var photo: Photo? by mutableStateOf(null)
        private set

    private val settingsFile = gameDir.resolve("reglages.json")
    var settings: Settings by mutableStateOf(Settings.read(settingsFile))
        private set

    private var microsoft: String? by mutableStateOf(direct?.lastName)

    val options: Options
        get() {
            val most = Settings.mostMemory(machineMemory)
            val whole = pack?.java?.args?.memoryGigabytes() ?: 4
            val asked = if (settings.graphics == Graphics.LEGER) minOf(whole, Graphics.memory(machineMemory)) else whole
            return Options(
                settings, asked.coerceAtMost(most), most, direct != null, microsoft,
                "Launcher ${LauncherVersion.CURRENT}" + (pack?.let { ", pack ${it.pack.version}" } ?: ""), suited)
        }

    private var job: Job? = null
    @Volatile
    private var running: Process? = null
    private var signIn: Account.SignIn? = null

    fun check() = work { game = freshness(refreshPack()) }

    fun act() = when (game) {
        is Game.Checking, is Game.Working, Game.Playing -> Unit
        Game.SigningIn -> direct?.giveUp() ?: Unit
        is Game.Blocked -> if (pack == null) check() else play()
        else -> play()
    }

    /** Vrai tant que Minecraft descend de nous : finir alors lui couperait le micro. */
    fun isPlaying(): Boolean = official.isPlaying() || running?.isAlive == true

    private fun play() = work {
        // Première fois sur cet ordinateur : autant commencer par ce qui lui va, et ne pas télécharger le reste.
        if (settings.graphics == null && !io { Graphics.isSet(gameDir) }) {
            change(settings.copy(graphics = suited))
            io { runCatching { suited.write(gameDir) } }
        }
        // Le launcher a pu rester ouvert pendant qu'un pack sortait. Si le serveur ne répond
        // plus, celui qu'on connaît déjà suffit pour partir.
        val manifest = try {
            refreshPack()
        } catch (e: DownloadException) {
            pack?.let { mine(it) } ?: throw e
        }

        // Tant que le pack ne le demande pas, le serveur ne connaît que Mojang : on prépare seulement la preuve.
        step = Step.LAUNCH
        if (account != null) game = Game.Working("On vérifie votre compte", 0, 0)
        val house = io { house(manifest) }
        if (house is HousePass.Ready && manifest.server.houseAccounts && engine != null) {
            return@work playGame(engine, manifest, house.session, settings, manifest.links.harbour)
        }
        val proof = (house as? HousePass.ToProve)?.secret
        if (direct != null) playDirectly(direct, manifest, proof) else handOver(manifest, proof)
    }

    private fun house(manifest: PackManifest): HousePass? {
        val needed = manifest.server.houseAccounts
        return try {
            account?.house() ?: if (needed) throw HouseSignedOut() else null
        } catch (e: HouseRefused) {
            if (needed) throw e else null
        } catch (e: IOException) {
            if (needed) throw HouseUnreachable(e) else null
        }
    }

    /** Tout se passe ici : la session, le jeu entier, puis son démarrage. */
    private suspend fun playDirectly(direct: DirectPlay, manifest: PackManifest, proof: String?) {
        // D'abord le compte : inutile de télécharger un jeu que l'on ne pourra pas ouvrir.
        step = Step.SIGN_IN
        game = Game.Working("On vérifie votre compte", 0, 0)
        val session = io { direct.session() } ?: run {
            game = Game.SigningIn
            io { direct.signIn(browse) } ?: run {
                game = freshness(manifest)
                return
            }
        }
        microsoft = session.name

        // Le serveur n'admet que le compte maison : cette fois-ci, le jeu ne sert qu'à prouver.
        val here = if (manifest.server.houseAccounts) settings.copy(joinServer = false) else settings
        playGame(direct, manifest, session, here, proof = proof)
    }

    private suspend fun playGame(
        engine: Engine, manifest: PackManifest, session: Session, settings: Settings,
        house: String? = null, proof: String? = null,
    ) {
        installMods(manifest)
        step = Step.GAME
        if (!engineReady(manifest)) {
            io {
                engine.install(manifest) { label, done, total -> game = Game.Working(label, done, total) }
                installer.rememberEngine(manifest.forgeVersion)
            }
        }

        step = Step.LAUNCH
        val process = io {
            ServerList.ensure(gameDir, SERVER_NAME, "${manifest.server.host}:${manifest.server.port}")
            leavePass(manifest)
            leaveProof(manifest, proof)
            engine.start(manifest, session, settings.copy(memory = memory(manifest)), house)
        }
        running = process
        game = Game.Playing
        val code = io { process.waitFor() }
        running = null
        // 130, 143 : quelqu'un l'a fermé de l'extérieur. Ce n'est pas une panne.
        if (code != 0 && code != 130 && code != 143) {
            throw GameCrashed(code, io { engine.lastWords() }.replace(session.token, "***"))
        }
        game = freshness(manifest)
    }

    private suspend fun installMods(manifest: PackManifest) {
        step = Step.MODS
        game = Game.Working("Mods", 0, 1)
        io {
            installer.installMods(manifest) { _, done, total -> game = Game.Working("Mods", done, total) }
        }
    }

    /** Sans application admise par Mojang, le lanceur officiel garde le dernier clic. */
    private suspend fun handOver(manifest: PackManifest, proof: String?) {
        step = Step.LAUNCH
        if (!io { official.isPresent() }) throw OfficialLauncherMissing()
        val version = "${manifest.minecraft.version}-forge-${manifest.minecraft.forge}"
        io { official.refuseIfOpenElsewhere(version) }

        installMods(manifest)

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
                    SERVER_NAME, version, gameDir, manifest.java.args, profileIcon,
                    memory(manifest)?.let { "${it}G" }))
            leavePass(manifest)
            leaveProof(manifest, proof)
            official.open()
        }
        game = if (manifest.server.houseAccounts) Game.Proving else Game.HandedOver
    }

    /** Le pack de ce joueur-ci. */
    private fun mine(whole: PackManifest) = whole.with(extras = settings.graphics?.extras ?: true)

    /**
     * Ce qu'il faut imposer. `null` : rien, le pack et le lanceur officiel gardent leur valeur. Après un choix d'image on
     * impose toujours : revenu de Léger, le joueur resterait sinon avec la petite mémoire inscrite avant.
     */
    private fun memory(manifest: PackManifest): Int? = settings.memory
        ?: options.advised.takeIf { settings.graphics != null || it < (manifest.java.args.memoryGigabytes() ?: 0) }

    private suspend fun refreshPack(): PackManifest {
        step = Step.PACK
        if (pack == null) game = Game.Checking
        return mine(io { readPack() }.also { pack = it })
    }

    private suspend fun freshness(manifest: PackManifest): Game = io {
        when {
            installer.state.packVersion == 0 -> Game.NotInstalled
            installer.plan(manifest).hasWork() || !gameReady(manifest) -> Game.UpdateReady
            else -> Game.UpToDate
        }
    }

    private fun gameReady(manifest: PackManifest) =
        ownEngine(manifest) && engineReady(manifest) || direct == null && forgeReady(manifest)

    /** Le jeu s'ouvre-t-il par nous ? Avec un compte maison, le lanceur officiel ne sert qu'à la preuve. */
    private fun ownEngine(manifest: PackManifest) =
        direct != null || engine != null && manifest.server.houseAccounts &&
            // Ni l'un ni l'autre : une réparation a échoué en route, ou rien n'est encore posé.
            (installer.state.engine != null || installer.state.forge == null)

    private fun engineReady(manifest: PackManifest) = installer.state.engine == manifest.forgeVersion

    private fun forgeReady(manifest: PackManifest) =
        installer.state.forge == manifest.forgeVersion && forge.isInstalled(manifest)

    /** À appeler de temps en temps. La capitainerie d'abord, le serveur lui-même à défaut. */
    suspend fun lookAtSea() {
        val manifest = pack ?: return
        val player = skin?.name
        sea = io {
            val harbour = manifest.links.harbour?.let { Harbour(it) }
            val state = harbour?.state() ?: HarbourState()
            // « Fermé » peut vouloir dire que le jeu ne lui parle pas encore : le serveur tranche.
            val ping = if (state.ouvert != true) {
                ServerPing.ask(manifest.server.host, manifest.server.port)
            } else {
                null
            }
            val log = harbour?.log().orEmpty()
            val now = System.currentTimeMillis()
            Sea(
                open = state.ouvert == true || ping != null,
                players = if (state.ouvert == true) state.joueurs else ping?.players,
                maintenance = state.maintenance,
                announcement = state.annonce?.texte,
                log = log,
                isles = harbour?.isles().orEmpty(),
                captain = player?.let { harbour?.captain(it) },
                meeting = log.filter { (it.rendezvous ?: 0) > now }.minByOrNull { it.rendezvous!! })
        }
    }

    // ---- le personnage et les réglages

    private var asked: String? = null
    private var tries = 0

    /** À appeler de temps en temps. Mojang n'est interrogé qu'une fois par nom, trois s'il se tait. */
    suspend fun lookAtPlayer() {
        val skins = skins ?: return
        val name = microsoft ?: (identity as? Identity.In)?.member?.capitaine?.nom
            ?: io { Skins.lastPlayer(gameDir) } ?: return
        if (name != asked) {
            asked = name
            tries = 0
            skin = io { skins.remembered(name) }
        }
        if (tries >= 3) return
        val seen = io { skins.ask(name) }
        if (seen == null) tries++ else {
            tries = 3
            skin = seen
        }
    }

    /** La dernière capture d'écran du joueur. Relue seulement quand il y en a une nouvelle. */
    suspend fun lookAtPhotos() {
        val last = io { Photo.last(gameDir.resolve(Folder.SCREENSHOTS.path)) }
        if (last != photo?.file) photo = last?.let { file -> io { Photo.read(file) } }
    }

    /** La couleur a pu changer en jeu. */
    suspend fun lookAtTint() {
        Ink.tint = io { Tint.read(gameDir) }
    }

    fun dye(tint: Tint) {
        Ink.tint = tint
        scope.launch { io { runCatching { Tint.write(gameDir, tint) } } }
    }

    /** Pose ce niveau dans le jeu. Les mods qui vont avec suivent à la prochaine mise à jour, donc au prochain départ. */
    fun draw(chosen: Graphics) {
        change(settings.copy(graphics = chosen))
        scope.launch {
            io { runCatching { chosen.write(gameDir) } }
            if (game == Game.UpToDate || game == Game.UpdateReady) pack?.let { game = freshness(mine(it)) }
        }
    }

    fun change(chosen: Settings) {
        settings = chosen
        scope.launch { io { runCatching { Settings.write(settingsFile, chosen) } } }
    }

    fun folder(folder: Folder): Path = gameDir.resolve(folder.path).normalize().also { Files.createDirectories(it) }

    /** Revérifie chaque fichier au lieu de se fier à ce qu'on a noté. Rien du joueur n'est touché. */
    fun repair() = work {
        val manifest = refreshPack()
        val own = engine.takeIf { io { ownEngine(manifest) } }
        io {
            installer.rememberEngine(null)
            installer.rememberForge(null)
        }
        installMods(manifest)
        step = if (own != null) Step.GAME else Step.FORGE
        io {
            if (own != null) {
                own.install(manifest) { label, done, total -> game = Game.Working(label, done, total) }
                installer.rememberEngine(manifest.forgeVersion)
            } else {
                if (!official.isPresent()) throw OfficialLauncherMissing()
                game = Game.Working("Forge, une à trois minutes", 0, 0)
                forge.install(manifest)
                installer.rememberForge(manifest.forgeVersion)
            }
        }
        game = freshness(manifest)
    }

    fun leaveMicrosoft() {
        microsoft = null
        scope.launch { io { direct?.signOut() } }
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

    /** De quoi prouver une fois, depuis le jeu, que ce Minecraft a été acheté : la capitainerie, puis le secret. */
    private fun leaveProof(manifest: PackManifest, proof: String?) {
        val file = gameDir.resolve("waterline-preuve")
        try {
            Files.deleteIfExists(file)
            proof?.let { writePrivately(file, "${manifest.links.harbour}\n$it\n") }
        } catch (e: IOException) {
            if (manifest.server.houseAccounts) throw e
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
        if (seen is Identity.In) agreeOnTint(account, Tint.of(seen.member.couleur))
    }

    /**
     * La même couleur partout : le dernier choix gagne. [agreed] retient celle que les deux côtés avaient, ce qui dit
     * lequel a changé depuis : ici ou en jeu, on l'envoie au compte ; au panel, on la prend.
     */
    private suspend fun agreeOnTint(account: Account, theirs: Tint?) {
        val agreed = gameDir.resolve("waterline-couleur")
        try {
            io {
                val before = runCatching { Tint.of(Files.readString(agreed).trim()) }.getOrNull()
                val mine = Tint.read(gameDir)
                val kept = if (theirs == null || before != null && mine != before) mine else theirs
                if (kept != theirs) account.dye(kept)
                // Le jeu ouvert garde la sienne, et la réécrirait par-dessus : ce sera pour son retour.
                if (kept != mine) { if (isPlaying()) return@io else Tint.write(gameDir, kept) }
                if (kept != before) Files.writeString(agreed, kept.key)
            }
        } catch (e: IOException) {
            return // au prochain passage
        }
        lookAtTint()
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
                Identity.Out("La connexion n'a pas abouti. Recommencez.")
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
