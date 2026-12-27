package fr.gabinsimond.waterline.launcher.official

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.file.Files
import java.nio.file.Path

/**
 * Inscrit le serveur dans la liste multijoueur du jeu.
 *
 * Seulement si la liste n'existe pas encore : ensuite elle appartient au joueur. Le fichier est
 * un NBT sans compression, réduit ici aux trois étiquettes dont on a besoin.
 */
object ServerList {

    private const val END = 0
    private const val STRING = 8
    private const val LIST = 9
    private const val COMPOUND = 10

    fun ensure(gameDir: Path, name: String, address: String) {
        val file = gameDir.resolve("servers.dat")
        if (Files.exists(file)) {
            return
        }
        Files.createDirectories(gameDir)
        Files.write(file, encode(name, address))
    }

    fun encode(name: String, address: String): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).run {
            writeByte(COMPOUND); writeUTF("")
            writeByte(LIST); writeUTF("servers"); writeByte(COMPOUND); writeInt(1)
            writeByte(STRING); writeUTF("name"); writeUTF(name)
            writeByte(STRING); writeUTF("ip"); writeUTF(address)
            writeByte(END)
            writeByte(END)
        }
        return bytes.toByteArray()
    }
}
