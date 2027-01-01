package fr.gabinsimond.waterline.mc.town;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.gabinsimond.waterline.core.folk.Attire;
import fr.gabinsimond.waterline.core.folk.Garb;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.folk.FolkRegistry;
import fr.gabinsimond.waterline.mc.folk.Talk;
import fr.gabinsimond.waterline.mc.folk.Townsman;
import fr.gabinsimond.waterline.mc.hands.HandsTalk;
import fr.gabinsimond.waterline.mc.guide.Welcome;
import fr.gabinsimond.waterline.mc.mooring.Ferryman;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.quest.Quests;
import fr.gabinsimond.waterline.mc.tavern.Smugglers;
import fr.gabinsimond.waterline.mc.tavern.Tavern;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Les gens de l'île de départ. Leurs noms et ce qu'ils disent viennent du paquet de l'île, jamais du jar.
 *
 * <p>Ils sont nombreux et tout le monde passe chez eux : ils se promènent sans penser comme des villageois, et seulement
 * quand un joueur est là pour les voir.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Islanders {

    private static final String TAG = "waterline_ilien";
    private static final String SAYS = "waterline_dit";
    private static final String HOST = "waterline_accueil";
    /** Ce qu'on fait chez lui : « taverne » ou « marche-noir ». */
    private static final String TRADE = "waterline_commerce";

    /** Celui qui accueille se tient près du tableau. */
    private static final double ABOUT = 48;

    /** Jusqu'où l'on s'éloigne de sa place, en blocs. Qui tient un étal ou accueille y reste à peu près. */
    private static final int LEASH = 7;
    private static final int SHOP = 2;

    private Islanders() {}

    static void settle(ServerLevel level, BlockPos at, JsonObject who) {
        Townsman one = FolkRegistry.TOWNSMAN.get().create(level);
        if (one == null) {
            return;
        }
        float gaze = GsonHelper.getAsFloat(who, "regard", 0);
        // Sur une dalle ou une marche, on se tient dessus, pas dedans.
        VoxelShape under = level.getBlockState(at).getCollisionShape(level, at);
        double lift = under.isEmpty() ? 0 : Math.min(1, under.max(Direction.Axis.Y));
        one.moveTo(at.getX() + 0.5, at.getY() + lift, at.getZ() + 0.5, gaze, 0);
        one.setYHeadRot(gaze);
        one.setYBodyRot(gaze);
        one.setVillagerData(new VillagerData(VillagerType.byBiome(level.getBiome(at)), BuiltInRegistries
            .VILLAGER_PROFESSION.get(new ResourceLocation(GsonHelper.getAsString(who, "metier", "none"))), 2));
        String name = GsonHelper.getAsString(who, "nom");
        one.wear(attire(who, name));
        one.setCustomName(Component.literal(name));
        one.setInvulnerable(true);
        one.setPersistenceRequired();
        one.addTag(TAG);
        ListTag says = new ListTag();
        for (JsonElement line : GsonHelper.getAsJsonArray(who, "dit", new JsonArray())) {
            says.add(StringTag.valueOf(line.getAsString()));
        }
        one.getPersistentData().put(SAYS, says);
        one.getPersistentData().putBoolean(HOST, GsonHelper.getAsBoolean(who, "accueil", false));
        one.getPersistentData().putString(TRADE, GsonHelper.getAsString(who, "commerce", ""));
        one.stroll(BlockPos.containing(one.position()), Math.max(1, GsonHelper.getAsInt(who, "rayon", leash(one))));
        level.addFreshEntity(one);
    }

    private static int leash(Townsman one) {
        CompoundTag data = one.getPersistentData();
        return data.getBoolean(HOST) || !data.getString(TRADE).isEmpty() ? SHOP : LEASH;
    }

    /** Dans un monde d'avant, ils étaient des statues : ils s'animent dès qu'on les revoit. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof Townsman one && ours(one) && !one.strolls()) {
            one.stroll(one.blockPosition(), leash(one));
        }
    }

    /** Le paquet peut dire la tenue (« corsaire ») et s'il s'agit d'une femme ; sinon, le métier en décide. */
    private static Attire attire(JsonObject who, String name) {
        Attire guess = Garb.guess(name);
        return new Attire(Garb.byId(GsonHelper.getAsString(who, "tenue", "")).orElse(guess.garb()),
            GsonHelper.getAsBoolean(who, "femme", guess.woman()), guess.face());
    }

    /** L'allure d'un de nos gens, ou vide si ce n'en est pas un. */
    static Optional<Attire> attire(Villager one) {
        return ours(one) ? Optional.of(Garb.guess(one.getName().getString())) : Optional.empty();
    }

    private static boolean ours(Entity entity) {
        return entity instanceof Villager && entity.getTags().contains(TAG);
    }

    /** Celui qui accueille les nouveaux venus, s'il est en vue. */
    public static Optional<Villager> host(ServerLevel level, BlockPos board) {
        return level.getEntitiesOfClass(Villager.class, new AABB(board).inflate(ABOUT),
            one -> ours(one) && one.getPersistentData().getBoolean(HOST)).stream().findFirst();
    }

    @SubscribeEvent
    public static void onTalk(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !ours(event.getTarget())) {
            return;
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getTarget() instanceof Townsman one)) {
            return;
        }
        CompoundTag data = one.getPersistentData();
        List<String> says = new ArrayList<>();
        if (data.getBoolean(HOST)) {
            Welcome.greet(player).ifPresent(says::add);
        }
        for (Tag line : data.getList(SAYS, Tag.TAG_STRING)) {
            says.add(line.getAsString().replace("@p", player.getGameProfile().getName()));
        }
        if (says.isEmpty()) {
            List<String> idle = one.attire().garb().idle();
            says.add(idle.get(player.getRandom().nextInt(idle.size())));
        }
        Function<ServerPlayer, Talk.Page> usual = who -> page(who, one, says, 0);
        Talk.show(player, one, Quests.opening(player, one, usual).orElseGet(() -> usual.apply(player)));
    }

    /** Une phrase, et de quoi entendre la suivante jusqu'à la dernière. */
    private static Talk.Page page(ServerPlayer player, Townsman one, List<String> says, int at) {
        CompoundTag data = one.getPersistentData();
        List<Talk.Reply> replies = new ArrayList<>(Quests.offers(player, one, who -> page(who, one, says, at)));
        switch (data.getString(TRADE)) {
            case "taverne" -> {
                replies.add(Talk.main("Voir les avis", Tavern::open));
                replies.add(HandsTalk.tavern(false, who -> page(who, one, says, at)));
            }
            case "marche-noir" -> replies.add(new Talk.Reply("Voir la marchandise", true, who ->
                Smugglers.open(who).map(no -> new Talk.Page(no, List.of(Talk.bye()))).orElse(null)));
            default -> { }
        }
        if (data.getBoolean(HOST)) {
            Ports.desk(player).ifPresent(desk ->
                replies.add(Talk.main("Voir les contrats", who -> Ports.open(who, desk.board()))));
        }
        if (data.getString(TRADE).isEmpty() && !(player.getVehicle() instanceof Boat)) {
            Ferryman.directions(player).ifPresent(way ->
                replies.add(Talk.ask("Où prendre une barque ?", who -> {
                    Welcome.seek(who);
                    return new Talk.Page(way, List.of(Talk.bye()));
                })));
        }
        if (at + 1 < says.size()) {
            replies.add(Talk.ask("Et ensuite ?", who -> page(who, one, says, at + 1)));
        }
        replies.add(Talk.bye());
        return new Talk.Page(says.get(at), replies);
    }

    /** On n'enlève personne en canot. */
    @SubscribeEvent
    public static void onMount(EntityMountEvent event) {
        if (event.isMounting() && ours(event.getEntityMounting())) {
            event.setCanceled(true);
        }
    }
}
