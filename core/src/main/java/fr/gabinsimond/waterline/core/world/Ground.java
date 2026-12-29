package fr.gabinsimond.waterline.core.world;

/** Ce qu'on a sous les pieds, ou sous la quille. */
public enum Ground {
    HERBE, SABLE, GALETS, ROCHE, BASALTE, BOUE, LAVE, QUAI, NEIGE, CENDRE, PODZOL, SEL, TERRE_CUITE,
    SABLE_ROUGE, MYCELIUM, FOND_SABLE, FOND_VASE,
    // depuis la 0.38.0 : sous les arbres, sous la jungle, dans la savane, et entre les pierres d'un volcan
    HUMUS, MOUSSE, TERRE_SECHE, COULEE,
    // la pierre et les éboulis d'une montagne
    ROCHE_MELEE, EBOULIS
}
