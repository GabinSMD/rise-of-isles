package fr.gabinsimond.waterline.mc.town;

import fr.gabinsimond.waterline.core.conquest.Conquest;
import fr.gabinsimond.waterline.core.crew.Crew;
import fr.gabinsimond.waterline.core.folk.Attire;
import fr.gabinsimond.waterline.core.nature.Harvest;
import fr.gabinsimond.waterline.core.port.Dweller;
import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.port.WreckSite;
import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.core.world.Isle;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.folk.FolkRegistry;
import fr.gabinsimond.waterline.mc.folk.Talk;
import fr.gabinsimond.waterline.mc.folk.Townsman;
import fr.gabinsimond.waterline.mc.hands.HandsTalk;
import fr.gabinsimond.waterline.mc.guide.Welcome;
import fr.gabinsimond.waterline.mc.isle.IsleLedger;
import fr.gabinsimond.waterline.mc.nature.Gatherings;
import fr.gabinsimond.waterline.mc.port.PortLedger;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.quest.Quests;
import fr.gabinsimond.waterline.mc.shipyard.Shipyard;
import fr.gabinsimond.waterline.mc.trade.Counter;
import fr.gabinsimond.waterline.mc.trade.Exchange;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Les gens du port. Ils ont la vie des villageois de Minecraft : ils travaillent, se retrouvent à la cloche et
 * dorment la nuit sans une ligne de code. Ils ne font pas commerce, sinon des émeraudes ruineraient le
 * comptoir : on leur parle, et ils disent ce qui se passe vraiment en mer.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Townsfolk {

    static final String TAG = "waterline_habitant";
    private static final String ROLE = "waterline_metier";
    private static final String PORT = "waterline_port";
    private static final String HOME = "waterline_foyer";
    /** Combien de fois son port avait été démonté quand il est né. */
    private static final String AGE = "waterline_age";

    /** Au-delà, on le ramène chez lui : un villageois tombé à l'eau dérive sans fin. */
    private static final double STRAY = 72;

    /** Aussi loin du tableau qu'une maison peut l'être. */
    private static final double ABOUT = 160;

    /** Combien de fois chacun a parlé : à chaque clic, la phrase suivante. */
    private static final Map<ServerPlayer, Integer> HEARD = new WeakHashMap<>();

    private Townsfolk() {}

    /** Son métier pour le jeu : l'atelier où Minecraft l'enverra travailler. */
    private static VillagerProfession trade(Dweller role) {
        return switch (role) {
            case TAVERNIER -> VillagerProfession.BUTCHER;
            case VIEUX_MARIN -> VillagerProfession.NITWIT;
            case MAITRE_DU_PORT -> VillagerProfession.CARTOGRAPHER;
            case MARCHAND -> VillagerProfession.FARMER;
            case FORGERON -> VillagerProfession.WEAPONSMITH;
            case PECHEUR -> VillagerProfession.FISHERMAN;
            case MATELOT -> VillagerProfession.LEATHERWORKER;
            case CHARPENTIER -> VillagerProfession.MASON;
            case CANONNIER -> VillagerProfession.ARMORER;
        };
    }

    /** Fait naître un habitant. Un métier inconnu laisse simplement la place vide. */
    static void settle(ServerLevel level, Harbour harbour, String id, BlockPos at) {
        Dweller role = Dweller.byId(id).orElse(null);
        Townsman one = role == null ? null : FolkRegistry.TOWNSMAN.get().create(level);
        if (one == null) {
            Waterline.LOGGER.warn("port : habitant inconnu « {} »", id);
            return;
        }
        one.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        // Au niveau 2, un villageois garde son métier même sans atelier à lui.
        one.setVillagerData(new VillagerData(VillagerType.byBiome(level.getBiome(at)), trade(role), 2));
        one.wear(role.attire(harbour));
        one.setCustomName(Component.literal(role.title(harbour)));
        one.setInvulnerable(true);
        one.setPersistenceRequired();
        one.setCanPickUpLoot(false); // sans pain, pas d'enfants : le port garde sa taille
        one.addTag(TAG);
        CompoundTag data = one.getPersistentData();
        data.putString(ROLE, role.name());
        data.putString(PORT, harbour.id());
        data.putLong(HOME, at.asLong());
        data.putInt(AGE, PortLedger.of(level.getServer()).razings(harbour));
        level.addFreshEntity(one);
    }

    private static boolean ours(Entity entity) {
        return entity instanceof Villager && entity.getTags().contains(TAG);
    }

    /** L'allure d'un de nos gens, ou vide si ce n'en est pas un. */
    static Optional<Attire> attire(Villager one) {
        CompoundTag data = one.getPersistentData();
        return !ours(one) ? Optional.empty() : Dweller.byId(data.getString(ROLE)).flatMap(role ->
            Harbour.byId(data.getString(PORT)).map(role::attire));
    }

    /** Quelqu'un de ce port, s'il est en vue. */
    public static Optional<Villager> find(ServerLevel level, Harbour harbour, Dweller role) {
        return PortLedger.of(level.getServer()).where(harbour)
            .filter(place -> place.dimension().equals(level.dimension()))
            .flatMap(place -> level.getEntitiesOfClass(Villager.class, new AABB(place.pos()).inflate(ABOUT),
                one -> ours(one) && one.getPersistentData().getString(ROLE).equals(role.name())).stream().findFirst());
    }

    // ------------------------------------------------------------------ parler

    @SubscribeEvent
    public static void onTalk(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !ours(event.getTarget())) {
            return;
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (event.getHand() == InteractionHand.MAIN_HAND && event.getTarget() instanceof Townsman one) {
            speak(player, one);
        }
    }

    private static void speak(ServerPlayer player, Townsman one) {
        Dweller role = Dweller.byId(one.getPersistentData().getString(ROLE)).orElse(null);
        Harbour harbour = Harbour.byId(one.getPersistentData().getString(PORT)).orElse(null);
        if (role == null || harbour == null) {
            return;
        }
        String said = Welcome.counsel(player, role, harbour).orElseGet(() -> next(player, advice(role, harbour)));
        Function<ServerPlayer, Talk.Page> usual = who -> {
            Talk.Page page = page(who, role, harbour, said);
            List<Talk.Reply> replies = new ArrayList<>(Quests.offers(who, one, back -> page(back, role, harbour, said)));
            replies.addAll(page.replies());
            return new Talk.Page(page.text(), replies);
        };
        Talk.show(player, one, Quests.opening(player, one, usual).orElseGet(() -> usual.apply(player)));
    }

    private static String next(ServerPlayer player, List<String> lines) {
        return lines.get((HEARD.merge(player, 1, Integer::sum) - 1) % lines.size());
    }

    /** Ce qu'il dit, et ce qu'on peut lui demander. */
    private static Talk.Page page(ServerPlayer player, Dweller role, Harbour harbour, String said) {
        List<Talk.Reply> replies = new ArrayList<>();
        // Son tableau et son comptoir sont les mêmes que ceux du quai : on n'y a accès que de là.
        Optional<BlockPos> board = Ports.desk(player).map(Ports.Desk::board);
        if (role == Dweller.MAITRE_DU_PORT) {
            board.ifPresent(at -> replies.add(Talk.main("Voir les contrats", who -> Ports.open(who, at))));
            replies.add(Talk.ask("Et mon contrat ?", who -> page(who, role, harbour, Ports.status(who).message())));
        }
        if (role == Dweller.MARCHAND) {
            board.ifPresent(at -> replies.add(Talk.main("Voir le comptoir", who -> Counter.show(who, at, "", true))));
            if (Gatherings.any(player)) {
                replies.add(Talk.ask("Vendre ma récolte", who -> harvest(who, harbour)));
            }
        }
        if (role == Dweller.TAVERNIER) {
            replies.add(HandsTalk.tavern(true, who -> page(who, role, harbour, "Autre chose ?")));
        }
        if (role == Dweller.MARCHAND || role == Dweller.TAVERNIER || role == Dweller.VIEUX_MARIN || role == Dweller.PECHEUR) {
            replies.add(Talk.ask("Quoi de neuf ?", who -> page(who, role, harbour, next(who, news(who, role)))));
        }
        // Fort-Galet n'a pas de charpentier : le maître du port y montre les plans aussi.
        if (role == Dweller.CHARPENTIER || role == Dweller.MAITRE_DU_PORT) {
            replies.add(new Talk.Reply("Voir les navires", role == Dweller.CHARPENTIER, who -> {
                Shipyard.open(who);
                return null;
            }));
        }
        replies.add(Talk.ask(role == Dweller.MARCHAND ? "Que charger ?" : "Un conseil ?",
            who -> page(who, role, harbour, next(who, advice(role, harbour)))));
        replies.add(Talk.bye());
        return new Talk.Page(said, replies);
    }

    /** Ce qu'il donne d'une cueillette, et l'accord du joueur avant de la prendre. */
    private static Talk.Page harvest(ServerPlayer player, Harbour harbour) {
        Harvest.Sale sale = Gatherings.offer(player, harbour);
        List<Talk.Reply> replies = new ArrayList<>();
        if (sale.doubloons() > 0) {
            replies.add(new Talk.Reply("Vendre pour " + sale.doubloons() + " doublons", true,
                who -> page(who, Dweller.MARCHAND, harbour, Gatherings.sell(who, harbour))));
        }
        replies.add(Talk.ask(sale.doubloons() > 0 ? "Non, je garde" : "D'accord",
            who -> page(who, Dweller.MARCHAND, harbour, "Comme vous voudrez.")));
        return new Talk.Page(Gatherings.haggle(player, harbour, sale), replies);
    }

    private static List<String> advice(Dweller role, Harbour harbour) {
        return role == Dweller.MARCHAND ? trade(harbour) : role.says();
    }

    /** Ce qui se passe vraiment en mer. */
    private static List<String> news(ServerPlayer player, Dweller role) {
        List<String> news = new ArrayList<>();
        if (role == Dweller.MARCHAND) {
            Exchange.of(player.server).news().ifPresent(one -> news.add(one.text()));
        } else {
            rumour(player).ifPresent(news::add);
            unclaimed(player).ifPresent(news::add);
        }
        return news.isEmpty() ? List.of(role == Dweller.MARCHAND ? "Rien. Les prix dorment, profitez-en."
            : "Rien de neuf. La mer est calme, et ça ne dure jamais.") : news;
    }

    private static List<String> trade(Harbour harbour) {
        String here = goods(harbour);
        String there = goods(harbour.other());
        return List.of(
            "Chez nous, on charge : " + here + ". " + harbour.other().title() + " en manque toujours.",
            "Rapportez-moi de " + harbour.other().title() + " : " + there + ". Le comptoir vous le reprendra.",
            "Ananas, piment, tabac, indigo, cochléaire : cueillez, je prends par lots de " + Harvest.LOT + ".");
    }

    private static String goods(Harbour harbour) {
        return Arrays.stream(Commodity.values()).filter(one -> one.source() == harbour)
            .map(one -> one.title().toLowerCase(java.util.Locale.FRENCH)).collect(Collectors.joining(", "));
    }

    /** Qui mène la course à la couronne. */
    private static Optional<String> rumour(ServerPlayer player) {
        return IsleLedger.of(player.server).conquest().ranking().stream().findFirst()
            .flatMap(first -> CrewLedger.of(player.server).roster().byId(first.crew()).map(Crew::name)
                .map(name -> "On ne parle que de « " + name + " » : " + first.isles()
                    + (first.isles() > 1 ? " îles" : " île") + " sous leur pavillon."));
    }

    /** L'île sans maître la plus proche. */
    private static Optional<String> unclaimed(ServerPlayer player) {
        Conquest conquest = IsleLedger.of(player.server).conquest();
        return ArchipelWorld.of(player.server).flatMap(world ->
            world.isles(player.getX(), player.getZ(), 2500).stream()
                .filter(isle -> !isle.holds(player.getX(), player.getZ())
                    && conquest.holdOf(isle.id()).isEmpty())
                .min(Comparator.comparingDouble(isle -> far(isle, player))))
            .map(isle -> isle.title() + " n'a pas de maître. C'est à "
                + WreckSite.direction(isle.port().x() - player.getBlockX(),
                    isle.port().z() - player.getBlockZ()) + ".");
    }

    private static double far(Isle isle, ServerPlayer player) {
        return player.distanceToSqr(isle.port().x(), player.getY(), isle.port().z());
    }

    // ------------------------------------------------------------------ rester au port

    /** Les habitants d'un port démonté s'en vont, même ceux dont la maison n'était pas en vue ce jour-là. */
    private static boolean former(ServerLevel level, Entity entity) {
        CompoundTag data = entity.getPersistentData();
        return ours(entity) && Harbour.byId(data.getString(PORT))
            .filter(harbour -> data.getInt(AGE) < PortLedger.of(level.getServer()).razings(harbour)).isPresent();
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level && former(level, event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        if (event.getEntity().tickCount % 20 == 0 && event.getEntity().level() instanceof ServerLevel level
                && former(level, event.getEntity())) {
            event.getEntity().discard();
            return;
        }
        if (event.getEntity().tickCount % 200 == 0 && !event.getEntity().level().isClientSide
                && ours(event.getEntity())) {
            BlockPos home = BlockPos.of(event.getEntity().getPersistentData().getLong(HOME));
            if (!home.closerToCenterThan(event.getEntity().position(), STRAY)) {
                event.getEntity().teleportTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5);
            }
        }
    }

    /** On n'enlève personne en canot. */
    @SubscribeEvent
    public static void onMount(EntityMountEvent event) {
        if (event.isMounting() && ours(event.getEntityMounting())) {
            event.setCanceled(true);
        }
    }
}
