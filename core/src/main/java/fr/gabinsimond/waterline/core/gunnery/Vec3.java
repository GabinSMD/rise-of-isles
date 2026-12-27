package fr.gabinsimond.waterline.core.gunnery;

/**
 * Vecteur immuable minimal, en mètres ou en mètres par seconde selon l'usage.
 *
 * <p>Pas de JOML : {@code core} ne l'importe pas, c'est la règle qui garde le modèle vivant si
 * VS2 change. L'artillerie manipule assez de vitesses et de directions pour qu'un type dédié
 * évite des erreurs d'ordre d'arguments.
 *
 * <p>Attention à l'égalité : un record compare ses {@code double} avec {@link Double#compare},
 * pour qui {@code −0.0 ≠ 0.0}. Comparer deux vecteurs calculés par distance, pas par
 * {@code equals}.
 */
public record Vec3(double x, double y, double z) {

    public static final Vec3 ZERO = new Vec3(0, 0, 0);

    /** Le haut du monde : Minecraft compte les y vers le ciel. */
    public static final Vec3 UP = new Vec3(0, 1, 0);

    /** Sous cette longueur, un vecteur n'a pas de direction. */
    private static final double MIN_LENGTH = 1e-12;

    public Vec3 plus(Vec3 o) {
        return new Vec3(x + o.x, y + o.y, z + o.z);
    }

    public Vec3 minus(Vec3 o) {
        return new Vec3(x - o.x, y - o.y, z - o.z);
    }

    public Vec3 scale(double k) {
        return new Vec3(x * k, y * k, z * k);
    }

    public double dot(Vec3 o) {
        return x * o.x + y * o.y + z * o.z;
    }

    /** Produit vectoriel, règle de la main droite. */
    public Vec3 cross(Vec3 o) {
        return new Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x);
    }

    public double length() {
        return Math.sqrt(dot(this));
    }

    /**
     * Le même vecteur ramené à la longueur 1.
     *
     * @throws IllegalStateException si le vecteur est nul
     */
    public Vec3 normalized() {
        double len = length();
        if (!(len >= MIN_LENGTH)) {
            throw new IllegalStateException("vecteur nul : aucune direction");
        }
        return scale(1.0 / len);
    }
}
