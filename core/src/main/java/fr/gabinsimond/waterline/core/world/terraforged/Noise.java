package fr.gabinsimond.waterline.core.world.terraforged;

/** Un bruit, ou une transformation d'un autre bruit. */
public interface Noise {

    float compute(float x, float z);

    default float min() {
        return 0;
    }

    default float max() {
        return 1;
    }
}
