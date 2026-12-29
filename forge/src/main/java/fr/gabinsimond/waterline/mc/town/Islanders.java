package fr.gabinsimond.waterline.mc.town;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.guide.Welcome;
import fr.gabinsimond.waterline.mc.tavern.Smugglers;
import fr.gabinsimond.waterline.mc.tavern.Tavern;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Les gens de l'île de départ. Leurs noms et ce qu'ils disent viennent du paquet de l'île, jamais du jar.
 *
 * <p>Ils sont nombreux et tout le monde passe chez eux : ils ne marchent pas et ne pensent pas, pour ne rien coûter.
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

    /** Combien de fois chacun a parlé : à chaque clic, la phrase suivante. */
    private static final Map<ServerPlayer, Integer> HEARD = new WeakHashMap<>();

    private Islanders() {}

    static void settle(ServerLevel level, BlockPos at, JsonObject who) {
        Villager one = EntityType.VILLAGER.create(level);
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
        one.setCustomName(Component.literal(GsonHelper.getAsString(who, "nom")));
        one.setNoAi(true);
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
        level.addFreshEntity(one);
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
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Villager one = (Villager) event.getTarget();
        CompoundTag data = one.getPersistentData();
        ListTag says = data.getList(SAYS, Tag.TAG_STRING);
        String said = (data.getBoolean(HOST) ? Welcome.greet(player) : Optional.<String>empty()).orElseGet(() ->
            says.isEmpty() ? "" : says.getString((HEARD.merge(player, 1, Integer::sum) - 1) % says.size()));
        one.playSound(SoundEvents.VILLAGER_AMBIENT, 1, one.getVoicePitch());
        if (!said.isEmpty()) {
            player.sendSystemMessage(Component.literal(one.getName().getString() + " : ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal(said.replace("@p", player.getGameProfile().getName()))
                    .withStyle(ChatFormatting.WHITE)));
        }
        switch (data.getString(TRADE)) {
            case "taverne" -> Tavern.open(player);
            case "marche-noir" -> Smugglers.open(player);
            default -> { }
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
