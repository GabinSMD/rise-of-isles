package fr.gabinsimond.waterline.mc.market;

import fr.gabinsimond.waterline.core.conquest.Isle;
import fr.gabinsimond.waterline.core.crew.Crew;
import fr.gabinsimond.waterline.core.port.WreckSite;
import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.core.trade.IsleMarket;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.folk.Talk;
import fr.gabinsimond.waterline.mc.isle.IsleLedger;
import fr.gabinsimond.waterline.mc.isle.Isles;
import fr.gabinsimond.waterline.mc.market.MarketStands.Stand;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import fr.gabinsimond.waterline.mc.trade.TradeSettings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/** Bâtir un marché, savoir où il y en a, et ce qui en revient à l'équipage de l'île. Les échanges sont dans {@link MarketWindow}. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Markets {

    /** On regarde si des offres ont expiré toutes les tant de ticks. */
    private static final int SWEEP = 1200;

    private Markets() {}

    // ------------------------------------------------------------------ bâtir

    /** L'île de son équipage où se tient ce joueur, ou la raison pour laquelle il n'y bâtira rien. */
    private record Ground(Isle isle, int crew, String refusal) {}

    private static Ground ground(ServerPlayer player) {
        Isle isle = Isles.isleAt(player.serverLevel(), player.blockPosition()).orElse(null);
        int crew = crewOf(player);
        String refusal = isle == null ? "Un marché se bâtit sur une île."
            : crew == 0 || Isles.holder(player.server, isle.id()) != crew
                ? "Cette île n'est pas à votre équipage : hissez d'abord votre pavillon au mât."
            : IsleLedger.of(player.server).conquest().siegeOf(isle.id()).isPresent()
                ? "Pas pendant un siège." : null;
        return new Ground(isle, crew, refusal);
    }

    private static Outcome already(Stand stand, Isle isle) {
        return Ports.no(isle.name() + " a déjà son marché, en " + stand.keeper().getX() + ", " + stand.keeper().getZ() + ".");
    }

    /** Paie de quoi monter un marché. */
    public static Outcome order(ServerPlayer player) {
        Ground ground = ground(player);
        if (ground.refusal != null) {
            return Ports.no(ground.refusal);
        }
        Stand stand = MarketStands.of(player.server).stand(ground.isle.id()).orElse(null);
        if (stand != null) {
            return already(stand, ground.isle);
        }
        if (player.getInventory().contains(new ItemStack(MarketKit.ITEM.get()))) {
            return Ports.no("Vous avez déjà un marché à monter. Tenez-le en main et cliquez le sol.");
        }
        int price = MarketSettings.PRICE.get();
        if (!Goods.charge(player, price)) {
            return Ports.no("Un marché coûte " + price + " doublons, vous en avez " + Goods.purse(player) + ".");
        }
        Goods.give(player, new ItemStack(MarketKit.ITEM.get()));
        return Ports.yes("Marché à monter : cliquez le sol, là où sera le comptoir.");
    }

    static Outcome build(ServerPlayer player, BlockPos at, Direction gaze) {
        Ground ground = ground(player);
        if (ground.refusal != null) {
            return Ports.no(ground.refusal);
        }
        MarketStands stands = MarketStands.of(player.server);
        Stand stand = stands.stand(ground.isle.id()).orElse(null);
        if (stand != null) {
            return already(stand, ground.isle);
        }
        Optional<String> refusal = stands.raise(player.serverLevel(), ground.isle, at, gaze, ground.crew);
        if (refusal.isPresent()) {
            return Ports.no(refusal.get());
        }
        String crew = CrewLedger.of(player.server).roster().byId(ground.crew).map(Crew::name).orElse("");
        player.server.getPlayerList().broadcastSystemMessage(Component.literal("Commerce : ").withStyle(ChatFormatting.GOLD)
            .append(Component.literal("un marché ouvre sur " + ground.isle.name() + ", chez " + crew + ".")
                .withStyle(ChatFormatting.WHITE)), false);
        return Ports.yes("Votre marché est ouvert à tous.");
    }

    /** Démonte le marché de l'île où l'on est. Ce que les joueurs y avaient laissé les attend ailleurs. */
    public static Outcome strike(ServerPlayer player) {
        Ground ground = ground(player);
        if (ground.refusal != null) {
            return Ports.no(ground.refusal);
        }
        if (!MarketStands.of(player.server).strike(player.serverLevel(), ground.isle.id())) {
            return Ports.no("Il n'y a pas de marché sur " + ground.isle.name() + ".");
        }
        MarketBook book = MarketBook.of(player.server);
        book.refund(offer -> offer.isle().equals(ground.isle.id()));
        int coffer = book.empty(ground.isle.id());
        if (coffer > 0) {
            Goods.pay(player, coffer);
        }
        Goods.give(player, new ItemStack(MarketKit.ITEM.get()));
        Waterline.LOGGER.info("marché : {} démonte celui de {}", player.getScoreboardName(), ground.isle.id());
        return Ports.yes("Marché démonté, à remonter où vous voulez."
            + (coffer > 0 ? " Sa caisse contenait " + coffer + " doublons." : ""));
    }

    // ------------------------------------------------------------------ prix

    static IsleMarket prices(MinecraftServer server, String isle) {
        return new IsleMarket(TradeSettings.rules(), MarketSettings.CRAVING.get() / 100.0,
            MarketSettings.CRAVING_TIME.get() * 1200L, server.overworld().getSeed(), isle, server.overworld().getGameTime());
    }

    static double glut(MinecraftServer server, IsleMarket market, String isle, Commodity goods) {
        MarketBook book = MarketBook.of(server);
        return market.settle(book.glut(isle, goods.id()), book.since(isle, goods.id(), server.overworld().getGameTime()));
    }

    /** Ce que ce marché vend et achète, une ligne chacun. */
    static List<String> quote(MinecraftServer server, String isle) {
        IsleMarket market = prices(server, isle);
        List<String> sold = new ArrayList<>();
        List<String> bought = new ArrayList<>();
        for (Commodity goods : Commodity.values()) {
            (market.sells(goods) ? sold : bought).add(goods.title() + " "
                + market.price(goods, glut(server, market, isle, goods)));
        }
        List<String> lines = new ArrayList<>(List.of("Vend : " + String.join(", ", sold),
            "Achète : " + String.join(", ", bought)));
        market.craves().ifPresent(goods -> lines.add("Envie " + goods.of() + ", encore " + market.minutesLeft() + " min"));
        return lines;
    }

    /** Les marchés ouverts, les plus proches de ce joueur d'abord. */
    static List<Map.Entry<Isle, Stand>> nearest(ServerPlayer player) {
        Vec3 here = VSGameUtilsKt.toWorldCoordinates(player.level(), player.position());
        return MarketStands.open(player.server).entrySet().stream()
            .sorted(Comparator.comparingDouble(one -> one.getValue().keeper().distToCenterSqr(here))).toList();
    }

    static String way(ServerPlayer player, Stand stand) {
        Vec3 here = VSGameUtilsKt.toWorldCoordinates(player.level(), player.position());
        return WreckSite.direction((int) (stand.keeper().getX() - here.x), (int) (stand.keeper().getZ() - here.z));
    }

    /** {@code /ile marches} : où aller, et pour quoi faire. */
    public static List<Component> bulletin(ServerPlayer player) {
        List<Component> lines = new ArrayList<>();
        nearest(player).stream().limit(8).forEach(one -> {
            lines.add(Component.literal(one.getKey().name() + ", " + way(player, one.getValue())).withStyle(ChatFormatting.GOLD));
            quote(player.server, one.getKey().id()).forEach(line -> lines.add(Component.literal("  " + line)));
        });
        if (lines.isEmpty()) {
            lines.add(Component.literal("Aucun marché n'est ouvert. Prenez une île, et bâtissez le premier : /ile marche"));
        }
        return lines;
    }

    // ------------------------------------------------------------------ l'équipage de l'île

    static int crewOf(ServerPlayer player) {
        return CrewLedger.of(player.server).roster().of(player.getUUID()).map(Crew::id).orElse(0);
    }

    /**
     * Ce qui revient à l'équipage de l'île sur une affaire de ce montant. Rien si c'est l'un des siens qui la fait.
     *
     * @param trader celui qui encaisse, ou qui traite avec le marchand
     */
    static int tithe(MinecraftServer server, String isle, UUID trader, int sum) {
        int holder = Isles.holder(server, isle);
        if (holder == 0 || CrewLedger.of(server).roster().of(trader).filter(crew -> crew.id() == holder).isPresent()) {
            return 0;
        }
        MarketBook book = MarketBook.of(server);
        int share = IsleMarket.share(sum, MarketSettings.SHARE.get(), MarketSettings.DAILY.get() - book.earned(holder));
        book.tithe(isle, holder, share);
        return share;
    }

    // ------------------------------------------------------------------ parler au marchand

    static Talk.Page page(ServerPlayer player, String isle) {
        MinecraftServer server = player.server;
        String name = IsleLedger.of(server).conquest().isle(isle).map(Isle::name).orElse("cette île");
        List<Talk.Reply> replies = new ArrayList<>();
        boolean open = MarketStands.open(server, isle);
        replies.add(Talk.main(open ? "Commercer" : "Reprendre mes affaires", who -> MarketWindow.open(who, isle, name)));
        if (open) {
            replies.add(Talk.ask("Comment ça marche ?", who -> new Talk.Page("Je vends ce que l'île produit, j'achète le "
                + "reste. Mes prix changent. Mouille ton navire dans ces eaux, et je décharge tes caisses. Tu peux "
                + "aussi vendre aux autres marins : clique un objet de ton sac.", List.of(Talk.bye()))));
        }
        replies.add(Talk.bye());
        String said = !open ? "Je n'ouvre pas quand on se bat, ni sans pavillon au mât. Tes affaires, je te les rends."
            : prices(server, isle).craves().map(goods -> "Bienvenue sur " + name + ". On manque " + goods.of()
                + ", ici. Je paie bien.").orElse("Bienvenue sur " + name + ". Tout s'achète, tout se vend.");
        return new Talk.Page(said, replies);
    }

    // ------------------------------------------------------------------ le temps qui passe

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.getServer().getTickCount() % SWEEP == 0) {
            MarketBook.of(event.getServer()).expire(MarketSettings.DAYS.get());
        }
    }

    /** On apprend en arrivant ce qui s'est vendu pendant qu'on dormait. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            MarketBook.Dues due = MarketBook.of(player.server).dues(player.getUUID());
            if (!due.isEmpty()) {
                tell(player, waiting(due) + ". À retirer dans n'importe quel marché.");
            }
        }
    }

    static String waiting(MarketBook.Dues due) {
        String goods = due.goods.isEmpty() ? "" : due.goods.stream()
            .map(stack -> stack.getCount() + " × " + stack.getHoverName().getString()).limit(3).collect(Collectors.joining(", "))
            + (due.goods.size() > 3 ? "…" : "");
        return "On vous garde " + (due.doubloons > 0 ? due.doubloons + " doublons" + (goods.isEmpty() ? "" : ", ") : "") + goods;
    }

    static void tell(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal("Marché : ").withStyle(ChatFormatting.GOLD)
            .append(Component.literal(text).withStyle(ChatFormatting.WHITE)));
    }
}
