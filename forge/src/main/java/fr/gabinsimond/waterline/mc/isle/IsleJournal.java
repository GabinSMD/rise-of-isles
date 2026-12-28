package fr.gabinsimond.waterline.mc.isle;

import fr.gabinsimond.waterline.core.conquest.Isle;
import fr.gabinsimond.waterline.mc.Waterline;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Ce qu'était chaque bloc d'une île avant de changer, quelle qu'en soit la cause : pioche, boulet,
 * feu, explosion, piston.
 *
 * <p>Pour remettre une île comme elle était à une heure donnée, il suffit de la <strong>première</strong>
 * note de chaque bloc après cette heure. On n'écrit donc qu'une note par bloc et par tranche de cinq
 * minutes : une horloge de redstone ne remplit pas le disque. {@link #mark} ouvre une tranche neuve,
 * pour qu'un assaut se défasse à l'instant près.
 *
 * <p>Un dossier par île, un fichier par jour ou par démarrage : un arrêt brutal n'abîme que la fin d'un
 * fichier où plus rien ne s'écrira.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class IsleJournal {

    static final long SLICE = Duration.ofMinutes(5).toMillis();
    private static final long DAY = Duration.ofDays(1).toMillis();

    /** Ce qui sépare « avant » de « après », en millisecondes, bornes comprises. */
    record Window(long start, long end) {

        /** Part du début de la tranche, sinon un bloc déjà noté juste avant manquerait. */
        static Window since(long start, long end) {
            return new Window(Math.floorDiv(start, SLICE) * SLICE, end);
        }
    }

    /** @param data le contenu du bloc (coffre, panneau…), vide s'il n'en a pas */
    record Note(BlockPos pos, BlockState state, CompoundTag data) {}

    private static final class Page {
        private final DataOutputStream out;
        private final long opened;
        private boolean unsaved;

        private Page(DataOutputStream out, long opened) {
            this.out = out;
            this.opened = opened;
        }
    }

    private static IsleJournal current;
    private static boolean silent;

    private final MinecraftServer server;
    private final IsleLedger ledger;
    private final Path folder;
    private final Map<String, Page> pages = new HashMap<>();
    private final Map<String, Set<Long>> noted = new HashMap<>();
    private long slice;

    private IsleJournal(MinecraftServer server) {
        this.server = server;
        ledger = IsleLedger.of(server);
        folder = server.getWorldPath(LevelResource.ROOT).resolve("waterline").resolve("journal");
    }

    // ------------------------------------------------------------------ noter

    /** Appelé par le mixin avant tout changement de bloc, donc très souvent. */
    public static void beforeChange(ServerLevel level, BlockPos pos, BlockState next) {
        IsleJournal journal = current;
        if (journal == null || silent || level.getServer() != journal.server
                || !journal.server.isSameThread()) {
            return;
        }
        Isle isle = journal.ledger.isleAt(level, pos);
        if (isle != null) {
            BlockState state = level.getBlockState(pos);
            // Les feuilles recomptent sans cesse leur distance au tronc : neuf notes sur dix d'une forêt.
            boolean rustling = state.getBlock() instanceof LeavesBlock && next.is(state.getBlock());
            if (state != next && !rustling) {
                journal.note(isle.id(), level, pos, state);
            }
        }
    }

    /** Note un bloc qui va changer de contenu sans changer lui-même : un coffre qu'on ouvre. */
    static void beforeOpening(ServerLevel level, BlockPos pos) {
        Isle isle = current == null ? null : current.ledger.isleAt(level, pos);
        if (isle != null) {
            current.note(isle.id(), level, pos, level.getBlockState(pos));
        }
    }

    /** Fait un geste qui n'est pas un dégât, comme lancer un navire. */
    public static <T> T unrecorded(Supplier<T> act) {
        boolean before = silent;
        silent = true;
        try {
            return act.get();
        } finally {
            silent = before;
        }
    }

    /** À partir d'ici, chaque bloc sera noté de nouveau. */
    static void mark() {
        if (current != null) {
            current.noted.clear();
        }
    }

    private void note(String isle, ServerLevel level, BlockPos pos, BlockState state) {
        long now = System.currentTimeMillis();
        if (now / SLICE != slice) {
            slice = now / SLICE;
            noted.clear();
        }
        if (!noted.computeIfAbsent(isle, id -> new HashSet<>()).add(pos.asLong())) {
            return;
        }
        CompoundTag tag = new CompoundTag();
        tag.put("state", NbtUtils.writeBlockState(state));
        tag.put("data", contents(level, pos));
        try {
            DataOutputStream out = page(isle, now);
            out.writeLong(now);
            out.writeLong(pos.asLong());
            NbtIo.write(tag, out);
        } catch (IOException e) {
            Waterline.LOGGER.error("journal de {} : bloc {} non noté", isle, pos, e);
        }
    }

    static CompoundTag contents(ServerLevel level, BlockPos pos) {
        BlockEntity holder = level.getBlockEntity(pos);
        return holder == null ? new CompoundTag() : holder.saveWithoutMetadata();
    }

    private DataOutputStream page(String isle, long now) throws IOException {
        Page page = pages.get(isle);
        if (page != null && now - page.opened > DAY) {
            page.out.close();
            pages.remove(isle);
            page = null;
        }
        if (page == null) {
            Path at = Files.createDirectories(folder.resolve(isle)).resolve(now + ".notes");
            page = new Page(new DataOutputStream(new BufferedOutputStream(
                new GZIPOutputStream(Files.newOutputStream(at), 8192, true))), now);
            pages.put(isle, page);
        }
        page.unsaved = true;
        return page.out;
    }

    // ------------------------------------------------------------------ relire

    /** Ce qu'étaient, au début de la fenêtre, les blocs changés pendant elle. */
    static Collection<Note> before(ServerLevel level, String isle, Window window) throws IOException {
        Map<Long, Note> first = new LinkedHashMap<>();
        if (current == null) {
            return List.of();
        }
        current.flush();
        for (Path page : current.pagesOf(isle)) {
            if (Files.getLastModifiedTime(page).toMillis() + 1000 < window.start()) {
                continue;
            }
            try (DataInputStream in = new DataInputStream(
                    new BufferedInputStream(new GZIPInputStream(Files.newInputStream(page))))) {
                while (true) {
                    long time = in.readLong();
                    long pos = in.readLong();
                    CompoundTag tag = NbtIo.read(in);
                    if (time >= window.start() && time <= window.end() && !first.containsKey(pos)) {
                        first.put(pos, new Note(BlockPos.of(pos), NbtUtils.readBlockState(
                            level.holderLookup(Registries.BLOCK),
                            tag.getCompound("state")), tag.getCompound("data")));
                    }
                }
            } catch (EOFException end) {
                // Fin du fichier, au milieu d'une note si le serveur s'est arrêté net.
            }
        }
        return first.values();
    }

    /** Du plus ancien au plus récent : leur nom est leur heure d'ouverture. */
    private List<Path> pagesOf(String isle) throws IOException {
        Path at = folder.resolve(isle);
        if (Files.notExists(at)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(at)) {
            return files.filter(f -> f.toString().endsWith(".notes")).sorted().toList();
        }
    }

    // ------------------------------------------------------------------ tenir les fichiers

    private void flush() {
        pages.forEach((isle, page) -> {
            if (!page.unsaved) {
                return;
            }
            try {
                page.out.flush();
                page.unsaved = false;
            } catch (IOException e) {
                Waterline.LOGGER.error("journal de {} : écriture impossible", isle, e);
            }
        });
    }

    private void prune() {
        long oldest = System.currentTimeMillis() - ConquestSettings.JOURNAL.get() * DAY;
        if (Files.notExists(folder)) {
            return;
        }
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path page : files.filter(f -> f.toString().endsWith(".notes")).toList()) {
                if (Files.getLastModifiedTime(page).toMillis() < oldest) {
                    Files.delete(page);
                }
            }
        } catch (IOException e) {
            Waterline.LOGGER.warn("journal des îles : vieux fichiers non effacés", e);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onStarted(ServerStartedEvent event) {
        current = new IsleJournal(event.getServer());
        current.prune();
    }

    /** Chaque seconde : le journal est toujours en avance sur la sauvegarde du monde, jamais en retard. */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && current != null
                && event.getServer().getTickCount() % 20 == 0) {
            current.flush();
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        if (current == null) {
            return;
        }
        for (Page page : current.pages.values()) {
            try {
                page.out.close();
            } catch (IOException e) {
                Waterline.LOGGER.error("journal des îles : fermeture impossible", e);
            }
        }
        current = null;
    }
}
