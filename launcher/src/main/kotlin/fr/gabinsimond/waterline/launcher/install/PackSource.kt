package fr.gabinsimond.waterline.launcher.install

import fr.gabinsimond.waterline.launcher.LauncherVersion
import fr.gabinsimond.waterline.launcher.manifest.ManifestReader
import fr.gabinsimond.waterline.launcher.manifest.PackManifest
import fr.gabinsimond.waterline.launcher.net.Downloader
import fr.gabinsimond.waterline.launcher.verify.ManifestSignature
import fr.gabinsimond.waterline.launcher.verify.PublicKey

/** Le pack a bien été reçu, mais il ne faut pas l'installer. Aucun mode dégradé. */
sealed class PackRefused(message: String) : Exception(message) {

    class NotAuthentic : PackRefused("Le manifeste n'est pas authentique. Installation refusée.")

    class LauncherTooOld(val required: LauncherVersion) :
        PackRefused("Ce pack exige un launcher $required, celui-ci est ${LauncherVersion.CURRENT}.")
}

/** Va chercher le manifeste et ne le rend que signé, lisible et à notre portée. */
class PackSource(
    private val url: String,
    private val downloader: Downloader,
    private val publicKey: ByteArray = PublicKey.embedded(),
) {

    fun read(): PackManifest {
        val bytes = downloader.fetch(url)
        val signature = downloader.fetch("$url.sig")
        if (!ManifestSignature.verify(bytes, signature, publicKey)) {
            throw PackRefused.NotAuthentic()
        }
        val manifest = ManifestReader.read(bytes)
        val required = LauncherVersion.parse(manifest.requiresLauncher)
        if (!LauncherVersion.CURRENT.satisfies(required)) {
            throw PackRefused.LauncherTooOld(required)
        }
        return manifest
    }
}
