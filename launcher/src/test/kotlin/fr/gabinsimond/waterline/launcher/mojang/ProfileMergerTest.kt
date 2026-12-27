package fr.gabinsimond.waterline.launcher.mojang

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue

class ProfileMergerTest {

    private val platform = Platform(Os.LINUX, "x86_64")

    private fun read(json: String) = VersionProfileReader.read(json.trimIndent().toByteArray())

    private val parent = read("""
        {
          "id": "1.20.1",
          "mainClass": "net.minecraft.client.main.Main",
          "assetIndex": { "id": "5", "url": "https://x/5.json", "sha1": "aa", "size": 1,
                          "totalSize": 2 },
          "downloads": { "client": { "url": "https://x/client.jar", "sha1": "bb", "size": 3 } },
          "libraries": [ { "name": "vanilla:lib:1" } ],
          "arguments": { "jvm": ["-Dvanilla=1"], "game": ["--username", "x"] }
        }
    """)

    private val child = read("""
        {
          "id": "1.20.1-forge-47.4.2",
          "inheritsFrom": "1.20.1",
          "mainClass": "cpw.mods.bootstraplauncher.BootstrapLauncher",
          "libraries": [ { "name": "forge:lib:1" } ],
          "arguments": { "jvm": ["-Dforge=1"], "game": ["--launchTarget", "forgeclient"] }
        }
    """)

    @Test
    fun `identity and main class come from the child`() {
        val merged = ProfileMerger.merge(parent, child)
        assertEquals("1.20.1-forge-47.4.2", merged.id)
        assertEquals("cpw.mods.bootstraplauncher.BootstrapLauncher", merged.mainClass)
    }

    @Test
    fun `forge libraries come first so they win on the classpath`() {
        val merged = ProfileMerger.merge(parent, child)
        assertEquals(listOf("forge:lib:1", "vanilla:lib:1"), merged.libraries.map { it.name })
    }

    @Test
    fun `the asset index and client download are inherited`() {
        val merged = ProfileMerger.merge(parent, child)
        assertEquals("5", merged.assetIndex!!.id)
        assertEquals("https://x/client.jar", merged.downloads!!.client!!.url)
    }

    @Test
    fun `arguments are concatenated with the parent first`() {
        val merged = ProfileMerger.merge(parent, child)
        assertEquals(listOf("-Dvanilla=1", "-Dforge=1"), merged.flattenJvmArgs(platform))
        assertEquals(
            listOf("--username", "x", "--launchTarget", "forgeclient"),
            merged.flattenGameArgs(platform))
    }

    @Test
    fun `the merged profile no longer inherits`() {
        assertNull(ProfileMerger.merge(parent, child).inheritsFrom)
    }

    @Test
    fun `a child that declares its own asset index keeps it`() {
        val own = read("""
            { "id": "c", "inheritsFrom": "1.20.1", "mainClass": "M",
              "assetIndex": { "id": "9", "url": "https://y/9.json", "sha1": "zz", "size": 1,
                              "totalSize": 2 } }
        """)
        assertEquals("9", ProfileMerger.merge(parent, own).assetIndex!!.id)
    }

    @Test
    fun `merging is enough to launch - nothing essential stays null`() {
        val merged = ProfileMerger.merge(parent, child)
        assertTrue(merged.libraries.isNotEmpty())
        assertTrue(merged.mainClass.isNotBlank())
        assertTrue(merged.assetIndex != null && merged.downloads?.client != null)
    }
}
