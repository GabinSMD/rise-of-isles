package fr.gabinsimond.waterline.launcher.mojang

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue

class AssetIndexTest {

    private val json = """
        { "objects": {
            "icons/icon_16x16.png": { "hash": "bdf48ef6b5d0d23bbb02e17d04865216179f510a", "size": 3665 },
            "minecraft/sounds/ambient/cave/cave1.ogg": { "hash": "ab", "size": 10 }
        } }
    """.trimIndent().toByteArray()

    @Test
    fun `reads every object`() {
        val index = AssetIndexReader.read(json)
        assertEquals(2, index.objects.size)
        assertEquals(3665L, index.objects["icons/icon_16x16.png"]!!.size)
    }

    @Test
    fun `the path is the first two characters then the full hash`() {
        val obj = AssetIndexReader.read(json).objects["icons/icon_16x16.png"]!!
        assertEquals("bd/bdf48ef6b5d0d23bbb02e17d04865216179f510a", obj.relativePath())
    }

    @Test
    fun `the url is built on the resources host`() {
        val obj = AssetIndexReader.read(json).objects["icons/icon_16x16.png"]!!
        assertEquals(
            "https://resources.download.minecraft.net/bd/bdf48ef6b5d0d23bbb02e17d04865216179f510a",
            obj.url())
    }

    @Test
    fun `rejects a hash too short to split`() {
        assertThrows(IllegalArgumentException::class.java) { AssetObject("a", 1).relativePath() }
    }

    @Test
    fun `an empty index is legal`() {
        assertTrue(AssetIndexReader.read("""{ "objects": {} }""".toByteArray()).objects.isEmpty())
    }
}
