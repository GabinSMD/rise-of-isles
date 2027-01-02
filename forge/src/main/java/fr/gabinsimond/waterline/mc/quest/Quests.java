package fr.gabinsimond.waterline.mc.quest;

import fr.gabinsimond.waterline.core.crew.Crew;
import fr.gabinsimond.waterline.core.port.Contract;
import fr.gabinsimond.waterline.core.port.ContractKind;
import fr.gabinsimond.waterline.core.quest.Logbook;
import fr.gabinsimond.waterline.core.quest.Quest;
import fr.gabinsimond.waterline.core.quest.Quest.Kind;
import fr.gabinsimond.waterline.core.quest.Quest.Stage;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.folk.Talk;
import fr.gabinsimond.waterline.mc.folk.Townsman;
import fr.gabinsimond.waterline.mc.guide.Welcome;
import fr.gabinsimond.waterline.mc.isle.IsleLedger;
import fr.gabinsimond.waterline.mc.mooring.Ferryman;
import fr.gabinsimond.waterline.mc.net.ContractView.Target;
import fr.gabinsimond.waterline.mc.net.StepView;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.PortLedger;
import fr.gabinsimond.waterline.mc.quest.QuestBook.Choice;
import fr.gabinsimond.waterline.mc.quest.QuestBook.Deed;
import fr.gabinsimond.waterline.mc.quest.QuestBook.Need;
import fr.gabinsimond.waterline.mc.quest.QuestBook.Page;
import fr.gabinsimond.waterline.mc.quest.QuestBook.Place;
import fr.gabinsimond.waterline.mc.quest.QuestBook.Scene;
import fr.gabinsimond.waterline.mc.quest.QuestBook.Tale;
import fr.gabinsimond.waterline.mc.sea.Foe;
import fr.gabinsimond.waterline.mc.sea.Legends;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Les quêtes que donnent les habitants de l'île de départ et des ports : ce qu'ils en disent, et ce qui les fait avancer. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Quests {

    /** À cette distance, on voit que quelqu'un a quelque chose à nous dire. */
    private static final double BECKON = 24;

    /** De si près, on a fait la traversée ensemble. */
    private static final double ASHORE = 64;

    /** Le souvenir d'avoir tenu une île. */
    private static final String LANDED = "ile=tenue";

    private Quests() {}

    static long today() {
        return LocalDate.now().toEpochDay();
    }

    static Collection<Tale> tales(ServerPlayer player) {
        return QuestBook.tales(player.server).values();
    }

    static Logbook log(ServerPlayer player) {
        return QuestLedger.of(player.server).of(player.getUUID());
    }

    /** Ce qu'il est en train de faire dans cette quête, ou {@code null}. */
    static Scene scene(ServerPlayer player, Tale tale, Kind kind) {
        Logbook log = log(player);
        return log.stage(tale.quest()).filter(stage -> stage.kind() == kind)
            .map(stage -> tale.scenes().get(log.number(tale.quest()))).orElse(null);
    }

    // ------------------------------------------------------------------ ce que dit l'habitant

    /**
     * La page par laquelle il commence si une quête le concerne : ce qu'on attendait de lui, ou la suite de l'histoire.
     *
     * @param usual sa conversation de tous les jours, toujours à portée
     */
    public static Optional<Talk.Page> opening(ServerPlayer player, Townsman one, Function<ServerPlayer, Talk.Page> usual) {
        String who = one.getName().getString();
        for (Tale tale : tales(player)) {
            Scene scene = awaited(player, tale, who);
            if (scene != null) {
                return Optional.of(scene.wanted().isEmpty() || carries(player, scene)
                    ? page(player, tale, scene, 0, usual) : missing(scene, usual));
            }
        }
        for (Tale tale : tales(player)) {
            if (tale.quest().story() && offered(player, tale, who)) {
                return Optional.of(page(player, tale, tale.scenes().get(0), 0, usual));
            }
        }
        return Optional.empty();
    }

    /** Les services qu'il demande, à mettre parmi les réponses de sa conversation. */
    public static List<Talk.Reply> offers(ServerPlayer player, Townsman one, Function<ServerPlayer, Talk.Page> usual) {
        String who = one.getName().getString();
        return tales(player).stream().filter(tale -> offered(player, tale, who))
            .map(tale -> new Talk.Reply(tale.offer(), true, to -> page(to, tale, tale.scenes().get(0), 0, usual)))
            .limit(2).toList();
    }

    private static boolean offered(ServerPlayer player, Tale tale, String who) {
        return tale.quest().stages().get(0).who().equals(who) && mayStart(player, tale);
    }

    private static boolean mayStart(ServerPlayer player, Tale tale) {
        return log(player).mayStart(tale.quest(), today()) && (tale.need() != Need.COURONNE
            || IsleLedger.of(player.server).conquest().crowns().stream()
                .anyMatch(crown -> crown.sailors().contains(player.getGameProfile().getName())));
    }

    private static Scene awaited(ServerPlayer player, Tale tale, String who) {
        Logbook log = log(player);
        return log.stage(tale.quest()).filter(stage -> stage.who().equals(who))
            .map(stage -> tale.scenes().get(log.number(tale.quest()))).orElse(null);
    }

    /** La première page, à partir de celle-ci, qui s'adresse à ce joueur ; après la dernière, le nombre de pages. */
    private static int meant(ServerPlayer player, Scene scene, int from) {
        int at = from;
        while (at < scene.pages().size() && !scene.pages().get(at).only().isEmpty()
                && !log(player).recalls(scene.pages().get(at).only())) {
            at++;
        }
        return at;
    }

    private static Talk.Page page(ServerPlayer reader, Tale tale, Scene scene, int from, Function<ServerPlayer, Talk.Page> usual) {
        int at = meant(reader, scene, from);
        if (at == scene.pages().size()) { // la suite n'était que pour d'autres
            return conclude(reader, tale, scene, usual);
        }
        Page page = scene.pages().get(at);
        boolean last = at + 1 == scene.pages().size();
        Function<ServerPlayer, Talk.Page> on = player -> last ? conclude(player, tale, scene, usual)
            : page(player, tale, scene, at + 1, usual);
        List<Talk.Reply> replies = new ArrayList<>();
        boolean trap = page.choices().stream().anyMatch(choice -> !choice.wrong().isEmpty()); // l'or trahirait la bonne réponse
        for (Choice choice : page.choices()) {
            replies.add(choice.wrong().isEmpty() ? new Talk.Reply(choice.words(), !trap && page.choices().size() == 1,
                    player -> chosen(player, tale, scene, choice) ? on.apply(player) : null)
                : Talk.ask(choice.words(), player -> new Talk.Page(choice.wrong(), List.of(
                    Talk.ask("Je recommence", again -> page(again, tale, scene, at, usual)), Talk.bye()))));
        }
        if (replies.isEmpty()) {
            replies.add(new Talk.Reply(!scene.wanted().isEmpty() && last ? "Voilà pour vous" : last ? "Entendu"
                : "Et ensuite ?", true, on));
        }
        replies.add(Talk.ask("Une autre fois", usual));
        return new Talk.Page(named(reader, page.text()), replies);
    }

    /** Retient ce choix. Faux si la conversation n'a plus lieu d'être : on a pu y renoncer pendant qu'on lisait. */
    private static boolean chosen(ServerPlayer player, Tale tale, Scene scene, Choice choice) {
        if (choice.mark().isEmpty()) {
            return true;
        }
        Logbook log = log(player);
        boolean current = log.open().containsKey(tale.quest().id())
            ? tale.scenes().get(log.number(tale.quest())) == scene
            : scene == tale.scenes().get(0) && mayStart(player, tale);
        if (current && log.mark(choice.mark())) {
            QuestLedger.of(player.server).setDirty();
        }
        return current;
    }

    /** « @p » est le nom de qui lit. */
    private static String named(ServerPlayer player, String text) {
        return text.replace("@p", player.getGameProfile().getName());
    }

    /** Combien, le coin de l'écran le dit : lui seul connaît le nom des objets dans la langue du joueur. */
    private static Talk.Page missing(Scene scene, Function<ServerPlayer, Talk.Page> usual) {
        return new Talk.Page(scene.lacking().isEmpty() ? "Il m'en manque encore." : scene.lacking(),
            List.of(Talk.ask("Parlons d'autre chose", usual), Talk.bye()));
    }

    /** La conversation est finie. Tout se revérifie ici : il a pu se passer bien des choses pendant qu'on lisait. */
    private static Talk.Page conclude(ServerPlayer player, Tale tale, Scene scene, Function<ServerPlayer, Talk.Page> usual) {
        Quest quest = tale.quest();
        Logbook log = log(player);
        boolean opens = scene == tale.scenes().get(0) && !log.open().containsKey(quest.id());
        if (opens ? !mayStart(player, tale)
                : log.stage(quest).isEmpty() || tale.scenes().get(log.number(quest)) != scene) {
            return null;
        }
        if (!carries(player, scene)) {
            return missing(scene, usual);
        }
        if (scene.price() > 0 && !Goods.charge(player, scene.price())) {
            return new Talk.Page("C'est " + scene.price() + " doublons, et tu en as " + Goods.purse(player) + ".",
                List.of(Talk.ask("Parlons d'autre chose", usual), Talk.bye()));
        }
        scene.wanted().forEach(item -> take(player, item));
        if (opens) {
            tell(player, Component.literal("Nouvelle quête : " + quest.title()).withStyle(ChatFormatting.GOLD));
            grant(player, scene);
            settled(player, tale, log.accept(quest, today()));
        } else {
            advance(player, tale);
        }
        return null;
    }

    private static int held(ServerPlayer player, ItemStack item) {
        return player.getInventory().countItem(item.getItem());
    }

    private static boolean carries(ServerPlayer player, Scene scene) {
        return scene.wanted().stream().allMatch(item -> held(player, item) >= item.getCount());
    }

    private static void take(ServerPlayer player, ItemStack item) {
        player.getInventory().clearOrCountMatchingItems(stack -> stack.is(item.getItem()), item.getCount(),
            player.inventoryMenu.getCraftSlots());
    }

    // ------------------------------------------------------------------ avancer

    /** L'étape en cours est faite : on donne ce qu'elle donne, et on passe à la suite. */
    private static void advance(ServerPlayer player, Tale tale) {
        grant(player, tale.scenes().get(log(player).number(tale.quest())));
        settled(player, tale, log(player).advance(tale.quest(), today()));
    }

    private static void settled(ServerPlayer player, Tale tale, boolean over) {
        QuestLedger.of(player.server).setDirty();
        if (over) {
            gifts(player, tale.gifts());
            if (tale.pay() > 0) {
                Goods.pay(player, tale.pay());
            }
            tell(player, Component.literal("Quête terminée : " + tale.quest().title()
                + (tale.pay() > 0 ? ". Vous recevez " + tale.pay() + " doublons." : "")).withStyle(ChatFormatting.GOLD));
            if (!tale.end().isEmpty()) {
                tell(player, Component.literal(tale.end()).withStyle(ChatFormatting.ITALIC));
            }
            if (!tale.news().isEmpty()) {
                player.server.getPlayerList().broadcastSystemMessage(Component.literal(named(player, tale.news()))
                    .withStyle(ChatFormatting.GOLD), false);
            }
            player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1.1f);
        }
        Welcome.refresh(player);
    }

    /** Une bête abattue, un lieu atteint. */
    static void count(ServerPlayer player, Tale tale, int goal) {
        if (log(player).left(tale.quest(), goal) == 0) {
            return;
        }
        boolean all = log(player).count(tale.quest(), goal);
        QuestLedger.of(player.server).setDirty();
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.4f, all ? 1.4f : 1);
        if (all) {
            advance(player, tale);
        } else {
            Welcome.refresh(player);
        }
    }

    /** Il vient de tenir la barre, ou de tirer au canon. */
    public static void helmed(ServerPlayer player) {
        did(player, Deed.BARRE);
    }

    public static void fired(ServerPlayer player) {
        did(player, Deed.CANON);
    }

    /** Il vient d'honorer ce contrat. La cargaison compte pour tous ceux de son équipage qui sont là. */
    public static void delivered(ServerPlayer player, Contract contract) {
        if (contract.kind() != ContractKind.CARGAISON) {
            return;
        }
        List<UUID> crew = CrewLedger.of(player.server).roster().of(player.getUUID()).map(Crew::members).orElse(List.of());
        for (ServerPlayer one : List.copyOf(player.serverLevel().players())) {
            if (one == player || crew.contains(one.getUUID()) && one.distanceTo(player) < ASHORE) {
                carried(one, contract);
            }
        }
    }

    private static void carried(ServerPlayer player, Contract contract) {
        for (Tale tale : List.copyOf(tales(player))) {
            Scene scene = scene(player, tale, Kind.FAIT);
            if (scene != null && scene.deed() == Deed.CARGAISON && (scene.port() == null || scene.port() == contract.to())) {
                advance(player, tale);
            }
        }
    }

    /** Ce monstre vient d'être vaincu, par lui ou sous ses yeux. */
    public static void defeated(ServerPlayer player, Foe foe) {
        for (Tale tale : List.copyOf(tales(player))) {
            Scene scene = scene(player, tale, Kind.AFFRONTER);
            if (scene != null && scene.foe() == foe) {
                advance(player, tale);
                read(player, scene);
            }
        }
    }

    /** Ce qu'on lit quand personne ne parle. */
    private static void read(ServerPlayer player, Scene scene) {
        for (int at = meant(player, scene, 0); at < scene.pages().size(); at = meant(player, scene, at + 1)) {
            tell(player, Component.literal(named(player, scene.pages().get(at).text())).withStyle(ChatFormatting.ITALIC));
        }
    }

    private static void did(ServerPlayer player, Deed deed) {
        for (Tale tale : List.copyOf(tales(player))) {
            Scene scene = scene(player, tale, Kind.FAIT);
            if (scene != null && scene.deed() == deed) {
                advance(player, tale);
            }
        }
    }

    private static void grant(ServerPlayer player, Scene scene) {
        gifts(player, scene.gifts());
        if (scene.chart()) {
            Legends.chart(player);
        }
    }

    private static void gifts(ServerPlayer player, List<ItemStack> gifts) {
        gifts.forEach(gift -> Goods.give(player, gift.copy()));
    }

    private static void tell(ServerPlayer player, Component text) {
        player.sendSystemMessage(text);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 20 != 7 || player.level().dimension() != ServerLevel.OVERWORLD
                || tales(player).isEmpty()) {
            return;
        }
        beckon(player);
        settle(player);
        if (log(player).open().isEmpty()) {
            return;
        }
        for (Tale tale : tales(player)) {
            arrive(player, tale);
            Scene scene = scene(player, tale, Kind.CHASSER);
            if (scene != null) {
                Hunts.stock(player, tale, scene);
            }
            Scene fight = scene(player, tale, Kind.AFFRONTER);
            if (fight != null) {
                Legends.summon(player, fight.foe());
            }
        }
        if (CrewLedger.of(player.server).roster().of(player.getUUID()).isPresent()) {
            did(player, Deed.EQUIPAGE);
        }
        if (PortLedger.of(player.server).honouredBy(player.getUUID()) > 0) {
            did(player, Deed.LIVRAISON);
        }
        if (log(player).recalls(LANDED)) {
            did(player, Deed.ILE);
        }
    }

    /** Une île tenue un jour compte pour toujours, même perdue avant que l'histoire n'en parle. */
    private static void settle(ServerPlayer player) {
        if (!log(player).recalls(LANDED) && CrewLedger.of(player.server).roster().of(player.getUUID())
                .filter(crew -> IsleLedger.of(player.server).conquest().held(crew.id()) > 0).isPresent()) {
            log(player).mark(LANDED);
            QuestLedger.of(player.server).setDirty();
        }
    }

    private static void arrive(ServerPlayer player, Tale tale) {
        Scene scene = scene(player, tale, Kind.ALLER);
        if (scene == null || scene.rowed() && !(player.getVehicle() instanceof Boat)) {
            return;
        }
        for (int i = 0; i < scene.places().size(); i++) {
            Place place = scene.places().get(i);
            if (log(player).left(tale.quest(), i) > 0 && within(player, place)) {
                boolean last = log(player).stage(tale.quest()).orElseThrow().goals().size() == 1 || remaining(player, tale) == 1;
                count(player, tale, i);
                if (last) {
                    read(player, scene);
                }
                return;
            }
        }
    }

    private static boolean within(ServerPlayer player, Place place) {
        BlockPos at = place.at();
        return Math.hypot(player.getX() - at.getX() - 0.5, player.getZ() - at.getZ() - 0.5) <= place.radius()
            && Math.abs(player.getY() - at.getY()) <= Math.max(3, place.radius() / 2.0);
    }

    private static int remaining(ServerPlayer player, Tale tale) {
        Stage stage = log(player).stage(tale.quest()).orElseThrow();
        int left = 0;
        for (int i = 0; i < stage.goals().size(); i++) {
            left += log(player).left(tale.quest(), i);
        }
        return left;
    }

    /** Des étincelles au-dessus de qui a quelque chose à lui dire ; lui seul les voit. */
    private static void beckon(ServerPlayer player) {
        for (Townsman one : player.level().getEntitiesOfClass(Townsman.class, player.getBoundingBox().inflate(BECKON))) {
            String who = one.getName().getString();
            boolean story = false;
            boolean service = false;
            for (Tale tale : tales(player)) {
                if (awaited(player, tale, who) != null || offered(player, tale, who)) {
                    story |= tale.quest().story();
                    service = true;
                }
            }
            if (service) {
                player.serverLevel().sendParticles(player, story ? ParticleTypes.WAX_ON : ParticleTypes.HAPPY_VILLAGER,
                    false, one.getX(), one.getY() + 2.4, one.getZ(), 3, 0.15, 0.15, 0.15, 0);
            }
        }
    }

    // ------------------------------------------------------------------ le coin de l'écran

    /** Ce que la quête suivie demande maintenant, ou vide si le guide des premiers pas a mieux à dire. */
    public static Optional<StepView> reminder(ServerPlayer player) {
        Logbook log = log(player);
        for (Tale tale : tales(player)) {
            Quest quest = tale.quest();
            if (!quest.id().equals(log.followed()) || log.stage(quest).isEmpty()) {
                continue;
            }
            Scene scene = tale.scenes().get(log.number(quest));
            if (scene.deed() == Deed.LIVRAISON && Welcome.guided(player)) {
                return Optional.empty(); // le guide des premiers pas explique mieux comment livrer
            }
            return Optional.of(new StepView(quest.title(), log.number(quest), quest.stages().size() - 1,
                describe(player, tale, scene), heading(player, tale, scene)));
        }
        return Welcome.guided(player) ? next(player) : Optional.empty();
    }

    /** Entre deux chapitres, qui raconte la suite ; l'ouverture, elle, revient au guide des premiers pas. */
    private static Optional<StepView> next(ServerPlayer player) {
        Logbook log = log(player);
        for (Tale tale : tales(player)) {
            Quest quest = tale.quest();
            if (quest.story() && log.open().containsKey(quest.id())) {
                return Optional.empty(); // rangée exprès
            }
            if (quest.story() && !quest.after().isEmpty() && mayStart(player, tale)) {
                String who = quest.stages().get(0).who();
                return Optional.of(new StepView(quest.title(), 1, 0, Component.literal(brief(who)
                    + " a quelque chose à vous dire."), QuestBook.home(player.server, who).map(at ->
                        new Target(brief(who), at.getX(), at.getZ()))));
            }
        }
        return Optional.empty();
    }

    private static MutableComponent describe(ServerPlayer player, Tale tale, Scene scene) {
        Logbook log = log(player);
        Stage stage = log.stage(tale.quest()).orElseThrow();
        MutableComponent text = Component.literal(scene.hint().isEmpty() ? "Allez voir " + brief(stage.who()) + "."
            : scene.hint());
        for (int i = 0; i < stage.goals().size() && stage.kind() == Kind.CHASSER; i++) {
            int goal = stage.goals().get(i);
            if (goal > 1) { // une seule bête : la flèche la nomme déjà
                text.append((i == 0 ? " " : ", ") + scene.preys().get(i).name() + " "
                    + (goal - log.left(tale.quest(), i)) + "/" + goal);
            }
        }
        for (int i = 0; i < scene.wanted().size(); i++) {
            ItemStack item = scene.wanted().get(i);
            text.append(i == 0 ? " " : ", ").append(item.getHoverName())
                .append(" " + Math.min(held(player, item), item.getCount()) + "/" + item.getCount());
        }
        return text;
    }

    /** « Jean, tonnelier » devient « Jean ». */
    private static String brief(String who) {
        return who.split(",")[0];
    }

    /** Le but le plus proche qui reste à faire. */
    private static Optional<Target> heading(ServerPlayer player, Tale tale, Scene scene) {
        Stage stage = log(player).stage(tale.quest()).orElseThrow();
        List<Place> places = new ArrayList<>();
        if (!stage.who().isEmpty()) {
            QuestBook.home(player.server, stage.who()).ifPresent(at -> places.add(new Place(brief(stage.who()), at, 0)));
        }
        if (scene.port() != null) {
            PortLedger.of(player.server).where(scene.port()).ifPresent(at ->
                places.add(new Place(scene.port().title(), at.pos(), 0)));
        }
        if (scene.foe() != null) {
            Legends.lair(player, scene.foe()).ifPresent(at ->
                places.add(new Place(scene.foe() == Foe.CRABE ? "Le coffre" : "L'épave", at, 0)));
        }
        for (int i = 0; i < stage.goals().size() && (stage.kind() == Kind.CHASSER || stage.kind() == Kind.ALLER); i++) {
            if (log(player).left(tale.quest(), i) > 0) {
                places.add(stage.kind() == Kind.CHASSER ? scene.preys().get(i).place() : scene.places().get(i));
            }
        }
        if (scene.rowed() && !(player.getVehicle() instanceof Boat)) { // par l'eau : le ponton d'abord, s'il n'est pas déjà rendu
            Ferryman.nearest(player).ifPresent(at -> places.removeIf(place ->
                place.at().distToCenterSqr(player.position()) > at.distToCenterSqr(player.position())));
            if (places.isEmpty()) {
                return Ferryman.nearest(player).map(at -> new Target("Ponton des barques", at.getX(), at.getZ()));
            }
        }
        return places.stream().min(Comparator.comparingDouble(place -> place.at().distToCenterSqr(player.position())))
            .map(place -> new Target(place.name(), place.at().getX(), place.at().getZ()));
    }

    // ------------------------------------------------------------------ le carnet

    /** Ce qui est en cours, et ce qu'on peut en faire. */
    static int read(ServerPlayer player) {
        Logbook log = log(player);
        List<Tale> open = tales(player).stream().filter(tale -> log.stage(tale.quest()).isPresent()).toList();
        long finished = tales(player).stream().filter(tale -> log.done().containsKey(tale.quest().id())).count();
        tell(player, Component.literal("Vos quêtes : " + open.size() + " en cours, " + finished + " finie"
            + (finished > 1 ? "s" : "") + " sur " + tales(player).size() + ".").withStyle(ChatFormatting.GOLD));
        for (Tale tale : open) {
            String id = tale.quest().id();
            boolean followed = id.equals(log.followed());
            tell(player, Component.literal((followed ? "» " : "• ") + tale.quest().title()).withStyle(ChatFormatting.BOLD)
                .append(Component.literal(" ").append(describe(player, tale, tale.scenes().get(log.number(tale.quest())))).append(" ")
                    .withStyle(style -> style.withBold(false)))
                .append(followed ? button("[ranger]", "/quetes ranger", "Ne plus l'afficher à l'écran")
                    : button("[suivre]", "/quetes suivre " + id, "L'afficher à l'écran"))
                .append(" ").append(button("[laisser]", "/quetes laisser " + id, "Y renoncer ; on pourra la reprendre du début")));
        }
        if (open.isEmpty()) {
            tell(player, Component.literal(tales(player).isEmpty() ? "Personne n'a besoin de vous ici."
                : "Cherchez les habitants qui brillent sur l'île de départ : ils ont quelque chose à vous dire."));
        }
        return open.size();
    }

    private static MutableComponent button(String words, String command, String hint) {
        return Component.literal(words).withStyle(style -> style.withBold(false).withColor(ChatFormatting.YELLOW)
            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(hint))));
    }

    static int follow(ServerPlayer player, String quest) {
        return change(player, log(player).follow(quest), quest.isEmpty() ? "Quête rangée. /quetes pour la retrouver."
            : "Quête affichée à l'écran.");
    }

    static int drop(ServerPlayer player, String quest) {
        return change(player, log(player).drop(quest), "Quête laissée. Vous pourrez la reprendre du début.");
    }

    /** Pour un opérateur : « en cours : chasse 2 ; finies : suite ». */
    static String summary(ServerPlayer player) {
        Logbook log = log(player);
        return "En cours : " + log.open().entrySet().stream().map(one -> one.getKey() + " " + one.getValue().stage()
            + (one.getValue().counts().isEmpty() ? "" : " " + one.getValue().counts())).collect(Collectors.joining(", "))
            + " ; finies : " + String.join(", ", log.done().keySet());
    }

    static void forget(ServerPlayer player) {
        QuestLedger.of(player.server).forget(player.getUUID());
        Welcome.refresh(player);
    }

    private static int change(ServerPlayer player, boolean done, String message) {
        if (done) {
            QuestLedger.of(player.server).setDirty();
            Welcome.refresh(player);
        }
        tell(player, Component.literal(done ? message : "Vous n'avez pas cette quête."));
        return done ? 1 : 0;
    }
}
