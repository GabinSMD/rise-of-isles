package fr.gabinsimond.waterline.launcher.manifest

import fr.gabinsimond.waterline.launcher.verify.ManifestSignature
import fr.gabinsimond.waterline.launcher.verify.PublicKey
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue

/**
 * Le manifeste doit être lisible et estampillé, et sa version publiée authentique.
 *
 * Il est lu depuis le dépôt, pas depuis le réseau : ce test passe hors ligne. Sa raison d'être
 * est d'attraper les deux fautes qu'on commet en éditant un manifeste à la main — oublier de
 * l'estampiller, auquel cas les empreintes restent à zéro et le launcher retéléchargerait tout
 * à chaque lancement en silence ; et le modifier après l'avoir signé, auquel cas tous les
 * launcheurs refuseraient de l'installer.
 */
class PublishedManifestTest {

    private val dir: Path = Paths.get("..", "infra", "manifest")

    /** Le manifeste signé porte l'adresse du serveur : il reste sur la machine qui publie. */
    private val published: Path = Paths.get("..", "secrets", "manifest")

    /** Le modèle du dépôt, et le manifeste à publier quand il est là. */
    private fun manifests(): List<PackManifest> =
        listOf(dir, published).map { it.resolve("manifest.json") }.filter(Files::exists)
            .map { ManifestReader.read(Files.readAllBytes(it)) }

    @Test
    fun `the published manifest is valid and stamped`() {
        for (manifest in manifests()) checkStamped(manifest)
    }

    private fun checkStamped(manifest: PackManifest) {
        assertEquals(3, manifest.mods.size)
        assertEquals("1.20.1", manifest.minecraft.version)
        assertEquals("47.4.2", manifest.minecraft.forge)
        assertEquals(25565, manifest.server.port)

        for (mod in manifest.mods) {
            assertTrue(mod.size > 0, "taille non estampillée pour ${mod.file}")
            assertTrue(mod.sha256 != "0".repeat(64), "empreinte non estampillée pour ${mod.file}")
        }
    }

    @Test
    fun `the published signature verifies against the key embedded in the binary`() {
        assumeTrue(Files.exists(published.resolve("manifest.json")), "pas de manifeste à publier ici")
        val payload = Files.readAllBytes(published.resolve("manifest.json"))
        val signature = Files.readAllBytes(published.resolve("manifest.json.sig"))

        // La clé est lue exactement comme le launcher la lira chez un joueur : depuis le jar.
        // Comparer à une copie posée à côté ne prouverait rien sur ce qui est réellement livré.
        assertTrue(
            ManifestSignature.verify(payload, signature, PublicKey.embedded()),
            "le manifeste a été modifié après signature, ou la clé embarquée n'est pas la bonne")
    }

    @Test
    fun `third party mods are fetched from their own cdn`() {
        // Ne pas redistribuer VS2 nous évite d'endosser sa LGPL : ses octets doivent venir
        // de chez Modrinth, pas de chez nous.
        for (mod in manifests().flatMap { it.mods }.filter { it.id != "waterline" }) {
            assertTrue(
                mod.url.startsWith("https://cdn.modrinth.com/"),
                "${mod.id} doit être servi par Modrinth, pas par nous : ${mod.url}")
        }
    }
}
