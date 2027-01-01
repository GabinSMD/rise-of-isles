package fr.gabinsimond.waterline.mc.stow;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/** Le coffre d'un marin. Il ne retient que son maître : ses affaires sont dans {@link LockerLedger}, à l'abri du naufrage. */
final class Locker extends StowEntity {

    private static final String OWNER = "Maitre";
    private static final String NAME = "Nom";

    private UUID owner;
    private String name = "";

    Locker(BlockPos pos, BlockState state) {
        super(StowRegistry.LOCKER_ENTITY.get(), pos, state);
    }

    void assign(Player player) {
        owner = player.getUUID();
        name = player.getScoreboardName();
        setChanged();
    }

    boolean belongs(Player player) {
        return player.getUUID().equals(owner);
    }

    @Override
    void use(ServerPlayer player) {
        if (!belongs(player)) {
            player.displayClientMessage(Component.literal(name.isEmpty() ? "Ce coffre n'a pas de maître."
                : "Le coffre de " + name + ". Lui seul a la clé."), true);
            return;
        }
        Stowage.Verdict verdict = Stowage.reaching(player, worldPosition);
        if (!verdict.allowed()) {
            player.displayClientMessage(Component.literal(verdict.words()), true);
            return;
        }
        StowMenu.openLocker(player, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (owner != null) {
            tag.putUUID(OWNER, owner);
            tag.putString(NAME, name);
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        owner = tag.hasUUID(OWNER) ? tag.getUUID(OWNER) : null;
        name = tag.getString(NAME);
    }
}
