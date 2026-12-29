package fr.gabinsimond.waterline.core.world.grove;

import java.util.Random;

/** Les arbres de l'archipel. Chacun pousse autrement à chaque fois. */
public enum Essence {

    // ------------------------------------------------------------------ les terres chaudes

    /** Penché vers la mer, ses noix sous les palmes. */
    COCOTIER(3, 2) {
        @Override
        void grow(Plant plant, Random random) {
            int height = 7 + random.nextInt(6);
            double[] top = plant.lean(height, turn(random), random.nextDouble() * 4.5, 1.8);
            // Quatre longues palmes le long des axes, quatre courtes qui pendent entre elles : une étoile, pas un disque.
            for (int i = 0; i < 8; i++) {
                boolean high = i % 2 == 0;
                plant.frond(top[0], height, top[1], i * Math.PI / 4 + (random.nextDouble() - 0.5) * 0.4,
                    high ? 5 : 3, high ? 0.2 : 0.4);
            }
            plant.blob(top[0], height + 1, top[1], 1.2, 0.6, 1, Part.FEUILLES);
            int x = (int) Math.floor(top[0] + 0.5);
            int z = (int) Math.floor(top[1] + 0.5);
            for (int[] side : SIDES) {
                if (random.nextInt(2) == 0) {
                    plant.put(x + side[0], height - 1, z + side[1], Part.FRUIT);
                }
            }
        }
    },
    PALMETTE(2, 2) {
        @Override
        void grow(Plant plant, Random random) {
            int height = 1 + random.nextInt(3);
            plant.limb(0, 0, 0, 0, height, 0);
            double first = turn(random);
            for (int i = 0; i < 7; i++) {
                plant.frond(0, height, 0, first + i * 0.9, 3, 0.26);
            }
        }
    },
    /** Le géant de la jungle : des contreforts plus hauts qu'un homme, des étages de feuillage. */
    FROMAGER(7, 2) {
        @Override
        void grow(Plant plant, Random random) {
            double size = size(random);
            int height = (int) (23 * size);
            plant.bole(height, 1.9 * size, 1.1);
            plant.buttresses(6, 5, 8 * size, turn(random));
            plant.roots(5, 3, 6, 1.5);
            canopy(plant, random, height, 0.42, 9, 9, 2.5, 4, 2.2, 0.5);
            plant.cloud(0, height + 1.8, 0, 5.4, 3);
        }
    },
    BOIS_DE_JUNGLE(5, 2) {
        @Override
        void grow(Plant plant, Random random) {
            double size = size(random);
            int height = (int) (11 * size);
            plant.bole(height, 1.05 * size, size > 1.2 ? 1.05 : 0.5);
            plant.roots(4, 1, 2.6, 1.6);
            canopy(plant, random, height, 0.4, 6, 5.6, 1.8, 3, 1.8, 0.3);
            plant.cloud(0, height + 1.4, 0, 3.8, 2.5);
        }
    },
    /** Un tronc comme une tour, et presque rien dessus. */
    BAOBAB(8, 1) {
        @Override
        void grow(Plant plant, Random random) {
            double size = size(random);
            int height = (int) (10 * size);
            plant.bole(height, 3.3 * Math.min(1.35, size), 1.9);
            plant.roots(8, 3, 3.5, 2.5);
            double first = turn(random);
            for (int i = 0; i < 8; i++) {
                double[] end = plant.bough(0, height - i % 3, 0, first + i * 0.8, 6 + random.nextInt(4), 2 + random.nextInt(4), 0.5);
                plant.cloud(end[0], end[1] + 0.6, end[2], 2.7 + random.nextDouble(), 1.6);
            }
        }
    },
    PARASOL(6, 2) {
        @Override
        void grow(Plant plant, Random random) {
            double size = size(random);
            int height = (int) (5 * size);
            double angle = turn(random);
            double[] top = plant.lean(height, angle, 1 + random.nextDouble() * 2, 1.6);
            plant.roots(4, 0.6, 2.2, 1.8);
            int arms = 3 + random.nextInt(2);
            for (int i = 0; i < arms; i++) {
                double[] end = plant.bough(top[0], height, top[1], angle + i * 2 * Math.PI / arms, 4 + random.nextInt(3),
                    2 + i * 1.6 * size, 0.3);
                plant.cloud(end[0], end[1] + 0.5, end[2], 4 + random.nextDouble() * 1.4, 1.2);
            }
        }
    },
    /** Des branches en éventail sous une coupole : l'arbre des îles de pierre. */
    DRAGONNIER(5, 2) {
        @Override
        void grow(Plant plant, Random random) {
            int height = 4 + random.nextInt(3);
            plant.limb(0, 0, 0, 0, height, 0);
            double first = turn(random);
            for (int i = 0; i < 9; i++) {
                double way = first + i * 2 * Math.PI / 9;
                double reach = i % 3 == 0 ? 2 : 3.8;
                plant.limb(0, height, 0, Math.cos(way) * reach, height + 3, Math.sin(way) * reach);
            }
            for (int x = -6; x <= 6; x++) {
                for (int z = -6; z <= 6; z++) {
                    double away = Math.sqrt(x * x + z * z) / 5.6;
                    if (away < 0.9 || away < 1 && random.nextInt(3) > 0) {
                        int dome = (int) Math.round(height + 4 + 1.6 * (1 - away * away));
                        plant.put(x, dome, z, Part.FEUILLES);
                        plant.put(x, dome - 1, z, Part.FEUILLES);
                    }
                }
            }
        }
    },

    // ------------------------------------------------------------------ les terres tempérées

    CHENE(5, 2) {
        @Override
        void grow(Plant plant, Random random) {
            double size = size(random);
            int height = (int) (8 * size);
            plant.bole(height, 1.05 * size, size > 1.25 ? 1.05 : 0.5);
            plant.roots(4, 0.8, 2.2, 1.7);
            canopy(plant, random, height, 0.4, 6, 5, 1.6, 2.7, 1.9, 0.35);
            plant.cloud(0, height + 1.6, 0, 3.4, 2.8);
        }
    },
    /** Celui sous lequel on enterre un coffre. */
    VIEUX_CHENE(8, 1) {
        @Override
        void grow(Plant plant, Random random) {
            double size = size(random);
            int height = (int) (10 * size);
            plant.bole(height, 2.3 * Math.min(1.3, size), 1.2);
            plant.roots(8, 1.8, 5, 3);
            canopy(plant, random, height, 0.4, 9, 10, 2.4, 3.3, 2.2, 0.8);
            plant.cloud(0, height + 3, 0, 4.4, 3.4);
        }
    },
    CHENE_NOIR(6, 1) {
        @Override
        void grow(Plant plant, Random random) {
            double size = size(random);
            int height = (int) (9 * size);
            plant.bole(height, 1.7 * size, 1.1);
            plant.roots(6, 1.2, 4, 2.6);
            canopy(plant, random, height, 0.55, 7, 7, 2, 3.5, 2, 0.6);
            plant.cloud(0, height + 1.8, 0, 4.6, 2.7);
        }
    },
    BOULEAU(3, 2) {
        @Override
        void grow(Plant plant, Random random) {
            double size = size(random);
            int height = (int) (11 * size);
            double[] top = plant.lean(height, turn(random), random.nextDouble() * 1.5, 2);
            plant.roots(3, 0.4, 1.4, 1.4);
            double first = turn(random);
            for (int y = height * 2 / 5, i = 0; y < height; y += 2, i++) {
                double left = (double) (height - y) / height;
                double[] end = plant.bough(top[0] * 0.3, y, top[1] * 0.3, first + i * 2.4, 1.2 + 2.6 * left, 1, 0);
                plant.cloud(end[0], end[1] + 0.4, end[2], 2 + 1.1 * left, 1.6);
            }
            plant.cloud(top[0], height + 0.8, top[1], 2, 2.8);
        }
    },
    CYPRES(3, 3) {
        @Override
        void grow(Plant plant, Random random) {
            double size = size(random);
            int height = (int) (12 * size);
            plant.limb(0, 0, 0, 0, height, 0);
            plant.roots(3, 0.4, 1.2, 1.2);
            column(plant, random, 2, height + 2, 1.7 + 0.5 * size);
        }
    },
    PIN_PARASOL(6, 3) {
        @Override
        void grow(Plant plant, Random random) {
            double size = size(random);
            int height = (int) (10 * size);
            double[] top = plant.lean(height, turn(random), random.nextDouble() * 3, 1.3);
            plant.roots(4, 0.6, 2.4, 1.8);
            double first = turn(random);
            for (int i = 0; i < 5; i++) {
                double[] end = plant.bough(top[0], height - 1 - i % 2, top[1], first + i * 1.26, 4 + random.nextDouble() * 2,
                    2 + i % 3, 0.2);
                plant.cloud(end[0], end[1] + 0.5, end[2], 2.9 + random.nextDouble() * 0.6, 1.5);
            }
            plant.cloud(top[0], height + 2.6, top[1], 3, 1.7);
        }
    },
    /** Ses rideaux tombent presque jusqu'à l'eau. */
    SAULE(7, 1) {
        @Override
        void grow(Plant plant, Random random) {
            weeping(plant, random, 5);
        }
    },
    CERISIER_PLEUREUR(7, 1) {
        @Override
        void grow(Plant plant, Random random) {
            weeping(plant, random, 4);
        }
    },

    // ------------------------------------------------------------------ les terres froides

    SAPIN(4, 3) {
        @Override
        void grow(Plant plant, Random random) {
            double size = size(random);
            int height = (int) (13 * size);
            plant.bole(height * 2 / 3, 0.9 * size, 0.5);
            plant.limb(0, 0, 0, 0, height, 0);
            plant.roots(4, 0.5, 1.8, 1.5);
            tiers(plant, random, 2 + random.nextInt(2), height + 2, 3.4 + 1.3 * size);
        }
    },
    SAPIN_GEANT(6, 2) {
        @Override
        void grow(Plant plant, Random random) {
            double size = size(random);
            int height = (int) (25 * size);
            plant.bole(height - 5, 1.9 * Math.min(1.3, size), 1.05);
            plant.limb(0, 0, 0, 0, height, 0);
            plant.roots(7, 1.4, 4, 3.4);
            tiers(plant, random, 6 + random.nextInt(4), height + 2, 6.6);
        }
    },
    PIN_HAUT(5, 2) {
        @Override
        void grow(Plant plant, Random random) {
            double size = size(random);
            int height = (int) (17 * size);
            plant.bole(height * 3 / 4, 1.05 * size, 0.5);
            plant.limb(0, 0, 0, 0, height, 0);
            plant.roots(5, 0.8, 2.6, 2);
            double first = turn(random);
            for (int i = 0; i < 6; i++) {
                double[] end = plant.bough(0, height * (0.5 + 0.085 * i), 0, first + i * 2.4, 5.6 - 0.6 * i, 1, 0);
                plant.cloud(end[0], end[1] + 0.5, end[2], 2.9 - 0.15 * i, 1.4);
            }
            plant.cloud(0, height + 0.8, 0, 2.7, 2);
        }
    },
    /** Couché par le vent du large, toujours du même côté. */
    PIN_TORDU(5, 6) {
        @Override
        void grow(Plant plant, Random random) {
            double size = size(random);
            int height = (int) (6 * size);
            double angle = 0.6 + (random.nextDouble() - 0.5) * 0.5;
            double[] top = plant.lean(height, angle, 3 + random.nextDouble() * 3, 1.5);
            plant.roots(4, 0.6, 2.6, 1.8);
            for (int i = 0; i < 4; i++) {
                double[] end = plant.bough(top[0] * (0.5 + 0.16 * i), height - 3 + i, top[1] * (0.5 + 0.16 * i),
                    angle + (i % 2 == 0 ? 0.7 : -0.7), 2 + random.nextInt(3), 1, 0);
                plant.cloud(end[0], end[1] + 0.5, end[2], 2.6, 1.3);
            }
        }
    },

    // ------------------------------------------------------------------ partout

    ARBRE_MORT(3, 4) {
        @Override
        void grow(Plant plant, Random random) {
            int height = 5 + random.nextInt(5);
            double[] top = plant.lean(height, turn(random), random.nextDouble() * 2, 1.4);
            double first = turn(random);
            for (int i = 0; i < 3 + random.nextInt(3); i++) {
                double way = first + i * 2.2;
                double from = height * (0.5 + 0.12 * i);
                double x = Math.cos(way) * (2 + random.nextInt(3));
                double z = Math.sin(way) * (2 + random.nextInt(3));
                plant.limb(top[0] * 0.4, from, top[1] * 0.4, x, from + 1 + random.nextInt(3), z);
            }
        }
    },
    BUISSON(2, 4) {
        @Override
        void grow(Plant plant, Random random) {
            plant.put(0, 0, 0, Part.ECORCE);
            double wide = 1.3 + 2.2 * Math.pow(random.nextDouble(), 1.6);
            plant.cloud(random.nextDouble() - 0.5, 0.4, random.nextDouble() - 0.5, wide, 1 + random.nextDouble() * 0.9);
        }
    },
    TRONC_COUCHE(3, 1) {
        @Override
        void grow(Plant plant, Random random) {
            fallen(plant, random, 5 + random.nextInt(7), true);
        }
    },
    BOIS_FLOTTE(3, 1) {
        @Override
        void grow(Plant plant, Random random) {
            fallen(plant, random, 2 + random.nextInt(4), false);
        }
    };

    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private final int girth;
    private final int steepest;

    Essence(int girth, int steepest) {
        this.girth = girth;
        this.steepest = steepest;
    }

    abstract void grow(Plant plant, Random random);

    public Plant grow(Random random) {
        Plant plant = new Plant(random);
        grow(plant, random);
        return plant;
    }

    /** Deux troncs du même tronçon se tiennent à cette distance, chacun apportant la sienne. */
    public int girth() {
        return girth;
    }

    /** La plus forte pente où il tient, en blocs d'une colonne à l'autre. */
    public int steepest() {
        return steepest;
    }

    /** Vrai pour ce qui est posé à plat, et ne descend pas de racines. */
    public boolean lying() {
        return this == TRONC_COUCHE || this == BOIS_FLOTTE;
    }

    // ------------------------------------------------------------------ des gestes communs

    private static double turn(Random random) {
        return random.nextDouble() * 2 * Math.PI;
    }

    /** La taille d'un arbre : beaucoup de jeunes, et de loin en loin un ancêtre qui dépasse la forêt. */
    private static double size(Random random) {
        double drawn = random.nextDouble();
        return drawn > 0.93 ? 1.5 + 0.2 * random.nextDouble() : 0.72 + 0.62 * Math.pow(drawn, 1.3);
    }

    /**
     * Des branches maîtresses en vis autour du tronc, chacune avec son nuage de feuilles. Les plus basses vont le
     * plus loin ; entre deux nuages, on voit le bois et le ciel.
     *
     * @param from   où elles commencent, en part de la hauteur
     * @param reach  la longueur des plus basses
     * @param fork   la chance qu'une branche se dédouble
     */
    private static void canopy(Plant plant, Random random, int height, double from, int boughs, double reach,
                               double rise, double wide, double tall, double fork) {
        double first = turn(random);
        for (int i = 0; i < boughs; i++) {
            double up = (i + 0.4 * random.nextDouble()) / boughs;
            double way = first + i * 2.4 + (random.nextDouble() - 0.5) * 0.5;
            double length = reach * (1 - 0.45 * up) * (0.75 + 0.4 * random.nextDouble());
            double y = height * (from + (1 - from) * up);
            double[] end = plant.bough(0, y, 0, way, length, rise, 0.45);
            double leaves = wide * (0.8 + 0.4 * random.nextDouble());
            plant.cloud(end[0], end[1] + 0.6, end[2], leaves, tall);
            if (random.nextDouble() < fork) {
                double half = length * 0.55;
                double[] twig = plant.bough(Math.cos(way) * half, y + rise * 0.35, Math.sin(way) * half,
                    way + (random.nextBoolean() ? 1 : -1), length * 0.5, rise + 1, 0);
                plant.cloud(twig[0], twig[1] + 0.6, twig[2], leaves * 0.75, tall * 0.8);
            }
        }
    }

    /** Une colonne de feuilles, ventrue puis pointue. */
    private static void column(Plant plant, Random random, int from, int to, double wide) {
        for (int y = from; y <= to; y++) {
            double t = (double) (y - from) / (to - from);
            double radius = 0.35 + (wide - 0.35) * Math.sin(Math.PI * Math.min(1, 0.18 + 0.86 * Math.pow(t, 0.8)));
            // Le tronc s'arrête deux cases plus bas : jusque-là, il reste couvert.
            layer(plant, random, y, y <= to - 2 ? Math.max(1, radius) : radius);
        }
    }

    /** Des étages de branches qui retombent, avec le tronc à nu entre deux. */
    private static void tiers(Plant plant, Random random, int from, int to, double wide) {
        int y = to;
        layer(plant, random, y--, 0.5);
        layer(plant, random, y--, 1);
        while (y >= from) {
            double t = Math.pow((double) (to - y) / (to - from), 0.8);
            double radius = 1 + wide * t * (0.85 + 0.25 * random.nextDouble());
            int arms = 5 + random.nextInt(3);
            double first = turn(random);
            int reach = (int) Math.ceil(radius);
            for (int x = -reach; x <= reach; x++) {
                for (int z = -reach; z <= reach; z++) {
                    double away = Math.sqrt(x * x + z * z);
                    double edge = radius * (0.8 + 0.2 * Math.cos(arms * (Math.atan2(z, x) - first)));
                    if (away > Math.max(1, edge)) {
                        continue;
                    }
                    // Le bout des branches pend d'une case.
                    int sag = away > 0.6 * radius && radius > 2 ? 1 : 0;
                    if (sag > 0) {
                        plant.put(x, y - 1, z, Part.OMBRE);
                    }
                    if (away < 0.85 * radius) {
                        plant.put(x, y, z, Part.FEUILLES);
                    }
                    if (away < 0.5 * radius) {
                        plant.put(x, y + 1, z, Part.FEUILLES);
                    }
                }
            }
            for (int i = 0; radius > 2.7 && i < 4; i++) {
                double way = first + i * Math.PI / 2;
                plant.limb(0, y, 0, Math.cos(way) * (radius - 1.8), y, Math.sin(way) * (radius - 1.8));
            }
            y -= radius > 3.4 ? 4 : 3;
        }
    }

    private static void layer(Plant plant, Random random, int y, double radius) {
        int wide = (int) Math.ceil(radius);
        for (int x = -wide; x <= wide; x++) {
            for (int z = -wide; z <= wide; z++) {
                double away = Math.sqrt(x * x + z * z);
                if (away <= radius && (away <= 1 || away < radius - 0.8 || random.nextInt(4) > 0)) {
                    plant.put(x, y, z, Part.FEUILLES);
                }
            }
        }
    }

    /** Un tronc court, des branches en ombrelle, et de chacune un rideau qui tombe. */
    private static void weeping(Plant plant, Random random, int longest) {
        double size = size(random);
        int height = (int) (6.5 * size);
        plant.bole(height, 1.6 * size, 1.05);
        plant.roots(6, 1.1, 3.6, 2.4);
        double first = turn(random);
        for (int i = 0; i < 6; i++) {
            double[] end = plant.bough(0, height - 1 - i % 2, 0, first + i * Math.PI / 3, 4.4 + random.nextDouble() * 2.4,
                2 + i % 3 * 0.8, 0.4);
            plant.cloud(end[0], end[1] + 0.6, end[2], 2.8, 1.8);
            plant.curtain(end[0], end[1] + 0.4, end[2], 2.8, 10, longest);
        }
        plant.cloud(0, height + 2.4, 0, 3.4, 2.4);
    }

    private static void fallen(Plant plant, Random random, int length, boolean mossy) {
        boolean east = random.nextBoolean();
        boolean thick = length > 7; // un ancêtre abattu par le vent
        for (int i = 0; i < length; i++) {
            plant.put(east ? i : 0, 0, east ? 0 : i, east ? Part.TRONC_X : Part.TRONC_Z);
            if (thick) {
                plant.put(east ? i : 1, 0, east ? 1 : i, east ? Part.TRONC_X : Part.TRONC_Z);
                plant.put(east ? i : 0, 1, east ? 0 : i, east ? Part.TRONC_X : Part.TRONC_Z);
                plant.put(east ? i : 1, 1, east ? 1 : i, east ? Part.TRONC_X : Part.TRONC_Z);
            }
            if (mossy && random.nextInt(2) == 0) {
                plant.put(east ? i : 0, thick ? 2 : 1, east ? 0 : i, Part.MOUSSE);
            }
        }
        if (mossy) {
            plant.put(east ? -2 : 0, 0, east ? 0 : -2, Part.TRONC_Y); // la souche
        }
    }
}
