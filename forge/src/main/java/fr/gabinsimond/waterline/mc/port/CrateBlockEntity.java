package fr.gabinsimond.waterline.mc.port;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Retient à quel contrat appartient une caisse posée, ou quelle marchandise elle contient. */
public class CrateBlockEntity extends BlockEntity {

    private int contract;
    private String mark = "";
    private String cargo = "";

    public CrateBlockEntity(BlockPos pos, BlockState state) {
        super(PortRegistry.CRATE_ENTITY.get(), pos, state);
    }

    /** Zéro : aucun contrat. */
    public int contract() {
        return contract;
    }

    /** Vide : rien à revendre. */
    public String cargo() {
        return cargo;
    }

    /** La caisse telle qu'on la ramasse, étiquette comprise. */
    public static ItemStack packed(BlockEntity crate) {
        ItemStack stack = new ItemStack(PortRegistry.CRATE_ITEM.get());
        BlockItem.setBlockEntityData(stack, PortRegistry.CRATE_ENTITY.get(), crate.saveWithoutMetadata());
        return stack;
    }

    void assign(int contract, String mark) {
        this.contract = contract;
        this.mark = mark;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (contract != 0) {
            tag.putInt(Goods.CONTRACT, contract);
        }
        if (!cargo.isEmpty()) {
            tag.putString(Goods.CARGO, cargo);
        }
        if (!mark.isEmpty()) {
            tag.putString(Goods.MARK, mark);
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        contract = tag.getInt(Goods.CONTRACT);
        cargo = tag.getString(Goods.CARGO);
        mark = tag.getString(Goods.MARK);
    }
}
