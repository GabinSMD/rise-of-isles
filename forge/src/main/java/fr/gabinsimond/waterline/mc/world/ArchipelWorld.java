package fr.gabinsimond.waterline.mc.world;

import com.mojang.serialization.Codec;
import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.Chart;
import fr.gabinsimond.waterline.core.world.ChartPrinter;
import fr.gabinsimond.waterline.core.world.Isle;
import fr.gabinsimond.waterline.core.world.IsleName;
import fr.gabinsimond.waterline.core.world.PortSite;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.isle.IsleLedger;
import fr.gabinsimond.waterline.mc.isle.Isles;
import fr.gabinsimond.waterline.mc.port.PortLedger;
import fr.gabinsimond.waterline.mc.port.Ports;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.storage.LevelResource;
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

    /** Les douze îles, toujours dans le même ordre ; aucune dans un monde d'un autre type. */
    public static List<Isle> isles(MinecraftServer server) {
        return of(server).map(Archipelago::isles).orElse(List.of());
    }

    /** L'île dont ce point occupe les terres ou les eaux. */
    public static Optional<Isle> isleAt(ServerLevel level, double x, double z) {
        return level.dimension() == Level.OVERWORLD
            ? of(level.getServer()).flatMap(world -> world.watersAt(x, z)) : Optional.empty();
    }

    // ------------------------------------------------------------------ à la création du monde

    /** On arrive sur le quai de Port-Braise. */
    @SubscribeEvent
    public static void onCreateSpawn(LevelEvent.CreateSpawnPosition event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) {
            return;
        }
        of(level.getServer()).ifPresent(world -> {
            PortSite port = world.isle(IsleName.BRAISE).port();
            Direction sea = Direction.fromDelta(port.seaX(), 0, port.seaZ());
            event.getSettings().setSpawn(new BlockPos(port.x(), PortSite.Y, port.z())
                .relative(sea.getOpposite(), 8), sea.toYRot());
            // Minecraft éparpille les arrivants sur dix blocs : ce serait dans l'eau une fois sur deux.
            level.getGameRules().getRule(GameRules.RULE_SPAWN_RADIUS).set(3, level.getServer());
            event.setCanceled(true);
        });
    }

    /** Fonde les deux premiers ports s'ils manquent, et range la carte avec la sauvegarde. */
    @SubscribeEvent
    public static void onStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        of(server).ifPresent(world -> {
            if (found(server, Harbour.BRAISE, world.isle(IsleName.BRAISE).port())) {
                // Monde neuf : il s'arrête où finit la carte. Plus tôt, Minecraft y remettrait la
                // bordure par défaut ; plus tard, on écraserait le réglage d'un opérateur.
                WorldBorder border = server.overworld().getWorldBorder();
                border.setCenter(0, 0);
                border.setSize(Chart.SPAN);
            }
            found(server, Harbour.GALET, world.isle(IsleName.GALET).port());
            world.isles().forEach(isle -> raise(server, isle));
            Path folder = folder(server);
            if (Files.notExists(folder.resolve("iles.json"))) {
                Util.ioPool().execute(() -> print(world, folder));
            }
        });
    }

    /** @return faux si le port existait déjà */
    private static boolean found(MinecraftServer server, Harbour harbour, PortSite site) {
        if (PortLedger.of(server).where(harbour).isPresent()) {
            return false;
        }
        ServerLevel level = server.overworld();
        BlockPos board = new BlockPos(site.x(), PortSite.Y, site.z());
        Direction sea = Direction.fromDelta(site.seaX(), 0, site.seaZ());
        clear(level, board);
        Waterline.LOGGER.info("archipel : {}", Ports.found(level, harbour, board, sea).message());
        return true;
    }

    /** Dresse le mât d'une île à prendre. Les deux ports restent à tout le monde. */
    private static void raise(MinecraftServer server, Isle isle) {
        IsleName name = isle.name();
        if (name == IsleName.BRAISE || name == IsleName.GALET
                || IsleLedger.of(server).mastOf(name.id()).isPresent()) {
            return;
        }
        ServerLevel level = server.overworld();
        BlockPos mast = new BlockPos(isle.port().flagX(), PortSite.Y, isle.port().flagZ());
        clear(level, mast);
        Waterline.LOGGER.info("archipel : {}", Isles.found(level,
            new fr.gabinsimond.waterline.core.conquest.Isle(name.id(), name.title(), isle.x(), isle.z(),
                isle.waters()), mast).message());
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
