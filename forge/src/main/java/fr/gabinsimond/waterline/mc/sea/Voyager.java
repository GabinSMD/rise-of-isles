package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.repute.Act;
import fr.gabinsimond.waterline.core.season.Deed;
import net.minecraft.nbt.CompoundTag;

/** Un navire qui mène seul sa route. Ce qui suit est sauvegardé ; ce qui se recalcule vit dans {@link Voyages}. */
public final class Voyager {

    enum Kind {
        PIRATE("pirate", 7),
        MARCHAND("marchand", 6);

        final String file;
        /** Où l'eau lui arrive, en blocs depuis la quille. */
        final int waterline;

        Kind(String file, int waterline) {
            this.file = file;
            this.waterline = waterline;
        }
    }

    final long ship;
    final Kind kind;
    final String name;
    final long born;
    /** Où il va, pour un marchand. */
    final double toX;
    final double toZ;
    /** Combien il avait de marins, et combien lui en restent. */
    int crew;
    int hands;
    /** L'instant où il a cessé de naviguer, coulé ou vidé de ses marins. Zéro tant qu'il navigue. */
    long ended;
    /** Le pirate a renoncé : il s'en va. */
    boolean leaving;
    boolean sunk;

    Voyager(long ship, Kind kind, String name, long born, double toX, double toZ) {
        this.ship = ship;
        this.kind = kind;
        this.name = name;
        this.born = born;
        this.toX = toX;
        this.toZ = toZ;
    }

    /** « le pirate la Murène », tel qu'on l'écrit dans une annonce. */
    public String title() {
        return (kind == Kind.PIRATE ? "le pirate « " : "le marchand « ") + name + " »";
    }

    public String name() {
        return name;
    }

    /** Ce qu'il fait en mer, en un mot : « Pirate », « Marchand ». */
    public String trade() {
        return Character.toUpperCase(kind.file.charAt(0)) + kind.file.substring(1);
    }

    /** Combien de marins lui restent. */
    public int hands() {
        return hands;
    }

    /** Ce que vaut sa perte, en doublons. Couler un marchand ne rapporte que ce qu'on repêche. */
    public int bounty() {
        return kind == Kind.PIRATE ? SeaSettings.PIRATE_BOUNTY.get() : 0;
    }

    /** Ce que sa perte vaut au rang de saison. */
    public Deed deed() {
        return kind == Kind.PIRATE ? Deed.PIRATE : Deed.PRISE;
    }

    /** Ce que sa perte fait à la réputation du vainqueur. */
    public Act act() {
        return kind == Kind.PIRATE ? Act.PIRATE : Act.MARCHAND;
    }

    /** Vrai s'il avait encore des marins : vaincu puis coulé, il ne compte qu'une fois. */
    public boolean manned() {
        return hands > 0;
    }

    public boolean pirate() {
        return kind == Kind.PIRATE;
    }

    /** Vrai tant qu'il a encore quelqu'un pour le mener. */
    public boolean sails() {
        return ended == 0;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("ship", ship);
        tag.putString("kind", kind.file);
        tag.putString("name", name);
        tag.putLong("born", born);
        tag.putDouble("toX", toX);
        tag.putDouble("toZ", toZ);
        tag.putInt("crew", crew);
        tag.putInt("hands", hands);
        tag.putLong("ended", ended);
        tag.putBoolean("leaving", leaving);
        tag.putBoolean("sunk", sunk);
        return tag;
    }

    static Voyager load(CompoundTag tag) {
        Voyager one = new Voyager(tag.getLong("ship"),
            tag.getString("kind").equals(Kind.PIRATE.file) ? Kind.PIRATE : Kind.MARCHAND,
            tag.getString("name"), tag.getLong("born"), tag.getDouble("toX"), tag.getDouble("toZ"));
        one.crew = tag.getInt("crew");
        one.hands = tag.getInt("hands");
        one.ended = tag.getLong("ended");
        one.leaving = tag.getBoolean("leaving");
        one.sunk = tag.getBoolean("sunk");
        return one;
    }
}
