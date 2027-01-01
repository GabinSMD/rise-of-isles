package fr.gabinsimond.waterline.mc.season;

import fr.gabinsimond.waterline.core.season.Career.Worn;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Le grand pavillon hissé : lequel c'est, et à qui il fut. */
public final class GreatFlag extends BlockEntity {

    private static final String NAME = "name";
    private static final String PIRATE = "pirate";
    private static final String MARINE = "marine";
    private static final String CLOTH = "etoffe";

    /** Le début du nom des étoffes unies, avant leur couleur. */
    public static final String PLAIN = "uni_";

    private Worn piece = SeasonFlags.read((CompoundTag) null);
    private Component name;
    /** Hissé par un navire sans joueur : personne ne l'a gagné, il ne se vole donc pas. */
    private boolean pirate;
    private boolean marine;
    /** Sur un bâtiment, le nom de son étoffe. Vide pour tous les autres. */
    private String cloth = "";

    /** Où l'étoffe pointait à l'image d'avant, pour qu'elle tourne sans à-coup. Au dessin seulement. */
    public float heading = Float.NaN;
    public long drawn;

    public GreatFlag(BlockPos pos, BlockState state) {
        super(SeasonRegistry.FLAG_ENTITY.get(), pos, state);
    }

    public Worn piece() {
        return piece;
    }

    public boolean pirate() {
        return pirate;
    }

    public boolean marine() {
        return marine;
    }

    public String cloth() {
        return cloth;
    }

    /** Vrai pour un pavillon que personne n'a gagné : il ne se ramasse pas. */
    boolean common() {
        return pirate || marine || !cloth.isEmpty();
    }

    /** Donne au pavillon d'un bâtiment la couleur d'un équipage. */
    public void dye(String colour) {
        cloth = PLAIN + colour;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    void name(Component name) {
        this.name = name;
        setChanged();
    }

    ItemStack item() {
        ItemStack stack = new ItemStack(SeasonRegistry.FLAG_ITEM.get());
        CompoundTag tag = new CompoundTag();
        tag.putInt(SeasonFlags.SEASON, piece.season());
        tag.putString(SeasonFlags.PIECE, piece.reward().id());
        BlockItem.setBlockEntityData(stack, SeasonRegistry.FLAG_ENTITY.get(), tag);
        if (name != null) {
            stack.setHoverName(name);
        }
        return stack;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        tag.putInt(SeasonFlags.SEASON, piece.season());
        tag.putString(SeasonFlags.PIECE, piece.reward().id());
        if (pirate) {
            tag.putBoolean(PIRATE, true);
        }
        if (marine) {
            tag.putBoolean(MARINE, true);
        }
        if (!cloth.isEmpty()) {
            tag.putString(CLOTH, cloth);
        }
        if (name != null) {
            tag.putString(NAME, Component.Serializer.toJson(name));
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        piece = SeasonFlags.read(tag);
        pirate = tag.getBoolean(PIRATE);
        marine = tag.getBoolean(MARINE);
        cloth = tag.getString(CLOTH);
        if (tag.contains(NAME)) {
            name = Component.Serializer.fromJson(tag.getString(NAME));
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** L'étoffe déborde de six blocs de tous côtés, selon le vent. */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(6, 0, 6).expandTowards(0, 7, 0);
    }
}
