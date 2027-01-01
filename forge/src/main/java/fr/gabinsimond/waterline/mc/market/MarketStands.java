package fr.gabinsimond.waterline.mc.market;

import fr.gabinsimond.waterline.core.conquest.Isle;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.isle.Edifice;
import fr.gabinsimond.waterline.mc.isle.IsleLedger;
import fr.gabinsimond.waterline.mc.isle.Isles;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Les marchés bâtis, un par île au plus. Ils restent debout quand l'île change de main : la toile prend les couleurs du
 * nouvel équipage, et le marchand continue. Sur une île libre ou en pleine bataille, il ferme.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class MarketStands extends SavedData {

    private static final String FILE = "waterline_marches_batis";
    private static final ResourceLocation TEMPLATE = new ResourceLocation(Waterline.MOD_ID, "ile/marche");
    private static final int WATCH = 100;

    /** Du milieu du marché à la première case des clients. */
    private static final int FRONT = 2;

    private final Map<String, Edifice> stands = new HashMap<>();

    public static MarketStands of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(MarketStands::load, MarketStands::new, FILE);
    }

    public Optional<Edifice> stand(String isle) {
        return Optional.ofNullable(stands.get(isle));
    }

    /** Vrai pour un bloc d'un marché : personne ne le casse. */
    public static boolean holds(ServerLevel level, BlockPos pos) {
        return of(level.getServer()).stands.values().stream().anyMatch(stand -> stand.covers(level, pos));
    }

    /** Vrai si l'on y commerce : le marché est bâti, l'île est tenue, et l'on ne s'y bat pas. */
    public static boolean open(MinecraftServer server, String isle) {
        return of(server).stands.containsKey(isle) && Isles.holder(server, isle) != 0
            && !IsleLedger.of(server).conquest().embattled(isle);
    }

    /** Les marchés où l'on commerce en ce moment. */
    public static Map<Isle, Edifice> open(MinecraftServer server) {
        Map<Isle, Edifice> all = new HashMap<>();
        of(server).stands.forEach((id, stand) -> {
            if (open(server, id)) {
                IsleLedger.of(server).conquest().isle(id).ifPresent(isle -> all.put(isle, stand));
            }
        });
        return all;
    }

    /** L'île dont le marché est à portée de ce point. */
    static Optional<String> around(ServerLevel level, BlockPos pos, int reach) {
        return of(level.getServer()).stands.entrySet().stream()
            .filter(one -> one.getValue().dimension() == level.dimension()
                && one.getValue().box().inflatedBy(reach).isInside(pos))
            .map(Map.Entry::getKey).findFirst();
    }

    // ------------------------------------------------------------------ monter

    /**
     * @param at   le premier bloc libre au-dessus du sol, au milieu de la façade
     * @param gaze vers où regarde celui qui le pose : le comptoir lui fera face
     * @return ce qui empêche de bâtir là, ou vide si c'est fait
     */
    Optional<String> raise(ServerLevel level, Isle isle, BlockPos at, Direction gaze, int crew) {
        StructureTemplate template = level.getStructureManager().get(TEMPLATE).orElse(null);
        if (template == null) {
            Waterline.LOGGER.error("marché : structure {} absente", TEMPLATE);
            return Optional.of("Le marché n'a pas pu être monté.");
        }
        Edifice.Site site = Edifice.site(level, template, at, gaze).orElse(null);
        if (site == null) {
            return Optional.of("Le sol est trop en pente ici : il faut 13 blocs sur 7 à peu près plats, à ciel ouvert et au sec.");
        }
        BoundingBox box = site.box();
        Optional<String> refusal = Edifice.refusal(level, isle, box, "Le marché");
        if (refusal.isPresent()) {
            return refusal;
        }
        if (!reachable(level, box, gaze.getOpposite())) {
            return Optional.of("Il faut un sol plat devant le comptoir : les clients arrivent par là.");
        }
        Edifice stand = Edifice.raise(level, template, site, Isles.dye(crew), Blocks.SPRUCE_LOG.defaultBlockState());
        stands.put(isle.id(), stand);
        setDirty();
        Waterline.LOGGER.info("marché : bâti sur « {} » en {}", isle.id(), stand.heart().toShortString());
        MarketKeeper.attend(level, isle.id(), stand);
        return Optional.empty();
    }

    /** Les clients arrivent par la façade : le sol y est au niveau du comptoir, à une marche près. */
    private static boolean reachable(ServerLevel level, BoundingBox box, Direction out) {
        for (int aside = -2; aside <= 2; aside++) {
            for (int ahead = 0; ahead < 4; ahead++) {
                BlockPos step = box.getCenter().relative(out, FRONT + ahead).relative(out.getClockWise(), aside);
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, step.getX(), step.getZ());
                if (Math.abs(box.minY() - y) > 1) {
                    return false;
                }
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ démonter

    /** @return faux s'il n'y avait rien à démonter */
    boolean strike(ServerLevel level, String isle) {
        Edifice stand = stands.remove(isle);
        if (stand == null) {
            return false;
        }
        stand.raze(level);
        MarketKeeper.leave(level, stand);
        setDirty();
        return true;
    }

    // ------------------------------------------------------------------ le temps qui passe

    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || level.getGameTime() % WATCH != 0) {
            return;
        }
        MarketStands all = of(level.getServer());
        for (Map.Entry<String, Edifice> one : List.copyOf(all.stands.entrySet())) {
            Edifice stand = one.getValue();
            if (stand.dimension() == level.dimension() && level.isPositionEntityTicking(stand.heart())) {
                all.dye(level, one.getKey(), stand);
                MarketKeeper.attend(level, one.getKey(), stand);
            }
        }
    }

    /** L'île a changé de main : la toile aussi. */
    private void dye(ServerLevel level, String isle, Edifice stand) {
        String due = Isles.dye(Isles.holder(level.getServer(), isle));
        if (due.equals(stand.colour())) {
            return;
        }
        stands.put(isle, stand.dyed(level, due));
        setDirty();
    }

    // ------------------------------------------------------------------ garder

    @Override
    public CompoundTag save(CompoundTag tag) {
        stands.forEach((isle, stand) -> tag.put(isle, stand.save()));
        return tag;
    }

    private static MarketStands load(CompoundTag tag) {
        MarketStands all = new MarketStands();
        tag.getAllKeys().forEach(isle -> all.stands.put(isle, Edifice.load(tag.getCompound(isle))));
        return all;
    }
}
