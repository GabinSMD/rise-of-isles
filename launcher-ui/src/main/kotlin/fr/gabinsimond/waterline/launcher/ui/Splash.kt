package fr.gabinsimond.waterline.launcher.ui

import fr.gabinsimond.waterline.launcher.state.Tint
import java.awt.AWTEvent
import java.awt.Color
import java.awt.Cursor
import java.awt.Dimension
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.Toolkit
import java.awt.event.AWTEventListener
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.WindowEvent
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import javax.swing.JComponent
import javax.swing.JFrame
import javax.swing.SwingUtilities

/** Java tient ce chargeur de classes de qui ouvre la première fenêtre : il faut le lui changer aussi. */
internal fun useLoader(loader: ClassLoader) {
    Thread.currentThread().contextClassLoader = loader
    if (Splash.shown) SwingUtilities.invokeAndWait { Thread.currentThread().contextClassLoader = loader }
}

/** La petite carte montrée pendant une mise à jour. En Swing : Compose appartient à la version à venir. */
internal class Splash(private val tint: Tint) {

    @Volatile
    var later = false
        private set
    private var frame: JFrame? = null
    private var label = ""
    private var part = -1f

    fun show(text: String) = onScreen {
        label = text
        if (frame == null) {
            frame = JFrame(SERVER_NAME).apply {
                isUndecorated = true
                iconImage = ICON
                contentPane = Card()
                pack()
                setLocationRelativeTo(null)
                defaultCloseOperation = JFrame.DO_NOTHING_ON_CLOSE
                isVisible = true
            }
            shown = true
        }
        frame!!.repaint()
    }

    fun progress(done: Long, total: Long) = onScreen {
        part = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else -1f
        frame?.repaint()
    }

    /** Pas avant : sans aucune fenêtre ouverte, Java croirait le programme fini et l'écran resterait vide. */
    fun closeBehindNextWindow() {
        val own = frame ?: return
        val toolkit = Toolkit.getDefaultToolkit()
        toolkit.addAWTEventListener(object : AWTEventListener {
            override fun eventDispatched(event: AWTEvent) {
                if (event.id != WindowEvent.WINDOW_OPENED || event.source === own) return
                toolkit.removeAWTEventListener(this)
                own.dispose()
            }
        }, AWTEvent.WINDOW_EVENT_MASK)
    }

    private fun onScreen(change: () -> Unit) = SwingUtilities.invokeAndWait(change)

    private inner class Card : JComponent() {
        private val skip = Rectangle(CARD_WIDTH - 130, CARD_HEIGHT - 52, 106, 32)

        init {
            preferredSize = Dimension(CARD_WIDTH, CARD_HEIGHT)
            val mouse = object : MouseAdapter() {
                override fun mouseClicked(event: MouseEvent) {
                    if (event.point in skip) later = true
                }

                override fun mouseMoved(event: MouseEvent) {
                    cursor = Cursor.getPredefinedCursor(if (event.point in skip) Cursor.HAND_CURSOR else Cursor.DEFAULT_CURSOR)
                }
            }
            addMouseListener(mouse)
            addMouseMotionListener(mouse)
        }

        override fun paintComponent(graphics: Graphics) {
            val g = graphics as Graphics2D
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.color = Color(tint.ground)
            g.fillRect(0, 0, CARD_WIDTH, CARD_HEIGHT)
            g.color = Color(tint.patch)
            g.drawRect(0, 0, CARD_WIDTH - 1, CARD_HEIGHT - 1)
            g.drawImage(ICON, 24, 24, 56, 56, null)
            g.color = SAIL
            g.font = TITLE
            g.drawString(SERVER_NAME, 96, 54)
            g.font = BODY
            g.drawString(label, 96, 78)
            g.drawString("Plus tard", skip.x + (skip.width - g.fontMetrics.stringWidth("Plus tard")) / 2, skip.y + 21)
            g.color = Color(tint.patch)
            g.drawRoundRect(skip.x, skip.y, skip.width, skip.height, 12, 12)
            g.fillRoundRect(24, CARD_HEIGHT - 39, BAR, 6, 6, 6)
            if (part > 0) {
                g.color = GOLD
                g.fillRoundRect(24, CARD_HEIGHT - 39, (BAR * part).toInt(), 6, 6, 6)
            }
        }
    }

    companion object {
        // Ni WIDTH ni HEIGHT : tout composant de Java en a déjà, qui valent 1 et 2.
        private const val CARD_WIDTH = 420
        private const val CARD_HEIGHT = 156
        private const val BAR = CARD_WIDTH - 178
        private val SAIL = Color(0xF6ECD9)
        private val GOLD = Color(0xF2BE5C)
        private val ICON: BufferedImage by lazy { ImageIO.read(stream("img/icone.png")) }
        private val TITLE by lazy { font("fonts/grenze-gotisch-bold.ttf", 32f) }
        private val BODY by lazy { font("fonts/hanken-grotesk-regular.ttf", 15f) }

        var shown = false
            private set

        private fun stream(path: String) = Splash::class.java.getResourceAsStream("/$path")!!
        private fun font(path: String, size: Float) =
            stream(path).use { Font.createFont(Font.TRUETYPE_FONT, it) }.deriveFont(size)
    }
}
