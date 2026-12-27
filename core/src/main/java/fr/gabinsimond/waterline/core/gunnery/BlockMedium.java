package fr.gabinsimond.waterline.core.gunnery;

/**
 * Le milieu que traverse le boulet : des coordonnées de bloc vers un {@link Material}.
 * La couche forge l'implémente sur le monde ou sur un navire ; les tests, par une lambda.
 */
@FunctionalInterface
public interface BlockMedium {

    Material at(int x, int y, int z);
}
