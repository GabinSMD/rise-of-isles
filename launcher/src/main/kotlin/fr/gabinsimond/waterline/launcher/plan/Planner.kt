package fr.gabinsimond.waterline.launcher.plan

import fr.gabinsimond.waterline.launcher.manifest.PackManifest
import fr.gabinsimond.waterline.launcher.state.InstallState

/**
 * Compare ce qui est installé à ce qui devrait l'être.
 *
 * C'est le cœur de valeur du launcher, et il est volontairement une fonction pure : trois
 * valeurs entrent, une liste d'actions sort. Les cas qui cassent les launcheurs en production —
 * fichier corrompu, mod retiré, mod ajouté par le joueur, montée de version — se prouvent donc
 * en millisecondes, sans réseau et sans disque.
 *
 * Trois règles gouvernent le calcul.
 *
 * **Un fichier est conforme s'il a la bonne empreinte**, pas s'il a le bon nom.
 *
 * **Un fichier absent du manifeste n'est supprimé que si le journal dit que nous l'avons
 * posé.** C'est ainsi qu'une minimap ajoutée par un joueur survit aux mises à jour.
 *
 * **L'ordre est déterministe** : les entrées du manifeste dans leur ordre, puis les suppressions
 * triées, puis les fichiers laissés. Un plan reproductible se teste, se journalise et s'affiche
 * sans surprise.
 */
object Planner {

    fun plan(
        manifest: PackManifest,
        onDisk: Map<String, String>,
        state: InstallState,
    ): List<Action> {
        val actions = mutableListOf<Action>()
        val expected = manifest.mods.map { it.file }.toSet()

        for (mod in manifest.mods) {
            val present = onDisk[mod.file]?.lowercase()
            actions += when {
                present == null -> Action.Download(mod)
                present == mod.sha256.lowercase() -> Action.Keep(mod.file)
                else -> Action.Replace(mod)
            }
        }

        val leftovers = onDisk.keys.filterNot { it in expected }.sorted()
        actions += leftovers.filter { state.owns(it) }.map { Action.Remove(it) }
        actions += leftovers.filterNot { state.owns(it) }.map { Action.Leave(it) }

        return actions
    }
}
