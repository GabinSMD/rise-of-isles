package fr.gabinsimond.waterline.mc.stow;

import fr.gabinsimond.waterline.core.stow.Lock;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.net.LockView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Le coffre d'équipage : autant de place qu'un grand coffre, dans un seul bloc.
 *
 * <p>C'est un vrai contenant, les marins engagés y trouvent leurs boulets et leurs planches. Mais aucun entonnoir n'y
 * accède : il contournerait la serrure.
 */
final class CrewChest extends StowEntity implements WorldlyContainer {

    static final int ROWS = 6;

    private static final int[] SEALED = {};

    private final NonNullList<ItemStack> items = NonNullList.withSize(ROWS * 9, ItemStack.EMPTY);
    private final Lock lock = new Lock();

    CrewChest(BlockPos pos, BlockState state) {
        super(StowRegistry.CREW_CHEST_ENTITY.get(), pos, state);
    }

    // ------------------------------------------------------------------ ouvrir

    boolean gaping() {
        return lock.gaping(level.getGameTime());
    }

    @Override
    boolean gapes() {
        return gaping();
    }

    @Override
    void use(ServerPlayer player) {
        Stowage.Verdict verdict = gaping() ? Stowage.Verdict.yes("") : Stowage.opening(player, worldPosition);
        if (verdict.allowed()) {
            StowMenu.openChest(player, this);
            return;
        }
        if (verdict.stranger()) {
            if (lock.attack(player.getUUID(), level.getGameTime())) {
                WaterlineNetwork.show(player, new LockView(LockView.Stage.FORCING, 0, StowSettings.FORCING.get() * 20));
                Waterline.LOGGER.info("coffres : {} force un coffre d'équipage en {}", player.getScoreboardName(),
                    worldPosition.toShortString());
                Stowage.alarm((ServerLevel) level, worldPosition, "On force un coffre à bord de votre navire !");
            }
            return;
        }
        player.displayClientMessage(Component.literal(verdict.words()), true);
    }

    @Override
    void tick() {
        super.tick();
        if (lock.thief() == null || !(level instanceof ServerLevel server)) {
            return;
        }
        ServerPlayer thief = server.getServer().getPlayerList().getPlayer(lock.thief());
        if (thief == null || !thief.isAlive() || thief.level() != level || !reaches(thief)) {
            lock.release();
            if (thief != null) {
                WaterlineNetwork.show(thief, new LockView(LockView.Stage.DROPPED, 0, 0));
            }
            return;
        }
        long now = level.getGameTime();
        int needed = StowSettings.FORCING.get() * 20;
        double progress = lock.progress(now, needed);
        if (progress >= 1) {
            int gaping = StowSettings.GAPING.get() * 20;
            lock.burst(now, gaping);
            server.playSound(null, worldPosition, SoundEvents.ITEM_BREAK, SoundSource.BLOCKS, 1, 0.7f);
            WaterlineNetwork.show(thief, new LockView(LockView.Stage.BURST, 1, gaping));
        } else if (now % 10 == 0) {
            WaterlineNetwork.show(thief, new LockView(LockView.Stage.FORCING, (float) progress, needed));
            server.playSound(null, worldPosition, SoundEvents.CHAIN_HIT, SoundSource.BLOCKS, 1, 0.8f);
        }
    }

    // ------------------------------------------------------------------ contenu

    @Override
    public int getContainerSize() {
        return items.size();
    }

    @Override
    public boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getItem(int slot) {
        return items.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int count) {
        ItemStack taken = ContainerHelper.removeItem(items, slot, count);
        if (!taken.isEmpty()) {
            setChanged();
        }
        return taken;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(items, slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return reaches(player);
    }

    @Override
    public void clearContent() {
        items.clear();
    }

    @Override
    public int[] getSlotsForFace(Direction side) {
        return SEALED;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
        return false;
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return false;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ContainerHelper.saveAllItems(tag, items);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        items.clear();
        ContainerHelper.loadAllItems(tag, items);
    }
}
