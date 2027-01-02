package fr.gabinsimond.waterline.launcher.net

import fr.gabinsimond.waterline.launcher.verify.Digest
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.Duration

class DownloadException(message: String) : Exception(message)

/**
 * Téléchargement vérifié et atomique.
 *
 * Deux propriétés portent tout le reste. **Rien n'atterrit à sa place définitive avant d'avoir
 * été vérifié** : on écrit à côté, on contrôle l'empreinte, puis on bascule. Une coupure au
 * mauvais moment laisse donc l'état précédent intact plutôt qu'un fichier tronqué qui porte le
 * bon nom — panne qui se manifesterait bien plus tard, au démarrage du jeu, sans rien qui
 * désigne la cause.
 *
 * **Et un fichier déjà conforme n'est pas retéléchargé.** Sur une installation de 500 Mo
 * d'assets, c'est la différence entre un lancement instantané et dix minutes d'attente à chaque
 * fois.
 *
 * Mojang publie du SHA-1 pour ses fichiers, le manifeste Waterline du SHA-256 : les deux sont
 * acceptés, chacun sur son domaine.
 */
class Downloader(
    private val client: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(30))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build(),
) {

    /** @param progress reçoit le nombre d'octets déjà arrivés */
    fun fetch(url: String, progress: (Long) -> Unit = {}): ByteArray = try {
        val response = client.send(request(url), HttpResponse.BodyHandlers.ofInputStream())
        response.body().use { body ->
            if (response.statusCode() !in 200..299) {
                throw DownloadException("$url a répondu ${response.statusCode()}")
            }
            val received = ByteArrayOutputStream()
            val buffer = ByteArray(BUFFER)
            while (true) {
                val read = body.read(buffer)
                if (read < 0) break
                received.write(buffer, 0, read)
                progress(received.size().toLong())
            }
            received.toByteArray()
        }
    } catch (e: DownloadException) {
        throw e
    } catch (e: Exception) {
        throw DownloadException("échec de $url : ${e.message}")
    }

    fun download(
        url: String,
        target: Path,
        expectedSha1: String? = null,
        expectedSha256: String? = null,
        progress: (Long) -> Unit = {},
    ) {
        if (conforms(target, expectedSha1, expectedSha256)) {
            return
        }

        val bytes = fetch(url, progress)
        check(bytes, url, expectedSha1, expectedSha256)

        val parent = target.parent
        parent?.let { Files.createDirectories(it) }
        val temp = Files.createTempFile(parent, ".dl-", ".part")
        try {
            Files.write(temp, bytes)
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
        } catch (e: Exception) {
            Files.deleteIfExists(temp)
            throw DownloadException("écriture impossible dans $target : ${e.message}")
        }
    }

    private fun conforms(target: Path, sha1: String?, sha256: String?): Boolean {
        if (!Files.isRegularFile(target)) {
            return false
        }
        if (sha1 == null && sha256 == null) {
            return false // sans empreinte, on ne peut rien affirmer : on retélécharge
        }
        val bytes = Files.readAllBytes(target)
        return try {
            check(bytes, target.toString(), sha1, sha256)
            true
        } catch (e: DownloadException) {
            false
        }
    }

    private fun check(bytes: ByteArray, source: String, sha1: String?, sha256: String?) {
        sha1?.let {
            val actual = MessageDigest.getInstance("SHA-1").digest(bytes)
                .joinToString("") { b -> "%02x".format(b) }
            if (!actual.equals(it, ignoreCase = true)) {
                throw DownloadException("empreinte SHA-1 inattendue pour $source")
            }
        }
        sha256?.let {
            if (!Digest.sha256(bytes).equals(it, ignoreCase = true)) {
                throw DownloadException("empreinte SHA-256 inattendue pour $source")
            }
        }
    }

    private fun request(url: String) = HttpRequest.newBuilder(URI.create(url))
        .timeout(Duration.ofMinutes(10))
        .GET()
        .build()

    private companion object {
        const val BUFFER = 64 * 1024
    }
}
