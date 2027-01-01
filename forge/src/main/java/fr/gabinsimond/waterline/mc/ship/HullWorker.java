package fr.gabinsimond.waterline.mc.ship;

import fr.gabinsimond.waterline.core.Compartment;
import fr.gabinsimond.waterline.core.CompartmentDetector;
import fr.gabinsimond.waterline.core.RestartableWorker;
import fr.gabinsimond.waterline.mc.Waterline;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Exécute la détection de compartiments hors du thread serveur.
 *
 * <p>Le flood-fill d'une coque de 7 200 voxels coûte environ 0,1 ms — négligeable seul, mais
 * une bordée en déclenche plusieurs et le thread serveur n'a pas de marge à donner. Un unique
 * thread démon suffit : les balayages sont rares (au plus un par navire toutes les dix ticks)
 * et les sérialiser évite de saturer le processeur quand une flotte entière encaisse.
 */
public final class HullWorker {

    private static final int SEAL_RADIUS = 1;

    private static final RestartableWorker WORKER =
        new RestartableWorker("waterline-hull-worker");

    private static final AtomicLong GENERATION = new AtomicLong();

    private HullWorker() {}

    /**
     * @param publisher reçoit le modèle résolu, sur le thread worker. L'implémentation doit se
     *                  contenter d'écrire une référence {@code volatile} : elle n'est pas sur
     *                  le thread serveur et ne doit toucher à rien du jeu.
     */
    public static void submit(HullSnapshot snapshot, Consumer<HullModel> publisher) {
        WORKER.submit(() -> {
            try {
                List<Compartment> comps =
                    CompartmentDetector.detect(snapshot.grid(), SEAL_RADIUS, snapshot.wounds());
                publisher.accept(
                    new HullModel(snapshot.grid(), comps, GENERATION.incrementAndGet()));
            } catch (RuntimeException e) {
                // Un worker qui meurt en silence donnerait un navire qui cesse simplement de
                // flotter, sans trace. On veut la trace.
                Waterline.LOGGER.error("Échec du calcul de coque pour le navire {}",
                    snapshot.shipId(), e);
            }
        });
    }

    /** À l'arrêt du serveur. Le monde suivant, dans la même JVM, relance le thread. */
    public static void shutdown() {
        WORKER.stop();
    }
}
