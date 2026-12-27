package fr.gabinsimond.waterline.core.gunnery;

import java.util.Objects;

/**
 * Un bloc, vu du boulet : sa nature et sa dureté. La couche forge le construit à partir de
 * l'état de bloc ; le cœur n'en sait pas plus.
 *
 * @param kind     ce que le boulet en fait
 * @param hardness dureté, à la manière de Minecraft (planche de chêne : 2)
 */
public record Material(Kind kind, double hardness) {

    public enum Kind {
        /** Rien à traverser. */
        AIR,
        /** Freine le boulet, peut le faire ricocher à angle rasant. */
        WATER,
        /** Coque, pont, cloison : se casse si l'énergie suffit. */
        SOLID,
        /** Mât, vergue : se casse, à un coût qui dépend de la munition. */
        RIGGING,
        /** Toile : jamais cassée, déchirée. */
        SAIL,
        /** Bedrock et consorts : arrête tout. */
        UNBREAKABLE
    }

    public static final Material AIR = new Material(Kind.AIR, 0.0);
    public static final Material WATER = new Material(Kind.WATER, 0.0);
    public static final Material SAIL = new Material(Kind.SAIL, 0.0);
    public static final Material UNBREAKABLE = new Material(Kind.UNBREAKABLE, Double.POSITIVE_INFINITY);

    public Material {
        Objects.requireNonNull(kind, "kind");
        if (!(hardness >= 0.0)) {
            throw new IllegalArgumentException("dureté négative ou indéfinie : " + hardness);
        }
    }

    public static Material solid(double hardness) {
        return new Material(Kind.SOLID, hardness);
    }

    public static Material rigging(double hardness) {
        return new Material(Kind.RIGGING, hardness);
    }
}
