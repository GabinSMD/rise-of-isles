package fr.gabinsimond.waterline.launcher.install

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.zip.ZipInputStream

/**
 * Déballe une archive dans un répertoire.
 *
 * Les entrées sont contrôlées avant écriture : une archive dont une entrée s'appelle
 * `../../.bashrc` écrirait hors du répertoire cible. C'est la même faille que celle du nom de
 * fichier du manifeste, sous un autre déguisement, et elle porte un nom — « zip slip ».
 */
object Unzip {

    /** Extensions des bibliothèques compilées, par système. */
    private val NATIVE_SUFFIXES = listOf(".dylib", ".jnilib", ".so", ".dll")

    /**
     * Extrait les seules bibliothèques compilées, **à plat**.
     *
     * Les jars de natives de LWJGL rangent leurs binaires en profondeur —
     * `macos/x64/org/lwjgl/liblwjgl.dylib` — et déposent à côté des fichiers `.sha1` et `.git`
     * qui ne servent à rien ici. Or la JVM ne fouille pas : `-Djava.library.path` désigne un
     * répertoire, et elle y cherche les fichiers directement. Reproduire l'arborescence donne
     * un répertoire bien rempli où LWJGL ne trouve rien, et un plantage au premier lancement
     * qui n'accuse aucun coupable.
     */
    fun nativesInto(archive: Path, targetDir: Path) {
        Files.createDirectories(targetDir)

        ZipInputStream(Files.newInputStream(archive)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) {
                    continue
                }
                val name = entry.name.substringAfterLast('/')
                if (NATIVE_SUFFIXES.none { name.endsWith(it) }) {
                    continue
                }
                Files.copy(zip, targetDir.resolve(name), StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }

    fun into(archive: Path, targetDir: Path) {
        Files.createDirectories(targetDir)
        val root = targetDir.toAbsolutePath().normalize()

        ZipInputStream(Files.newInputStream(archive)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory || entry.name.startsWith("META-INF/")) {
                    continue
                }
                val destination = root.resolve(entry.name).normalize()
                require(destination.startsWith(root)) {
                    "entrée d'archive hors du répertoire cible : « ${entry.name} »"
                }
                destination.parent?.let { Files.createDirectories(it) }
                Files.copy(zip, destination, StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }
}
