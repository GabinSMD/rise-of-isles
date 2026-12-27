package fr.gabinsimond.waterline.core;

/**
 * Une force verticale et son point d'application, en coordonnées navire.
 *
 * <p>Le point d'application est tout l'intérêt : c'est lui qui produit le couple. La couche
 * Minecraft passera ces valeurs à {@code physShip.applyWorldForceToModelPos}.
 *
 * @param magnitude newtons, positif vers le haut
 */
public record BuoyantForce(double magnitude, double pointX, double pointY, double pointZ) {}
