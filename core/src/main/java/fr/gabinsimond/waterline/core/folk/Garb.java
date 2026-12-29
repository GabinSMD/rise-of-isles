package fr.gabinsimond.waterline.core.folk;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Les tenues des gens d'un port ou d'une île. Les images sont dessinées par {@code scripts/habiller_habitants.py}, sous
 * les mêmes noms.
 */
public enum Garb {
    // L'ordre compte : la première qui se reconnaît dans le métier l'emporte.
    VAGABOND("alco|ivrogne|vagabond|prisonn|bon a rien|donjon|mendiant",
        "Une pièce, marin ? Non ? Tant pis.", "J'ai eu un navire, moi aussi.", "Le rhum est cher, le soleil est gratuit."),
    PIRATE("pirate|flibust|filbust|boucanier",
        "Tu cherches un équipage, ou des ennuis ?", "Un pavillon noir, ça se mérite.",
        "La mer est à qui la prend."),
    CONTREBANDIER("contreb|bracon|voleur|mysterieu|receleur|espion",
        "Tu ne m'as pas vu.", "Pas si fort. On nous écoute.", "La nuit, tout se vend."),
    CAPITAINE("^capitaine|amiral|commandant",
        "Un bon équipage vaut mieux qu'un bon navire.", "J'ai perdu deux navires. Jamais un homme.",
        "Garde un œil sur l'horizon, et l'autre sur ta cale."),
    CORSAIRE("corsaire|quartier|navigat|mercenaire|lieutenant",
        "Je me bats pour qui me paie, et toujours en mer.", "Vise la ligne de flottaison. Le reste suivra.",
        "Une lettre de marque, et le pillage devient un métier."),
    MATELOT("mousse|matelot|can+on+ier|gabier|passeur|marin",
        "Belle brise, aujourd'hui.", "On repart à la marée. Enfin, dès qu'on nous paie.",
        "Hisse trop de toile, et le mât s'en souviendra."),
    NOTABLE("banqui|instruct|secret|contro|architect|monsieur|dame|gouverneur|fille du",
        "Chacun paie ses dettes, ici.", "Tenez-vous bien, on vous regarde.", "Cette île n'est à personne. C'est ce qui la sauve."),
    MARCHAND("marchan|commerc|tresor|negoc|vendeur",
        "Tout s'achète, tout se vend.", "Les prix changent avec le vent.", "Reviens les cales pleines."),
    TAVERNIER("cuisin|vigneron|tavern|aubergiste",
        "Assieds-toi, il reste du ragoût.", "Ici, les armes restent à la ceinture.", "On boit d'abord, on parle ensuite."),
    FORGERON("forgeron|armurier",
        "Attention, c'est chaud.", "Un boulet mal coulé tue celui qui le tire.", "Le sel mange le fer. J'ai toujours du travail."),
    PECHEUR("pecheur|pecheuse",
        "Chut. Ça mord.", "Par petit fond, on ne pêche pas que du poisson.", "La mer donne à qui se tait."),
    CHARPENTIER("charpent|mineur|bucheron|tanneu|macon|calfat",
        "Du bon bois, et rien ne coule.", "Une planche de travers, et c'est l'eau qui entre.",
        "Je répare ce que les canons défont."),
    SAVANT("alchim|sorci|botan|chaman|heal|gueris|medecin",
        "Ne touche pas à ça.", "Les étoiles mentent moins que les cartes.", "J'ai de quoi soigner. J'ai aussi le contraire."),
    GARDE("garde|soldat|sentinelle",
        "Circule, marin.", "Pas de bagarre ici.", "Je vois passer tous les pavillons."),
    PAYSAN("paysan|villageois|animalier|maman|enfant|tisse|chasseur|fermi",
        "La terre ne tangue pas, elle.", "Tu arrives de loin ?", "Tant que les navires viennent, on mange.");

    /** Combien de visages différents par tenue, pour un homme comme pour une femme. Le dernier est vieux. */
    public static final int FACES = 4;

    private static final Pattern OLD = Pattern.compile("\\bvieu|\\bvieil");
    private static final Pattern WOMAN =
        Pattern.compile("paysanne|villageoise|tisseuse|maman|fille|pecheuse|marchande|voyageuse|sorciere|dame\\b|reine");

    /** Qui n'a pas de métier vient de la mer : c'est une île de marins. */
    private static final Garb[] SEAFARERS = {PIRATE, MATELOT, CORSAIRE, PIRATE, CONTREBANDIER, MATELOT, PAYSAN};

    private final Pattern trades;
    private final List<String> idle;

    Garb(String trades, String... idle) {
        this.trades = Pattern.compile(trades);
        this.idle = List.of(idle);
    }

    /** Ce que dit quelqu'un à qui l'on n'a rien donné à dire. */
    public List<String> idle() {
        return idle;
    }

    public static Optional<Garb> byId(String id) {
        for (Garb one : values()) {
            if (one.name().equalsIgnoreCase(id)) {
                return Optional.of(one);
            }
        }
        return Optional.empty();
    }

    /**
     * La tenue de quelqu'un d'après son nom complet : « Anatole, forgeron ». La même personne est toujours habillée pareil.
     */
    public static Attire guess(String title) {
        String plain = plain(title);
        String trade = plain.contains(",") ? plain.substring(plain.indexOf(',') + 1).strip() : "";
        int dice = Math.floorMod(plain.hashCode() * 31 >> 3, 9973);
        Garb found = SEAFARERS[dice % SEAFARERS.length];
        for (Garb one : values()) {
            if (one.trades.matcher(trade.isEmpty() ? plain : trade).find()) {
                found = one;
                break;
            }
        }
        boolean old = OLD.matcher(plain).find();
        return new Attire(found, WOMAN.matcher(trade).find(), old ? FACES - 1 : dice / 7 % FACES);
    }

    private static String plain(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}
