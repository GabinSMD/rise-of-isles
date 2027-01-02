package fr.gabinsimond.waterline.launcher.manifest

import fr.gabinsimond.waterline.launcher.LauncherVersion
import java.net.URI
import java.net.URISyntaxException
import kotlinx.serialization.json.Json

class ManifestException(message: String) : Exception(message)

/**
 * Lit un manifeste et refuse tout ce qui n'est pas exactement conforme.
 *
 * C'est le seul endroit où des données extérieures entrent dans le launcher, donc le seul qui
 * puisse être hostile. Les champs inconnus sont tolérés — un manifeste plus récent doit rester
 * lisible, c'est `requiresLauncher` qui arbitre la compatibilité — mais tout champ connu et mal
 * formé fait échouer la lecture entière.
 *
 * La vérification du nom de fichier n'est pas de la coquetterie : sans elle, un manifeste
 * compromis contenant `"file": "../../.bashrc"` ferait écrire le launcher hors de son dossier.
 */
object ManifestReader {

    const val SUPPORTED_SCHEMA = 1

    private val HEX_64 = Regex("[0-9a-f]{64}")

    /** Commence par une lettre ou un chiffre, puis lettres, chiffres, point, tiret, plus, souligné. */
    private val SAFE_FILE_NAME = Regex("[A-Za-z0-9][A-Za-z0-9._+-]*")

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    fun read(bytes: ByteArray): PackManifest {
        val raw = try {
            json.decodeFromString(PackManifest.serializer(), String(bytes, Charsets.UTF_8))
        } catch (e: Exception) {
            throw ManifestException("manifeste illisible : ${e.message}")
        }

        if (raw.schema != SUPPORTED_SCHEMA) {
            throw ManifestException(
                "schéma de manifeste ${raw.schema} non pris en charge (attendu $SUPPORTED_SCHEMA)")
        }

        try {
            LauncherVersion.parse(raw.requiresLauncher)
        } catch (e: IllegalArgumentException) {
            throw ManifestException("requiresLauncher illisible : ${e.message}")
        }

        if (raw.pack.version < 0) {
            throw ManifestException("version de pack négative")
        }
        if (raw.server.port !in 1..65535) {
            throw ManifestException("port de serveur hors bornes : ${raw.server.port}")
        }

        raw.links.harbour?.let { checkLink(it) }
        if (raw.server.houseAccounts && raw.links.harbour == null) {
            throw ManifestException("les comptes maison demandent l'adresse de la capitainerie")
        }
        for (page in raw.links.pages) {
            if (page.title.isBlank()) {
                throw ManifestException("onglet sans titre")
            }
            checkLink(page.url)
        }

        raw.launcher?.checked()

        val seen = mutableSetOf<String>()
        val mods = raw.mods.map { mod ->
            checkFileName(mod.file)
            if (!seen.add(mod.file)) {
                throw ManifestException("le fichier « ${mod.file} » est déclaré deux fois")
            }
            if (mod.id.isBlank()) {
                throw ManifestException("identifiant de mod vide")
            }
            if (!mod.url.startsWith("https://")) {
                throw ManifestException("l'URL de « ${mod.file} » doit être en https")
            }
            if (mod.size < 0) {
                throw ManifestException("taille négative pour « ${mod.file} »")
            }
            val digest = mod.sha256.lowercase()
            if (!HEX_64.matches(digest)) {
                throw ManifestException("empreinte SHA-256 invalide pour « ${mod.file} »")
            }
            mod.copy(sha256 = digest)
        }

        return raw.copy(mods = mods)
    }

    private fun checkLink(url: String) {
        val uri = try {
            URI(url)
        } catch (e: URISyntaxException) {
            throw ManifestException("adresse illisible : « $url »")
        }
        if (uri.scheme != "https" || uri.host.isNullOrBlank()) {
            throw ManifestException("l'adresse « $url » doit être en https")
        }
    }

    /**
     * Un nom de fichier nu, et rien d'autre.
     *
     * Liste blanche délibérément, pas liste noire. Une liste noire oblige à deviner tout ce qui
     * est dangereux, et on en oublie toujours : la première version de ce contrôle rejetait
     * bien `/` et `\` mais laissait passer un caractère de contrôle glissé par une séquence
     * d'échappement JSON — `"a\b.jar"` arrive comme `a`, retour arrière, `.jar`, sans le
     * moindre séparateur. Une liste blanche n'a pas ce défaut : ce qui n'est pas prévu est
     * refusé.
     *
     * Le motif couvre les noms de jars réels — `waterline-forge-0.2.0.jar`,
     * `valkyrienskies-120-2.4.11.jar`, `kotlinforforge-4.12.0-all.jar` — et rejette du même
     * geste les séparateurs, les caractères de contrôle, les espaces, le point initial et `..`.
     */
    private fun checkFileName(name: String) {
        if (!SAFE_FILE_NAME.matches(name)) {
            throw ManifestException("nom de fichier refusé : « $name »")
        }
    }
}
