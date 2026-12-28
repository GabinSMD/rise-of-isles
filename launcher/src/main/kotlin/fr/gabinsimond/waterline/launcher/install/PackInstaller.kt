package fr.gabinsimond.waterline.launcher.install

import fr.gabinsimond.waterline.launcher.manifest.ModEntry
import fr.gabinsimond.waterline.launcher.manifest.PackManifest
import fr.gabinsimond.waterline.launcher.net.Downloader
import fr.gabinsimond.waterline.launcher.plan.Action
import fr.gabinsimond.waterline.launcher.plan.Planner
import fr.gabinsimond.waterline.launcher.state.InstallState
import fr.gabinsimond.waterline.launcher.verify.Digest
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

class DiskFull(val missingBytes: Long) :
    Exception("il manque ${missingBytes / 1_000_000 + 1} Mo sur le disque")

/**
 * Met `mods/` en accord avec le manifeste, d'un bloc.
 *
 * Tout est téléchargé et vérifié dans `staging/` avant que `mods/` ne bouge : une coupure au
 * troisième fichier laisse le pack précédent entier, et ce qui est déjà arrivé ressert au
 * prochain essai.
 */
class PackInstaller(
    private val root: Path,
    private val downloader: Downloader,
) {

    private val modsDir = root.resolve("mods")
    private val stagingDir = root.resolve("staging")
    private val statePath = root.resolve("waterline-state.json")

    val state: InstallState get() = InstallState.read(statePath)

    fun plan(manifest: PackManifest): List<Action> =
        Planner.plan(manifest, Digest.inventory(modsDir), state)

    /** @param onFile nom du fichier en cours, combien sont faits, combien en tout */
    fun installMods(manifest: PackManifest, onFile: (String, Int, Int) -> Unit = { _, _, _ -> }) {
        val before = state
        val actions = plan(manifest)
        val wanted = actions.mapNotNull { it.wantedMod() }

        Files.createDirectories(stagingDir)
        checkRoom(wanted.sumOf { it.size })
        wanted.forEachIndexed { index, mod ->
            onFile(mod.file, index, wanted.size)
            downloader.download(mod.url, stagingDir.resolve(mod.file), expectedSha256 = mod.sha256)
        }

        // Avant de bouger quoi que ce soit : si l'on est coupé pendant la bascule, le prochain
        // passage doit encore savoir que ces fichiers sont à nous.
        val names = manifest.mods.map { it.file }.toSet()
        InstallState.write(statePath, before.copy(files = before.files + names))

        Files.createDirectories(modsDir)
        for (mod in wanted) {
            Files.move(
                stagingDir.resolve(mod.file), modsDir.resolve(mod.file),
                StandardCopyOption.REPLACE_EXISTING)
        }
        for (action in actions.filterIsInstance<Action.Remove>()) {
            Files.deleteIfExists(modsDir.resolve(action.file))
        }
        InstallState.write(
            statePath, before.copy(packVersion = manifest.pack.version, files = names))
    }

    /** À n'appeler qu'une fois l'installeur Forge allé au bout. */
    fun rememberForge(version: String?) =
        InstallState.write(statePath, state.copy(forge = version))

    fun rememberEngine(version: String?) =
        InstallState.write(statePath, state.copy(engine = version))

    private fun checkRoom(needed: Long) {
        val free = Files.getFileStore(root).usableSpace
        if (free < needed) {
            throw DiskFull(needed - free)
        }
    }

    private fun Action.wantedMod(): ModEntry? = when (this) {
        is Action.Download -> mod
        is Action.Replace -> mod
        is Action.Keep, is Action.Leave, is Action.Remove -> null
    }
}
