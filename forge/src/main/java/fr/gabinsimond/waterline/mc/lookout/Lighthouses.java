package fr.gabinsimond.waterline.mc.lookout;

import fr.gabinsimond.waterline.core.conquest.Conquest;
import fr.gabinsimond.waterline.core.conquest.Isle;
import fr.gabinsimond.waterline.core.lookout.LightSite;
import fr.gabinsimond.waterline.core.lookout.Sightline;
import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.isle.Edifice;
import fr.gabinsimond.waterline.mc.isle.IsleJournal;
import fr.gabinsimond.waterline.mc.isle.IsleLedger;
import fr.gabinsimond.waterline.mc.isle.Isles;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.PortLedger;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import fr.gabinsimond.waterline.mc.town.Town;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Les phares : ceux des ports, ceux de quelques îles sauvages, ouverts à tous, et ceux que les équipages bâtissent pour
 * eux seuls. Un par île au plus. Ce qu'ils voient est dans {@link Lookouts}.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Lighthouses extends SavedData {

    /** @param since quand il a été bâti : un équipage garde allumés les plus anciens des siens */
    private record Lamp(Edifice tower, boolean open, long since) {}

    /**
     * Un phare et ce qu'il peut.
     *
     * @param id    unique, le même d'un redémarrage à l'autre
     * @param title « le phare du Croc »
     * @param open  vrai si tout le monde le consulte
     * @param crew  sinon, l'équipage de son île, ou zéro
     * @param lit   faux s'il ne voit rien en ce moment
     */
    public record Post(String id, String title, int x, int z, int range, boolean open, int crew, boolean lit) {

        /** Vrai si cet équipage, zéro pour qui n'en a pas, lit ce que ce phare a vu. */
        boolean tells(int who) {
            return open || crew != 0 && crew == who;
        }
    }

    private static final String FILE = "waterline_phares";
    private static final ResourceLocation TEMPLATE = new ResourceLocation(Waterline.MOD_ID, "ile/phare");
    private static final int WATCH = 100;

    /** La toile d'un phare public. */
    private static final String OPEN = "gray";

    /** Au-dessus du toit, on dégage encore les branches. */
    private static final int ROOM = 2;

    private final Map<String, Lamp> lamps = new HashMap<>();
    /** Les îles où un phare public n'a pas trouvé de place, ou dont la place est bâtie. */
    private final Set<String> bare = new HashSet<>();

    /** Où dresser celui d'une île : le chercher lit tout son relief, une fois suffit, et hors du fil du jeu. */
    private static final Map<String, CompletableFuture<Optional<LightSite.Spot>>> SPOTS = new HashMap<>();

    private static Lighthouses of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Lighthouses::load, Lighthouses::new, FILE);
    }

    /** Vrai pour un bloc d'un phare : personne ne le casse. */
    public static boolean holds(ServerLevel level, BlockPos pos) {
        return of(level.getServer()).lamps.values().stream().anyMatch(lamp -> lamp.tower.covers(level, pos));
    }

    // ------------------------------------------------------------------ ce qui veille

    /** Tous les phares de la mer. */
    static List<Post> posts(MinecraftServer server) {
        List<Post> posts = new ArrayList<>();
        int open = LightSettings.PUBLIC_RANGE.get();
        for (Harbour harbour : Harbour.values()) {
            PortLedger.of(server).where(harbour).filter(place -> place.dimension() == Level.OVERWORLD)
                .ifPresent(place -> posts.add(new Post("port/" + harbour.id(), "le phare " + Sightline.of(harbour.title()),
                    place.pos().getX(), place.pos().getZ(), open, true, 0, open > 0)));
        }
        Conquest conquest = IsleLedger.of(server).conquest();
        Map<Integer, Integer> lit = new HashMap<>();
        of(server).lamps.entrySet().stream().filter(one -> one.getValue().tower.dimension() == Level.OVERWORLD)
            .sorted(Comparator.<Map.Entry<String, Lamp>>comparingLong(one -> one.getValue().since)
                .thenComparing(Map.Entry::getKey))
            .forEach(one -> conquest.isle(one.getKey()).ifPresent(isle -> {
                Lamp lamp = one.getValue();
                int crew = lamp.open ? 0 : Isles.holder(server, isle.id());
                // Pendant une bataille, il ne compte pas moins : sinon un siège en rallumerait un autre.
                boolean burns = lamp.open ? open > 0 : crew != 0
                    && lit.merge(crew, 1, Integer::sum) <= LightSettings.LIT.get() && !conquest.embattled(isle.id());
                BlockPos at = lamp.tower.heart();
                posts.add(new Post(isle.id(), "le phare " + Sightline.of(isle.name()), at.getX(), at.getZ(),
                    lamp.open ? open : LightSettings.CREW_RANGE.get(), lamp.open, crew, burns));
            }));
        return posts;
    }

    // ------------------------------------------------------------------ celui d'un équipage

    /** Paie de quoi monter un phare. */
    public static Outcome order(ServerPlayer player) {
        Isles.Ground ground = Isles.ground(player, "Un phare");
        if (ground.refusal() != null) {
            return Ports.no(ground.refusal());
        }
        Lamp lamp = of(player.server).lamps.get(ground.isle().id());
        if (lamp != null) {
            return already(lamp, ground.isle());
        }
        if (player.getInventory().contains(new ItemStack(LightKit.ITEM.get()))) {
            return Ports.no("Vous avez déjà un phare à monter. Tenez-le en main et cliquez le sol.");
        }
        int price = LightSettings.PRICE.get();
        if (!Goods.charge(player, price)) {
            return Ports.no("Un phare coûte " + price + " doublons, vous en avez " + Goods.purse(player) + ".");
        }
        Goods.give(player, new ItemStack(LightKit.ITEM.get()));
        return Ports.yes("Phare à monter : cliquez le sol, là où sera sa porte." + spare(player, ground.crew(), 1));
    }

    private static Outcome already(Lamp lamp, Isle isle) {
        BlockPos at = lamp.tower.heart();
        return Ports.no(isle.name() + " a déjà son phare" + (lamp.open ? ", ouvert à tous" : "") + ", en " + at.getX() + ", "
            + at.getZ() + ".");
    }

    /** Ce qu'il faut savoir quand on en a plus qu'on n'en allume. */
    private static String spare(ServerPlayer player, int crew, int more) {
        long mine = posts(player.server).stream().filter(post -> post.crew == crew).count() + more;
        return mine <= LightSettings.LIT.get() ? ""
            : " Attention : seuls vos " + LightSettings.LIT.get() + " plus anciens phares restent allumés.";
    }

    static Outcome build(ServerPlayer player, BlockPos at, Direction gaze) {
        Isles.Ground ground = Isles.ground(player, "Un phare");
        if (ground.refusal() != null) {
            return Ports.no(ground.refusal());
        }
        ServerLevel level = player.serverLevel();
        Lighthouses all = of(player.server);
        Isle isle = ground.isle();
        Lamp lamp = all.lamps.get(isle.id());
        if (lamp != null) {
            return already(lamp, isle);
        }
        StructureTemplate template = template(level);
        if (template == null) {
            return Ports.no("Le phare n'a pas pu être monté.");
        }
        Edifice.Site site = Edifice.site(level, template, at, gaze).orElse(null);
        if (site == null) {
            return Ports.no("Le sol est trop en pente ici : il faut 11 blocs sur 11 à peu près plats, à ciel ouvert et au sec.");
        }
        Optional<String> refusal = Edifice.refusal(level, isle, site.box(), "Le phare");
        if (refusal.isPresent()) {
            return Ports.no(refusal.get());
        }
        all.raise(level, template, site, isle.id(), Isles.dye(ground.crew()), false);
        return Ports.yes("Votre phare est allumé. Ce qu'il voit paraît sur votre carte (touche N), "
            + minutes(LightSettings.delay()) + " plus tard." + spare(player, ground.crew(), 0));
    }

    /** Démonte le phare de l'île où l'on est. */
    public static Outcome strike(ServerPlayer player) {
        Isles.Ground ground = Isles.ground(player, "Un phare");
        if (ground.refusal() != null) {
            return Ports.no(ground.refusal());
        }
        Lighthouses all = of(player.server);
        Lamp lamp = all.lamps.get(ground.isle().id());
        if (lamp == null) {
            return Ports.no("Il n'y a pas de phare sur " + ground.isle().name() + ".");
        }
        if (lamp.open) {
            return Ports.no("Ce phare est à tout le monde.");
        }
        all.lamps.remove(ground.isle().id());
        all.setDirty();
        lamp.tower.raze(player.serverLevel());
        Goods.give(player, new ItemStack(LightKit.ITEM.get()));
        Waterline.LOGGER.info("phare : {} démonte celui de {}", player.getScoreboardName(), ground.isle().id());
        return Ports.yes("Phare démonté, à remonter où vous voulez.");
    }

    static String minutes(long millis) {
        long seconds = millis / 1000;
        return seconds < 60 ? seconds + " s" : seconds / 60 + " min";
    }

    private static StructureTemplate template(ServerLevel level) {
        StructureTemplate template = level.getStructureManager().get(TEMPLATE).orElse(null);
        if (template == null) {
            Waterline.LOGGER.error("phare : structure {} absente", TEMPLATE);
        }
        return template;
    }

    private void raise(ServerLevel level, StructureTemplate template, Edifice.Site site, String isle, String colour, boolean open) {
        Edifice tower = Edifice.raise(level, template, site, colour, Blocks.STONE_BRICKS.defaultBlockState());
        lamps.put(isle, new Lamp(tower, open, System.currentTimeMillis()));
        setDirty();
        Waterline.LOGGER.info("phare : {} sur « {} » en {}", open ? "public" : "d'équipage", isle, tower.heart().toShortString());
    }

    // ------------------------------------------------------------------ ceux de tout le monde

    /** Le phare public d'une île se dresse quand quelqu'un s'en approche, comme son mât. */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % WATCH != 0 || player.level().dimension() != Level.OVERWORLD) {
            return;
        }
        ServerLevel level = player.serverLevel();
        Archipelago world = ArchipelWorld.of(player.server).orElse(null);
        if (world == null) {
            return;
        }
        Lighthouses all = of(player.server);
        world.watersAt(player.getX(), player.getZ()).filter(isle -> !all.lamps.containsKey(isle.id())
                && !all.bare.contains(isle.id()) && LightSite.chosen(world, isle, LightSettings.EVERY.get())
                && IsleLedger.of(player.server).mastOf(isle.id()).isPresent()
                // Une île prise avant lui est chez quelqu'un : on n'y bâtit rien sans lui.
                && Isles.holder(player.server, isle.id()) == 0
                && world.isle(Harbour.BRAISE) != isle && world.isle(Harbour.GALET) != isle)
            .ifPresent(isle -> all.stand(level, world, isle));
    }

    private void stand(ServerLevel level, Archipelago world, fr.gabinsimond.waterline.core.world.Isle isle) {
        CompletableFuture<Optional<LightSite.Spot>> search = SPOTS.computeIfAbsent(isle.id(), id ->
            CompletableFuture.supplyAsync(() -> LightSite.find(world, isle), Util.backgroundExecutor()));
        if (!search.isDone()) {
            return;
        }
        LightSite.Spot spot = search.join().orElse(null);
        StructureTemplate template = template(level);
        if (spot == null || template == null) {
            bare.add(isle.id());
            setDirty();
            return;
        }
        // Le terrain voisin aussi : on y abat des arbres entiers.
        if (!level.hasChunksAt(spot.x() - 16, spot.z() - 16, spot.x() + 16, spot.z() + 16)) {
            return;
        }
        // La porte vers le mât : c'est de là qu'on vient.
        int dx = isle.port().flagX() - spot.x();
        int dz = isle.port().flagZ() - spot.z();
        Direction gaze = Direction.getNearest(Math.abs(dx) >= Math.abs(dz) ? dx : 0, 0, Math.abs(dx) >= Math.abs(dz) ? 0 : dz)
            .getOpposite();
        int half = template.getSize().getX() / 2;
        BoundingBox room = new BoundingBox(spot.x() - half, spot.y() + 1, spot.z() - half, spot.x() + half,
            spot.y() + template.getSize().getY() + ROOM, spot.z() + half);
        Edifice.Site site = !clear(level, room) ? null : Edifice.site(level, template,
            new BlockPos(spot.x(), spot.y() + 1, spot.z()).relative(gaze.getOpposite(), half), gaze).orElse(null);
        Isle taken = IsleLedger.of(level.getServer()).conquest().isle(isle.id()).orElseThrow();
        String refusal = site == null ? "place déjà bâtie ou sol inégal"
            : Edifice.refusal(level, taken, site.box(), "Le phare").orElse(null);
        if (refusal != null) {
            Waterline.LOGGER.info("phare : pas de phare public sur « {} » en {}, {} : {}", isle.id(), spot.x(), spot.z(), refusal);
            bare.add(isle.id());
            setDirty();
            return;
        }
        raise(level, template, site, isle.id(), OPEN, true);
    }

    /** Dégage la place de ses arbres et de ses herbes. Faux, et rien n'a bougé, si quelqu'un y a bâti. */
    private static boolean clear(ServerLevel level, BoundingBox room) {
        Iterable<BlockPos> all = BlockPos.betweenClosed(room.minX(), room.minY(), room.minZ(), room.maxX(), room.maxY(), room.maxZ());
        for (BlockPos pos : all) {
            if (!Town.natural(level.getBlockState(pos))) {
                return false;
            }
        }
        IsleJournal.unrecorded(() -> {
            for (BlockPos pos : all) {
                BlockState state = level.getBlockState(pos);
                if (Town.plant(state)) {
                    Town.fell(level, pos.immutable(), at -> false);
                    if (Town.plant(level.getBlockState(pos))) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
            return 0;
        });
        return true;
    }

    /** L'île a changé de main : la toile de son phare aussi. */
    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || level.getGameTime() % WATCH != 50) {
            return;
        }
        Lighthouses all = of(level.getServer());
        for (Map.Entry<String, Lamp> one : List.copyOf(all.lamps.entrySet())) {
            Lamp lamp = one.getValue();
            String due = lamp.open ? OPEN : Isles.dye(Isles.holder(level.getServer(), one.getKey()));
            if (lamp.tower.dimension() == level.dimension() && !due.equals(lamp.tower.colour())
                    && level.isPositionEntityTicking(lamp.tower.heart())) {
                all.lamps.put(one.getKey(), new Lamp(lamp.tower.dyed(level, due), lamp.open, lamp.since));
                all.setDirty();
            }
        }
    }

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent event) {
        ArchipelWorld.of(event.getServer()).ifPresent(world -> Waterline.LOGGER.info("phares publics prévus : {}",
            world.isles().stream().filter(isle -> LightSite.chosen(world, isle, LightSettings.EVERY.get()))
                .map(fr.gabinsimond.waterline.core.world.Isle::id).toList()));
    }

    /** En solo la JVM survit au monde. */
    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        SPOTS.clear();
    }

    // ------------------------------------------------------------------ garder

    @Override
    public CompoundTag save(CompoundTag tag) {
        CompoundTag built = new CompoundTag();
        lamps.forEach((isle, lamp) -> {
            CompoundTag one = lamp.tower.save();
            one.putBoolean("open", lamp.open);
            one.putLong("since", lamp.since);
            built.put(isle, one);
        });
        ListTag none = new ListTag();
        bare.forEach(isle -> none.add(StringTag.valueOf(isle)));
        tag.put("lamps", built);
        tag.put("bare", none);
        return tag;
    }

    private static Lighthouses load(CompoundTag tag) {
        Lighthouses all = new Lighthouses();
        CompoundTag built = tag.getCompound("lamps");
        for (String isle : built.getAllKeys()) {
            CompoundTag one = built.getCompound(isle);
            all.lamps.put(isle, new Lamp(Edifice.load(one), one.getBoolean("open"), one.getLong("since")));
        }
        tag.getList("bare", Tag.TAG_STRING).forEach(isle -> all.bare.add(isle.getAsString()));
        return all;
    }
}
