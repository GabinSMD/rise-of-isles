package fr.gabinsimond.waterline.launcher.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import fr.gabinsimond.waterline.launcher.manifest.SitePage
import fr.gabinsimond.waterline.launcher.net.DownloadException
import fr.gabinsimond.waterline.launcher.server.Captain
import fr.gabinsimond.waterline.launcher.server.CaptainCard
import fr.gabinsimond.waterline.launcher.server.Contract
import fr.gabinsimond.waterline.launcher.server.Isle
import fr.gabinsimond.waterline.launcher.server.LogEntry
import fr.gabinsimond.waterline.launcher.server.Member
import fr.gabinsimond.waterline.launcher.server.Skin
import fr.gabinsimond.waterline.launcher.state.Settings
import fr.gabinsimond.waterline.launcher.state.Tint
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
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
            LogEntry("Les Tenaces ont pris l'Anse aux Cendres.", 1798286400000)),
        isles = listOf(
            Isle("Cap Belurelle", 15.0, 25.0, "tenaces"), Isle("Marétos", 1158.0, 38.0, "autres", true),
            Isle("Atoll Tamistelle", -1.0, -1176.0)),
        captain = CaptainCard("Morvan", 7, Contract("Courrier pour Fort-Galet", "Fort-Galet", 2, 5), "tenaces", "Les Tenaces", "capitaine"),
        meeting = LogEntry("Bataille pour Marétos", 1798372800000, 1798480800000))
    /** Ce que la vraie capitainerie rend quand personne n'a encore rien fait. */
    private val youngSea = Sea(
        open = true, players = 0, log = listOf(LogEntry("Un navire sans maître a sombré.", 1798414144441)),
        isles = busySea.isles.map { it.copy(equipage = null, conteste = false) })

    enum class Case(val game: Game, val quiet: Boolean = true, val width: Int = 1280, val scale: Float = 1f,
                    val identity: Identity = Identity.Unknown, val on: String? = null, val slim: Boolean? = null,
                    val old: Boolean = false, val tint: Tint = Tint.GOUDRON) {
        PREMIERE(Game.NotInstalled),
        PRET(Game.UpToDate, quiet = false, scale = 2f, slim = false),
        INSTALLE(Game.Working("Mods", 1, 3)),
        FORGE(Game.Working("Forge, une à trois minutes", 0, 0)),
        PARTI(Game.HandedOver, quiet = false, slim = true),
        PREUVE(Game.Proving, quiet = false),
        CONNEXION(Game.SigningIn, quiet = false),
        EN_JEU(Game.Playing, slim = false, old = true),
        BLOQUE(Game.Blocked(Problem.of(DownloadException("x"), Step.PACK))),
        PETITE(Game.UpdateReady, quiet = false, width = 960, slim = true),
        COMPTE_DEHORS(Game.UpToDate, identity = Identity.Out("Connexion annulée."), on = ACCOUNT),
        COMPTE_ATTENTE(Game.UpToDate, identity = Identity.SigningIn, on = ACCOUNT),
        COMPTE_SEUL(Game.UpToDate, identity = Identity.In(Member("Anne")), on = ACCOUNT),
        COMPTE_RELIE(Game.UpToDate, identity = Identity.In(Member("Anne", Captain("Morvan", "Les Tenaces", "capitaine"))), on = ACCOUNT),
        COMPTE_PLEIN(Game.UpToDate, identity = Identity.In(Member("Anne", LogbookTest.MORVAN)), on = ACCOUNT, slim = false, scale = 2f),
        DEBUT(Game.UpToDate, slim = false),
        CARREE(Game.UpToDate),
        REGLAGES(Game.UpToDate, on = SETTINGS),
        REGLAGES_DIRECT(Game.UpToDate, on = SETTINGS, scale = 2f),
        BORDEAUX(Game.UpToDate, quiet = false, slim = false, tint = Tint.BORDEAUX),
        VERT(Game.UpToDate, on = SETTINGS, tint = Tint.VERT),
    }

    @ParameterizedTest
    @EnumSource(Case::class)
    fun draws(case: Case) = SwingUtilities.invokeAndWait {
        // Sur le fil de Swing, comme l'application. Ailleurs, Compose se bloque de temps en temps :
        // ce fil-ci et le sien prennent les mêmes verrous dans l'ordre inverse.
        Ink.tint = case.tint
        val width = (case.width * case.scale).toInt()
        ImageComposeScene(width, width * 9 / 16, Density(case.scale)) {
            LauncherWindow(
                case.game, if (case == Case.DEBUT) youngSea else if (case.quiet) Sea(open = true.takeIf { case.game !is Game.Blocked }) else busySea,
                if (case.quiet) emptyList() else listOf(SitePage("Équipage", "https://site.fr/equipage")),
                Actions(),
                Options(Settings(), 4, 8, case == Case.REGLAGES_DIRECT, "Morvan", "Launcher 0.5.0, pack 17"),
                notes = "Deux ports, des canons.", skin = case.slim?.let { sailor(it, case.old) },
                photo = Photo(Path.of("."), Picture.Fleet).takeIf { !case.quiet }, rounded = case != Case.CARREE,
                identity = case.identity, startOn = case.on)
        }.use { scene ->
            scene.render(0)
            val image = scene.render(600_000_000)
            val file = Files.createDirectories(Path.of("build/apercus")).resolve("${case.name.lowercase()}.png")
            Files.write(file, image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            assertTrue(Files.size(file) > 100_000, "la fenêtre est presque vide")
        }
    }

    /** Un skin à nous : aucune image de Minecraft dans le dépôt. */
    private fun sailor(slim: Boolean, old: Boolean): Skin {
        val sheet = BufferedImage(64, if (old) 32 else 64, BufferedImage.TYPE_INT_ARGB)
        fun paint(color: Int, x: Int, y: Int, w: Int, h: Int) {
            for (i in x until x + w) for (j in y until y + h) {
                // Un grain léger, pour voir que chaque case tombe à sa place.
                val shade = if ((i * 7 + j * 3) % 5 == 0) 10 else 0
                val part = { shift: Int -> ((color shr shift and 255) - shade).coerceAtLeast(0) shl shift }
                sheet.setRGB(i, j, (255 shl 24) or part(16) or part(8) or part(0))
            }
        }
        paint(0xD8A27A, 0, 0, 32, 16)
        paint(0x9E2B25, 0, 0, 32, 10)
        paint(0xD8A27A, 8, 10, 8, 6)
        paint(0xFFFFFF, 9, 12, 2, 1); paint(0x1B2A24, 10, 12, 1, 1)
        paint(0x111111, 13, 11, 2, 2)
        paint(0x4A2C17, 9, 14, 6, 2)
        paint(0xE9DFC8, 16, 16, 24, 16)
        paint(0x24443A, 16, 20, 7, 12); paint(0x24443A, 25, 20, 15, 12)
        paint(0x6B3F1D, 16, 28, 24, 2)
        paint(0x24443A, 40, 16, 16, 12); paint(0xD8A27A, 40, 28, 16, 4)
        paint(0x3A2A1C, 0, 16, 16, 16)
        if (!old) {
            paint(0x24443A, 32, 48, 16, 12); paint(0xD8A27A, 32, 60, 16, 4)
            paint(0x3A2A1C, 16, 48, 16, 16)
            paint(0xC23A2E, 32, 6, 32, 3)
        }
        return Skin("Morvan", ByteArrayOutputStream().also { ImageIO.write(sheet, "png", it) }.toByteArray(), slim)
    }
}
