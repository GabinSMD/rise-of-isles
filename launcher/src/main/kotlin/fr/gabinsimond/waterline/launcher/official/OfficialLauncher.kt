package fr.gabinsimond.waterline.launcher.official

import fr.gabinsimond.waterline.launcher.launch.withMemory
import fr.gabinsimond.waterline.launcher.mojang.Os
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** Le lanceur Minecraft n'est pas là, ou n'a jamais été ouvert. */
class OfficialLauncherMissing : Exception("le lanceur Minecraft n'a pas été trouvé")

/** Il tourne déjà, ouvert par un autre que nous. */
class OfficialLauncherAlreadyOpen : Exception("le lanceur Minecraft est déjà ouvert")

/** Son fichier de profils n'a pas la forme attendue : on n'y touche pas. */
class OfficialProfilesUnreadable(file: Path) : Exception("profils illisibles : $file")

/** Ce que le joueur trouvera dans la liste des installations du lanceur Minecraft. */
data class GameProfile(
    val name: String,
    val versionId: String,
    val gameDir: Path,
    val javaArgs: List<String>,
    val icon: String,
    /** La mémoire choisie dans nos réglages, comme « 6G ». `null` : on laisse ce qu'il y a. */
    val memory: String? = null,
)

/**
 * Passe la main au lanceur Minecraft, qui connaît déjà le compte du joueur.
 *
 * On lui ajoute une installation, une seule, et on ne touche à rien d'autre : les siennes, ses
 * réglages et ses mondes restent comme ils étaient. Le jour où le launcher saura ouvrir une
 * session Microsoft lui-même, cette classe disparaît sans que le reste bouge.
 *
 * @param program sur Mac, le programme du lanceur Minecraft, à démarrer nous-mêmes. macOS accorde le
 * micro à l'application dont descend le jeu, et le lanceur Minecraft ne le demande pas : ouvert à
 * part, il rend le joueur muet sans rien dire (MCL-19889).
 * @param names sur Windows, les programmes du lanceur Minecraft. Déjà ouvert, il ne relit pas ses
 * installations : la nôtre n'y apparaîtrait pas.
 */
class OfficialLauncher(
    val dir: Path,
    private val openCommands: List<List<String>>,
    private val program: Path? = null,
    private val names: Set<String> = emptySet(),
) {

    @Volatile
    private var started: Process? = null

    /** Le lanceur démarré par nous, et tout ce qui en descend : le jeu lui survit parfois. */
    private val ours = mutableSetOf<ProcessHandle>()

    /** Le lanceur du Microsoft Store tient ses profils dans un fichier à part. */
    private val profileFiles: List<Path>
        get() = listOf("launcher_profiles.json", "launcher_profiles_microsoft_store.json")
            .map { dir.resolve(it) }
            .filter { Files.isRegularFile(it) }

    fun isPresent(): Boolean = profileFiles.isNotEmpty()

    fun writeProfile(profile: GameProfile, now: Instant = Instant.now()) {
        val files = profileFiles
        if (files.isEmpty()) {
            throw OfficialLauncherMissing()
        }
        // Tout lire avant de rien écrire : un fichier illisible ne doit pas laisser l'autre modifié.
        for ((file, profiles) in files.map { it to merge(profilesIn(it), profile, now) }) {
            save(file, profiles)
        }
    }

    /**
     * Fait [work], puis remet la liste des installations comme elle était. L'installeur Forge y
     * laisse la sienne, « forge », qui ouvrirait le jeu sans nos mods et prêterait à confusion. Si
     * le joueur en avait déjà une de ce nom, il en change l'icône et la version.
     */
    fun keepingInstallations(work: () -> Unit) {
        val before = profileFiles.associateWith { profilesIn(it) }
        work()
        for ((file, profiles) in before) {
            if (profilesIn(file) != profiles) {
                save(file, profiles)
            }
        }
    }

    private fun document(file: Path): JsonObject = try {
        json.parseToJsonElement(Files.readString(file)).jsonObject
    } catch (e: Exception) {
        throw OfficialProfilesUnreadable(file)
    }

    private fun profilesIn(file: Path): JsonObject =
        (document(file)["profiles"] ?: JsonObject(emptyMap())) as? JsonObject
            ?: throw OfficialProfilesUnreadable(file)

    private fun save(file: Path, profiles: JsonObject) {
        val content = json.encodeToString(
            JsonObject.serializer(), JsonObject(document(file) + ("profiles" to profiles)))
        val temp = Files.createTempFile(dir, ".profils-", ".part")
        try {
            Files.writeString(temp, content)
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    private fun merge(profiles: JsonObject, profile: GameProfile, now: Instant): JsonObject {
        // Le joueur a pu régler son installation, la mémoire par exemple : ses choix restent.
        val previous = profiles[PROFILE_KEY] as? JsonObject ?: JsonObject(emptyMap())
        val defaults = mapOf(
            "created" to JsonPrimitive(now.toString()),
            "javaArgs" to JsonPrimitive(profile.javaArgs.joinToString(" ")))
        val ours = mapOf(
            "name" to JsonPrimitive(profile.name),
            "type" to JsonPrimitive("custom"),
            // Le lanceur ouvre sur l'installation utilisée en dernier.
            "lastUsed" to JsonPrimitive(now.toString()),
            "lastVersionId" to JsonPrimitive(profile.versionId),
            "gameDir" to JsonPrimitive(profile.gameDir.toString()),
            "icon" to JsonPrimitive(profile.icon))
        val merged = defaults + previous + ours
        val memory = profile.memory?.let { chosen ->
            val args = (merged["javaArgs"] as? JsonPrimitive)?.content.orEmpty().split(' ').filter { it.isNotEmpty() }
            mapOf("javaArgs" to JsonPrimitive(args.withMemory(chosen).joinToString(" ")))
        }.orEmpty()
        return JsonObject(profiles + (PROFILE_KEY to JsonObject(merged + memory)))
    }

    /** Essaie chaque façon connue d'ouvrir le lanceur, jusqu'à la première qui marche. */
    fun open() {
        // Le jeu seul ne suffit pas : un lanceur rouvert par macOS ne descendrait plus de nous.
        if (program != null && Files.isExecutable(program) && started?.isAlive != true) {
            refuseIfOpenElsewhere()
            if (opens(listOf(program.toString()))) return
            System.err.println("$program ne démarre pas : ouvert autrement, il laissera le vocal muet")
        }
        // Le nôtre tourne déjà : ces commandes le ramènent devant.
        if (openCommands.none { opens(it) }) {
            throw OfficialLauncherMissing()
        }
    }

    /**
     * Un lanceur déjà ouvert garderait la main : ni notre installation, ni le micro n'y seraient.
     * Sans micro en jeu, il ne gêne pas s'il connaît déjà [versionId].
     */
    fun refuseIfOpenElsewhere(versionId: String? = null) {
        if (started?.isAlive == true) return
        val updated = dir.resolve("launcher").toString() + "/"
        val open = ProcessHandle.allProcesses().anyMatch { process ->
            val command = process.info().command().orElse("")
            if (program == null) {
                command.substringAfterLast('\\').lowercase() in names
            } else {
                !isOurs(process) && (command == program.toString() || command.startsWith(updated))
            }
        }
        if (open && (program != null || !knows(versionId))) throw OfficialLauncherAlreadyOpen()
    }

    private fun knows(versionId: String?): Boolean = profileFiles.all { file ->
        val ours = profilesIn(file)[PROFILE_KEY] as? JsonObject
        ours != null && (ours["lastVersionId"] as? JsonPrimitive)?.content == versionId
    }

    /**
     * Le lanceur que nous avons démarré, ou son jeu, tourne-t-il encore ? À demander régulièrement :
     * c'est ainsi que l'on connaît le jeu avant que le lanceur ne se ferme.
     */
    @Synchronized
    fun isPlaying(): Boolean {
        ours += ours.flatMap { it.descendants().toList() }
        ours.removeIf { !it.isAlive }
        return ours.isNotEmpty()
    }

    @Synchronized
    private fun isOurs(process: ProcessHandle) = process in ours

    @Synchronized
    private fun follow(process: Process) {
        started = process
        ours += process.toHandle()
    }

    private fun opens(command: List<String>): Boolean = try {
        val process = ProcessBuilder(command)
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .start()
        if (command.first() == program?.toString()) follow(process)
        // `open` et `explorer` rendent la main tout de suite ; un lanceur qui reste ouvert a réussi.
        // `explorer` répond 1 même quand tout va bien : son code ne dit rien.
        !process.waitFor(3, TimeUnit.SECONDS) || process.exitValue() == 0 ||
            command.first() == "explorer.exe"
    } catch (e: java.io.IOException) {
        false
    }

    companion object {
        const val PROFILE_KEY = "rise-of-isles"

        private val json = Json { prettyPrint = true }

        fun forThisMachine(): OfficialLauncher {
            val home = Path.of(System.getProperty("user.home"))
            return when (Os.current()) {
                Os.MACOS -> OfficialLauncher(
                    home.resolve("Library/Application Support/minecraft"),
                    listOf(listOf("open", "-a", "Minecraft")),
                    listOf(Path.of("/Applications"), home.resolve("Applications"))
                        .map { it.resolve("Minecraft.app/Contents/MacOS/launcher") }
                        .firstOrNull { Files.isExecutable(it) })
                Os.WINDOWS -> {
                    val programs = System.getenv("ProgramFiles(x86)") ?: "C:\\Program Files (x86)"
                    OfficialLauncher(
                        Path.of(System.getenv("APPDATA") ?: "$home\\AppData\\Roaming", ".minecraft"),
                        listOf(
                            listOf("$programs\\Minecraft Launcher\\MinecraftLauncher.exe"),
                            listOf("explorer.exe", "shell:AppsFolder\\$STORE_APP")),
                        // Le premier vient du site de Minecraft, le second du Microsoft Store.
                        names = setOf("minecraftlauncher.exe", "minecraft.exe"))
                }
                Os.LINUX -> OfficialLauncher(
                    home.resolve(".minecraft"), listOf(listOf("minecraft-launcher")))
            }
        }

        private const val STORE_APP = "Microsoft.4297127D64EC6_8wekyb3d8bbwe!Minecraft"
    }
}
