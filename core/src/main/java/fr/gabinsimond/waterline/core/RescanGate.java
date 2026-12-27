package fr.gabinsimond.waterline.core;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Étrangle les recalculs de géométrie.
 *
 * <p>Une bordée casse quarante blocs dans le même tick du serveur. Recalculer quarante fois
 * la même coque serait absurde : le drapeau « sale » s'arme quarante fois et ne déclenche
 * qu'un seul balayage.
 *
 * <p>{@link #markDirty()} est appelé depuis le mixin, c'est-à-dire potentiellement hors du
 * thread serveur : le drapeau est donc atomique. {@link #shouldRescan(long)} n'est appelé que
 * depuis le tick serveur, et lui seul touche à la date du dernier balayage.
 */
public final class RescanGate {

    private final int minimumInterval;
    private final AtomicBoolean dirty = new AtomicBoolean(false);
    private long lastRescanTick = Long.MIN_VALUE;

    public RescanGate(int minimumInterval) {
        if (minimumInterval < 0) {
            throw new IllegalArgumentException("intervalle de recalcul négatif");
        }
        this.minimumInterval = minimumInterval;
    }

    public void markDirty() {
        dirty.set(true);
    }

    public boolean isDirty() {
        return dirty.get();
    }

    /**
     * Vrai si un balayage est dû maintenant. Consomme le drapeau quand il rend vrai ; sinon
     * le conserve, pour que le besoin soit seulement différé et jamais perdu.
     */
    public boolean shouldRescan(long tick) {
        if (!dirty.get()) {
            return false;
        }
        long elapsed = tick - lastRescanTick;
        // Un compteur qui recule — rechargement de monde — ne doit pas geler le mod.
        if (elapsed >= 0 && elapsed < minimumInterval) {
            return false;
        }
        lastRescanTick = tick;
        dirty.set(false);
        return true;
    }
}
