package fr.gabinsimond.waterline.launcher.install

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Trouve un JRE utilisable pour lancer le jeu.
 *
 * En L2 on se contente de celui qui exécute ce programme, ce qui suffit puisqu'il est déjà en
 * 17. Poser un JRE quand la machine n'en a pas est le travail de L3, où le launcher ne peut plus
 * supposer qu'un développeur a préparé le terrain.
 */
object JavaRuntimeLocator {

    fun locate(requiredMajor: Int): Path {
        val current = Runtime.version().feature()
        if (current != requiredMajor) {
            throw IllegalStateException(
                "Java $requiredMajor est requis, ce programme tourne sous $current")
        }
        return current()
    }

    /** Le Java qui nous exécute, quelle que soit sa version : il suffit à l'installeur Forge. */
    fun current(): Path {
        val binary = if (System.getProperty("os.name").lowercase().contains("win")) {
            "java.exe"
        } else {
            "java"
        }
        val path = Paths.get(System.getProperty("java.home"), "bin", binary)
        if (!Files.isExecutable(path)) {
            throw IllegalStateException("aucun exécutable Java trouvé à $path")
        }
        return path
    }
}
