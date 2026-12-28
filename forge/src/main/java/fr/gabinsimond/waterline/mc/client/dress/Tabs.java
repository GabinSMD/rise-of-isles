package fr.gabinsimond.waterline.mc.client.dress;

import java.util.function.Consumer;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** Les écrans de la partie, et la rangée d'onglets qui passe de l'un à l'autre. */
public enum Tabs {

    CONTRACT("Contrat", "contrat", "Votre contrat en cours et le cap à suivre"),
    CROWN("Couronne", "couronne", "La carte des îles et qui les tient"),
    CREW("Équipage", "equipage", "Votre équipage et vos compagnons");

    public static final int WIDTH = 56;
    public static final int HEIGHT = 16;

    final String label;
    final String command;
    final String help;

    Tabs(String label, String command, String help) {
        this.label = label;
        this.command = command;
        this.help = help;
    }

    /** Pose la rangée au-dessus d'un panneau. L'onglet de l'écran affiché reste éteint. */
    public static void above(int left, int top, Tabs current, Consumer<Button> add) {
        for (Tabs tab : values()) {
            Button button = new BoardButton(left + 14 + tab.ordinal() * (WIDTH + 2),
                top - HEIGHT, WIDTH, HEIGHT, tab.label, () -> Orders.ask(tab.command));
            button.active = tab != current && Orders.known(tab.command);
            button.setTooltip(Tooltip.create(Component.literal(tab.help)));
            add.accept(button);
        }
    }
}
