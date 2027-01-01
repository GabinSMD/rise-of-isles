package fr.gabinsimond.waterline.mc.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Ce que le jeu s'apprête à écrire au milieu de l'écran : nous le posons sur nos cartes. */
@Mixin(Gui.class)
public interface AccessGui {

    @Accessor("overlayMessageString")
    Component waterline$word();

    @Accessor("overlayMessageTime")
    int waterline$wordTime();

    @Accessor("title")
    Component waterline$title();

    @Accessor("subtitle")
    Component waterline$subtitle();

    @Accessor("titleTime")
    int waterline$titleTime();

    @Accessor("titleFadeInTime")
    int waterline$fadeIn();

    @Accessor("titleStayTime")
    int waterline$stay();

    @Accessor("titleFadeOutTime")
    int waterline$fadeOut();
}
