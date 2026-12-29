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
    FROMAGER(6, 2) {
        @Override
        void grow(Plant plant, Random random) {
            int height = 22 + random.nextInt(9);
            plant.bole(height, 1.6, 1.05);
            plant.buttresses(5, 4, 8, turn(random));
            double first = turn(random);
            int limbs = 6 + random.nextInt(2);
            for (int i = 0; i < limbs; i++) {
                limbed(plant, random, height - 2 - i * 1.6, first + i * 2.4, 5 + random.nextInt(4),
                    2 + random.nextInt(2), 3.6 + random.nextDouble(), 1.7);
            }
            plant.foliage(0, height + 1.5, 0, 5.5, 2.4);
        }
    },
    BOIS_DE_JUNGLE(4, 2) {
        @Override
        void grow(Plant plant, Random random) {
            int height = 9 + random.nextInt(6);
            double[] top = plant.lean(height, turn(random), random.nextDouble() * 2.5, 1.5);
            double first = turn(random);
            for (int i = 0; i < 3; i++) {
                limbed(plant, random, top[0] * 0.6, height - 3 - i, top[1] * 0.6, first + i * 2.1,
                    3 + random.nextInt(2), 2, 2.6, 1.5);
            }
            plant.foliage(top[0], height + 1, top[1], 3.4, 2);
        }
    },
    /** Un tronc comme une tour, et presque rien dessus. */
    BAOBAB(7, 1) {
        @Override
        void grow(Plant plant, Random random) {
            int height = 9 + random.nextInt(5);
            plant.bole(height, 3.1, 1.9);
            double first = turn(random);
            for (int i = 0; i < 7; i++) {
                limbed(plant, random, height - i % 3, first + i * 0.9, 4 + random.nextInt(3),
                    3 + random.nextInt(2), 2.4 + random.nextDouble() * 0.6, 1.1);
            }
        }
    },
    PARASOL(5, 2) {
        @Override
        void grow(Plant plant, Random random) {
            int height = 5 + random.nextInt(3);
            double angle = turn(random);
            double[] top = plant.lean(height, angle, 1 + random.nextDouble() * 2, 1.6);
            for (int i = 0; i < 2 + random.nextInt(2); i++) {
                double way = angle + (i - 0.5) * 2.2;
                double x = top[0] + Math.cos(way) * 3.5;
                double z = top[1] + Math.sin(way) * 3.5;
                double y = height + 2 + random.nextInt(3);
                plant.limb(top[0], height, top[1], x, y, z);
                plant.foliage(x, y + 0.6, z, 4.2 + random.nextDouble(), 0.9);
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

    CHENE(4, 2) {
        @Override
        void grow(Plant plant, Random random) {
            int height = 5 + random.nextInt(4);
            double[] top = plant.lean(height, turn(random), random.nextDouble() * 1.6, 1.4);
            double first = turn(random);
            for (int i = 0; i < 2 + random.nextInt(2); i++) {
                limbed(plant, random, top[0] * 0.5, height - 2 - i % 2, top[1] * 0.5, first + i * 2.2,
                    2 + random.nextInt(2), 1, 2.2, 1.5);
            }
            plant.foliage(top[0], height + 0.8, top[1], 3, 2.2);
        }
    },
    /** Celui sous lequel on enterre un coffre. */
    VIEUX_CHENE(7, 1) {
        @Override
        void grow(Plant plant, Random random) {
            int height = 6 + random.nextInt(4);
            plant.bole(height, 1.9, 1.05);
            plant.buttresses(5, 3, 2.4, turn(random));
            double first = turn(random);
            for (int i = 0; i < 7; i++) {
                limbed(plant, random, height - i % 3, first + i * 2.4, 4 + random.nextInt(4),
                    1 + random.nextInt(3), 2.9 + random.nextDouble() * 0.8, 1.8);
            }
            plant.foliage(0, height + 2.4, 0, 4.2, 2.3);
        }
    },
    CHENE_NOIR(5, 1) {
        @Override
        void grow(Plant plant, Random random) {
            int height = 7 + random.nextInt(4);
            plant.bole(height, 1.5, 1.05);
            plant.buttresses(4, 2, 2, turn(random));
            double first = turn(random);
            for (int i = 0; i < 5; i++) {
                limbed(plant, random, height - 1 - i % 2, first + i * 1.3, 4 + random.nextInt(2),
                    1 + random.nextInt(2), 3.3, 1.4);
            }
            plant.foliage(0, height + 1.3, 0, 4.4, 1.6);
        }
    },
    BOULEAU(3, 2) {
        @Override
        void grow(Plant plant, Random random) {
            int height = 9 + random.nextInt(6);
            plant.lean(height, turn(random), random.nextDouble(), 2);
            column(plant, random, height * 2 / 5, height + 2, 2.4);
        }
    },
    CYPRES(3, 3) {
        @Override
        void grow(Plant plant, Random random) {
            int height = 10 + random.nextInt(7);
            plant.limb(0, 0, 0, 0, height, 0);
            column(plant, random, 1, height + 2, 1.75);
        }
    },
    PIN_PARASOL(5, 3) {
        @Override
        void grow(Plant plant, Random random) {
            int height = 9 + random.nextInt(5);
            double[] top = plant.lean(height, turn(random), random.nextDouble() * 3, 1.3);
            double first = turn(random);
            for (int i = 0; i < 4; i++) {
                double way = first + i * 1.6;
                plant.limb(top[0], height - 1, top[1], top[0] + Math.cos(way) * 3, height + 1,
                    top[1] + Math.sin(way) * 3);
            }
            plant.foliage(top[0], height + 1.7, top[1], 5 + random.nextDouble(), 1.6);
        }
    },
    /** Ses rideaux tombent presque jusqu'à l'eau. */
    SAULE(6, 1) {
        @Override
        void grow(Plant plant, Random random) {
            weeping(plant, random, 6 + random.nextInt(3), 4.8, 26, 5);
        }
    },
    CERISIER_PLEUREUR(6, 1) {
        @Override
        void grow(Plant plant, Random random) {
            weeping(plant, random, 6 + random.nextInt(3), 5, 22, 4);
        }
    },

    // ------------------------------------------------------------------ les terres froides

    SAPIN(3, 3) {
        @Override
        void grow(Plant plant, Random random) {
            int height = 10 + random.nextInt(8);
            plant.limb(0, 0, 0, 0, height, 0);
            tiers(plant, random, 2, height + 2, 3.4);
        }
    },
    SAPIN_GEANT(5, 2) {
        @Override
        void grow(Plant plant, Random random) {
            int height = 22 + random.nextInt(9);
            plant.bole(height - 5, 1.5, 1.05);
            plant.limb(0, 0, 0, 0, height, 0);
            plant.buttresses(4, 2, 3, turn(random));
            tiers(plant, random, 6, height + 2, 5.6);
        }
    },
    PIN_HAUT(4, 2) {
        @Override
        void grow(Plant plant, Random random) {
            int height = 14 + random.nextInt(8);
            double[] top = plant.lean(height, turn(random), random.nextDouble() * 1.5, 2);
            double first = turn(random);
            for (int i = 0; i < 5; i++) {
                limbed(plant, random, top[0] * 0.6, height - 1 - i * 1.4, top[1] * 0.6, first + i * 2.4,
                    2 + random.nextInt(2), 1, 2.1, 0.9);
            }
            plant.foliage(top[0], height + 1, top[1], 2.4, 1.4);
        }
    },
    /** Couché par le vent du large, toujours du même côté. */
    PIN_TORDU(4, 6) {
        @Override
        void grow(Plant plant, Random random) {
            int height = 5 + random.nextInt(4);
            double angle = 0.6 + (random.nextDouble() - 0.5) * 0.5;
            double[] top = plant.lean(height, angle, 3 + random.nextDouble() * 3, 1.5);
            for (int i = 0; i < 3; i++) {
                double x = top[0] * (0.55 + 0.4 * i) + random.nextDouble();
                double z = top[1] * (0.55 + 0.4 * i) + random.nextDouble();
                double y = height - 2 + i * 1.2;
                plant.limb(top[0] * 0.7, height - 2, top[1] * 0.7, x, y, z);
                plant.foliage(x, y + 0.7, z, 2.6, 0.95);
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
            plant.foliage(random.nextDouble() - 0.5, 0.5, random.nextDouble() - 0.5,
                1.5 + random.nextDouble(), 1.2 + random.nextDouble() * 0.5);
        }
    },
    TRONC_COUCHE(3, 1) {
        @Override
        void grow(Plant plant, Random random) {
            fallen(plant, random, 4 + random.nextInt(4), true);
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

    private static void limbed(Plant plant, Random random, double from, double way, double length, double rise,
                               double wide, double tall) {
        limbed(plant, random, 0, from, 0, way, length, rise, wide, tall);
    }

    /** Une branche et son bouquet. */
    private static void limbed(Plant plant, Random random, double x, double from, double z, double way,
                               double length, double rise, double wide, double tall) {
        double angle = way + (random.nextDouble() - 0.5) * 0.5;
        double toX = x + Math.cos(angle) * length;
        double toZ = z + Math.sin(angle) * length;
        plant.limb(x, from, z, toX, from + rise, toZ);
        plant.foliage(toX, from + rise + 0.6, toZ, wide, tall);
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

    /** Des étages de branches qui retombent. */
    private static void tiers(Plant plant, Random random, int from, int to, double wide) {
        for (int y = from; y <= to; y++) {
            double t = (double) (to - y) / (to - from);
            double shelf = switch ((to - y) % 3) {
                case 0 -> 0.55;
                case 1 -> 0.8;
                default -> 1.05;
            };
            double radius = 0.4 + wide * Math.pow(t, 0.85) * shelf;
            layer(plant, random, y, y <= to - 2 ? Math.max(1, radius) : radius);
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

    private static void weeping(Plant plant, Random random, int height, double wide, int strands, int longest) {
        plant.bole(height, 1.4, 1.05);
        double first = turn(random);
        for (int i = 0; i < 6; i++) {
            double way = first + i * Math.PI / 3;
            plant.limb(0, height - 1, 0, Math.cos(way) * 3.6, height + 1, Math.sin(way) * 3.6);
        }
        plant.foliage(0, height + 1.4, 0, wide, 2.3);
        plant.curtain(0, height + 0.6, 0, wide, strands, longest);
    }

    private static void fallen(Plant plant, Random random, int length, boolean mossy) {
        boolean east = random.nextBoolean();
        for (int i = 0; i < length; i++) {
            plant.put(east ? i : 0, 0, east ? 0 : i, east ? Part.TRONC_X : Part.TRONC_Z);
            if (mossy && random.nextInt(2) == 0) {
                plant.put(east ? i : 0, 1, east ? 0 : i, Part.MOUSSE);
            }
        }
        if (mossy) {
            plant.put(east ? -2 : 0, 0, east ? 0 : -2, Part.TRONC_Y); // la souche
        }
    }
}
