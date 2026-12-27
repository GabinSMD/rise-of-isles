package fr.gabinsimond.waterline.core.world;

/** La taille d'une île. Le rayon est en blocs, avant que la côte ne soit découpée. */
public enum IsleRank {
    GRANDE(150, 175),
    MOYENNE(105, 130),
    PETITE(74, 92);

    final int smallest;
    final int largest;

    IsleRank(int smallest, int largest) {
        this.smallest = smallest;
        this.largest = largest;
    }
}
