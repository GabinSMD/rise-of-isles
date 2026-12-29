package fr.gabinsimond.waterline.mc.sea;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;

/** Un morceau de monstre qu'on peut toucher. Il suit la forme qu'on voit, et rend les coups au corps entier. */
public final class BeastPart extends PartEntity<Beast> {

    private final EntityDimensions size;

    BeastPart(Beast parent, float width, float height) {
        super(parent);
        size = EntityDimensions.fixed(width, height);
        refreshDimensions();
    }

    /** L'amène là, centré sur ce point. */
    void follow(Vec3 middle) {
        xo = xOld = getX();
        yo = yOld = getY();
        zo = zOld = getZ();
        setPos(middle.x, middle.y - size.height / 2, middle.z);
    }

    @Override
    public boolean isPickable() {
        return getParent().exposed();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return !isInvulnerableTo(source) && getParent().hurt(source, amount);
    }

    @Override
    public boolean is(Entity entity) {
        return this == entity || getParent() == entity;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return size;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void defineSynchedData() {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
