package fr.gabinsimond.waterline.launcher.verify

import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import kotlin.io.path.isRegularFile
import kotlin.io.path.name

/**
 * Empreintes SHA-256.
 *
 * C'est ce qui donne son sens à « conforme » dans tout le launcher : un fichier n'est pas jugé
 * sur son nom mais sur son contenu. Un jar tronqué par une coupure réseau porte le bon nom et
 * sera pourtant remplacé.
 */
object Digest {

    private const val BUFFER = 64 * 1024

    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes)
        .toHex()

    /** Lit en flux : un jar de VS2 fait 27 Mo, on ne le charge pas en mémoire pour rien. */
    fun sha256(path: Path): String {
        val digest = MessageDigest.getInstance("SHA-256")
        Files.newInputStream(path).use { input ->
            val buffer = ByteArray(BUFFER)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().toHex()
    }

    /**
     * Empreintes des fichiers ordinaires d'un répertoire, sans descendre dans les
     * sous-répertoires. Un répertoire absent rend une carte vide : c'est le cas d'une
     * installation vierge, pas une erreur.
     */
    fun inventory(dir: Path): Map<String, String> {
        if (!Files.isDirectory(dir)) {
            return emptyMap()
        }
        Files.list(dir).use { stream ->
            return stream.filter { it.isRegularFile() }
                .toList()
                .associate { it.name to sha256(it) }
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
