package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.crew.Crew;
import fr.gabinsimond.waterline.core.port.WreckSite;
import fr.gabinsimond.waterline.core.sea.BurialSite;
import fr.gabinsimond.waterline.core.season.Deed;
import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.core.trinket.Trinket;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.Isle;
import fr.gabinsimond.waterline.core.world.Terrain;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.crew.CrewReport;
import fr.gabinsimond.waterline.mc.gunnery.GunneryRegistry;
import fr.gabinsimond.waterline.mc.isle.IsleJournal;
import fr.gabinsimond.waterline.mc.isle.IsleLedger;
import fr.gabinsimond.waterline.mc.link.HarbourLink;
import fr.gabinsimond.waterline.mc.net.ChartView;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import fr.gabinsimond.waterline.mc.season.Seasons;
import fr.gabinsimond.waterline.mc.trinket.TrinketRegistry;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Les cartes au trésor. La carte est celle de Minecraft, croix rouge et repère du joueur compris ; seul le dessin est
 * à nous : il sort du générateur, sans rien charger de l'île.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
final class Treasure {

    /** Le côté d'une feuille, en points. */
    private static final int SIDE = 128;

    /** Le coffre est mis en terre quand on arrive là, avant qu'on puisse le voir. */
    private static final double NEAR = 90;
    /** À cette distance d'un coffre déjà ouvert, son gardien sort de nouveau. */
    private static final double WATCH = 16;
    /** Sans île libre à portée, on attend avant de chercher de nouveau. En tours de jeu. */
    private static final int PATIENCE = 60 * 20;
    private static final Map<ServerPlayer, Long> BARREN = new WeakHashMap<>();
    /** Terre au-dessus du coffre. */
    private static final int DEPTH = 2;

    private Treasure() {}

    // ------------------------------------------------------------------ la carte

    /** Une carte vers une île que personne ne tient, ou vide s'il n'y en a pas à portée. */
    static Optional<ItemStack> map(ServerLevel level, double x, double z) {
        return map(level, x, z, null);
    }

    private static Optional<ItemStack> map(ServerLevel level, double x, double z, UUID seeker) {
        Archipelago world = ArchipelWorld.of(level.getServer()).orElse(null);
        if (world == null) {
            return Optional.empty();
        }
        Random dice = new Random(level.getRandom().nextLong());
        var conquest = IsleLedger.of(level.getServer()).conquest();
        List<Isle> isles = new ArrayList<>();
        // Au large d'une île seule, il faut chercher plus loin que prévu.
        for (int wider = 1; wider <= 2 && isles.isEmpty(); wider++) {
            isles.addAll(world.isles(x, z, wider * SeaSettings.TREASURE_FARTHEST.get()).stream()
                .filter(isle -> conquest.holdOf(isle.id()).isEmpty()
                    && Math.hypot(isle.x() - x, isle.z() - z) >= SeaSettings.TREASURE_NEAREST.get()).toList());
        }
        Collections.shuffle(isles, dice);
        for (Isle isle : isles) {
            BurialSite.Spot spot = BurialSite.on(world, isle, dice).orElse(null);
            if (spot != null) {
                BlockPos chest = new BlockPos(spot.x(), spot.y() - DEPTH, spot.z());
                SeaLedger.of(level.getServer()).promise(chest, isle.title(), seeker);
                Waterline.LOGGER.info("trésor : promis sur {} en {}", isle.title(), chest.toShortString());
                return Optional.of(draw(level, world, isle, chest));
            }
        }
        return Optional.empty();
    }

    private static ItemStack draw(ServerLevel level, Archipelago world, Isle isle, BlockPos chest) {
        // Minecraft range ses cartes sur une grille : l'île y serait coupée. La nôtre est centrée sur elle, et
        // verrouillée, sinon la feuille se redessinerait sous les yeux du joueur.
        int scale = isle.reach() > SIDE * 8 ? 4 : isle.reach() > SIDE * 2 ? 3 : 2;
        CompoundTag paper = new CompoundTag();
        paper.putString("dimension", level.dimension().location().toString());
        paper.putInt("xCenter", isle.x());
        paper.putInt("zCenter", isle.z());
        paper.putByte("scale", (byte) scale);
        paper.putBoolean("trackingPosition", true);
        paper.putBoolean("unlimitedTracking", true);
        paper.putBoolean("locked", true);
        MapItemSavedData sheet = MapItemSavedData.load(paper);
        int step = 1 << scale;
        for (int px = 0; px < SIDE; px++) {
            for (int pz = 0; pz < SIDE; pz++) {
                sheet.setColor(px, pz, ink(world, isle.x() + (px - SIDE / 2) * step, isle.z() + (pz - SIDE / 2) * step,
                    px, pz));
            }
        }
        int number = level.getFreeMapId();
        level.setMapData(MapItem.makeKey(number), sheet);
        ItemStack map = new ItemStack(Items.FILLED_MAP);
        map.getOrCreateTag().putInt("map", number);
        MapItemSavedData.addTargetDecoration(map, chest, "+", MapDecoration.Type.RED_X);
        map.setHoverName(Component.literal("Carte au trésor").withStyle(style -> style.withItalic(false)
            .withColor(ChatFormatting.GOLD)));
        ListTag lines = new ListTag();
        lines.add(line(isle.title()));
        lines.add(line("Creusez sous la croix de terre."));
        map.getOrCreateTagElement(ItemStack.TAG_DISPLAY).put(ItemStack.TAG_LORE, lines);
        CompoundTag tag = map.getOrCreateTag();
        tag.putLong("Tresor", chest.asLong());
        return map;
    }

    private static StringTag line(String text) {
        return StringTag.valueOf(Component.Serializer.toJson(Component.literal(text)
            .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY))));
    }

    /** Un vieux parchemin : la mer hachurée, la côte à l'encre, les hauteurs en ombre. */
    private static byte ink(Archipelago world, int x, int z, int px, int pz) {
        Terrain here = world.at(x, z);
        if (here.submerged()) {
            boolean surf = here.depth() < 3;
            return surf ? MapColor.COLOR_BROWN.getPackedId(MapColor.Brightness.LOWEST)
                : (px + pz * 3) % 9 == 0 ? MapColor.SAND.getPackedId(MapColor.Brightness.LOW)
                : MapColor.SAND.getPackedId(MapColor.Brightness.HIGH);
        }
        int slope = here.height() - world.at(x - 4, z - 4).height();
        return MapColor.WOOD.getPackedId(slope > 1 ? MapColor.Brightness.HIGH
            : slope < -1 ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL);
    }

    /** Le coffre que l'histoire de ce joueur lui fait chercher, promis s'il ne l'était pas encore. */
    static Optional<SeaLedger.Hoard> sought(ServerPlayer player) {
        SeaLedger ledger = SeaLedger.of(player.server);
        SeaLedger.Hoard hoard = ledger.soughtBy(player.getUUID()).orElse(null);
        if (hoard != null && !hoard.opened && lost(player, hoard)) {
            ledger.found(hoard);
            hoard = null;
        }
        long now = player.level().getGameTime();
        if (hoard == null && now >= BARREN.getOrDefault(player, 0L)
                && map(player.serverLevel(), player.getX(), player.getZ(), player.getUUID()).isEmpty()) {
            BARREN.put(player, now + PATIENCE);
        }
        return ledger.soughtBy(player.getUUID());
    }

    /** L'île a été prise par d'autres avant qu'on y creuse : ils n'ouvriraient pas leur sol. */
    private static boolean lost(ServerPlayer player, SeaLedger.Hoard hoard) {
        var conquest = IsleLedger.of(player.server).conquest();
        int crew = CrewLedger.of(player.server).roster().of(player.getUUID()).map(Crew::id).orElse(0);
        return conquest.watersAt(hoard.pos.getX(), hoard.pos.getZ()).flatMap(isle -> conquest.holdOf(isle.id()))
            .filter(hold -> hold.crew() != crew).isPresent();
    }

    /** La carte de ce coffre-là, pour l'avoir en main. */
    static Optional<ItemStack> chart(ServerPlayer player) {
        Archipelago world = ArchipelWorld.of(player.server).orElse(null);
        return world == null ? Optional.empty() : sought(player).flatMap(hoard ->
            world.watersAt(hoard.pos.getX(), hoard.pos.getZ()).map(isle ->
                draw(player.serverLevel(), world, isle, hoard.pos)));
    }

    /** Une fois par seconde, près du coffre déjà ouvert : son gardien revient s'il n'est plus là. */
    static void guard(ServerPlayer player, SeaLedger.Hoard hoard) {
        if (hoard.opened && player.distanceToSqr(hoard.pos.getCenter()) < WATCH * WATCH
                && player.serverLevel().getEntitiesOfClass(GiantCrab.class, new AABB(hoard.pos).inflate(3 * WATCH),
                    GiantCrab::isAlive).isEmpty()) {
            crab(player, hoard.pos.above(DEPTH + 1));
        }
    }

    /** Une bouteille à la mer, à quelques brasses devant l'étrave. */
    static boolean bottle(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        double ahead = Voyages.course(player);
        double[] at = {player.getX() + 45 * Math.sin(ahead), player.getZ() - 45 * Math.cos(ahead)};
        if (level.getFluidState(BlockPos.containing(at[0], level.getSeaLevel() - 1, at[1])).isEmpty()) {
            return false;
        }
        ItemStack map = map(level, player.getX(), player.getZ()).orElse(null);
        if (map == null) {
            return false;
        }
        Voyages.adrift(level, at[0], at[1], 3, map);
        Voyages.hail(level, player.getX(), player.getZ(), "Une bouteille flotte " + Voyages.where(player, at)
            + ". Il y a un papier dedans.", ChatFormatting.GOLD);
        return true;
    }

    /** Les croix de toutes les cartes qu'un joueur porte et dont le trésor est encore là. */
    static List<ChartView.Sight> crosses(ServerPlayer player) {
        List<ChartView.Sight> crosses = new ArrayList<>();
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            CompoundTag tag = player.getInventory().getItem(slot).getTag();
            if (tag != null && tag.contains("Tresor")) {
                BlockPos chest = BlockPos.of(tag.getLong("Tresor"));
                SeaLedger.of(player.server).hoards().stream().filter(one -> one.pos.equals(chest)).findFirst()
                    .ifPresent(one -> crosses.add(new ChartView.Sight("Trésor de " + one.isle, chest.getX(), chest.getZ(),
                        -1, false)));
            }
        }
        return crosses;
    }

    /** Ce que dit une carte tenue en main : l'île et le cap. */
    static Optional<String> read(ServerPlayer player) {
        for (ItemStack held : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (held.is(Items.FILLED_MAP) && held.getTag() != null && held.getTag().contains("Tresor")) {
                BlockPos chest = BlockPos.of(held.getTag().getLong("Tresor"));
                return SeaLedger.of(player.server).hoards().stream().filter(one -> one.pos.equals(chest)).findFirst()
                    .map(one -> "Le trésor de " + one.isle + " est à "
                        + WreckSite.direction(chest.getX() - player.getBlockX(), chest.getZ() - player.getBlockZ()) + ".")
                    .or(() -> Optional.of("Quelqu'un a déjà creusé là."));
            }
        }
        return Optional.empty();
    }

    // ------------------------------------------------------------------ le coffre

    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || level.dimension() != Level.OVERWORLD || level.getGameTime() % 40 != 0) {
            return;
        }
        SeaLedger ledger = SeaLedger.of(level.getServer());
        for (SeaLedger.Hoard hoard : ledger.hoards()) {
            if (!hoard.buried && level.isLoaded(hoard.pos) && level.players().stream()
                    .anyMatch(player -> player.distanceToSqr(hoard.pos.getCenter()) < NEAR * NEAR)) {
                hoard.buried = true;
                ledger.setDirty();
                IsleJournal.unrecorded(() -> {
                    bury(level, hoard.pos);
                    return null;
                });
            }
        }
    }

    private static void bury(ServerLevel level, BlockPos pos) {
        Random dice = new Random(level.getRandom().nextLong());
        level.setBlock(pos, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            List<ItemStack> loot = new ArrayList<>(coins(SeaSettings.TREASURE_DOUBLOONS.get()));
            Commodity[] all = Commodity.values();
            if (SeaSettings.TREASURE_CRATES.get() > 0) {
                loot.add(Goods.cargo(all[dice.nextInt(all.length)], SeaSettings.TREASURE_CRATES.get()));
            }
            loot.addAll(powder(dice));
            loot.add(new ItemStack(Items.GOLD_INGOT, 1 + dice.nextInt(4)));
            loot.add(new ItemStack(TrinketRegistry.item(Trinket.found(dice))));
            stow(chest, loot, dice);
        }
        BlockPos ground = pos.above(DEPTH);
        for (int[] arm : new int[][] {{0, 0}, {1, 1}, {-1, -1}, {1, -1}, {-1, 1}, {2, 2}, {-2, -2}, {2, -2}, {-2, 2}}) {
            for (int up = 1; up >= -1; up--) {
                BlockPos top = ground.offset(arm[0], up, arm[1]);
                if (level.getBlockState(top).isSolidRender(level, top)) {
                    level.setBlock(top.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(top, Blocks.COARSE_DIRT.defaultBlockState(), Block.UPDATE_ALL);
                    break;
                }
            }
        }
        BlockPos post = ground.offset(4, 1, 0);
        if (level.getBlockState(post).canBeReplaced() && level.getBlockState(post.above()).canBeReplaced()
                && level.getBlockState(post.below()).isSolidRender(level, post.below())) {
            level.setBlock(post, Blocks.DARK_OAK_FENCE.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(post.above(), Blocks.SKELETON_SKULL.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    /** Après tous les refus : sur une île tenue, un coffre reste fermé aux autres. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onOpen(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || !player.level().getBlockState(event.getPos()).is(Blocks.CHEST)) {
            return;
        }
        SeaLedger ledger = SeaLedger.of(player.server);
        ledger.hoards().stream().filter(one -> one.buried && !one.opened && one.pos.equals(event.getPos())).findFirst().ifPresent(one -> {
            if (one.seeker == null) {
                ledger.found(one);
            } else {
                one.opened = true;
                ledger.setDirty();
            }
            String news = player.getGameProfile().getName() + " a trouvé le trésor de " + one.isle + ".";
            player.server.getPlayerList().broadcastSystemMessage(Component.literal(news).withStyle(ChatFormatting.GOLD),
                false);
            HarbourLink.tell("tresor", news, player.getUUID(), CrewReport.of(player.server, player.getUUID()));
            Seasons.share(player, Deed.TRESOR);
            ambush(player, one.pos.above(DEPTH + 1), one.seeker != null);
        });
    }

    /** Un trésor ne dort jamais seul. @param story c'est le grand crabe qu'on attend là, et personne d'autre */
    private static void ambush(ServerPlayer player, BlockPos around, boolean story) {
        ServerLevel level = player.serverLevel();
        if ((story || level.getRandom().nextInt(100) < SeaSettings.CRAB_ODDS.get()) && crab(player, around) || story) {
            return;
        }
        int risen = 0;
        for (int tries = 0; tries < 60 && risen < SeaSettings.TREASURE_AMBUSH.get(); tries++) {
            double angle = level.getRandom().nextDouble() * 2 * Math.PI;
            BlockPos at = around.offset((int) (9 * Math.cos(angle)), 0, (int) (9 * Math.sin(angle)));
            for (int up = 3; up >= -3; up--) {
                BlockPos feet = at.above(up);
                if (level.getBlockState(feet.below()).isSolidRender(level, feet.below())
                        && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                        && level.getFluidState(feet).isEmpty()
                        && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) {
                    Sailor guard = SeaRegistry.SAILOR.get().create(level);
                    if (guard != null) {
                        guard.moveTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, 0, 0);
                        guard.enlist(0, Voyager.Kind.PIRATE, false);
                        level.addFreshEntity(guard);
                        risen++;
                    }
                    break;
                }
            }
        }
        if (risen > 0) {
            level.playSound(null, around, SoundEvents.PILLAGER_CELEBRATE, SoundSource.HOSTILE, 2, 0.8f);
            player.sendSystemMessage(Component.literal("« Ce coffre a déjà un maître ! »").withStyle(ChatFormatting.RED));
        }
    }

    /** Le grand crabe sort du sable, s'il a la place de se tenir près du coffre. */
    private static boolean crab(ServerPlayer player, BlockPos around) {
        ServerLevel level = player.serverLevel();
        GiantCrab crab = SeaRegistry.GIANT_CRAB.get().create(level);
        for (int tries = 0; tries < 40 && crab != null; tries++) {
            double angle = level.getRandom().nextDouble() * 2 * Math.PI;
            BlockPos at = around.offset((int) (8 * Math.cos(angle)), 0, (int) (8 * Math.sin(angle)));
            for (int up = 4; up >= -4; up--) {
                BlockPos feet = at.above(up);
                if (level.getBlockState(feet.below()).isSolidRender(level, feet.below())
                        && level.getFluidState(feet).isEmpty()) {
                    crab.moveTo(feet.getX() + 0.5, feet.getY() + 0.1, feet.getZ() + 0.5, 0, 0);
                    if (level.noCollision(crab, crab.getBoundingBox().deflate(0.6, 0, 0.6).move(0, 1, 0))) {
                        crab.vigour((int) level.players().stream()
                            .filter(one -> !one.isSpectator() && one.distanceTo(player) < 40).count());
                        level.addFreshEntity(crab);
                        level.playSound(null, feet, SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 2, 0.7f);
                        player.sendSystemMessage(Component.literal("Le sable se soulève. Ce coffre était à lui !")
                            .withStyle(ChatFormatting.RED));
                        return true;
                    }
                    break;
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ remplir un coffre

    static List<ItemStack> coins(int doubloons) {
        List<ItemStack> piles = new ArrayList<>();
        // Par petits tas : un coffre se vide avec plus de plaisir qu'une seule case.
        for (int left = doubloons; left > 0; left -= 16) {
            piles.add(new ItemStack(PortRegistry.DOUBLOON.get(), Math.min(16, left)));
        }
        return piles;
    }

    static List<ItemStack> powder(Random dice) {
        return List.of(new ItemStack(GunneryRegistry.POWDER.get(), 2 + dice.nextInt(5)),
            new ItemStack(GunneryRegistry.SHOT.get(), 2 + dice.nextInt(5)));
    }

    static void stow(Container chest, List<ItemStack> loot, Random dice) {
        List<Integer> slots = new ArrayList<>();
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            slots.add(slot);
        }
        Collections.shuffle(slots, dice);
        for (int i = 0; i < Math.min(loot.size(), slots.size()); i++) {
            chest.setItem(slots.get(i), loot.get(i));
        }
    }
}
