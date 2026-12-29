package fr.gabinsimond.waterline.mc.quest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.gabinsimond.waterline.core.quest.Quest;
import fr.gabinsimond.waterline.core.quest.Quest.Kind;
import fr.gabinsimond.waterline.core.quest.Quest.Stage;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.town.StartIsle;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;

/**
 * Les quêtes de l'île de départ, telles que son paquet les écrit : le jar n'en contient aucune.
 *
 * <p>Relues à chaque {@code /reload}. Une quête mal écrite est laissée de côté, et le journal dit pourquoi.
 */
final class QuestBook {

    private static final ResourceLocation FILE =
        new ResourceLocation(Waterline.MOD_ID, "structures/depart/quetes.json");

    /** @param wrong ce qu'on répond à un mauvais choix ; vide si c'est le bon */
    record Choice(String words, String wrong) {}

    record Page(String text, List<Choice> choices) {}

    /** Des bêtes ou des bandits, autour d'un point. {@code crowd} : combien à la fois. */
    record Prey(String name, EntityType<?> type, int size, boolean caught, int crowd, Place place) {}

    record Place(String name, BlockPos at, int radius) {}

    /**
     * Ce qu'une étape a de plus que sa règle.
     *
     * @param hint    ce que le coin de l'écran en dit
     * @param pages   ce que dit l'habitant, ou ce qu'on lit en arrivant
     * @param lacking ce qu'il dit tant qu'il manque quelque chose
     * @param price   ce que cette conversation coûte
     */
    record Scene(String hint, List<Page> pages, String lacking, int price, List<ItemStack> wanted,
                 List<ItemStack> gifts, List<Prey> preys, List<Place> places, boolean rowed, Deed deed) {}

    /** Ce que le jeu sait déjà constater. */
    enum Deed { LIVRAISON, EQUIPAGE, BARRE, CANON }

    /**
     * @param offer la réplique du joueur qui ouvre la conversation
     * @param end   ce qu'on lit quand tout est fini
     */
    record Tale(Quest quest, List<Scene> scenes, String offer, int pay, List<ItemStack> gifts, String end) {}

    private static ResourceManager read;
    private static Map<String, Tale> tales = Map.of();
    private static Map<String, BlockPos> folk = Map.of();

    private QuestBook() {}

    /** Toutes les quêtes, dans l'ordre du fichier ; aucune tant que l'île n'est pas bâtie. */
    static Map<String, Tale> tales(MinecraftServer server) {
        ResourceManager now = server.getResourceManager();
        if (now != read && StartIsle.corner(server).isPresent()) {
            read = now;
            load(server, StartIsle.corner(server).get());
        }
        return read == now ? tales : Map.of();
    }

    /** Où se tient un habitant. */
    static Optional<BlockPos> home(String who) {
        return Optional.ofNullable(folk.get(who));
    }

    private static void load(MinecraftServer server, BlockPos corner) {
        folk = StartIsle.folk(server);
        Map<String, Tale> all = new LinkedHashMap<>();
        server.getResourceManager().getResource(FILE).ifPresent(resource -> {
            try (Reader reader = resource.openAsReader()) {
                for (JsonElement one : GsonHelper.getAsJsonArray(GsonHelper.parse(reader), "quetes")) {
                    String id = GsonHelper.getAsString(one.getAsJsonObject(), "id", "?");
                    try {
                        if (all.putIfAbsent(id, tale(one.getAsJsonObject(), id, corner)) != null) {
                            throw new IllegalArgumentException("deux quêtes portent ce nom");
                        }
                    } catch (RuntimeException | CommandSyntaxException e) {
                        Waterline.LOGGER.error("quête « {} » laissée de côté : {}", id, e.toString());
                    }
                }
            } catch (IOException | RuntimeException e) {
                Waterline.LOGGER.error("quêtes : fichier illisible", e);
            }
        });
        all.values().forEach(tale -> tale.quest().after().stream().filter(id -> !all.containsKey(id)).forEach(id ->
            Waterline.LOGGER.error("quête « {} » : elle attend « {} », qui n'existe pas", tale.quest().id(), id)));
        tales = all;
        Waterline.LOGGER.info("quêtes : {} lues", all.size());
    }

    // ------------------------------------------------------------------ une quête

    private static Tale tale(JsonObject json, String id, BlockPos corner) throws CommandSyntaxException {
        List<Stage> stages = new ArrayList<>();
        List<Scene> scenes = new ArrayList<>();
        for (JsonElement one : GsonHelper.getAsJsonArray(json, "etapes")) {
            JsonObject stage = one.getAsJsonObject();
            Kind kind = Kind.valueOf(GsonHelper.getAsString(stage, "faire").toUpperCase(Locale.ROOT));
            String who = kind == Kind.PARLER || kind == Kind.APPORTER ? GsonHelper.getAsString(stage, "qui") : "";
            if (!who.isEmpty() && !folk.containsKey(who)) {
                throw new IllegalArgumentException("« " + who + " » n'habite pas l'île");
            }
            Scene scene = scene(stage, kind, corner);
            stages.add(new Stage(kind, who, switch (kind) {
                case PARLER, APPORTER -> List.of();
                case CHASSER -> goals(stage);
                case ALLER -> scene.places().stream().map(place -> 1).toList();
                case FAIT -> List.of(1);
            }));
            if (!who.isEmpty() && scene.pages().isEmpty()) {
                throw new IllegalArgumentException("« " + who + " » n'a rien à dire");
            }
            scenes.add(scene);
        }
        String title = GsonHelper.getAsString(json, "titre");
        return new Tale(new Quest(id, title, strings(json, "apres"), stages, GsonHelper.getAsBoolean(json, "fil", false),
            GsonHelper.getAsBoolean(json, "chaqueJour", false)), scenes, GsonHelper.getAsString(json, "offre", title),
            GsonHelper.getAsInt(json, "paie", 0), items(json, "don"), GsonHelper.getAsString(json, "fin", ""));
    }

    private static Scene scene(JsonObject json, Kind kind, BlockPos corner) throws CommandSyntaxException {
        List<Page> pages = new ArrayList<>();
        for (JsonElement one : GsonHelper.getAsJsonArray(json, "dit", new JsonArray())) {
            if (one.isJsonPrimitive()) {
                pages.add(new Page(one.getAsString(), List.of()));
                continue;
            }
            List<Choice> choices = new ArrayList<>();
            for (JsonElement choice : GsonHelper.getAsJsonArray(one.getAsJsonObject(), "choix", new JsonArray())) {
                choices.add(new Choice(GsonHelper.getAsString(choice.getAsJsonObject(), "mots"),
                    GsonHelper.getAsString(choice.getAsJsonObject(), "faux", "")));
            }
            if (!choices.isEmpty() && choices.stream().noneMatch(choice -> choice.wrong().isEmpty())) {
                throw new IllegalArgumentException("aucun bon choix : la conversation ne finirait jamais");
            }
            pages.add(new Page(GsonHelper.getAsString(one.getAsJsonObject(), "texte"), choices));
        }
        List<Prey> preys = new ArrayList<>();
        for (JsonElement one : GsonHelper.getAsJsonArray(json, "cibles", new JsonArray())) {
            JsonObject prey = one.getAsJsonObject();
            ResourceLocation type = new ResourceLocation(GsonHelper.getAsString(prey, "espece"));
            if (!BuiltInRegistries.ENTITY_TYPE.containsKey(type)) {
                throw new IllegalArgumentException("espèce inconnue : " + type);
            }
            preys.add(new Prey(GsonHelper.getAsString(prey, "nom"), BuiltInRegistries.ENTITY_TYPE.get(type),
                GsonHelper.getAsInt(prey, "taille", 0), GsonHelper.getAsBoolean(prey, "attraper", false),
                GsonHelper.getAsInt(prey, "ensemble", 1), place(prey, corner)));
        }
        List<Place> places = new ArrayList<>();
        for (JsonElement one : GsonHelper.getAsJsonArray(json, "lieux", new JsonArray())) {
            places.add(place(one.getAsJsonObject(), corner));
        }
        if (kind == Kind.CHASSER && preys.isEmpty() || kind == Kind.ALLER && places.isEmpty()) {
            throw new IllegalArgumentException("une étape n'a pas de but");
        }
        List<ItemStack> wanted = items(json, "objets");
        if (kind == Kind.APPORTER && wanted.isEmpty()) {
            throw new IllegalArgumentException("une étape n'a rien à apporter");
        }
        return new Scene(GsonHelper.getAsString(json, "indice", ""), pages, GsonHelper.getAsString(json, "manque", ""),
            GsonHelper.getAsInt(json, "prix", 0), wanted, items(json, "don"), preys, places,
            GsonHelper.getAsBoolean(json, "barque", false), kind == Kind.FAIT
            ? Deed.valueOf(GsonHelper.getAsString(json, "quoi").toUpperCase(Locale.ROOT)) : null);
    }

    private static List<Integer> goals(JsonObject stage) {
        List<Integer> goals = new ArrayList<>();
        GsonHelper.getAsJsonArray(stage, "cibles", new JsonArray())
            .forEach(prey -> goals.add(GsonHelper.getAsInt(prey.getAsJsonObject(), "combien", 1)));
        return goals;
    }

    private static Place place(JsonObject json, BlockPos corner) {
        JsonArray at = GsonHelper.getAsJsonArray(json, "ou");
        return new Place(GsonHelper.getAsString(json, "nom"),
            corner.offset(at.get(0).getAsInt(), at.get(1).getAsInt(), at.get(2).getAsInt()),
            GsonHelper.getAsInt(json, "rayon", 5));
    }

    private static List<String> strings(JsonObject json, String key) {
        List<String> all = new ArrayList<>();
        GsonHelper.getAsJsonArray(json, key, new JsonArray()).forEach(one -> all.add(one.getAsString()));
        return all;
    }

    /** « minecraft:stick 10 », ou un objet complet au format des commandes, « {id:"…",Count:1b,tag:{…}} ». */
    private static List<ItemStack> items(JsonObject json, String key) throws CommandSyntaxException {
        List<ItemStack> all = new ArrayList<>();
        for (String text : strings(json, key)) {
            ItemStack stack;
            if (text.startsWith("{")) {
                stack = ItemStack.of(TagParser.parseTag(text));
            } else {
                String[] words = text.split(" ");
                stack = new ItemStack(BuiltInRegistries.ITEM.get(new ResourceLocation(words[0])),
                    words.length > 1 ? Integer.parseInt(words[1]) : 1);
            }
            if (stack.isEmpty()) {
                throw new IllegalArgumentException("objet inconnu : " + text);
            }
            all.add(stack);
        }
        return all;
    }
}
