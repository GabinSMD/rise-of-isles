package fr.gabinsimond.waterline.launcher.ui

import fr.gabinsimond.waterline.launcher.server.Isle
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.time.LocalDate
import java.time.ZoneOffset
import javax.imageio.ImageIO
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class CardsTest {

    private val home = Isle("Cap", 0.0, 0.0)
    private val north = Isle("Atoll", 0.0, -1000.0, "a")
    private val east = Isle("Récif", 1000.0, 0.0, "b")

    @Test
    fun `puts every isle on the chart, north up, distances kept`() {
        val (h, n, e) = chart(listOf(home, north, east), 2f)
        assertEquals(Spot(h.x, 0f), n)
        assertEquals(1f, h.y)
        assertEquals(h.y, e.y)
        assertEquals(.5f, e.x - h.x)
        assertEquals(Spot(.5f, .5f), chart(listOf(home), 2f).single())
    }

    @Test
    fun `says what matters most about the isles`() {
        assertEquals("Une île à prendre", islesLine(listOf(home)))
        assertEquals("Encore une île à prendre", islesLine(listOf(home, north)))
        assertEquals("Toutes les îles sont tenues", islesLine(listOf(north, east)))
        assertEquals("On se bat pour Récif", islesLine(listOf(home, east.copy(conteste = true))))
    }

    @Test
    fun `says when to come`() {
        val day = LocalDate.of(2026, 12, 29)
        fun at(date: LocalDate) = meetingTime(date.atTime(21, 0).toInstant(ZoneOffset.UTC).toEpochMilli(), ZoneOffset.UTC, day)
        assertEquals("Aujourd'hui, 21:00", at(day))
        assertEquals("Demain, 21:00", at(day.plusDays(1)))
        assertEquals("Le 02/01, 21:00", at(LocalDate.of(2027, 1, 2)))
    }

    @Test
    fun `shows the latest screenshot, never a broken one`(@TempDir dir: Path) {
        assertNull(Photo.last(dir.resolve("absent")))
        val old = dir.resolve("b.png")
        ImageIO.write(BufferedImage(1920, 1080, BufferedImage.TYPE_INT_ARGB), "png", old.toFile())
        Files.setLastModifiedTime(old, FileTime.fromMillis(1000))
        assertEquals(old, Photo.last(dir))
        assertEquals(720 to 405, Photo.read(old)!!.image.let { it.width to it.height })
        val broken = Files.writeString(dir.resolve("a.png"), "pas une image")
        assertEquals(broken, Photo.last(dir))
        assertNull(Photo.read(broken))
    }
}
