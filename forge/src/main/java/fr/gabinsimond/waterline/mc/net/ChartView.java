package fr.gabinsimond.waterline.mc.net;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Ce que la carte en jeu pose sur la mer. Jamais la place d'un autre joueur, ni celle de son navire.
 *
 * @param drawn vrai si ce monde a une carte : sans elle, on ne montre que les îles et les ports fondés
 * @param open  vrai pour ouvrir l'écran s'il ne l'est pas
 */
public record ChartView(boolean drawn, List<Land> isles, List<Port> ports, List<Vessel> ships, List<Sight> sights,
                        List<Zone> zones, boolean open) {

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
        buf.writeCollection(zones, (out, zone) -> zone.write(out));
        buf.writeBoolean(open);
    }

    static ChartView read(FriendlyByteBuf buf) {
        return new ChartView(buf.readBoolean(), buf.readList(Land::read), buf.readList(Port::read),
            buf.readList(Vessel::read), buf.readList(Sight::read), buf.readList(Zone::read), buf.readBoolean());
    }
}
