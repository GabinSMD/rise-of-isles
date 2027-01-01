package fr.gabinsimond.waterline.mc.stow;

import fr.gabinsimond.waterline.core.crew.Role;
import fr.gabinsimond.waterline.core.stow.HullClass;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.EnumValue;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

/** Les coffres de bord, dans {@code serverconfig/waterline-coffres.toml} du monde. */
public final class StowSettings {

    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder().push("coffres");

    static final EnumValue<Role> PLACING = B
        .comment("Le plus petit rôle qui pose et retire les coffres d'équipage.")
        .defineEnum("quiPose", Role.QUARTIER_MAITRE);
    static final EnumValue<Role> OPENING = B
        .comment("Le plus petit rôle qui ouvre les coffres d'équipage.")
        .defineEnum("quiOuvre", Role.MATELOT);
    static final IntValue FORCING = B
        .comment("Secondes qu'il faut à un étranger pour forcer un coffre d'équipage. À 0, la serrure ne sert à rien.")
        .defineInRange("secondesPourForcer", 10, 0, 600);
    static final IntValue GAPING = B
        .comment("Secondes pendant lesquelles un coffre forcé reste ouvert à tous.")
        .defineInRange("secondesForce", 300, 1, 3600);

    private static final Map<Role, IntValue> ROWS = new EnumMap<>(Role.class);
    private static final Map<HullClass, IntValue> SHARED = new EnumMap<>(HullClass.class);
    private static final Map<HullClass, IntValue> LOCKERS = new EnumMap<>(HullClass.class);

    static {
        B.comment("Rangées de neuf places du coffre de marin, selon le rôle dans l'équipage.").push("rangees");
        ROWS.put(Role.CAPITAINE, count("capitaine", 3, 1, StowMenu.LOCKER_ROWS));
        ROWS.put(Role.QUARTIER_MAITRE, count("quartierMaitre", 2, 1, StowMenu.LOCKER_ROWS));
        ROWS.put(Role.MATELOT, count("matelot", 1, 1, StowMenu.LOCKER_ROWS));
        B.pop();
        B.comment("Coffres au plus par navire, selon sa taille en blocs. De la barque au vaisseau : 0, 300, 1000, 2000 et 4000 blocs.")
            .push("tailles");
        for (HullClass size : HullClass.values()) {
            B.push(size.name().toLowerCase(Locale.ROOT));
            SHARED.put(size, count("equipage", size.shared(), 0, 64));
            LOCKERS.put(size, count("marins", size.lockers(), 0, 64));
            B.pop();
        }
        B.pop();
    }

    public static final ForgeConfigSpec SPEC = B.pop().build();

    private StowSettings() {}

    private static IntValue count(String name, int plan, int min, int max) {
        return B.defineInRange(name, plan, min, max);
    }

    static int rows(Role role) {
        return ROWS.get(role).get();
    }

    static int most(HullClass size, boolean shared) {
        return (shared ? SHARED : LOCKERS).get(size).get();
    }
}
