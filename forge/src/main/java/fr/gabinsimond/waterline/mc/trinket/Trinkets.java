package fr.gabinsimond.waterline.mc.trinket;

import fr.gabinsimond.waterline.core.trinket.Place;
import fr.gabinsimond.waterline.core.trinket.Trinket;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.net.TrinketView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import java.lang.ref.WeakReference;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Ce que chacun porte d'accessoires. Rangé avec le joueur et non avec le monde : un arrêt brutal ne peut ni perdre ni
 * doubler un objet qui passe du sac à la parure, les deux s'écrivent ensemble.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Trinkets {

    private static final String TAG = "waterline_parure";

    /** Une seule boîte par joueur, celle de l'écran ouvert comprise : vidée à sa mort, elle l'est partout. */
    private static final Map<ServerPlayer, Box> BOXES = new WeakHashMap<>();

    private Trinkets() {}

    static final class Box extends SimpleContainer {

        private final WeakReference<ServerPlayer> owner;
        private boolean reading = true;

        private Box(ServerPlayer owner) {
            super(Place.values().length);
            this.owner = new WeakReference<>(owner);
            ListTag saved = owner.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getList(TAG, Tag.TAG_COMPOUND);
            for (int i = 0; i < saved.size(); i++) {
                CompoundTag one = saved.getCompound(i);
                if (one.getByte("Place") < getContainerSize()) {
                    setItem(one.getByte("Place"), ItemStack.of(one));
                }
            }
            reading = false;
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public void setChanged() {
            super.setChanged();
            ServerPlayer player = owner.get();
            if (reading || player == null) {
                return;
            }
            ListTag saved = new ListTag();
            for (int i = 0; i < getContainerSize(); i++) {
                if (!getItem(i).isEmpty()) {
                    CompoundTag one = getItem(i).save(new CompoundTag());
                    one.putByte("Place", (byte) i);
                    saved.add(one);
                }
            }
            CompoundTag data = player.getPersistentData();
            CompoundTag kept = data.getCompound(Player.PERSISTED_NBT_TAG);
            kept.put(TAG, saved);
            data.put(Player.PERSISTED_NBT_TAG, kept);
            WaterlineNetwork.showAround(player, view(player));
        }
    }

    static Box box(ServerPlayer player) {
        return BOXES.computeIfAbsent(player, Box::new);
    }

    private static TrinketView view(ServerPlayer player) {
        Set<Trinket> worn = EnumSet.noneOf(Trinket.class);
        Box box = box(player);
        for (int i = 0; i < box.getContainerSize(); i++) {
            if (box.getItem(i).getItem() instanceof TrinketItem one) {
                worn.add(one.trinket());
            }
        }
        return new TrinketView(player.getUUID(), worn);
    }

    public static void open(ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, bag, who) -> new TrinketMenu(id, bag, box(player)),
            Component.literal("Parure")));
    }

    /** Met l'accessoire tenu, et rend celui qu'il remplace. */
    static ItemStack swap(ServerPlayer player, Place place, ItemStack held) {
        Box box = box(player);
        ItemStack before = box.getItem(place.ordinal());
        box.setItem(place.ordinal(), held.copy());
        player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.PLAYERS, 1, 1);
        return before;
    }

    // ------------------------------------------------------------------ mourir, arriver, se croiser

    /** Un accessoire est un objet comme un autre : il tombe avec le sac, et reste avec lui si le monde le garde. */
    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
            return;
        }
        for (ItemStack stack : box(player).removeAllItems()) {
            ItemEntity dropped = new ItemEntity(player.level(), player.getX(), player.getEyeY() - 0.3, player.getZ(), stack);
            dropped.setPickUpDelay(40);
            event.getDrops().add(dropped);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        greet(event.getEntity());
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        greet(event.getEntity());
    }

    private static void greet(Player player) {
        if (player instanceof ServerPlayer one) {
            WaterlineNetwork.showAround(one, view(one));
        }
    }

    @SubscribeEvent
    public static void onTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer seen && event.getEntity() instanceof ServerPlayer viewer) {
            WaterlineNetwork.show(viewer, view(seen));
        }
    }
}
