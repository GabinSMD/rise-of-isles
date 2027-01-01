package fr.gabinsimond.waterline.mc.net;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Ce que la carte en jeu pose sur la mer. Jamais la place d'un autre joueur ; celle de
 * son navire, seulement telle qu'un phare l'a vue, et avec du retard.
 *
 * @param drawn vrai si ce monde a une carte : sans elle, on ne montre que les îles et les ports fondés
 * @param open  vrai pour ouvrir l'écran s'il ne l'est pas
 */
public record ChartView(boolean drawn, List<Land> isles, List<Port> ports, List<Vessel> ships, List<Sight> sights,
                        List<Light> lights, List<Report> reports, List<Zone> zones, boolean open) {

    /** Une carte où rien n'est posé. */
    public static final ChartView BLANK =
        new ChartView(false, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), false);

    /**
     * Une île découverte.
     *
     * @param radius   jusqu'où va sa côte, à peu près
     * @param crew     qui la tient, ou vide
     * @param contested vrai pendant un blocus ou une bataille
     * @param market   vrai si un marché y est ouvert
     */
    public record Land(String name, int x, int z, int radius, String crew, int colour, boolean contested,
                       boolean market) {

        void write(FriendlyByteBuf buf) {
            buf.writeUtf(name).writeVarInt(x).writeVarInt(z).writeVarInt(radius);
            buf.writeUtf(crew).writeInt(colour).writeBoolean(contested).writeBoolean(market);
        }

        static Land read(FriendlyByteBuf buf) {
            return new Land(buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                buf.readUtf(), buf.readInt(), buf.readBoolean(), buf.readBoolean());
        }
    }

    public record Port(String name, int x, int z) {

        void write(FriendlyByteBuf buf) {
            buf.writeUtf(name).writeVarInt(x).writeVarInt(z);
        }

        static Port read(FriendlyByteBuf buf) {
            return new Port(buf.readUtf(), buf.readVarInt(), buf.readVarInt());
        }
    }

    /** Un navire du joueur. @param heading son cap, 0 au nord et 90 à l'est, ou −1 s'il dort au loin */
    public record Vessel(int x, int z, int heading) {

        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(x).writeVarInt(z).writeVarInt(heading);
        }

        static Vessel read(FriendlyByteBuf buf) {
            return new Vessel(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
        }
    }

    /**
     * Un événement de mer : un navire sans joueur, en vue, ou la croix d'une carte au trésor que ce joueur porte.
     *
     * @param heading le cap du navire, ou −1 pour un trésor
     */
    public record Sight(String name, int x, int z, int heading, boolean hostile) {

        public boolean treasure() {
            return heading < 0;
        }

        void write(FriendlyByteBuf buf) {
            buf.writeUtf(name).writeVarInt(x).writeVarInt(z).writeVarInt(heading).writeBoolean(hostile);
        }

        static Sight read(FriendlyByteBuf buf) {
            return new Sight(buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean());
        }
    }

    /**
     * Un phare.
     *
     * @param title « le phare du Croc »
     * @param range jusqu'où il voit un grand navire, ou zéro s'il est éteint
     * @param open  vrai si tout le monde le consulte
     * @param tells vrai si ce joueur lit ce qu'il voit
     * @param crew  l'équipage à qui il est, ou vide
     * @param port  vrai pour celui d'un port, que l'ancre du port montre déjà
     */
    public record Light(String title, int x, int z, int range, boolean open, boolean tells, String crew, int colour,
                        boolean port) {

        void write(FriendlyByteBuf buf) {
            buf.writeUtf(title).writeVarInt(x).writeVarInt(z).writeVarInt(range).writeBoolean(open).writeBoolean(tells);
            buf.writeUtf(crew).writeInt(colour).writeBoolean(port);
        }

        static Light read(FriendlyByteBuf buf) {
            return new Light(buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(),
                buf.readBoolean(), buf.readUtf(), buf.readInt(), buf.readBoolean());
        }
    }

    /**
     * Où un phare a vu passer un navire.
     *
     * @param what  « Grand navire », « Pirate »…
     * @param flag  son équipage, ou vide si le phare ne l'a pas reconnu
     * @param ours  vrai pour un navire de son propre équipage
     * @param age   depuis combien de secondes
     * @param fade  l'âge, en secondes, où ce signe s'efface
     * @param light le phare qui l'a vu
     */
    public record Report(String what, String flag, int colour, boolean ours, int x, int z, int heading, int age, int fade,
                         String light) {

        void write(FriendlyByteBuf buf) {
            buf.writeUtf(what).writeUtf(flag).writeInt(colour).writeBoolean(ours);
            buf.writeVarInt(x).writeVarInt(z).writeVarInt(heading).writeVarInt(age).writeVarInt(fade).writeUtf(light);
        }

        static Report read(FriendlyByteBuf buf) {
            return new Report(buf.readUtf(), buf.readUtf(), buf.readInt(), buf.readBoolean(), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readUtf());
        }
    }

    /**
     * Un appel lancé à tous : le cercle où chercher.
     *
     * @param radius  zéro quand l'endroit exact est connu
     * @param minutes ce qui reste avant qu'il n'y ait plus rien
     */
    public record Zone(String name, String clue, int x, int z, int radius, int minutes) {

        void write(FriendlyByteBuf buf) {
            buf.writeUtf(name).writeUtf(clue).writeVarInt(x).writeVarInt(z).writeVarInt(radius).writeVarInt(minutes);
        }

        static Zone read(FriendlyByteBuf buf) {
            return new Zone(buf.readUtf(), buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                buf.readVarInt());
        }
    }

    void write(FriendlyByteBuf buf) {
        buf.writeBoolean(drawn);
        buf.writeCollection(isles, (out, isle) -> isle.write(out));
        buf.writeCollection(ports, (out, port) -> port.write(out));
        buf.writeCollection(ships, (out, ship) -> ship.write(out));
        buf.writeCollection(sights, (out, sight) -> sight.write(out));
        buf.writeCollection(lights, (out, light) -> light.write(out));
        buf.writeCollection(reports, (out, report) -> report.write(out));
        buf.writeCollection(zones, (out, zone) -> zone.write(out));
        buf.writeBoolean(open);
    }

    static ChartView read(FriendlyByteBuf buf) {
        return new ChartView(buf.readBoolean(), buf.readList(Land::read), buf.readList(Port::read),
            buf.readList(Vessel::read), buf.readList(Sight::read), buf.readList(Light::read),
            buf.readList(Report::read), buf.readList(Zone::read), buf.readBoolean());
    }
}
