package fr.gabinsimond.waterline.core.sea;

import java.util.Random;

/**
 * Le vent, le même sur toute la mer.
 *
 * <p>Beau temps, il tourne sans qu'on le voie tourner : une dizaine de degrés par minute, jamais plus d'une
 * trentaine. En tempête il force, saute d'un bord à l'autre et vient par rafales.
 *
 * @param toward où il va, en radians : 0 au nord (−z), positif vers l'est (+x), comme les caps de {@link Pilot}
 * @param force  1 pour une bonne brise
 */
public record Wind(double toward, double force) {

    public static final Wind STEADY = new Wind(0, 1);

    /** Trois balancements de périodes sans commune mesure : le vent ne repasse jamais par le même chemin. */
    private static final double[] TURNS = {67, 29, 11};
    private static final double[] SWINGS = {1.9, 1.1, 0.35};

    /** Le vent d'un temps ordinaire. La même graine et le même instant rendent le même vent. */
    public static Wind fair(long seed, double minutes) {
        Random random = new Random(seed ^ 0x57494E44L);
        double toward = random.nextDouble() * 2 * Math.PI;
        for (int i = 0; i < TURNS.length; i++) {
            toward += SWINGS[i] * Math.sin(2 * Math.PI * (minutes / TURNS[i] + random.nextDouble()));
        }
        double force = 1 + 0.2 * Math.sin(2 * Math.PI * (minutes / 23 + random.nextDouble()))
            + 0.1 * Math.sin(2 * Math.PI * (minutes / 7 + random.nextDouble()));
        return new Wind(Pilot.wrap(toward), force);
    }

    /**
     * Le même vent, dans une tempête.
     *
     * @param strength de 0, elle n'est pas encore là, à 1
     * @param push     ce qu'elle ajoute à la force : 1,4 pour un vent plus fort de 40 %
     */
    public Wind storm(double strength, double push, double seconds) {
        double veer = 0.55 * Math.sin(2 * Math.PI * seconds / 43) + 0.3 * Math.sin(2 * Math.PI * seconds / 17);
        double gust = 0.18 * Math.sin(2 * Math.PI * seconds / 13) + 0.12 * Math.sin(2 * Math.PI * seconds / 5.3);
        return new Wind(Pilot.wrap(toward + strength * veer), force * (1 + strength * (push * (1 + gust) - 1)));
    }

    public double east() {
        return Math.sin(toward);
    }

    public double south() {
        return -Math.cos(toward);
    }

    /** Combien il est dans le dos du navire à ce cap : 1 en plein, 0 dès qu'il vient de côté ou de face. */
    public double astern(double heading) {
        return Math.max(0, Math.cos(heading - toward));
    }

    /**
     * Ce qu'il ajoute à la poussée des voiles, qui s'orientent seules : jamais moins que 1, pour que naviguer reste
     * simple. Personne n'a à louvoyer.
     *
     * @param bonus ce que donne une bonne brise en plein dos : 0,3 pour 30 % de plus
     */
    public double drive(double heading, double bonus) {
        return 1 + bonus * astern(heading) * Math.min(force, 1.5);
    }

    /** « Vent dans le dos ». */
    public String side(double heading) {
        double back = Math.cos(heading - toward);
        return back > 0.5 ? "Vent dans le dos" : back > -0.5 ? "Vent de côté" : "Vent de face";
    }

    /** « Bonne brise ». */
    public String title() {
        return force < 0.85 ? "Petite brise" : force < 1.15 ? "Bonne brise" : force < 1.4 ? "Vent frais"
            : force < 1.75 ? "Grand frais" : "Coup de vent";
    }

    /** « du nord-ouest » : un marin nomme le vent par là d'où il vient. */
    public String from() {
        String[] names = {"du nord", "du nord-est", "d'est", "du sud-est", "du sud", "du sud-ouest", "d'ouest", "du nord-ouest"};
        return names[Math.floorMod((int) Math.round(Math.toDegrees(toward + Math.PI) / 45), 8)];
    }
}
