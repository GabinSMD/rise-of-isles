package fr.gabinsimond.waterline.mc.client.dress;

import fr.gabinsimond.waterline.core.trinket.Trinket;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import fr.gabinsimond.waterline.mc.trinket.TrinketRegistry;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

/** Les écrans de la partie, et la rangée d'onglets qui passe de l'un à l'autre. */
public enum Tabs {

    CHART("Carte", "carte", 36, () -> Items.FILLED_MAP, "Les îles, les ports et votre navire"),
    CONTRACT("Contrat", "contrat", 48, PortRegistry.LETTER, "Votre contrat en cours et le cap à suivre"),
    CROWN("Couronne", "couronne", 54, () -> Items.GOLDEN_HELMET, "Le classement, et l'île où vous êtes"),
    CREW("Équipage", "equipage", 53, () -> Items.WHITE_BANNER, "Votre équipage et vos compagnons"),
    RANK("Rang", "rang", 34, PortRegistry.DOUBLOON, "Votre rang de saison et vos récompenses"),
    REPUTE("Renom", "reputation", 40, () -> Items.BELL, "Votre réputation, et ce qu'elle change"),
    TRINKETS("Parure", "parure", 40, () -> TrinketRegistry.item(Trinket.TRICORNE), "Les accessoires que vous portez");

    static final int GAP = 1;

    /** La hauteur de la barre de {@link #bar}. */
    public static final int BAR = 20;

    final String label;
    final String command;
    final int width;
    final Supplier<? extends ItemLike> icon;
    final String help;

    /** @param width de quoi loger le nom sans qu'il défile */
    Tabs(String label, String command, int width, Supplier<? extends ItemLike> icon, String help) {
        this.label = label;
        this.command = command;
        this.width = width;
        this.icon = icon;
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

    /** Pose la rangée au milieu de l'écran. L'onglet affiché est clair. La barre se peint avec {@link #backdrop}. */
    public static void bar(int middle, int top, Tabs current, Consumer<Button> add) {
        int x = middle - barWidth() / 2 + 2;
        for (Tabs tab : values()) {
            LookButton button = new LookButton(x, top + 2, tab.width + spread(), BAR - 4, LookButton.Kind.TAB,
                tab.label, () -> Orders.ask(tab.command));
            button.active = Orders.known(tab.command);
            button.setTooltip(Look.hint(tab.help));
            add.accept(tab == current ? button.chosen() : button);
            x += tab.width + spread();
        }
    }

    public static void backdrop(GuiGraphics graphics, int middle, int top) {
        Look.card(graphics, middle - barWidth() / 2, top, barWidth(), BAR);
    }

    /** L'air autour de chaque nom : moins sur une petite fenêtre, pour que la rangée y tienne. */
    private static int spread() {
        Tabs last = values()[values().length - 1];
        int names = last.offset(0) + last.width;
        int room = Minecraft.getInstance().getWindow().getGuiScaledWidth() - 4 - names;
        return Math.max(1, Math.min(6, room / values().length));
    }

    private static int barWidth() {
        int width = 4;
        for (Tabs tab : values()) {
            width += tab.width + spread();
        }
        return width;
    }
}
