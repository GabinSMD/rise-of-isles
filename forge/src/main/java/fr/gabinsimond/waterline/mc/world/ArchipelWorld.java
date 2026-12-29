package fr.gabinsimond.waterline.mc.world;

import com.mojang.serialization.Codec;
import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.ChartPrinter;
import fr.gabinsimond.waterline.core.world.Isle;
import fr.gabinsimond.waterline.core.world.PortSite;
import fr.gabinsimond.waterline.core.world.TownPlan;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.isle.IsleLedger;
import fr.gabinsimond.waterline.mc.isle.Isles;
import fr.gabinsimond.waterline.mc.port.PortLedger;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import fr.gabinsimond.waterline.mc.town.StartIsle;
import fr.gabinsimond.waterline.mc.town.Town;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;

/** Ce que le reste du mod peut demander au monde Rise of Isles, et ce qu'on y pose au départ. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class ArchipelWorld {

    private static final DeferredRegister<Codec<? extends ChunkGenerator>> GENERATORS =
        DeferredRegister.create(Registries.CHUNK_GENERATOR, Waterline.MOD_ID);
    private static final DeferredRegister<Codec<? extends BiomeSource>> BIOMES =
        DeferredRegister.create(Registries.BIOME_SOURCE, Waterline.MOD_ID);

    static {
        GENERATORS.register("archipel", () -> ArchipelGenerator.CODEC);
        BIOMES.register("archipel", () -> ArchipelBiomes.CODEC);
    }

    private ArchipelWorld() {}

    public static void register(IEventBus bus) {
        GENERATORS.register(bus);
        BIOMES.register(bus);
    }

    /** L'archipel de ce serveur, ou vide si son monde est d'un autre type. */
    public static Optional<Archipelago> of(MinecraftServer server) {
        ServerLevel level = server.overworld();
        return level != null && level.getChunkSource().getGenerator() instanceof ArchipelGenerator sea
            ? Optional.of(sea.world()) : Optional.empty();
    }

    /**
     * Les îles que montre la carte ; aucune dans un monde d'un autre type. Celles qu'on peut prendre
     * sont dans {@link IsleLedger}, qui les apprend une à une.
     */
    public static List<Isle> isles(MinecraftServer server) {
        return of(server).map(Archipelago::isles).orElse(List.of());
    }

    /** L'île dont ce point occupe les terres ou les eaux. */
    public static Optional<Isle> isleAt(ServerLevel level, double x, double z) {
        return level.dimension() == Level.OVERWORLD
            ? of(level.getServer()).flatMap(world -> world.watersAt(x, z)) : Optional.empty();
    }

    /** Vrai si ce bloc est la roche d'une de nos îles, et pas l'ouvrage d'un joueur. */
    public static boolean bedded(ServerLevel level, BlockPos pos, BlockState state) {
        return of(level.getServer()).filter(world ->
            state.is(ArchipelGenerator.born(world, pos.getX(), pos.getY(), pos.getZ()).getBlock())).isPresent();
    }

    // ------------------------------------------------------------------ à la création du monde

    /** On arrive sur le ponton de Port-Braise, bâti juste après. */
    @SubscribeEvent
    public static void onCreateSpawn(LevelEvent.CreateSpawnPosition event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) {
            return;
        }
        of(level.getServer()).ifPresent(world -> {
            PortSite port = world.isle(Harbour.BRAISE).port();
            TownPlan.Cell landing = TownPlan.landing(port);
            event.getSettings().setSpawn(new BlockPos(landing.x(), PortSite.Y, landing.z()), Town.inland(port));
            event.setCanceled(true);
        });
    }

    /** Fonde les deux premiers ports s'ils manquent, et range la carte avec la sauvegarde. */
    @SubscribeEvent
    public static void onStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        of(server).ifPresent(world -> {
            boolean virgin = true;
            for (Harbour harbour : Harbour.values()) {
                Isle isle = world.isle(harbour);
                boolean fresh = found(server, harbour, isle.port());
                virgin &= fresh;
                raise(server, isle);
                if (fresh) {
                    Waterline.LOGGER.info("port : {}", Town.build(server, harbour, true).message());
                } else if (PortLedger.of(server).works(harbour).isEmpty()) {
                    // Des joueurs ont pu bâtir là : c'est à un opérateur de décider.
                    Waterline.LOGGER.info("port : {} n'est pas bâti. Pour le bâtir : /naval port batir",
                        harbour.title());
                }
            }
            if (virgin && StartIsle.known(server)) {
                Waterline.LOGGER.info("départ : {}", StartIsle.build(server, true).message());
            }
            StartIsle.recall(server);
            Path folder = folder(server);
            if (Files.notExists(folder.resolve("iles.json"))) {
                Util.ioPool().execute(() -> print(world, folder));
            }
        });
    }

    /** @return vrai si le port vient de naître */
    private static boolean found(MinecraftServer server, Harbour harbour, PortSite site) {
        if (PortLedger.of(server).where(harbour).isPresent()) {
            return false;
        }
        ServerLevel level = server.overworld();
        BlockPos board = new BlockPos(site.x(), PortSite.Y, site.z());
        Direction sea = Direction.fromDelta(site.seaX(), 0, site.seaZ());
        clear(level, board);
        Outcome founded = Ports.found(level, harbour, board, sea);
        Waterline.LOGGER.info("archipel : {}", founded.message());
        return founded.done();
    }

    /** Une île se découvre en approchant : son mât se dresse, et la conquête apprend qu'elle existe. */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 40 != 0) {
            return;
        }
        ServerLevel level = player.serverLevel();
        isleAt(level, player.getX(), player.getZ())
            // On n'attend pas qu'un terrain lointain se génère : le mât viendra quand il sera en vue.
            .filter(isle -> level.isLoaded(mast(isle)) && raise(level.getServer(), isle))
            .ifPresent(isle -> player.sendSystemMessage(Component.literal(
                "Terre ! Vous découvrez " + isle.title() + ".").withStyle(ChatFormatting.GOLD)));
    }

    private static BlockPos mast(Isle isle) {
        return new BlockPos(isle.port().flagX(), PortSite.Y, isle.port().flagZ());
    }

    /**
     * Dresse le mât d'une île. Sur celles des deux ports aussi : l'île se prend, son port reste à tous.
     *
     * @return faux si le mât y était déjà
     */
    private static boolean raise(MinecraftServer server, Isle isle) {
        if (IsleLedger.of(server).mastOf(isle.id()).isPresent()) {
            return false;
        }
        ServerLevel level = server.overworld();
        clear(level, mast(isle));
        Outcome raised = Isles.found(level, new fr.gabinsimond.waterline.core.conquest.Isle(isle.id(),
            isle.title(), isle.x(), isle.z(), isle.waters()), mast(isle));
        Waterline.LOGGER.info("archipel : {}", raised.message());
        return raised.done();
    }

    /** Une fleur ou un cactus à la place du tableau ou du mât ferait refuser l'endroit. */
    private static void clear(ServerLevel level, BlockPos middle) {
        for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-4, 0, -4), middle.offset(4, 4, 4))) {
            if (!level.getBlockState(pos).isAir()) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
        }
    }

    public static Path folder(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("carte").normalize();
    }

    private static void print(Archipelago world, Path folder) {
        try {
            ChartPrinter.print(world, folder);
            Waterline.LOGGER.info("archipel : carte écrite dans {}", folder);
        } catch (IOException | RuntimeException | LinkageError e) {
            // Sans carte, on joue quand même.
            Waterline.LOGGER.warn("archipel : carte non écrite", e);
        }
    }
}
