package fr.gabinsimond.waterline.mc.tavern;

import fr.gabinsimond.waterline.core.tavern.Bounties;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.crew.Names;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.HavenGuard;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.repute.Reputation;
import fr.gabinsimond.waterline.mc.town.StartIsle;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Les avis de recherche, chez le tavernier de l'île de départ. On mise sur une tête ; qui la fait tomber en mer reçoit
 * l'avis barré, et l'avis barré vaut la prime à qui le rapporte. En chemin, il se vole.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Tavern {

    /** Ce que porte un avis barré : sa prime. */
    private static final String PROOF = "waterline_prime";
    private static final String TITLE = "Avis de recherche";
    private static final int[] STAKES = {20, 50, 100, 250};
    /** Deux rangées d'avis et de visages ; la dernière sert aux boutons. */
    private static final int FACES = 18;
    private static final int ADD = 22;
    private static final int BACK = 18;

    private Tavern() {}

    // ------------------------------------------------------------------ au comptoir

    /** Le tavernier paie d'abord ce qu'on lui rapporte, puis montre son mur. */
    public static void open(ServerPlayer player) {
        int paid = redeem(player);
        if (paid > 0) {
            tell(player, "Avis réglé : " + paid + " doublons.");
        }
        wall(player);
    }

    /** Ce que vaut la tête de ce joueur. */
    public static int bounty(ServerPlayer player) {
        return TavernLedger.of(player.server).bounties().on(player.getUUID());
    }

    private static void wall(ServerPlayer player) {
        MinecraftServer server = player.server;
        Stall stall = new Stall();
        List<Bounties.Notice> notices = TavernLedger.of(server).bounties().notices();
        for (int i = 0; i < Math.min(FACES, notices.size()); i++) {
            Bounties.Notice notice = notices.get(i);
            String name = Names.of(server, notice.target());
            stall.put(i, Stall.label(face(name), name, List.of(notice.sum() + " doublons",
                Reputation.of(server, notice.target()).title(), seen(server, notice.target()),
                "Cliquez pour miser")), who -> stake(who, notice.target()));
        }
        if (notices.isEmpty()) {
            stall.put(13, Stall.label(new ItemStack(Items.PAPER), "Aucun avis", List.of("La mer est calme.")), who -> {});
        }
        stall.put(ADD, Stall.label(new ItemStack(Items.WRITABLE_BOOK), "Mettre une tête à prix",
            List.of("Parmi les marins en mer")), Tavern::faces);
        stall.show(player, TITLE);
    }

    private static void faces(ServerPlayer player) {
        Stall stall = new Stall();
        List<ServerPlayer> marks = player.server.getPlayerList().getPlayers().stream()
            .filter(one -> refusal(player, one.getUUID()) == null)
            .sorted(Comparator.comparing(ServerPlayer::getScoreboardName, String.CASE_INSENSITIVE_ORDER))
            .limit(FACES).toList();
        for (int i = 0; i < marks.size(); i++) {
            UUID target = marks.get(i).getUUID();
            String name = marks.get(i).getScoreboardName();
            stall.put(i, Stall.label(face(name), name, List.of(Reputation.of(player.server, target).title(),
                "Cliquez pour miser")), who -> stake(who, target));
        }
        if (marks.isEmpty()) {
            stall.put(13, Stall.label(new ItemStack(Items.PAPER), "Personne", List.of("Aucun autre équipage en mer.")),
                who -> {});
        }
        stall.put(BACK, Stall.label(new ItemStack(Items.ARROW), "Retour", List.of()), Tavern::wall);
        stall.show(player, "Qui faut-il chercher ?");
    }

    private static void stake(ServerPlayer player, UUID target) {
        Stall stall = new Stall();
        String name = Names.of(player.server, target);
        for (int i = 0; i < STAKES.length; i++) {
            int doubloons = STAKES[i];
            stall.put(10 + 2 * i, Stall.label(new ItemStack(PortRegistry.DOUBLOON.get()), "Miser " + doubloons, List.of("Vous avez " + Goods.purse(player) + " doublons")),
                who -> {
                    Ports.Outcome outcome = raise(who, target, doubloons);
                    tell(who, outcome.message());
                    if (outcome.done()) {
                        wall(who);
                    }
                });
        }
        stall.put(BACK, Stall.label(new ItemStack(Items.ARROW), "Retour", List.of()), Tavern::wall);
        stall.show(player, "Prime sur " + name);
    }

    /** Pourquoi ce joueur ne peut pas miser sur cette tête, ou {@code null}. */
    private static String refusal(ServerPlayer player, UUID target) {
        return target.equals(player.getUUID()) ? "On ne met pas sa propre tête à prix."
            : CrewLedger.of(player.server).roster().together(player.getUUID(), target)
                ? "Pas un membre de votre équipage." : null;
    }

    private static Ports.Outcome raise(ServerPlayer player, UUID target, int doubloons) {
        String refused = refusal(player, target);
        if (refused != null) {
            return Ports.no(refused);
        }
        TavernLedger ledger = TavernLedger.of(player.server);
        if (ledger.bounties().on(target) + doubloons > TavernSettings.HIGHEST.get()) {
            return Ports.no("Cette tête est déjà assez chère.");
        }
        if (!Goods.charge(player, doubloons)) {
            return Ports.no("Il faut " + doubloons + " doublons, vous en avez " + Goods.purse(player) + ".");
        }
        int sum = ledger.bounties().raise(target, doubloons);
        ledger.setDirty();
        String name = Names.of(player.server, target);
        // Le nom de qui mise reste entre lui et le tavernier.
        cry(player.server, "Avis de recherche : " + sum + " doublons pour la tête de " + name + ".");
        Waterline.LOGGER.info("prime : {} mise {} sur {}, {} en tout", player.getScoreboardName(), doubloons, name, sum);
        return Ports.yes("L'avis est cloué : " + sum + " doublons sur " + name + ".");
    }

    /** Assez pour savoir où chercher, pas assez pour le cueillir. */
    private static String seen(MinecraftServer server, UUID target) {
        ServerPlayer player = server.getPlayerList().getPlayer(target);
        if (player == null) {
            return "Au port, dit-on";
        }
        if (StartIsle.holds(player.serverLevel(), player.blockPosition())) {
            return "Vu sur cette île";
        }
        return ArchipelWorld.of(server).flatMap(world -> world.isles().stream()
                .min(Comparator.comparingDouble(isle -> Math.hypot(isle.x() - player.getX(), isle.z() - player.getZ()))))
            .map(isle -> "Vu du côté de " + isle.title()).orElse("En mer");
    }

    private static ItemStack face(String name) {
        ItemStack head = new ItemStack(Items.PLAYER_HEAD);
        head.getOrCreateTag().putString("SkullOwner", name);
        return head;
    }

    // ------------------------------------------------------------------ la chasse

    /** Une tête ne tombe qu'au large : personne ne se fait cueillir au port, ni par son équipage. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        // Le dernier à l'avoir touché, comme Minecraft l'entend : se noyer pour échapper au coup de grâce ne sauve rien.
        if (!(event.getEntity() instanceof ServerPlayer fallen)
                || !(fallen.getKillCredit() instanceof ServerPlayer hunter) || hunter == fallen
                || CrewLedger.of(fallen.server).roster().together(hunter.getUUID(), fallen.getUUID())
                || HavenGuard.inHaven(fallen.serverLevel(), fallen.blockPosition())) {
            return;
        }
        TavernLedger ledger = TavernLedger.of(fallen.server);
        int sum = ledger.bounties().claim(fallen.getUUID());
        if (sum == 0) {
            return;
        }
        ledger.setDirty();
        String name = fallen.getScoreboardName();
        ItemStack proof = Stall.label(new ItemStack(Items.PAPER), "Avis barré : " + name,
            List.of(sum + " doublons", "À rapporter à la taverne", "de l'île de départ"));
        proof.getOrCreateTag().putInt(PROOF, sum);
        Goods.give(hunter, proof);
        cry(fallen.server, Names.sailor(fallen.server, hunter.getUUID()) + " a eu la tête de " + name
            + ". Reste à rapporter l'avis.");
        Waterline.LOGGER.info("prime : {} fait tomber {}, {} doublons", hunter.getScoreboardName(), name, sum);
    }

    /** Reprend tous les avis barrés que porte ce joueur. */
    private static int redeem(ServerPlayer player) {
        int sum = 0;
        Inventory bag = player.getInventory();
        for (int slot = 0; slot < bag.getContainerSize(); slot++) {
            ItemStack stack = bag.getItem(slot);
            CompoundTag tag = stack.is(Items.PAPER) ? stack.getTag() : null;
            if (tag != null && tag.contains(PROOF)) {
                sum += tag.getInt(PROOF) * stack.getCount();
                bag.setItem(slot, ItemStack.EMPTY);
            }
        }
        if (sum > 0) {
            Goods.pay(player, sum);
        }
        return sum;
    }

    private static void cry(MinecraftServer server, String news) {
        server.getPlayerList().broadcastSystemMessage(Component.literal(news).withStyle(ChatFormatting.GOLD), false);
    }

    static void tell(ServerPlayer player, String message) {
        player.sendSystemMessage(Component.literal(message));
    }
}
