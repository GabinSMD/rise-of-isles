package fr.gabinsimond.waterline.launcher.launch

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue

class LaunchCommandTest {

    private val profile = LaunchProfile(
        mainClass = "cpw.mods.bootstraplauncher.BootstrapLauncher",
        classpath = listOf("/libs/a.jar", "/libs/b.jar"),
        jvmArgs = listOf("-Xmx4G", "-Djava.library.path=\${natives_directory}"),
        gameArgs = listOf("--username", "\${auth_player_name}", "--accessToken", "\${auth_access_token}"),
    )

    private val values = mapOf(
        "natives_directory" to "/inst/natives",
        "auth_player_name" to "Gabin",
        "auth_access_token" to "SECRET-TOKEN",
    )

    @Test
    fun `puts java first, then jvm args, classpath, main class and game args`() {
        val argv = LaunchCommand.build("/jre/bin/java", profile, values, ":")

        assertEquals("/jre/bin/java", argv[0])
        assertTrue(argv.contains("-Xmx4G"))
        assertEquals("-cp", argv[argv.indexOf("/libs/a.jar:/libs/b.jar") - 1])
        assertTrue(argv.indexOf("cpw.mods.bootstraplauncher.BootstrapLauncher") < argv.indexOf("--username"))
        assertEquals("Gabin", argv[argv.indexOf("--username") + 1])
    }

    @Test
    fun `substitutes placeholders everywhere`() {
        val argv = LaunchCommand.build("/jre/bin/java", profile, values, ":")
        assertTrue(argv.contains("-Djava.library.path=/inst/natives"))
        assertTrue(argv.contains("SECRET-TOKEN"))
    }

    @Test
    fun `joins the classpath with the platform separator`() {
        val windows = LaunchCommand.build("java.exe", profile, values, ";")
        assertTrue(windows.contains("/libs/a.jar;/libs/b.jar"))
    }

    @Test
    fun `refuses to launch with an unresolved placeholder`() {
        val e = assertThrows(IllegalStateException::class.java) {
            LaunchCommand.build("/jre/bin/java", profile, values - "auth_player_name", ":")
        }
        assertTrue(e.message!!.contains("auth_player_name"))
    }

    @Test
    fun `redacts secrets from the argv shown in logs`() {
        val argv = LaunchCommand.build("/jre/bin/java", profile, values, ":")
        val safe = LaunchCommand.redact(argv, listOf("SECRET-TOKEN"))

        assertFalse(safe.any { it.contains("SECRET-TOKEN") },
            "le jeton d'accès ne doit jamais atteindre un journal")
        assertTrue(safe.contains("Gabin"), "le pseudo reste lisible, il n'est pas secret")
        assertEquals(argv.size, safe.size)
    }

    @Test
    fun `redacts a secret embedded inside a larger argument`() {
        val safe = LaunchCommand.redact(listOf("--token=SECRET-TOKEN"), listOf("SECRET-TOKEN"))
        assertFalse(safe[0].contains("SECRET-TOKEN"))
        assertTrue(safe[0].startsWith("--token="))
    }

    @Test
    fun `redaction ignores blank secrets`() {
        val safe = LaunchCommand.redact(listOf("--username", "Gabin"), listOf("", "  "))
        assertEquals(listOf("--username", "Gabin"), safe)
    }

    @Test
    fun `an empty classpath omits the cp flag`() {
        val bare = profile.copy(classpath = emptyList())
        val argv = LaunchCommand.build("/jre/bin/java", bare, values, ":")
        assertFalse(argv.contains("-cp"))
    }
}
