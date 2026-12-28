package fr.gabinsimond.waterline.mc.net;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Ce que la carte en jeu pose sur la mer. Jamais la place d'un autre joueur, ni celle de son navire.
 *
 * @param drawn vrai si ce monde a une carte : sans elle, on ne montre que les îles et les ports fondés
 * @param open  vrai pour ouvrir l'écran s'il ne l'est pas
 */
public record ChartView(boolean drawn, List<Land> isles, List<Port> ports, List<Vessel> ships, boolean open) {

    /**
     * Une île découverte.
     *
     * @param radius   jusqu'où va sa côte, à peu près
     * @param crew     qui la tient, ou vide
     * @param contested vrai pendant un blocus ou une bataille
     */
    public record Land(String name, int x, int z, int radius, String crew, int colour, boolean contested) {

        void write(FriendlyByteBuf buf) {
            buf.writeUtf(name).writeVarInt(x).writeVarInt(z).writeVarInt(radius);
            buf.writeUtf(crew).writeInt(colour).writeBoolean(contested);
        }

        static Land read(FriendlyByteBuf buf) {
            return new Land(buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                buf.readUtf(), buf.readInt(), buf.readBoolean());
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

    void write(FriendlyByteBuf buf) {
        buf.writeBoolean(drawn);
        buf.writeCollection(isles, (out, isle) -> isle.write(out));
        buf.writeCollection(ports, (out, port) -> port.write(out));
        buf.writeCollection(ships, (out, ship) -> ship.write(out));
        buf.writeBoolean(open);
    }

    static ChartView read(FriendlyByteBuf buf) {
        return new ChartView(buf.readBoolean(), buf.readList(Land::read), buf.readList(Port::read),
            buf.readList(Vessel::read), buf.readBoolean());
    }
}
