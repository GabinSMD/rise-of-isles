package fr.gabinsimond.waterline.launcher.tool

import fr.gabinsimond.waterline.launcher.manifest.ManifestException
import fr.gabinsimond.waterline.launcher.manifest.ManifestReader
import fr.gabinsimond.waterline.launcher.manifest.PackManifest
import fr.gabinsimond.waterline.launcher.verify.Digest
import fr.gabinsimond.waterline.launcher.verify.ManifestSignature
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlinx.serialization.json.Json

/**
 * Outillage du développeur : fabriquer un manifeste, le signer, produire une paire de clés.
 *
 * Il ne tourne jamais chez un joueur. Sa raison d'être est d'ôter à la main la seule partie du
 * manifeste qu'on ne peut pas écrire soi-même sans se tromper : les empreintes et les tailles.
 * Un manifeste dont les empreintes sont fausses produit un launcher qui retélécharge tout à
 * chaque lancement, en silence.
 */
object ManifestTool {

    private val json = Json { prettyPrint = true; encodeDefaults = true }

    /**
     * Recalcule `sha256` et `size` de chaque mod à partir du fichier de même nom trouvé dans
     * [filesDir], de même pour le launcher s'il y est, et rend le manifeste réécrit. Tout le reste est conservé.
     */
    fun stamp(manifestJson: String, filesDir: Path): String {
        val manifest = ManifestReader.read(manifestJson.toByteArray())

        val stamped = manifest.mods.map { mod ->
            val path = filesDir.resolve(mod.file)
            if (!Files.isRegularFile(path)) {
                throw ManifestException("fichier introuvable pour l'empreinte : « ${mod.file} »")
            }
            mod.copy(sha256 = Digest.sha256(path), size = Files.size(path))
        }

        // Un pack sort plus souvent qu'un launcher : sans nouveau jar dans le lot, l'annonce reste la même.
        val launcher = manifest.launcher?.let { release ->
            release.copy(files = release.files.mapValues { (_, file) ->
                val path = filesDir.resolve(file.url.substringAfterLast('/'))
                if (Files.isRegularFile(path)) {
                    file.copy(sha256 = Digest.sha256(path), size = Files.size(path))
                } else {
                    file
                }
            })
        }

        return json.encodeToString(PackManifest.serializer(), manifest.copy(mods = stamped, launcher = launcher))
    }

    @JvmStatic
    fun main(args: Array<String>) {
        if (args.isEmpty()) {
            usage()
            return
        }
        when (args[0]) {
            "keygen" -> {
                require(args.size == 2) { "usage : keygen <répertoire>" }
                val dir = Paths.get(args[1])
                Files.createDirectories(dir)
                val (priv, pub) = ManifestSignature.generateKeyPair()
                Files.write(dir.resolve("manifest-key.priv"), priv)
                Files.write(dir.resolve("manifest-key.pub"), pub)
                println("clés écrites dans $dir — manifest-key.priv ne quitte jamais cette machine")
            }

            "stamp" -> {
                require(args.size == 3) { "usage : stamp <manifest.json> <répertoire-des-jars>" }
                val manifest = Paths.get(args[1])
                val output = stamp(Files.readString(manifest), Paths.get(args[2]))
                Files.writeString(manifest, output)
                println("empreintes et tailles inscrites dans $manifest")
            }

            "sign" -> {
                require(args.size == 4) { "usage : sign <manifest.json> <clé-privée> <sortie.sig>" }
                val payload = Files.readAllBytes(Paths.get(args[1]))
                val key = Files.readAllBytes(Paths.get(args[2]))
                Files.write(Paths.get(args[3]), ManifestSignature.sign(payload, key))
                println("signature écrite dans ${args[3]}")
            }

            else -> usage()
        }
    }

    private fun usage() {
        println(
            """
            Usage :
              keygen <répertoire>                          produit une paire de clés ed25519
              stamp  <manifest.json> <répertoire-des-jars> inscrit empreintes et tailles
              sign   <manifest.json> <clé-privée> <sortie> signe le manifeste
            """.trimIndent())
    }
}
