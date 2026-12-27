package fr.gabinsimond.waterline.launcher.verify

/**
 * La clé publique qui authentifie les manifestes, embarquée dans le binaire.
 *
 * **Embarquée, et non lue sur le disque.** Une clé qu'on va chercher dans un fichier à côté est
 * une clé qu'un attaquant peut remplacer, et la signature ne protégerait alors plus rien : il
 * suffirait de substituer clé et manifeste ensemble. Embarquée, elle est aussi difficile à
 * changer que le launcher lui-même — c'est exactement la propriété recherchée.
 *
 * Corollaire opérationnel : **renouveler la paire de clés oblige à réémettre tous les
 * launcheurs déployés.** C'est le prix de la garantie, et la raison pour laquelle la clé privée
 * ne doit jamais quitter la machine de publication.
 */
object PublicKey {

    private const val RESOURCE = "/manifest-key.pub"

    fun embedded(): ByteArray =
        PublicKey::class.java.getResourceAsStream(RESOURCE)?.use { it.readBytes() }
            ?: throw IllegalStateException(
                "clé publique absente du binaire : $RESOURCE. Ce launcher ne peut " +
                    "authentifier aucun manifeste et ne doit rien installer.")
}
