package fr.gabinsimond.waterline.launcher.manifest

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue

class ManifestReaderTest {

    private val HASH = "a".repeat(64)

    private fun entry(
        id: String = "waterline",
        file: String = "waterline-forge-0.2.0.jar",
        url: String = "https://waterline/files/waterline-forge-0.2.0.jar",
        sha256: String = HASH,
        size: Long = 50650,
    ) = """{ "id": "$id", "file": "$file", "url": "$url", "sha256": "$sha256", "size": $size }"""

    private fun manifestWith(entryJson: String) = """
        {
          "schema": 1,
          "pack": { "version": 7, "published": "2026-08-09T14:00:00Z", "notes": "essai" },
          "requiresLauncher": "0.1.0",
          "minecraft": { "version": "1.20.1", "forge": "47.4.2" },
          "server": { "host": "waterline", "port": 25565, "name": "Banc d'essai" },
          "java": { "major": 17, "args": ["-Xmx4G"] },
          "mods": [ $entryJson ]
        }
    """.trimIndent().toByteArray()

    @Test
    fun `reads a well formed manifest`() {
        val m = ManifestReader.read(manifestWith(entry()))
        assertEquals(1, m.schema)
        assertEquals(7, m.pack.version)
        assertEquals("1.20.1", m.minecraft.version)
        assertEquals("47.4.2", m.minecraft.forge)
        assertEquals(25565, m.server.port)
        assertEquals(listOf("-Xmx4G"), m.java.args)
        assertEquals(1, m.mods.size)
        assertEquals("waterline", m.mods[0].id)
        assertEquals(50650L, m.mods[0].size)
    }

    @Test
    fun `tolerates unknown fields so newer packs stay readable`() {
        val json = String(manifestWith(entry())).replace(
            "\"schema\": 1", "\"schema\": 1, \"futureField\": { \"a\": 1 }")
        val m = ManifestReader.read(json.toByteArray())
        assertEquals(7, m.pack.version)
    }

    @Test
    fun `house accounts are off unless asked, and need the harbour`() {
        val json = String(manifestWith(entry()))
        assertEquals(false, ManifestReader.read(json.toByteArray()).server.houseAccounts)
        val asked = json.replace("\"port\": 25565", "\"port\": 25565, \"houseAccounts\": true")
        assertThrows(ManifestException::class.java) { ManifestReader.read(asked.toByteArray()) }
        val whole = asked.replace("\"schema\": 1", "\"schema\": 1, \"links\": { \"harbour\": \"https://capitainerie.example\" }")
        assertTrue(ManifestReader.read(whole.toByteArray()).server.houseAccounts)
    }

    @Test
    fun `rejects an unsupported schema`() {
        val json = String(manifestWith(entry())).replace("\"schema\": 1", "\"schema\": 2")
        val e = assertThrows(ManifestException::class.java) { ManifestReader.read(json.toByteArray()) }
        assertTrue(e.message!!.contains("schéma"))
    }

    @Test
    fun `rejects malformed json`() {
        assertThrows(ManifestException::class.java) { ManifestReader.read("{ nope".toByteArray()) }
    }

    @Test
    fun `rejects a file name that escapes the mods directory`() {
        // Les valeurs sont écrites telles qu'elles apparaissent DANS le JSON : « \\\\ » y désigne
        // un antislash unique. L'écrire « \\ » ferait lire au parseur JSON la séquence \b,
        // c'est-à-dire un retour arrière — un tout autre cas, couvert juste en dessous.
        for (evil in listOf("../evil.jar", "a/b.jar", "a\\\\b.jar", "/etc/passwd", "", ".ssh")) {
            val e = assertThrows(ManifestException::class.java) {
                ManifestReader.read(manifestWith(entry(file = evil)))
            }
            assertTrue(e.message!!.contains("nom de fichier"), "message pour « $evil » : ${e.message}")
        }
    }

    @Test
    fun `rejects a file name carrying a control character`() {
        // « \b » en JSON est un retour arrière, pas un antislash suivi d'un b : le nom arrive
        // sans le moindre séparateur et passerait une simple liste noire.
        val e = assertThrows(ManifestException::class.java) {
            ManifestReader.read(manifestWith(entry(file = "a\\b.jar")))
        }
        assertTrue(e.message!!.contains("nom de fichier"))
    }

    @Test
    fun `accepts the real jar names of the pack`() {
        for (real in listOf(
            "waterline-forge-0.2.0.jar",
            "valkyrienskies-120-2.4.11.jar",
            "kotlinforforge-4.12.0-all.jar",
        )) {
            val m = ManifestReader.read(manifestWith(entry(file = real)))
            assertEquals(real, m.mods[0].file)
        }
    }

    @Test
    fun `rejects a non https url`() {
        val e = assertThrows(ManifestException::class.java) {
            ManifestReader.read(manifestWith(entry(url = "http://waterline/files/x.jar")))
        }
        assertTrue(e.message!!.contains("https"))
    }

    @Test
    fun `rejects a malformed digest`() {
        for (bad in listOf("", "abc", "z".repeat(64), "A".repeat(63))) {
            assertThrows(ManifestException::class.java) {
                ManifestReader.read(manifestWith(entry(sha256 = bad)))
            }
        }
    }

    @Test
    fun `accepts an upper case digest and normalises it`() {
        val m = ManifestReader.read(manifestWith(entry(sha256 = "A".repeat(64))))
        assertEquals("a".repeat(64), m.mods[0].sha256)
    }

    @Test
    fun `rejects a negative size`() {
        assertThrows(ManifestException::class.java) {
            ManifestReader.read(manifestWith(entry(size = -1)))
        }
    }

    @Test
    fun `rejects two mods claiming the same file`() {
        val two = entry(id = "a") + "," + entry(id = "b")
        val e = assertThrows(ManifestException::class.java) { ManifestReader.read(manifestWith(two)) }
        assertTrue(e.message!!.contains("deux fois"))
    }

    @Test
    fun `rejects an unparseable requiresLauncher`() {
        val json = String(manifestWith(entry())).replace("\"0.1.0\"", "\"pas-une-version\"")
        assertThrows(ManifestException::class.java) { ManifestReader.read(json.toByteArray()) }
    }

    private fun withLinks(links: String) = String(manifestWith(entry()))
        .replace("\"schema\": 1", "\"schema\": 1, \"links\": $links").toByteArray()

    @Test
    fun `reads the links to the other tools, all optional`() {
        assertEquals(Links(), ManifestReader.read(manifestWith(entry())).links)
        val links = ManifestReader.read(withLinks(
            """{ "harbour": "https://a.fr", "pages": [{ "title": "Équipage", "url": "https://b.fr/e" }] }""")).links
        assertEquals(Links("https://a.fr", listOf(SitePage("Équipage", "https://b.fr/e"))), links)
    }

    @Test
    fun `rejects a link that is not a plain https address`() {
        for (evil in listOf("http://a.fr", "file:///etc/passwd", "javascript:alert(1)", "https:", "a b")) {
            assertThrows(ManifestException::class.java) {
                ManifestReader.read(withLinks("""{ "harbour": "$evil" }"""))
            }
            assertThrows(ManifestException::class.java) {
                ManifestReader.read(withLinks("""{ "pages": [{ "title": "x", "url": "$evil" }] }"""))
            }
        }
    }
}
