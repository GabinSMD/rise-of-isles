package fr.gabinsimond.waterline.mc.stow;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Les affaires de chaque marin, dans la sauvegarde du monde et non dans le bloc.
 *
 * <p>Navire coulé, pris ou démonté, rien n'est à rendre ni à repêcher : on retrouve tout en posant un coffre ailleurs.
 */
final class LockerLedger extends SavedData {

    private static final String FILE = "waterline_coffres";

    private final Map<UUID, SimpleContainer> lockers = new HashMap<>();

    static LockerLedger of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(LockerLedger::load, LockerLedger::new, FILE);
    }

    SimpleContainer of(UUID sailor) {
        return lockers.computeIfAbsent(sailor, id -> {
            SimpleContainer locker = new SimpleContainer(StowMenu.LOCKER_ROWS * 9);
            locker.addListener(changed -> setDirty());
            return locker;
        });
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag all = new ListTag();
        lockers.forEach((sailor, locker) -> {
            ListTag items = new ListTag();
            for (int slot = 0; slot < locker.getContainerSize(); slot++) {
                if (!locker.getItem(slot).isEmpty()) {
                    CompoundTag one = locker.getItem(slot).save(new CompoundTag());
                    one.putByte("Slot", (byte) slot);
                    items.add(one);
                }
            }
            if (!items.isEmpty()) {
                CompoundTag one = new CompoundTag();
                one.putUUID("marin", sailor);
                one.put("affaires", items);
                all.add(one);
            }
        });
        tag.put("coffres", all);
        return tag;
    }

    static LockerLedger load(CompoundTag tag) {
        LockerLedger ledger = new LockerLedger();
        for (Tag raw : tag.getList("coffres", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            SimpleContainer locker = ledger.of(one.getUUID("marin"));
            for (Tag item : one.getList("affaires", Tag.TAG_COMPOUND)) {
                int slot = ((CompoundTag) item).getByte("Slot");
                if (slot >= 0 && slot < locker.getContainerSize()) {
                    locker.setItem(slot, ItemStack.of((CompoundTag) item));
                }
            }
        }
        ledger.setDirty(false);
        return ledger;
    }
}
