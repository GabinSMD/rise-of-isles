package fr.gabinsimond.waterline.mc.mooring;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.world.PortSite;
import fr.gabinsimond.waterline.core.world.TownPlan;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.port.PortLedger;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Le passeur : sur les pontons de l'île de départ et à Port-Braise. Il prête une barque pour rejoindre son navire, et mène
 * à l'autre rive qui n'en a pas. Personne ne reste donc bloqué sur l'île.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Ferryman extends SavedData {

    private static final String FILE = "waterline_passeurs";
    private static final String TAG = "waterline_passeur";

    /** On lui parle à cette distance, en blocs. */
    private static final double EARSHOT = 8;

    /** Frappé depuis moins longtemps, on ne s'échappe pas en barque, en ticks. */
    private static final int CALM = 200;

    private static final int WATCH = 100;

    /** Un ponton, et le côté que regarde le passeur, en degrés. */
    private record Post(BlockPos at, float yaw) {}

    private final List<Post> posts = new ArrayList<>();

    private static Ferryman of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Ferryman::load, Ferryman::new, FILE);
    }

    /** Place un passeur sur un ponton de l'île de départ. */
    public static void settle(MinecraftServer server, BlockPos at, float yaw) {
        Ferryman ledger = of(server);
        ledger.posts.removeIf(post -> post.at.closerThan(at, 3));
        ledger.posts.add(new Post(at.immutable(), yaw));
        ledger.setDirty();
    }

    /** Sa place à Port-Braise : sur le ponton, à côté de l'endroit où l'on débarque. */
    private static Optional<Post> braise(MinecraftServer server) {
        if (PortLedger.of(server).works(Harbour.BRAISE).isEmpty()) {
            return Optional.empty();
        }
        return ArchipelWorld.of(server).map(world -> {
            PortSite site = world.isle(Harbour.BRAISE).port();
            TownPlan.Cell landing = TownPlan.landing(site);
            BlockPos at = new BlockPos(landing.x() + 5 * site.seaX(), PortSite.Y, landing.z() + 5 * site.seaZ());
            return new Post(at, (float) Math.toDegrees(Math.atan2(site.seaX(), -site.seaZ())));
        });
    }

    /** Tous les postes. Sans ponton sur l'île, il n'a personne à passer. */
    private static List<Post> all(MinecraftServer server) {
        List<Post> all = new ArrayList<>(of(server).posts);
        if (!all.isEmpty()) {
            braise(server).ifPresent(all::add);
        }
        return all;
    }

    // ------------------------------------------------------------------ être là

    /** Un passeur à chaque poste, dès que quelqu'un passe par là. */
    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || level.dimension() != Level.OVERWORLD || level.getGameTime() % WATCH != 0) {
            return;
        }
        for (Post post : all(level.getServer())) {
            if (level.isPositionEntityTicking(post.at) && level.areEntitiesLoaded(ChunkPos.asLong(post.at))
                    && level.getEntitiesOfClass(Villager.class, new AABB(post.at).inflate(3), Ferryman::ours).isEmpty()) {
                appear(level, post);
            }
        }
    }

    private static void appear(ServerLevel level, Post post) {
        Villager one = EntityType.VILLAGER.create(level);
        if (one == null) {
            return;
        }
        one.moveTo(post.at.getX() + 0.5, post.at.getY(), post.at.getZ() + 0.5, post.yaw, 0);
        one.setYHeadRot(post.yaw);
        one.setYBodyRot(post.yaw);
        one.setVillagerData(new VillagerData(VillagerType.byBiome(level.getBiome(post.at)), VillagerProfession.FISHERMAN, 2));
        one.setCustomName(Component.literal("Le passeur"));
        one.setInvulnerable(true);
        one.setPersistenceRequired();
        one.setNoAi(true); // il finirait à l'eau
        one.addTag(TAG);
        level.addFreshEntity(one);
    }

    private static boolean ours(Entity entity) {
        return entity instanceof Villager && entity.getTags().contains(TAG);
    }

    @SubscribeEvent
    public static void onMount(EntityMountEvent event) {
        if (event.isMounting() ? ours(event.getEntityMounting())
                : event.getEntityBeingMounted() instanceof Barque barque && barque.holds(event.getEntityMounting())) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------ parler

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
        one.playSound(SoundEvents.VILLAGER_AMBIENT, 1, one.getVoicePitch());
        boolean isle = ashore(player);
        player.sendSystemMessage(Component.empty()
            .append(one.getName().copy().withStyle(ChatFormatting.GOLD))
            .append(Component.literal(isle ? " : « Où je te mène, marin ? »"
                : " : « L'île est là-bas. Les navires restent au large, ma barque non. »")));
        offer(player, "Prendre une barque", "/barque emprunter", "Pour rejoindre votre navire à l'ancre.");
        if (MooringSettings.FERRY.get()) {
            offer(player, isle ? "Aller à Port-Braise" : "Aller à l'île", "/barque traverser",
                "Il vous mène à l'autre rive, sans marchandises.");
        }
    }

    private static void offer(ServerPlayer player, String words, String order, String hint) {
        player.sendSystemMessage(Component.literal("  ▸ " + words).withStyle(style -> style
            .withColor(ChatFormatting.AQUA).withUnderlined(true)
            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, order))
            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(hint)))));
    }

    /** Vrai sur l'île de départ, faux à Port-Braise. */
    private static boolean ashore(ServerPlayer player) {
        return Roads.neutral(player.serverLevel(), player.getX(), player.getZ());
    }

    private static Optional<Post> near(ServerPlayer player) {
        return player.level().dimension() != Level.OVERWORLD ? Optional.empty()
            : all(player.server).stream().filter(post -> post.at.closerToCenterThan(player.position(), EARSHOT)).findFirst();
    }

    private static int borrow(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Post post = near(player).orElse(null);
        if (post == null) {
            Barques.say(player, "Il faut être près du passeur.");
            return 0;
        }
        if (player.getVehicle() instanceof Barque) {
            Barques.say(player, "Vous avez déjà une barque.");
            return 0;
        }
        Barque barque = Barques.lend(player.serverLevel(), post.at).orElse(null);
        if (barque == null) {
            Barques.say(player, "Trop de monde au ponton : attendez qu'une barque s'en aille.");
            return 0;
        }
        Barques.embark(player, barque);
        return 1;
    }

    private static int cross(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (near(player).isEmpty() || !MooringSettings.FERRY.get()) {
            Barques.say(player, "Il faut être près du passeur.");
            return 0;
        }
        if (player.getInventory().hasAnyMatching(stack ->
                stack.is(PortRegistry.CRATE_ITEM.get()) || stack.is(PortRegistry.LETTER.get()))) {
            Barques.say(player, "« Pas de marchandises ni de courrier dans ma barque. Il te faut un navire. »");
            return 0;
        }
        if (player.getLastHurtByMob() != null && player.tickCount - player.getLastHurtByMobTimestamp() < CALM) {
            Barques.say(player, "« Règle d'abord tes affaires. Je ne passe pas les fuyards. »");
            return 0;
        }
        boolean leaving = ashore(player);
        Post to = leaving ? braise(player.server).orElse(null)
            : of(player.server).posts.stream().min(Comparator.comparingDouble(post ->
                post.at.distToCenterSqr(player.position()))).orElse(null);
        if (to == null) {
            Barques.say(player, "Le passeur n'a personne à voir de l'autre côté.");
            return 0;
        }
        player.stopRiding();
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 50, 0, false, false));
        // Un pas devant lui, et non sur ses pieds.
        Vec3 front = Vec3.directionFromRotation(0, to.yaw);
        player.teleportTo(player.server.overworld(), to.at.getX() + 0.5 + front.x, to.at.getY(),
            to.at.getZ() + 0.5 + front.z, to.yaw, 0);
        player.resetFallDistance();
        player.serverLevel().playSound(null, to.at, SoundEvents.BOAT_PADDLE_WATER, SoundSource.NEUTRAL, 1, 0.8f);
        Barques.say(player, leaving ? "Le passeur vous dépose à Port-Braise." : "Le passeur vous dépose sur l'île.");
        return 1;
    }

    // ------------------------------------------------------------------ commandes

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("barque")
            .then(Commands.literal("emprunter").executes(context -> borrow(context.getSource())))
            .then(Commands.literal("traverser").executes(context -> cross(context.getSource()))));
        dispatcher.register(Commands.literal("naval").requires(source -> source.hasPermission(2))
            .then(Commands.literal("passeur")
                .then(Commands.literal("poser").executes(context -> {
                    CommandSourceStack source = context.getSource();
                    if (!Roads.neutral(source.getLevel(), source.getPosition().x, source.getPosition().z)) {
                        source.sendFailure(Component.literal("il se tient sur un ponton de l'île de départ, pas ailleurs"));
                        return 0;
                    }
                    settle(source.getServer(), BlockPos.containing(source.getPosition()), source.getRotation().y);
                    source.sendSuccess(() -> Component.literal("un passeur tiendra ce ponton"), true);
                    return 1;
                }))
                .then(Commands.literal("retirer").executes(context -> dismiss(context.getSource())))));
    }

    /** Retire le passeur le plus proche, et son poste. */
    private static int dismiss(CommandSourceStack source) {
        Ferryman ledger = of(source.getServer());
        boolean gone = ledger.posts.removeIf(post -> post.at.closerToCenterThan(source.getPosition(), EARSHOT));
        if (!gone) {
            source.sendFailure(Component.literal("aucun ponton de passeur à moins de " + (int) EARSHOT + " blocs"));
            return 0;
        }
        ledger.setDirty();
        source.getLevel().getEntitiesOfClass(Villager.class, AABB.ofSize(source.getPosition(), 2 * EARSHOT, 8, 2 * EARSHOT),
            Ferryman::ours).forEach(Entity::discard);
        source.sendSuccess(() -> Component.literal("ce ponton n'a plus de passeur"), true);
        return 1;
    }

    // ------------------------------------------------------------------ garder

    private static Ferryman load(CompoundTag tag) {
        Ferryman ledger = new Ferryman();
        for (Tag raw : tag.getList("pontons", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            ledger.posts.add(new Post(BlockPos.of(one.getLong("place")), one.getFloat("cap")));
        }
        return ledger;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag all = new ListTag();
        for (Post post : posts) {
            CompoundTag one = new CompoundTag();
            one.putLong("place", post.at.asLong());
            one.putFloat("cap", post.yaw);
            all.add(one);
        }
        tag.put("pontons", all);
        return tag;
    }
}
