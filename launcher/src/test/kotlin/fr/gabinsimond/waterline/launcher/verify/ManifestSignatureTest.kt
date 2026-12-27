package fr.gabinsimond.waterline.launcher.verify

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue

class ManifestSignatureTest {

    private val payload = """{ "schema": 1 }""".toByteArray()

    @Test
    fun `accepts a signature it produced`() {
        val (priv, pub) = ManifestSignature.generateKeyPair()
        val sig = ManifestSignature.sign(payload, priv)
        assertTrue(ManifestSignature.verify(payload, sig, pub))
    }

    @Test
    fun `rejects a payload modified by a single byte`() {
        val (priv, pub) = ManifestSignature.generateKeyPair()
        val sig = ManifestSignature.sign(payload, priv)

        val tampered = payload.copyOf()
        tampered[tampered.lastIndex] = (tampered.last() + 1).toByte()

        assertFalse(ManifestSignature.verify(tampered, sig, pub))
    }

    @Test
    fun `rejects a signature from another key`() {
        val (priv, _) = ManifestSignature.generateKeyPair()
        val (_, otherPub) = ManifestSignature.generateKeyPair()
        val sig = ManifestSignature.sign(payload, priv)
        assertFalse(ManifestSignature.verify(payload, sig, otherPub))
    }

    @Test
    fun `rejects a truncated signature without throwing`() {
        val (priv, pub) = ManifestSignature.generateKeyPair()
        val sig = ManifestSignature.sign(payload, priv)
        assertFalse(ManifestSignature.verify(payload, sig.copyOf(sig.size - 1), pub))
    }

    @Test
    fun `rejects garbage in place of a key without throwing`() {
        val (priv, _) = ManifestSignature.generateKeyPair()
        val sig = ManifestSignature.sign(payload, priv)
        assertFalse(ManifestSignature.verify(payload, sig, ByteArray(32) { 7 }))
    }

    @Test
    fun `rejects an empty signature`() {
        val (_, pub) = ManifestSignature.generateKeyPair()
        assertFalse(ManifestSignature.verify(payload, ByteArray(0), pub))
    }
}
