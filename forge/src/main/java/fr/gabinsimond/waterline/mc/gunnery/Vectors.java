package fr.gabinsimond.waterline.mc.gunnery;

import fr.gabinsimond.waterline.core.gunnery.Vec3;
import org.joml.Matrix4dc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/** Passage entre les vecteurs du cœur, ceux de JOML et ceux de Minecraft. */
public final class Vectors {

    private Vectors() {}

    public static Vec3 core(Vector3dc v) {
        return new Vec3(v.x(), v.y(), v.z());
    }

    public static Vec3 core(net.minecraft.world.phys.Vec3 v) {
        return new Vec3(v.x, v.y, v.z);
    }

    public static net.minecraft.world.phys.Vec3 game(Vec3 v) {
        return new net.minecraft.world.phys.Vec3(v.x(), v.y(), v.z());
    }

    public static Vec3 point(Matrix4dc matrix, Vec3 v) {
        return core(matrix.transformPosition(new Vector3d(v.x(), v.y(), v.z())));
    }

    public static Vec3 direction(Matrix4dc matrix, Vec3 v) {
        return core(matrix.transformDirection(new Vector3d(v.x(), v.y(), v.z())));
    }
}
