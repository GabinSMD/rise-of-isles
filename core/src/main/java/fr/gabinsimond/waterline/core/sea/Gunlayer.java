package fr.gabinsimond.waterline.core.sea;

import fr.gabinsimond.waterline.core.gunnery.Aim;
import fr.gabinsimond.waterline.core.gunnery.Ballistics;
import fr.gabinsimond.waterline.core.gunnery.Vec3;
import java.util.Optional;

/** Un canonnier sans joueur : il pointe avec la même balistique que tout le monde, et les mêmes limites de l'affût. */
public final class Gunlayer {

    private static final int ROUNDS = 5;
    private static final double STEP = Ballistics.TICK_SECONDS / 5;
    private static final double LONGEST = 4.0;

    private Gunlayer() {}

    /**
     * La direction de tir qui touche, dans le repère du monde, ou vide si la pièce ne porte pas là.
     *
     * @param axis   l'axe de la pièce
     * @param up     le haut du navire
     * @param speed  vitesse de sortie, en m/s
     * @param drift  vitesse de la cible moins celle de la pièce
     */
    public static Optional<Vec3> lay(Vec3 muzzle, Vec3 axis, Vec3 up, double speed, Vec3 target, Vec3 drift) {
        Vec3 aimed = target;
        Vec3 shot = target.minus(muzzle).normalized();
        for (int round = 0; round < ROUNDS; round++) {
            shot = aimed.minus(muzzle).normalized();
            Vec3 way = target.minus(muzzle);
            double far = Math.hypot(way.x(), way.z());
            Ballistics.State ball = new Ballistics.State(muzzle, shot.scale(speed));
            double time = 0;
            while (Math.hypot(ball.position().x() - muzzle.x(), ball.position().z() - muzzle.z()) < far) {
                ball = Ballistics.step(ball, STEP, Ballistics.AIR_DRAG);
                time += STEP;
                if (time > LONGEST) {
                    return Optional.empty();
                }
            }
            // Ce que le boulet a manqué, on le corrige à la visée.
            aimed = aimed.plus(target.plus(drift.scale(time)).minus(ball.position()));
        }
        return within(shot, axis, up) ? Optional.of(shot) : Optional.empty();
    }

    private static boolean within(Vec3 shot, Vec3 axis, Vec3 up) {
        double elevation = Math.asin(Math.max(-1, Math.min(1, shot.dot(up))));
        double ahead = shot.dot(axis);
        double aside = shot.dot(axis.cross(up));
        return elevation >= Aim.MIN_ELEVATION && elevation <= Aim.MAX_ELEVATION
            && ahead > 0 && Math.abs(Math.atan2(aside, ahead)) <= Aim.MAX_AZIMUTH;
    }
}
