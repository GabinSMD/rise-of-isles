package fr.gabinsimond.waterline.mc.client.dress;

import java.util.function.Consumer;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** Les écrans de la partie, et la rangée d'onglets qui passe de l'un à l'autre. */
public enum Tabs {

    CHART("Carte", "carte", 36, "Les îles, les ports et votre navire"),
    CONTRACT("Contrat", "contrat", 48, "Votre contrat en cours et le cap à suivre"),
    CROWN("Couronne", "couronne", 54, "Le classement, et l'île où vous êtes"),
    CREW("Équipage", "equipage", 53, "Votre équipage et vos compagnons"),
    RANK("Rang", "rang", 34, "Votre rang de saison et vos récompenses");

    public static final int HEIGHT = 16;
    static final int GAP = 1;

    final String label;
    final String command;
    final int width;
    final String help;

    /** @param width de quoi loger le nom sans qu'il défile */
    Tabs(String label, String command, int width, String help) {
        this.label = label;
        this.command = command;
        this.width = width;
        this.help = help;
    }

    /** Ce qui précède cet onglet dans une rangée. */
    int offset(int gap) {
        int offset = 0;
        for (int i = 0; i < ordinal(); i++) {
            offset += values()[i].width + gap;
        }
        return offset;
    }

    /** Où commence une rangée posée au milieu d'un panneau. */
    static int start(int left, int panel) {
        Tabs last = values()[values().length - 1];
        return left + (panel - last.offset(GAP) - last.width) / 2;
    }

    /** Pose la rangée au-dessus d'un panneau. L'onglet de l'écran affiché reste éteint. */
    public static void above(int left, int top, Tabs current, Consumer<Button> add) {
        for (Tabs tab : values()) {
            Button button = new BoardButton(left + 14 + tab.offset(GAP), top - HEIGHT, tab.width,
                HEIGHT, tab.label, () -> Orders.ask(tab.command));
            button.active = tab != current && Orders.known(tab.command);
            button.setTooltip(Tooltip.create(Component.literal(tab.help)));
            add.accept(button);
        }
    }
}
