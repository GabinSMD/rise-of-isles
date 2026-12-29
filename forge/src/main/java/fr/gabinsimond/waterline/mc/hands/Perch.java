package fr.gabinsimond.waterline.mc.hands;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * La place d'un marin sur le pont, dans le chantier du navire. C'est elle qui se déplace, et lui avec : ni le roulis ni
 * l'erre ne le font tomber, et il marche droit sur un pont qui penche.
 */
public final class Perch extends Entity {

    private double toX;
    private double toY;
    private double toZ;
    private int steps;

    public Perch(EntityType<? extends Perch> type, Level level) {
        super(type, level);
        noPhysics = true;
        blocksBuilding = false;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) {
            if (getPassengers().isEmpty()) {
                discard();
            }
        } else if (steps > 0) {
            setPos(getX() + (toX - getX()) / steps, getY() + (toY - getY()) / steps, getZ() + (toZ - getZ()) / steps);
            steps--;
        }
    }

    /** Deux ticks pour rejoindre ce que dit le serveur : sans cela, il avancerait par saccades. */
    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int increments, boolean teleport) {
        if (distanceToSqr(x, y, z) > 16) {
            setPos(x, y, z);
            steps = 0;
            return;
        }
        toX = x;
        toY = y;
        toZ = z;
        steps = 2;
    }

    /** Le pas de ce tick, à plat. */
    double stride() {
        return Math.hypot(getX() - xo, getZ() - zo);
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    @Override
    public double getPassengersRidingOffset() {
        return 0;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    protected void defineSynchedData() {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
