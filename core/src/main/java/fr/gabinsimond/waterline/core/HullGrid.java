package fr.gabinsimond.waterline.core;

import java.util.BitSet;

/**
 * Grille d'occupation des blocs pleins d'un navire.
 *
 * <p>Les coordonnées passées aux méthodes publiques sont des coordonnées navire absolues ;
 * l'origine de la grille est soustraite en interne. Toute position hors bornes est
 * considérée comme de l'air, ce qui évite des tests de bornes partout dans les algorithmes.
 */
public final class HullGrid {

    private final int originX;
    private final int originY;
    private final int originZ;
    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final BitSet solid;

    public HullGrid(int originX, int originY, int originZ, int sizeX, int sizeY, int sizeZ) {
        if (sizeX <= 0 || sizeY <= 0 || sizeZ <= 0) {
            throw new IllegalArgumentException("dimensions de grille strictement positives requises");
        }
        this.originX = originX;
        this.originY = originY;
        this.originZ = originZ;
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.solid = new BitSet(sizeX * sizeY * sizeZ);
    }

    public boolean inBounds(int x, int y, int z) {
        int lx = x - originX;
        int ly = y - originY;
        int lz = z - originZ;
        return lx >= 0 && lx < sizeX && ly >= 0 && ly < sizeY && lz >= 0 && lz < sizeZ;
    }

    /** Index linéaire, ou -1 hors bornes. */
    public int index(int x, int y, int z) {
        if (!inBounds(x, y, z)) {
            return -1;
        }
        int lx = x - originX;
        int ly = y - originY;
        int lz = z - originZ;
        return (ly * sizeZ + lz) * sizeX + lx;
    }

    private volatile int[] solidCache;

    public int xOf(int index) {
        return originX + index % sizeX;
    }

    public int yOf(int index) {
        return originY + index / (sizeX * sizeZ);
    }

    public int zOf(int index) {
        return originZ + (index / sizeX) % sizeZ;
    }

    public void setSolid(int x, int y, int z, boolean value) {
        int i = index(x, y, z);
        if (i >= 0) {
            solid.set(i, value);
            solidCache = null; // la grille change : l'inventaire des solides est périmé
        }
    }

    /**
     * Index de toutes les cellules solides, calculé une fois puis mémorisé.
     *
     * <p>La coque déplace l'eau, et le thread physique a besoin de la parcourir soixante fois
     * par seconde pour savoir quelle part en est immergée. Reparcourir la boîte englobante
     * entière à chaque passage coûterait le volume de l'emprise — souvent dix fois le nombre de
     * blocs réels, puisqu'un navire est surtout du vide. On ne garde donc que ce qui existe.
     *
     * <p>Le cache est invalidé par {@link #setSolid} : une grille en cours de remplissage n'a
     * pas d'inventaire figé, et une grille publiée ne change plus.
     */
    public int[] solidIndices() {
        int[] cached = solidCache;
        if (cached != null) {
            return cached;
        }
        int total = volume();
        int count = 0;
        for (int i = 0; i < total; i++) {
            if (solid.get(i)) {
                count++;
            }
        }
        int[] found = new int[count];
        int at = 0;
        for (int i = 0; i < total; i++) {
            if (solid.get(i)) {
                found[at++] = i;
            }
        }
        solidCache = found;
        return found;
    }

    public boolean isSolid(int x, int y, int z) {
        int i = index(x, y, z);
        return i >= 0 && solid.get(i);
    }

    public boolean isSolid(int index) {
        return solid.get(index);
    }

    public int volume() {
        return sizeX * sizeY * sizeZ;
    }

    public int originX() { return originX; }
    public int originY() { return originY; }
    public int originZ() { return originZ; }
    public int sizeX() { return sizeX; }
    public int sizeY() { return sizeY; }
    public int sizeZ() { return sizeZ; }
}
