package fr.gabinsimond.waterline.launcher

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue

class LauncherVersionTest {

    @Test
    fun `parses a three part version`() {
        val v = LauncherVersion.parse("0.3.1")
        assertEquals(0, v.major)
        assertEquals(3, v.minor)
        assertEquals(1, v.patch)
    }

    @Test
    fun `orders by major then minor then patch`() {
        assertTrue(LauncherVersion.parse("1.0.0") > LauncherVersion.parse("0.9.9"))
        assertTrue(LauncherVersion.parse("0.4.0") > LauncherVersion.parse("0.3.9"))
        assertTrue(LauncherVersion.parse("0.3.2") > LauncherVersion.parse("0.3.1"))
        assertEquals(LauncherVersion.parse("0.3.1"), LauncherVersion.parse("0.3.1"))
    }

    @Test
    fun `satisfies its own version`() {
        assertTrue(LauncherVersion.parse("0.3.0").satisfies(LauncherVersion.parse("0.3.0")))
    }

    @Test
    fun `a newer launcher satisfies an older requirement`() {
        assertTrue(LauncherVersion.parse("0.4.0").satisfies(LauncherVersion.parse("0.3.0")))
    }

    @Test
    fun `an older launcher does not satisfy a newer requirement`() {
        assertFalse(LauncherVersion.parse("0.2.9").satisfies(LauncherVersion.parse("0.3.0")))
    }

    @Test
    fun `rejects malformed versions`() {
        for (bad in listOf("", "1", "1.2", "1.2.3.4", "a.b.c", "1.-2.3", "1.2.x")) {
            assertThrows(IllegalArgumentException::class.java) { LauncherVersion.parse(bad) }
        }
    }
}
