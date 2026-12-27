package fr.gabinsimond.waterline.launcher.server

import com.sun.net.httpserver.HttpServer
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ServerTest {

    private fun replying(reply: ByteArray, use: (Int) -> Unit) = ServerSocket(0).use { server ->
        thread(isDaemon = true) {
            server.accept().use { socket ->
                val input = socket.getInputStream()
                repeat(2) { input.readNBytes(input.read()) } // poignée de main, puis demande
                DataOutputStream(socket.getOutputStream()).run { write(reply); flush() }
            }
        }
        use(server.localPort)
    }

    private fun statusPacket(json: String): ByteArray {
        fun varInt(n: Int) = if (n < 128) byteArrayOf(n.toByte())
            else byteArrayOf((n and 0x7F or 0x80).toByte(), (n ushr 7).toByte())
        val text = json.toByteArray()
        val body = byteArrayOf(0) + varInt(text.size) + text
        return varInt(body.size) + body
    }

    @Test
    fun `reads how many players are aboard`() {
        val motd = "x".repeat(200) // assez long pour une taille sur deux octets
        replying(statusPacket("""{"description":"$motd","players":{"max":20,"online":3}}""")) {
            assertEquals(ServerStatus(3, 20), ServerPing.ask("127.0.0.1", it))
        }
    }

    @Test
    fun `a nonsense reply is a server we cannot join`() =
        replying(statusPacket("""{"players":"beaucoup"}""")) {
            assertNull(ServerPing.ask("127.0.0.1", it))
        }

    @Test
    fun `a closed port is a server we cannot join`() {
        val port = ServerSocket(0).use { it.localPort }
        assertNull(ServerPing.ask("127.0.0.1", port, 500))
    }

    private fun harbour(replies: Map<String, String>, use: (Harbour) -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { ex ->
            val body = replies[ex.requestURI.path]?.toByteArray()
            ex.sendResponseHeaders(if (body == null) 500 else 200, body?.size?.toLong() ?: -1)
            ex.responseBody.use { out -> body?.let { out.write(it) } }
        }
        server.start()
        try {
            use(Harbour("http://127.0.0.1:${server.address.port}/"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `reads the state and the log, ignoring what it does not know`() = harbour(
        mapOf(
            "/v1/etat" to """{"ouvert":true,"joueurs":3,"max":20,"nouveau":1,"annonce":{"texte":"Blocus ce soir","quand":1}}""",
            "/v1/journal" to """{"evenements":[{"n":4,"texte":"Morvan a honoré un contrat.","quand":1798402292000}]}""")) {
        assertEquals(HarbourState(true, 3, 20, false, Announcement("Blocus ce soir")), it.state())
        assertEquals(listOf(LogEntry("Morvan a honoré un contrat.", 1798402292000)), it.log())
    }

    @Test
    fun `an absent field stays absent`() = harbour(mapOf("/v1/etat" to "{}")) {
        assertNull(it.state()!!.joueurs)
        assertNull(it.state()!!.ouvert)
    }

    @Test
    fun `a broken harbour is no harbour`() = harbour(mapOf("/v1/etat" to "<html>")) {
        assertNull(it.state())
        assertNull(it.log())
    }
}
