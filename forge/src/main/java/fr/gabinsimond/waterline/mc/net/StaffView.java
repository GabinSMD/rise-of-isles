package fr.gabinsimond.waterline.mc.net;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Ce que le panel de l'équipe affiche. Le serveur n'y met que l'onglet demandé, et rien de ce que ce
 * membre n'a pas le droit de voir.
 *
 * @param admin    vrai s'il a aussi les onglets du serveur
 * @param watching vrai s'il observe en ce moment
 * @param open     ouvre l'écran, au lieu de seulement le mettre à jour
 * @param done     faux si le message est un refus
 * @param waiting  signalements à traiter
 */
public record StaffView(Tab tab, boolean admin, boolean watching, boolean open, boolean done, String message,
                        int waiting, List<Sailor> sailors, Optional<Card> card, List<Report> reports,
                        Optional<Machine> machine, List<Integer> dials, List<Line> log) {

    public enum Tab { PLAYERS, REPORTS, SERVER, DIALS, LOG }

    /** Un joueur connecté. */
    public record Sailor(UUID id, String name, boolean muted, boolean reported) {}

    /** La fiche d'un joueur, présent ou non. */
    public record Card(UUID id, String name, boolean online, boolean muted, boolean banned, boolean guarded,
                       List<String> facts, String trouble, List<Line> past) {}

    public record Report(String id, long when, String name, String by, String reason, String place) {}

    /**
     * @param load      millisecondes par tour ; au-delà de 50, le jeu ralentit
     * @param memory    mégaoctets pris, sur {@code most}
     */
    public record Machine(float tps, float load, int sailors, int places, int ships, int creatures, int memory, int most,
                          long minutes) {}

    public record Line(long when, String text) {}

    void write(FriendlyByteBuf buf) {
        buf.writeEnum(tab);
        buf.writeBoolean(admin);
        buf.writeBoolean(watching);
        buf.writeBoolean(open);
        buf.writeBoolean(done);
        buf.writeUtf(message);
        buf.writeVarInt(waiting);
        buf.writeCollection(sailors, (b, one) -> {
            b.writeUUID(one.id);
            b.writeUtf(one.name);
            b.writeBoolean(one.muted);
            b.writeBoolean(one.reported);
        });
        buf.writeOptional(card, (b, one) -> {
            b.writeUUID(one.id);
            b.writeUtf(one.name);
            b.writeBoolean(one.online);
            b.writeBoolean(one.muted);
            b.writeBoolean(one.banned);
            b.writeBoolean(one.guarded);
            b.writeCollection(one.facts, FriendlyByteBuf::writeUtf);
            b.writeUtf(one.trouble);
            b.writeCollection(one.past, StaffView::line);
        });
        buf.writeCollection(reports, (b, one) -> {
            b.writeUtf(one.id);
            b.writeLong(one.when);
            b.writeUtf(one.name);
            b.writeUtf(one.by);
            b.writeUtf(one.reason);
            b.writeUtf(one.place);
        });
        buf.writeOptional(machine, (b, one) -> {
            b.writeFloat(one.tps);
            b.writeFloat(one.load);
            b.writeVarInt(one.sailors);
            b.writeVarInt(one.places);
            b.writeVarInt(one.ships);
            b.writeVarInt(one.creatures);
            b.writeVarInt(one.memory);
            b.writeVarInt(one.most);
            b.writeVarLong(one.minutes);
        });
        buf.writeCollection(dials, FriendlyByteBuf::writeVarInt);
        buf.writeCollection(log, StaffView::line);
    }

    static StaffView read(FriendlyByteBuf buf) {
        return new StaffView(buf.readEnum(Tab.class), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(),
            buf.readBoolean(), buf.readUtf(), buf.readVarInt(),
            buf.readList(b -> new Sailor(b.readUUID(), b.readUtf(), b.readBoolean(), b.readBoolean())),
            buf.readOptional(b -> new Card(b.readUUID(), b.readUtf(), b.readBoolean(), b.readBoolean(), b.readBoolean(),
                b.readBoolean(), b.readList(FriendlyByteBuf::readUtf), b.readUtf(), b.readList(StaffView::line))),
            buf.readList(b -> new Report(b.readUtf(), b.readLong(), b.readUtf(), b.readUtf(), b.readUtf(), b.readUtf())),
            buf.readOptional(b -> new Machine(b.readFloat(), b.readFloat(), b.readVarInt(), b.readVarInt(), b.readVarInt(),
                b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarLong())),
            buf.readList(FriendlyByteBuf::readVarInt), buf.readList(StaffView::line));
    }

    private static void line(FriendlyByteBuf buf, Line line) {
        buf.writeLong(line.when);
        buf.writeUtf(line.text);
    }

    private static Line line(FriendlyByteBuf buf) {
        return new Line(buf.readLong(), buf.readUtf());
    }
}
