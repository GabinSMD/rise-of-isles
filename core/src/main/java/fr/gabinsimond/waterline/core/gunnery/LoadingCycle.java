package fr.gabinsimond.waterline.core.gunnery;

import java.util.Objects;

/**
 * Le service d'une pièce (spec §6.1) : écouvillon, poudre (1 à 3 gargousses), boulet, mise à feu.
 *
 * <p>Immuable : chaque geste rend un {@link Step}. Un refus rend {@code this} inchangé et une
 * raison en français, affichée telle quelle. Le pointage n'est pas une étape du cycle : il se
 * fait à tout moment.
 *
 * @param stage       où en est le service
 * @param charges     gargousses dans le tube
 * @param munition    ce qui est chargé par-dessus, {@code null} avant le boulet
 * @param readyAtTick premier tick où la pièce peut de nouveau tirer
 */
public record LoadingCycle(Stage stage, int charges, Munition munition, long readyAtTick) {

    public enum Stage {
        /** Encrassée par le dernier coup : il faut écouvillonner. */
        FOUL,
        /** Propre et vide. */
        CLEAN,
        /** De la poudre, pas encore de boulet. */
        CHARGED,
        /** Prête à faire feu. */
        LOADED
    }

    /** Le résultat d'un geste. {@code fired} n'est rempli que par une mise à feu acceptée. */
    public record Step(LoadingCycle next, Shot fired, String refusal) {

        public boolean accepted() {
            return refusal == null;
        }
    }

    /** Ce qui sort du tube. */
    public record Shot(int charges, Munition munition) {
    }

    /** Une pièce neuve : propre, vide, prête à être chargée. */
    public static LoadingCycle ready() {
        return new LoadingCycle(Stage.CLEAN, 0, null, 0L);
    }

    public Step swab() {
        if (stage != Stage.FOUL) {
            return refuse("la pièce est déjà propre");
        }
        return accept(new LoadingCycle(Stage.CLEAN, 0, null, readyAtTick));
    }

    public Step addCharge() {
        return switch (stage) {
            case FOUL -> refuse("écouvillonner d'abord");
            case LOADED -> refuse("le boulet est déjà chargé");
            case CLEAN, CHARGED -> charges >= GunSpec.MAX_CHARGES
                ? refuse("trois gargousses au plus")
                : accept(new LoadingCycle(Stage.CHARGED, charges + 1, null, readyAtTick));
        };
    }

    public Step loadShot(Munition m) {
        Objects.requireNonNull(m, "munition");
        if (stage == Stage.LOADED) {
            return refuse("le boulet est déjà chargé");
        }
        if (stage != Stage.CHARGED) {
            return refuse("pas de poudre");
        }
        return accept(new LoadingCycle(Stage.LOADED, charges, m, readyAtTick));
    }

    public Step fire(long nowTick, GunSpec spec) {
        if (stage != Stage.LOADED) {
            return refuse("rien à tirer");
        }
        if (nowTick < readyAtTick) {
            return refuse("rechargement en cours");
        }
        LoadingCycle after = new LoadingCycle(Stage.FOUL, 0, null,
            nowTick + spec.calibre().reloadTicks());
        return new Step(after, new Shot(charges, munition), null);
    }

    private Step accept(LoadingCycle next) {
        return new Step(next, null, null);
    }

    private Step refuse(String reason) {
        return new Step(this, null, reason);
    }
}
