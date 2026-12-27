package fr.gabinsimond.waterline.launcher.mojang

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue

class RulesTest {

    private val mac = Platform(Os.MACOS, "aarch64")
    private val windows = Platform(Os.WINDOWS, "x86_64")
    private val linux = Platform(Os.LINUX, "x86_64")

    @Test
    fun `no rule at all means allowed`() {
        val none: List<Rule>? = null
        assertTrue(none.allows(mac))
        assertTrue(emptyList<Rule>().allows(mac))
    }

    @Test
    fun `an allow rule for macos excludes the others`() {
        val rules = listOf(Rule("allow", OsRule(name = "osx")))
        assertTrue(rules.allows(mac))
        assertFalse(rules.allows(windows))
        assertFalse(rules.allows(linux))
    }

    @Test
    fun `a disallow rule removes only its target`() {
        val rules = listOf(Rule("allow"), Rule("disallow", OsRule(name = "osx")))
        assertFalse(rules.allows(mac))
        assertTrue(rules.allows(windows))
    }

    @Test
    fun `an architecture rule discriminates`() {
        val rules = listOf(Rule("allow", OsRule(arch = "x86")))
        assertFalse(rules.allows(windows))
        assertTrue(rules.allows(Platform(Os.WINDOWS, "x86")))
    }

    @Test
    fun `the last matching rule wins`() {
        val rules = listOf(Rule("allow"), Rule("disallow"), Rule("allow"))
        assertTrue(rules.allows(mac))
    }

    @Test
    fun `a feature rule is never satisfied since we support no feature`() {
        val rules = listOf(Rule("allow", features = mapOf("is_demo_user" to true)))
        assertFalse(rules.allows(mac),
            "aucune fonctionnalité optionnelle n'est activée : démo, écran partagé, résolution")
    }

    @Test
    fun `mojang os names map to our enum`() {
        assertEquals(Os.MACOS, Os.fromMojang("osx"))
        assertEquals(Os.WINDOWS, Os.fromMojang("windows"))
        assertEquals(Os.LINUX, Os.fromMojang("linux"))
    }

    @Test
    fun `the current platform is one we support`() {
        val platform = Platform.current()
        assertTrue(platform.os in Os.entries)
        assertTrue(platform.arch.isNotBlank())
    }
}
