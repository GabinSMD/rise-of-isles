package fr.gabinsimond.waterline.core.pet;

/**
 * Ce qu'un singe a le droit de prendre à un joueur, et quand. La règle tient en une phrase : une petite prise, rarement,
 * jamais dans ce qu'on tient ou porte, et qu'on peut reprendre en rattrapant le voleur.
 */
public final class Larceny {

    /** Les neuf premières cases du sac sont la barre d'objets : ce qu'on y met sert à se défendre. */
    public static final int FIRST = 9;
    /** Une de plus que la dernière case du sac. Armure et main gauche viennent après. */
    public static final int END = 36;

    public enum Verdict {
        OUI(""),
        REPOS("Votre singe boude encore : laissez-le souffler."),
        CHARGE("Votre singe a déjà les pattes pleines."),
        ABRI("Terre neutre : les singes s'y tiennent bien."),
        CHEZ_LUI("Sur son île et hors bataille, on ne lui prend rien."),
        COMPAGNON("On ne vole pas son propre équipage."),
        INTERDIT("Sur ce serveur, les singes ne volent pas les joueurs."),
        TROP_TOT("Votre singe vient de faire les poches à quelqu'un. Attendez un peu."),
        DEJA_VOLE("On l'a déjà volé il y a peu : il tient ses poches."),
        TROP_LOIN("Trop loin pour votre singe.");

        private final String words;

        Verdict(String words) {
            this.words = words;
        }

        /** Ce qu'on dit au maître. */
        public String words() {
            return words;
        }
    }

    private Larceny() {}

    /** Vrai si l'on peut prendre à cette case, et dans cette pile. */
    public static boolean within(int slot, int most, boolean marked) {
        return slot >= FIRST && slot < END && most > 1 && !marked;
    }

    /** Combien il en prend. */
    public static int handful(int count, int most) {
        return Math.max(0, Math.min(count, most));
    }

    /**
     * @param sinceThief  millisecondes depuis le dernier vol de ce maître sur un joueur
     * @param sinceVictim millisecondes depuis le dernier vol subi par cette victime, de n'importe qui
     */
    public static Verdict pause(long sinceThief, long sinceVictim, int thiefMinutes, int victimMinutes) {
        if (sinceThief >= 0 && sinceThief < thiefMinutes * 60_000L) {
            return Verdict.TROP_TOT;
        }
        return sinceVictim >= 0 && sinceVictim < victimMinutes * 60_000L ? Verdict.DEJA_VOLE : Verdict.OUI;
    }
}
