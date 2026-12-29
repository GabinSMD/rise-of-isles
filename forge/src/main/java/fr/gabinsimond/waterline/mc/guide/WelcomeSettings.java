package fr.gabinsimond.waterline.mc.guide;

import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;
import net.minecraftforge.common.ForgeConfigSpec.ConfigValue;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

/** L'accueil d'un joueur, dans {@code serverconfig/waterline-accueil.toml} du monde. */
public final class WelcomeSettings {

    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder().push("regles");

    static final BooleanValue RULES = B
        .comment("Montrer les règles à qui ne les a pas encore acceptées. Jamais en solo.")
        .define("actives", true);
    static final IntValue EDITION = B
        .comment("À augmenter après un changement de fond : chacun devra les accepter de nouveau.")
        .defineInRange("edition", 1, 1, 10_000);
    static final ConfigValue<List<? extends String>> LINES = B
        .comment("Une règle par ligne. Cinq ou six courtes se lisent, vingt non.")
        .defineList("lignes", List.of(
            "Respectez les autres : ni insulte, ni haine, ni harcèlement.",
            "Pas de triche, ni de mod qui avantage.",
            "Piller et couler, c'est le jeu. S'acharner sur quelqu'un, non.",
            "Les ports sont neutres : on n'y attaque personne.",
            "Un souci ? /signaler prévient l'équipe."), one -> one instanceof String);
    static final ConfigValue<String> NOTICE = B
        .comment("Ce que le serveur garde en mémoire, montré sous les règles quand GriefLogger est installé.")
        .define("avis", "Le serveur note le chat, les commandes, les connexions, et ce que chacun casse, pose, "
            + "prend ou jette. Seule l'équipe peut le lire, pour régler les litiges.");

    static {
        B.pop().push("premiersPas");
    }

    static final BooleanValue GUIDE = B
        .comment("Guider un nouveau joueur jusqu'à sa première livraison.")
        .define("actifs", true);
    static final IntValue BONUS = B
        .comment("Doublons offerts à la fin, une seule fois par joueur.")
        .defineInRange("prime", 15, 0, 10_000);

    public static final ForgeConfigSpec SPEC = B.pop().build();

    private WelcomeSettings() {}
}
