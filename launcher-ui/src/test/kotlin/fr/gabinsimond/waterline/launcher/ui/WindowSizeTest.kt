package fr.gabinsimond.waterline.launcher.ui

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import java.awt.Rectangle
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class WindowSizeTest {

    @Test
    fun `fits the screen without changing shape or growing`() {
        assertEquals(DpSize(1280.dp, 720.dp), windowSize(Rectangle(1920, 1040)))
        // Un portable 1920 × 1080 à 150 %, barre des tâches déduite.
        assertEquals(DpSize(1200.dp, 675.dp), windowSize(Rectangle(1280, 675)))
        assertEquals(DpSize(1024.dp, 576.dp), windowSize(Rectangle(1024, 728)))
    }
}
