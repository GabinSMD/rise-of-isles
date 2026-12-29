package fr.gabinsimond.waterline.mc.season;

import com.mojang.datafixers.util.Pair;
import fr.gabinsimond.waterline.core.season.Reward;
import fr.gabinsimond.waterline.mc.Waterline;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.event.AnvilUpdateEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;

/**
 * Les pavillons des saisons : des bannières de Minecraft, avec nos motifs. Elles flottent sur un
 * navire, se posent au mur et se peignent sur un bouclier sans rien de plus.
 *
 * <p>Aucun objet ne donne nos motifs au métier à tisser, et au-delà de six couches une bannière ne se
 * copie plus : on ne l'a qu'en la gagnant, ou en la volant.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class SeasonFlags {

    /** Une bannière de plus de six motifs ne se recopie pas à l'établi. */
    private static final int UNIQUE = 7;

    /** Le début du nom court de tous nos motifs, tel que la bannière l'écrit. */
    private static final String MARK = "wl_";

    private static final DeferredRegister<BannerPattern> PATTERNS =
        DeferredRegister.create(Registries.BANNER_PATTERN, Waterline.MOD_ID);

    /** Un dessin et ses couleurs. Au bout de la liste on recommence ; le numéro, lui, change toujours. */
    private record Theme(String emblem, DyeColor field, DyeColor ink) {}

    private static final List<Theme> THEMES = List.of(
        new Theme("crane", DyeColor.RED, DyeColor.WHITE),
        new Theme("pieuvre", DyeColor.CYAN, DyeColor.BLACK),
        new Theme("sablier", DyeColor.ORANGE, DyeColor.BLACK),
        new Theme("ancre", DyeColor.BLUE, DyeColor.WHITE),
        new Theme("barre", DyeColor.GREEN, DyeColor.WHITE),
        new Theme("nef", DyeColor.PURPLE, DyeColor.WHITE));

    /** Les numéros dessinés : douze saisons, deux ans. */
    private static final int NUMBERS = 12;

    static {
        THEMES.forEach(theme -> pattern(theme.emblem()));
        for (int i = 1; i <= NUMBERS; i++) {
            pattern("saison_" + i);
        }
        List.of("galon", "sabres", "lauriers", "couronne").forEach(SeasonFlags::pattern);
    }

    private SeasonFlags() {}

    private static void pattern(String name) {
        PATTERNS.register(name, () -> new BannerPattern(MARK + name));
    }

    public static void register(IEventBus bus) {
        PATTERNS.register(bus);
    }

    /** Combien de dessins avant de recommencer. Les perroquets suivent le même compte. */
    public static int theme(int season) {
        return Math.floorMod(season - 1, THEMES.size());
    }

    private static DyeColor field(int season, Reward reward) {
        return switch (reward) {
            case PAVILLON_LEGENDE -> DyeColor.BLACK;
            case PAVILLON_ROI -> DyeColor.YELLOW;
            default -> THEMES.get(theme(season)).field();
        };
    }

    private static ListTag layers(int season, Reward reward) {
        Theme theme = THEMES.get(theme(season));
        DyeColor field = field(season, reward);
        ListTag drawn = new ListTag();
        DyeColor ink = theme.ink();
        switch (reward) {
            case PAVILLON_GALONNE -> add(drawn, MARK + "galon", ink);
            case PAVILLON_SABRES -> {
                add(drawn, "gru", DyeColor.BLACK);
                add(drawn, MARK + "sabres", DyeColor.LIGHT_GRAY);
                add(drawn, MARK + "galon", ink = DyeColor.WHITE);
            }
            case PAVILLON_LEGENDE -> {
                add(drawn, "gru", theme.field());
                add(drawn, MARK + "lauriers", DyeColor.ORANGE);
                add(drawn, MARK + "galon", ink = DyeColor.YELLOW);
            }
            case PAVILLON_ROI -> {
                add(drawn, "gru", DyeColor.ORANGE);
                add(drawn, MARK + "lauriers", DyeColor.RED);
                add(drawn, MARK + "galon", ink = DyeColor.BLACK);
            }
            default -> { }
        }
        add(drawn, MARK + (reward == Reward.PAVILLON_ROI ? "couronne" : theme.emblem()), ink);
        if (season <= NUMBERS) {
            add(drawn, MARK + "saison_" + season, ink);
        }
        ListTag layers = new ListTag();
        for (int i = drawn.size(); i < UNIQUE; i++) {
            add(layers, "b", field); // la couleur du fond sur elle-même : seul le compte change
        }
        layers.addAll(drawn);
        return layers;
    }

    private static void add(ListTag layers, String pattern, DyeColor colour) {
        CompoundTag one = new CompoundTag();
        one.putString(BannerBlockEntity.TAG_PATTERN, pattern);
        one.putInt(BannerBlockEntity.TAG_COLOR, colour.getId());
        layers.add(one);
    }

    static ItemStack stack(int season, Reward reward, String owner) {
        ItemStack flag = new ItemStack(BannerBlock.byColor(field(season, reward)));
        CompoundTag tag = new CompoundTag();
        tag.put(BannerBlockEntity.TAG_PATTERNS, layers(season, reward));
        BlockItem.setBlockEntityData(flag, BlockEntityType.BANNER, tag);
        // Le nom suit la bannière posée puis reprise : chacun lit à qui elle fut.
        flag.setHoverName(Component.literal(reward.title() + ", saison " + season + " · " + owner)
            .withStyle(style -> style.withItalic(false).withColor(
                reward == Reward.PAVILLON_ROI || reward == Reward.PAVILLON_LEGENDE
                    ? ChatFormatting.GOLD : ChatFormatting.WHITE)));
        return flag;
    }

    /** De quoi le dessiner à l'écran sans en faire un objet. */
    public static List<Pair<Holder<BannerPattern>, DyeColor>> drawing(int season, Reward reward) {
        return BannerBlockEntity.createPatterns(field(season, reward), layers(season, reward));
    }

    /** Vrai pour une bannière de saison, même teinte ou lavée depuis. */
    public static boolean is(ItemStack stack) {
        CompoundTag tag = BlockItem.getBlockEntityData(stack);
        if (tag == null) {
            return false;
        }
        for (Tag layer : new ArrayList<>(tag.getList(BannerBlockEntity.TAG_PATTERNS, Tag.TAG_COMPOUND))) {
            if (((CompoundTag) layer).getString(BannerBlockEntity.TAG_PATTERN).startsWith(MARK)) {
                return true;
            }
        }
        return false;
    }

    /** On peut voler un pavillon, pas effacer le nom de qui l'a gagné. */
    @SubscribeEvent
    public static void onAnvil(AnvilUpdateEvent event) {
        if (event.getLeft().getItem() instanceof BannerItem && is(event.getLeft())) {
            event.setCanceled(true);
        }
    }
}
