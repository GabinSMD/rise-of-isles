package fr.gabinsimond.waterline.launcher.mojang

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows

class MavenCoordinateTest {

    @Test
    fun `converts a plain coordinate`() {
        assertEquals(
            "com/mojang/logging/1.1.1/logging-1.1.1.jar",
            MavenCoordinate.toPath("com.mojang:logging:1.1.1"))
    }

    @Test
    fun `converts the forge coordinate`() {
        assertEquals(
            "net/minecraftforge/forge/1.20.1-47.4.2/forge-1.20.1-47.4.2.jar",
            MavenCoordinate.toPath("net.minecraftforge:forge:1.20.1-47.4.2"))
    }

    @Test
    fun `appends the classifier before the extension`() {
        assertEquals(
            "org/lwjgl/lwjgl/3.3.1/lwjgl-3.3.1-natives-macos.jar",
            MavenCoordinate.toPath("org.lwjgl:lwjgl:3.3.1:natives-macos"))
    }

    @Test
    fun `honours an explicit extension`() {
        assertEquals(
            "net/minecraftforge/forge/1.20.1-47.4.2/forge-1.20.1-47.4.2-universal.zip",
            MavenCoordinate.toPath("net.minecraftforge:forge:1.20.1-47.4.2:universal@zip"))
    }

    @Test
    fun `rejects a coordinate that is not a coordinate`() {
        for (bad in listOf("", "a", "a:b", "a:b:c:d:e")) {
            assertThrows(IllegalArgumentException::class.java) { MavenCoordinate.toPath(bad) }
        }
    }
}
