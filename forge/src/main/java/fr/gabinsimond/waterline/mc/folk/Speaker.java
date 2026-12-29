package fr.gabinsimond.waterline.mc.folk;

import fr.gabinsimond.waterline.core.folk.Attire;
import net.minecraft.world.entity.player.Player;

/** Quelqu'un à qui l'on parle par {@link Talk} : un habitant, ou un marin engagé. */
public interface Speaker {

    Attire attire();

    /** Tant qu'on lui parle, il s'arrête et regarde ; {@code null} quand c'est fini. */
    void listenTo(Player player);

    boolean listensTo(Player player);

    /** Côté client : la fenêtre ouverte le rappelle à chaque tick. */
    void spokenTo();

    /** Vrai s'il est assez près pour entendre. */
    boolean hears(Player player);
}
