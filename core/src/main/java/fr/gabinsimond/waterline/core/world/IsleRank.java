package fr.gabinsimond.waterline.core.world;

/** La taille d'une île. Le rayon est en blocs, avant que la côte ne soit découpée. */
public enum IsleRank {
    GRANDE(360, 410),
    MOYENNE(240, 285),
    PETITE(165, 195);

    final int smallest;
    final int largest;

    IsleRank(int smallest, int largest) {
        this.smallest = smallest;
        this.largest = largest;
    }
}
