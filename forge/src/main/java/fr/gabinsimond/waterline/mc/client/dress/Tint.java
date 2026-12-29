package fr.gabinsimond.waterline.mc.client.dress;

/**
 * Les couleurs entre lesquelles le joueur choisit. Leur nom est écrit tel quel dans son réglage, où le
 * launcher peut le lire : ne pas le changer.
 */
public enum Tint {

    GOUDRON("Noir goudron", 0x151311, 0xFF35302C),
    BORDEAUX("Bordeaux", 0x2C0D12, 0xFF7E2230),
    RHUM("Rhum", 0x2A190C, 0xFF8A5423),
    VERT("Vert profond", 0x101F19, 0xFF2F6B50);

    public final String label;
    /** Le fond des cartes. */
    final int ground;
    /** La même couleur, assez claire pour se reconnaître sur une pastille. */
    final int patch;

    Tint(String label, int ground, int patch) {
        this.label = label;
        this.ground = ground;
        this.patch = patch;
    }
}
