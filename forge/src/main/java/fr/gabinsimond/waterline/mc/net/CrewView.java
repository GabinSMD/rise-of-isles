package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.core.crew.Role;
import fr.gabinsimond.waterline.mc.hands.Hands;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;

/**
 * L'équipage d'un joueur, ou ce qu'il lui faut pour en trouver un.
 *
 * @param name        vide sans équipage : seules les invitations ont alors un sens
 * @param colour      celle du pavillon, la même qu'aux mâts et sur la carte
 * @param captain     vrai si le joueur commande, donc s'il peut inviter et débarquer
 * @param sailors     le capitaine d'abord, puis par ancienneté
 * @param most        marins au plus
 * @param guests      joueurs en mer sans équipage, seulement pour le capitaine
 * @param invitations équipages qui attendent ce joueur
 * @param hands       les marins engagés par ce joueur, qui le servent où qu'il soit
 * @param purse       doublons que le joueur a sur lui
 * @param open        vrai pour ouvrir l'écran, faux pour ne mettre à jour que s'il est déjà ouvert
 */
public record CrewView(String name, int colour, boolean captain, List<Sailor> sailors, int most,
                       List<Holding> isles, List<Guest> guests, List<String> invitations,
                       List<Hands.Line> hands, int purse, String footer, boolean open) {

    public record Sailor(UUID id, String name, boolean online, Role role) {

        void write(FriendlyByteBuf buf) {
            buf.writeUUID(id).writeUtf(name);
            buf.writeBoolean(online);
            buf.writeEnum(role);
        }

        static Sailor read(FriendlyByteBuf buf) {
            return new Sailor(buf.readUUID(), buf.readUtf(), buf.readBoolean(), buf.readEnum(Role.class));
        }
    }

    /**
     * Une île tenue.
     *
     * @param yield doublons à y toucher
     * @param owed  caisses qu'elle attend encore cette semaine
     */
    public record Holding(String isle, int yield, int owed, boolean contested) {

        void write(FriendlyByteBuf buf) {
            buf.writeUtf(isle).writeVarInt(yield).writeVarInt(owed);
            buf.writeBoolean(contested);
        }

        static Holding read(FriendlyByteBuf buf) {
            return new Holding(buf.readUtf(), buf.readVarInt(), buf.readVarInt(),
                buf.readBoolean());
        }
    }

    public record Guest(UUID id, String name, boolean invited) {

        void write(FriendlyByteBuf buf) {
            buf.writeUUID(id).writeUtf(name);
            buf.writeBoolean(invited);
        }

        static Guest read(FriendlyByteBuf buf) {
            return new Guest(buf.readUUID(), buf.readUtf(), buf.readBoolean());
        }
    }

    void write(FriendlyByteBuf buf) {
        buf.writeUtf(name).writeInt(colour);
        buf.writeBoolean(captain);
        buf.writeCollection(sailors, (out, sailor) -> sailor.write(out));
        buf.writeVarInt(most);
        buf.writeCollection(isles, (out, isle) -> isle.write(out));
        buf.writeCollection(guests, (out, guest) -> guest.write(out));
        buf.writeCollection(invitations, FriendlyByteBuf::writeUtf);
        buf.writeCollection(hands, (out, one) -> out.writeUUID(one.id()).writeUtf(one.name()).writeUtf(one.trade()).writeUtf(one.doing()));
        buf.writeVarInt(purse).writeUtf(footer);
        buf.writeBoolean(open);
    }

    static CrewView read(FriendlyByteBuf buf) {
        return new CrewView(buf.readUtf(), buf.readInt(), buf.readBoolean(),
            buf.readList(Sailor::read), buf.readVarInt(), buf.readList(Holding::read),
            buf.readList(Guest::read), buf.readList(FriendlyByteBuf::readUtf),
            buf.readList(in -> new Hands.Line(in.readUUID(), in.readUtf(), in.readUtf(), in.readUtf())), buf.readVarInt(),
            buf.readUtf(), buf.readBoolean());
    }
}
