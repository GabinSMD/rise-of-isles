package fr.gabinsimond.waterline.core.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Le large : des îles sauvages sans fin autour des douze îles à conquérir. Une case de la grille en
 * porte une au plus, et tout s'y calcule depuis la graine et les cases voisines : l'ordre dans lequel
 * les joueurs découvrent le monde n'y change rien.
 */
final class Wilds {

    /** Le côté d'une case, en blocs. D'une île à l'autre, quelques minutes de voile. */
    static final int CELL = 1300;
    /** Jusqu'où une île s'écarte du milieu de sa case, en parts de case. */
    private static final double DRIFT = 0.3;
    /** Une case sur huit reste vide : on y voit l'horizon. */
    private static final double EMPTY = 0.12;
    /** Plus petite, elle ne porterait rien. */
    private static final int SMALLEST = 110;

    private static final int ISLET_CELL = 640;
    private static final double ISLET_ODDS = 0.4;

    /** Au-delà, on oublie tout et on recalcule : la mémoire ne grandit pas avec le monde. */
    private static final int KEPT = 8192;

    /** Une étendue de même climat porte deux ou trois îles de front. */
    private static final double CLIMATE = 3600;

    private static final String[] LANDS = {"Île", "Île", "Île", "Terre", "Rocher", "Havre", "Refuge"};
    private static final String[] TALES = {
        "du Corbeau", "de la Sirène", "du Borgne", "des Brisants", "du Naufragé", "de la Vigie",
        "du Vieux Phare", "des Trois Mâts", "du Perroquet", "de la Lune", "du Silence", "des Embruns",
        "du Capitaine", "de la Veuve", "des Fantômes", "du Sextant", "de la Baleine", "du Requin",
        "des Tempêtes", "du Rhum", "de la Potence", "du Trésor", "des Goélands", "du Tambour",
        "de la Brume", "du Couchant", "des Contrebandiers", "du Kraken", "de l'Ancre", "de l'Orage",
        "de l'Albatros", "de l'Aurore", "du Boulet", "de la Boussole", "des Mutins", "du Mousse",
        "de la Longue-Vue", "du Vent Debout", "des Os", "de la Poudre", "du Grand Pavois", "des Récifs",
        "du Loup de Mer", "de la Marée", "des Quatre Vents", "du Forban", "de la Lanterne", "du Dernier Quart"};

    /** Une île qu'une case voudrait porter, avant de regarder ses voisines. */
    private record Wish(int x, int z, int radius) {
        double reach() {
            return Isle.reach(radius);
        }
    }

    private final long seed;
    private final Noise climate;
    private final Archipelago world;
    private final ConcurrentHashMap<Long, Optional<Isle>> isles = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Optional<Archipelago.Islet>> islets = new ConcurrentHashMap<>();

    Wilds(long seed, Archipelago world) {
        this.seed = Noise.mix(seed ^ 0x57494C44L);
        this.world = world;
        climate = new Noise(seed, 8);
    }

    /** Le climat en ce point. Les mers à conquérir sont chaudes, et rien n'y gèle. */
    Zone zone(double x, double z) {
        double away = Archipelago.length(x, z);
        double warmth = climate.fractal(x / CLIMATE, z / CLIMATE, 2);
        if (away < Archipelago.WORLD_RADIUS + 1500) {
            warmth += 1.5 * (1 - Archipelago.smooth(Archipelago.WORLD_RADIUS, Archipelago.WORLD_RADIUS + 1500, away));
        }
        return warmth < -0.24 ? Zone.GLACE : warmth < -0.04 ? Zone.FROID : warmth < 0.19 ? Zone.TEMPERE : Zone.CHAUD;
    }

    /** Les îles sauvages dont le centre est à moins de {@code reach} blocs d'un rectangle. */
    List<Isle> isles(double west, double north, double east, double south, double reach) {
        List<Isle> found = new ArrayList<>();
        for (int cz = cell(north - reach, CELL); cz <= cell(south + reach, CELL); cz++) {
            for (int cx = cell(west - reach, CELL); cx <= cell(east + reach, CELL); cx++) {
                isle(cx, cz).ifPresent(found::add);
            }
        }
        return found;
    }

    List<Archipelago.Islet> islets(double west, double north, double east, double south, double reach) {
        List<Archipelago.Islet> found = new ArrayList<>();
        for (int cz = cell(north - reach, ISLET_CELL); cz <= cell(south + reach, ISLET_CELL); cz++) {
            for (int cx = cell(west - reach, ISLET_CELL); cx <= cell(east + reach, ISLET_CELL); cx++) {
                islet(cx, cz).ifPresent(found::add);
            }
        }
        return found;
    }

    private static int cell(double block, int size) {
        return (int) Math.floor(block / size);
    }

    private static long key(int cx, int cz) {
        return (long) cx << 32 | cz & 0xFFFFFFFFL;
    }

    private Random random(int cx, int cz, int channel) {
        return new Random(Noise.mix(Noise.mix(seed + channel + cx * 0x632BE59BD9B4E019L)
            + cz * 0x8CB92BA72F3D8DD7L));
    }

    private Optional<Isle> isle(int cx, int cz) {
        Optional<Isle> known = isles.get(key(cx, cz));
        if (known == null) {
            if (isles.size() > KEPT) {
                isles.clear();
            }
            known = Optional.ofNullable(raise(cx, cz));
            isles.put(key(cx, cz), known);
        }
        return known;
    }

    private Wish wish(int cx, int cz) {
        Random random = random(cx, cz, 1);
        if (random.nextDouble() < EMPTY) {
            return null;
        }
        int x = (int) Math.round((cx + 0.5 + DRIFT * (2 * random.nextDouble() - 1)) * CELL);
        int z = (int) Math.round((cz + 0.5 + DRIFT * (2 * random.nextDouble() - 1)) * CELL);
        double size = random.nextDouble();
        int radius = size < 0.42 ? 150 + random.nextInt(80)
            : size < 0.78 ? 230 + random.nextInt(90)
            : size < 0.95 ? 320 + random.nextInt(100)
            : 420 + random.nextInt(110);
        boolean outside = Archipelago.length(x, z)
            > Archipelago.WORLD_RADIUS + Isle.reach(radius) + Archipelago.STRAIT;
        return outside ? new Wish(x, z, radius) : null;
    }

    private Isle raise(int cx, int cz) {
        Wish wish = wish(cx, cz);
        if (wish == null) {
            return null;
        }
        // Deux voisines se partagent la mer entre elles, chacune selon ce qu'elle voulait.
        double reach = wish.reach();
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                Wish other = dx == 0 && dz == 0 ? null : wish(cx + dx, cz + dz);
                if (other != null) {
                    double gap = Archipelago.length(wish.x - other.x, wish.z - other.z);
                    reach = Math.min(reach, (gap - Archipelago.STRAIT) * wish.reach()
                        / (wish.reach() + other.reach()));
                }
            }
        }
        int radius = (int) Math.floor(reach / 1.5);
        if (radius < SMALLEST) {
            return null;
        }
        Random random = random(cx, cz, 2);
        Zone zone = zone(wish.x, wish.z);
        List<Flora> choices = new ArrayList<>();
        for (Flora flora : Flora.values()) {
            if (flora.zone() == zone) {
                choices.add(flora);
            }
        }
        Flora flora = choices.get(random.nextInt(choices.size()));
        IsleKind kind = flora.kinds().get(random.nextInt(flora.kinds().size()));
        String title = LANDS[random.nextInt(LANDS.length)] + " " + TALES[random.nextInt(TALES.length)];
        // Au-delà des douze premiers, qui sont ceux des îles nommées.
        int salt = 100 + (random.nextInt() >>> 8);
        Isle isle = new Isle(null, title, kind, flora, salt, wish.x, wish.z, radius, null);
        PortSite cove = world.harbour(isle);
        if (cove == null) {
            // Un volcan trop près de sa côte pour garder sa lave : ce seront des collines.
            isle = new Isle(null, title, IsleKind.COLLINES, flora, salt, wish.x, wish.z, radius, null);
            cove = world.harbour(isle);
        }
        return isle.with(cove);
    }

    private Optional<Archipelago.Islet> islet(int cx, int cz) {
        Optional<Archipelago.Islet> known = islets.get(key(cx, cz));
        if (known == null) {
            if (islets.size() > KEPT) {
                islets.clear();
            }
            known = Optional.ofNullable(drop(cx, cz));
            islets.put(key(cx, cz), known);
        }
        return known;
    }

    private Archipelago.Islet drop(int cx, int cz) {
        Random random = random(cx, cz, 3);
        if (random.nextDouble() >= ISLET_ODDS) {
            return null;
        }
        Archipelago.Islet islet = new Archipelago.Islet(
            (int) Math.round((cx + 0.2 + 0.6 * random.nextDouble()) * ISLET_CELL),
            (int) Math.round((cz + 0.2 + 0.6 * random.nextDouble()) * ISLET_CELL),
            16 + random.nextInt(28), random.nextBoolean());
        if (Archipelago.length(islet.x(), islet.z()) < Archipelago.WORLD_RADIUS + 130) {
            return null;
        }
        for (Isle isle : isles(islet.x(), islet.z(), islet.x(), islet.z(), CELL)) {
            if (Archipelago.crowds(islet, isle)) {
                return null;
            }
        }
        return islet;
    }
}
