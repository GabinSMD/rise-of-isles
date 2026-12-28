package fr.gabinsimond.waterline.launcher.launch

import fr.gabinsimond.waterline.launcher.net.Downloader
import java.nio.file.Path

/**
 * Fait demander au jeu ses comptes à la capitainerie plutôt qu'à Mojang, sans toucher à un fichier de Minecraft.
 *
 * C'est [authlib-injector](https://github.com/yushijinhun/authlib-injector) (AGPL 3.0, avec une exception pour les
 * programmes qui le chargent ainsi). On ne le redistribue pas : chaque joueur le reçoit de ses auteurs. L'empreinte
 * est fixée ici, car il voit passer la session du joueur.
 */
object HouseSignIn {

    const val URL = "https://authlib-injector.yushi.moe/artifact/56/authlib-injector-1.2.8.jar"
    const val SHA256 = "9c7f4343e6c82034958ffb48c14a2cb0c85928be7283103ce17da00c6d5a7b10"

    fun file(root: Path): Path = root.resolve("authlib-injector-1.2.8.jar")

    fun install(root: Path, downloader: Downloader) =
        downloader.download(URL, file(root), expectedSha256 = SHA256)

    fun javaArgs(root: Path, harbour: String): List<String> =
        listOf("-javaagent:${file(root)}=${harbour.trimEnd('/')}/yggdrasil")
}
