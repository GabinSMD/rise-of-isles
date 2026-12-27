package fr.gabinsimond.waterline.launcher.verify

import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec

/**
 * Signature détachée du manifeste, en ed25519.
 *
 * Aujourd'hui le manifeste voyage en HTTPS derrière un tailnet privé et le risque est nul. Le
 * jour où il devient public, c'est le fichier qui dit à des inconnus quels binaires exécuter :
 * il doit alors être authentifié indépendamment du transport. L'ajouter maintenant coûte trente
 * lignes ; l'ajouter après coup imposerait de migrer tous les launcheurs déjà déployés.
 *
 * Ed25519 est fourni par le JDK depuis Java 15 — aucune dépendance cryptographique tierce.
 *
 * **Toute anomalie rend `false`, jamais une exception.** Une signature tronquée, une clé absurde
 * ou un tableau vide sont des cas ordinaires face à un fichier distant : les traiter comme des
 * pannes ferait remonter des traces au joueur là où « ce manifeste n'est pas authentique »
 * suffit.
 */
object ManifestSignature {

    private const val ALGORITHM = "Ed25519"

    fun generateKeyPair(): Pair<ByteArray, ByteArray> {
        val pair = KeyPairGenerator.getInstance(ALGORITHM).generateKeyPair()
        return pair.private.encoded to pair.public.encoded
    }

    fun sign(manifestBytes: ByteArray, privateKeyDer: ByteArray): ByteArray {
        val key = KeyFactory.getInstance(ALGORITHM)
            .generatePrivate(PKCS8EncodedKeySpec(privateKeyDer))
        return Signature.getInstance(ALGORITHM).run {
            initSign(key)
            update(manifestBytes)
            sign()
        }
    }

    fun verify(manifestBytes: ByteArray, signature: ByteArray, publicKeyDer: ByteArray): Boolean =
        try {
            val key = KeyFactory.getInstance(ALGORITHM)
                .generatePublic(X509EncodedKeySpec(publicKeyDer))
            Signature.getInstance(ALGORITHM).run {
                initVerify(key)
                update(manifestBytes)
                verify(signature)
            }
        } catch (e: Exception) {
            false
        }
}
