package fr.gabinsimond.waterline.launcher.mojang

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue

class VersionProfileTest {

    private val mac = Platform(Os.MACOS, "aarch64")
    private val windows = Platform(Os.WINDOWS, "x86_64")

    private val json = """
        {
          "id": "1.20.1",
          "mainClass": "net.minecraft.client.main.Main",
          "assetIndex": { "id": "5", "url": "https://x/5.json", "sha1": "aa", "size": 10,
                          "totalSize": 100 },
          "downloads": { "client": { "url": "https://x/client.jar", "sha1": "bb", "size": 20 } },
          "libraries": [
            { "name": "com.mojang:logging:1.1.1",
              "downloads": { "artifact": { "path": "com/mojang/logging/1.1.1/logging-1.1.1.jar",
                                           "url": "https://x/logging.jar", "sha1": "cc", "size": 5 } } },
            { "name": "ca.weblite:java-objc-bridge:1.1",
              "rules": [ { "action": "allow", "os": { "name": "osx" } } ],
              "downloads": { "artifact": { "path": "ca/weblite/x.jar", "url": "https://x/objc.jar",
                                           "sha1": "dd", "size": 6 } } }
          ],
          "arguments": {
            "jvm": [ "-Dfoo=bar",
                     { "rules": [ { "action": "allow", "os": { "name": "osx" } } ],
                       "value": ["-XstartOnFirstThread"] } ],
            "game": [ "--username", "${'$'}{auth_player_name}",
                      { "rules": [ { "action": "allow", "features": { "is_demo_user": true } } ],
                        "value": "--demo" } ]
          }
        }
    """.trimIndent().toByteArray()

    @Test
    fun `reads the essentials`() {
        val p = VersionProfileReader.read(json)
        assertEquals("1.20.1", p.id)
        assertEquals("net.minecraft.client.main.Main", p.mainClass)
        assertEquals("5", p.assetIndex!!.id)
        assertEquals("https://x/client.jar", p.downloads!!.client!!.url)
        assertEquals(2, p.libraries.size)
    }

    @Test
    fun `filters libraries by platform`() {
        val p = VersionProfileReader.read(json)
        assertEquals(2, p.librariesFor(mac).size)
        assertEquals(1, p.librariesFor(windows).size, "le pont objc est propre à macOS")
    }

    @Test
    fun `flattens plain and conditional jvm arguments`() {
        val p = VersionProfileReader.read(json)
        assertEquals(listOf("-Dfoo=bar", "-XstartOnFirstThread"), p.flattenJvmArgs(mac))
        assertEquals(listOf("-Dfoo=bar"), p.flattenJvmArgs(windows))
    }

    @Test
    fun `drops arguments gated behind a feature we do not support`() {
        val p = VersionProfileReader.read(json)
        val args = p.flattenGameArgs(mac)
        assertEquals(listOf("--username", "\${auth_player_name}"), args)
        assertFalse(args.contains("--demo"), "le mode démo n'est pas du périmètre")
    }

    @Test
    fun `a profile without arguments flattens to nothing`() {
        val bare = """{ "id": "x", "mainClass": "M", "libraries": [] }""".toByteArray()
        val p = VersionProfileReader.read(bare)
        assertTrue(p.flattenJvmArgs(mac).isEmpty())
        assertTrue(p.flattenGameArgs(mac).isEmpty())
    }
}
