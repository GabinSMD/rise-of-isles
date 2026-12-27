package fr.gabinsimond.waterline.launcher.server

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class ServerStatus(val players: Int, val max: Int)

/**
 * Demande au serveur Minecraft s'il est là, comme le fait l'écran multijoueur du jeu.
 *
 * Toute panne rend `null` : vu d'ici, un serveur éteint, un Tailscale coupé et une réponse
 * absurde sont le même fait, « on ne peut pas le rejoindre ».
 */
object ServerPing {

    /** Protocole de la 1.20.1. Le serveur répond de toute façon, quelle que soit la valeur. */
    private const val PROTOCOL = 763
    private const val MAX_REPLY = 1 shl 20

    fun ask(host: String, port: Int, timeoutMillis: Int = 4000): ServerStatus? = try {
        Socket().use { socket ->
            socket.soTimeout = timeoutMillis
            socket.connect(InetSocketAddress(host, port), timeoutMillis)
            val out = DataOutputStream(socket.getOutputStream())
            out.packet {
                writeVarInt(0)
                writeVarInt(PROTOCOL)
                val name = host.toByteArray()
                writeVarInt(name.size)
                write(name)
                writeShort(port)
                writeVarInt(1)
            }
            out.packet { writeVarInt(0) }
            out.flush()

            val input = DataInputStream(socket.getInputStream())
            input.readVarInt() // longueur du paquet
            if (input.readVarInt() != 0) throw IOException("réponse inattendue")
            val size = input.readVarInt()
            if (size !in 0..MAX_REPLY) throw IOException("réponse trop longue")
            read(String(ByteArray(size).also { input.readFully(it) }))
        }
    } catch (e: Exception) {
        null
    }

    private fun read(reply: String): ServerStatus {
        val players = Json.parseToJsonElement(reply).jsonObject.getValue("players").jsonObject
        return ServerStatus(
            players.getValue("online").jsonPrimitive.int, players.getValue("max").jsonPrimitive.int)
    }

    private fun DataOutputStream.packet(content: DataOutputStream.() -> Unit) {
        val body = ByteArrayOutputStream()
        DataOutputStream(body).content()
        writeVarInt(body.size())
        body.writeTo(this)
    }

    private fun DataOutputStream.writeVarInt(value: Int) {
        var rest = value
        while (rest and 0x7F.inv() != 0) {
            writeByte((rest and 0x7F) or 0x80)
            rest = rest ushr 7
        }
        writeByte(rest)
    }

    private fun DataInputStream.readVarInt(): Int {
        var value = 0
        for (shift in 0..28 step 7) {
            val byte = readUnsignedByte()
            value = value or ((byte and 0x7F) shl shift)
            if (byte and 0x80 == 0) return value
        }
        throw IOException("entier trop long")
    }
}
