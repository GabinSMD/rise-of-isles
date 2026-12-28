package fr.gabinsimond.waterline.launcher.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import fr.gabinsimond.waterline.launcher.manifest.SitePage
import fr.gabinsimond.waterline.launcher.net.DownloadException
import fr.gabinsimond.waterline.launcher.server.Captain
import fr.gabinsimond.waterline.launcher.server.LogEntry
import fr.gabinsimond.waterline.launcher.server.Member
import java.nio.file.Files
import java.nio.file.Path
import javax.swing.SwingUtilities
import org.jetbrains.skia.EncodedImageFormat
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

/**
 * Dessine chaque état de la fenêtre, sans écran. Les images vont dans `build/apercus` : c'est là
 * qu'on juge ce qu'aucun test ne sait dire.
 */
class WindowRenderTest {

    private val busySea = Sea(
        open = true, players = 3, announcement = "Blocus ce soir, 21 h",
        log = listOf(
            LogEntry("Morvan a honoré un contrat pour Fort-Galet.", 1798372800000),
            LogEntry("Les Tenaces ont pris Port-Braise.", 1798286400000)))

    enum class Case(val game: Game, val quiet: Boolean = true, val width: Int = 1280, val scale: Float = 1f,
                    val identity: Identity = Identity.Unknown) {
        PREMIERE(Game.NotInstalled),
        PRET(Game.UpToDate, quiet = false, scale = 2f),
        INSTALLE(Game.Working("Mods", 1, 3)),
        FORGE(Game.Working("Forge, une à trois minutes", 0, 0)),
        PARTI(Game.HandedOver, quiet = false),
        BLOQUE(Game.Blocked(Problem.of(DownloadException("x"), Step.PACK))),
        PETITE(Game.UpdateReady, quiet = false, width = 960),
        COMPTE_DEHORS(Game.UpToDate, identity = Identity.Out("Connexion annulée.")),
        COMPTE_ATTENTE(Game.UpToDate, identity = Identity.SigningIn),
        COMPTE_SEUL(Game.UpToDate, identity = Identity.In(Member("Anne"))),
        COMPTE_RELIE(Game.UpToDate, identity = Identity.In(Member("Anne", Captain("Morvan", "Les Tenaces", "capitaine")))),
    }

    @ParameterizedTest
    @EnumSource(Case::class)
    fun draws(case: Case) = SwingUtilities.invokeAndWait {
        // Sur le fil de Swing, comme l'application. Ailleurs, Compose se bloque de temps en temps :
        // ce fil-ci et le sien prennent les mêmes verrous dans l'ordre inverse.
        val width = (case.width * case.scale).toInt()
        ImageComposeScene(width, width * 9 / 16, Density(case.scale)) {
            LauncherWindow(
                case.game, if (case.quiet) Sea(open = true.takeIf { case.game !is Game.Blocked }) else busySea,
                if (case.quiet) emptyList() else listOf(SitePage("Équipage", "https://site.fr/equipage")),
                {}, {}, {}, {}, identity = case.identity, startOn = ACCOUNT)
        }.use { scene ->
            scene.render(0)
            val image = scene.render(600_000_000)
            val file = Files.createDirectories(Path.of("build/apercus")).resolve("${case.name.lowercase()}.png")
            Files.write(file, image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            assertTrue(Files.size(file) > 100_000, "la fenêtre est presque vide")
        }
    }
}
