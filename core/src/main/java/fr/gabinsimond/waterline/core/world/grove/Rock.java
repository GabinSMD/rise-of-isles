package fr.gabinsimond.waterline.core.world.grove;

import java.util.Random;

/** Les rochers posés sur une île. Leur pierre est celle de l'île. */
public enum Rock {
    /** Un bloc qui a roulé là. */
    BLOC {
        @Override
        void raise(Plant plant, Random random) {
            double wide = 1.4 + random.nextDouble() * 1.8;
            plant.blob(0, 0.4, 0, wide, wide * (0.7 + random.nextDouble() * 0.4), 0.7, Part.ROCHE);
            if (wide > 2.2) {
                plant.blob(wide, 0, random.nextInt(3) - 1, 1.3, 1.1, 0.7, Part.ROCHE);
            }
        }
    },
    /** Une porte de pierre, assez haute pour y passer à cheval. */
    ARCHE {
        @Override
        void raise(Plant plant, Random random) {
            double angle = random.nextDouble() * Math.PI;
            double half = 8 + random.nextInt(4);
            double tall = 9 + random.nextInt(8);
            for (double t = -0.25; t <= Math.PI + 0.25; t += 0.09) {
                double out = Math.cos(t) * half;
                double thick = 1.4 + 1.3 * Math.pow(Math.abs(Math.cos(t)), 2) + random.nextDouble() * 0.4;
                plant.blob(Math.cos(angle) * out, Math.sin(t) * tall, Math.sin(angle) * out, thick, thick, 0.8,
                    Part.ROCHE);
            }
        }
    },
    /** Une colonne rongée qui porte encore son chapeau. */
    CHEMINEE {
        @Override
        void raise(Plant plant, Random random) {
            int tall = 6 + random.nextInt(8);
            for (int y = -2; y <= tall; y++) {
                double waist = 1.1 + 1.2 * Math.pow(1 - Math.max(0, y) / (double) tall, 2) + random.nextDouble() * 0.3;
                plant.blob(0, y, 0, waist, 0.6, 1, Part.ROCHE);
            }
            plant.blob(0, tall + 1, 0, 2.5, 1.2, 0.7, Part.ROCHE);
        }
    },
    /** Des colonnes de basalte serrées, comme des tuyaux d'orgue. */
    ORGUES {
        @Override
        void raise(Plant plant, Random random) {
            int[] heights = new int[49];
            for (int i = 0; i < heights.length; i++) {
                heights[i] = random.nextInt(5);
            }
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) {
                    double away = Math.sqrt(x * x + z * z);
                    int column = Math.floorDiv(x + 6 + (Math.floorDiv(z + 6, 2) & 1), 2) + 7 * Math.floorDiv(z + 6, 2);
                    int top = (int) Math.round(8 - 1.7 * away) + heights[Math.min(48, column)];
                    for (int y = -3; away <= 5.3 && y < top; y++) {
                        plant.put(x, y, z, Part.TRONC_Y);
                    }
                }
            }
        }
    };

    abstract void raise(Plant plant, Random random);

    public Plant grow(Random random) {
        Plant plant = new Plant(random);
        raise(plant, random);
        return plant;
    }
}
