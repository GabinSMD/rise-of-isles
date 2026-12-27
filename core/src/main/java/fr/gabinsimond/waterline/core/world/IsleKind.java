package fr.gabinsimond.waterline.core.world;

/** Le visage d'une île : ce qui la fait reconnaître depuis le large. */
public enum IsleKind {
    /** Un cône noir, un cratère de lave. */
    VOLCAN,
    /** Un plateau ceint de falaises. */
    FALAISES,
    /** Une haute montagne : des sapins, puis la neige. */
    MONTAGNE,
    /** Un volcan éteint : une couronne de crêtes, un lac au milieu. */
    CALDEIRA,
    /** Des hauteurs battues par le vent, de la pierre grise et de vieux épicéas. */
    LANDES,
    /** Une plaine de fleurs et de bouleaux, presque sans relief. */
    PLAINE,
    /** Des reliefs ronds sous une jungle épaisse. */
    JUNGLE,
    /** Des collines douces, des cerisiers et des fleurs. */
    COLLINES,
    /** Du sable, du sel, et des buttes de terre cuite. */
    DESERT,
    /** Un anneau de sable autour d'un lagon. */
    ATOLL,
    /** Des mangroves à fleur d'eau. */
    MARAIS,
    /** Des aiguilles de pierre. */
    AIGUILLES
}
