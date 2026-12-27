package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.core.port.ContractKind;
import fr.gabinsimond.waterline.mc.port.Ports;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/**
 * Un bouton pressé sur le tableau. Le serveur revérifie tout : portée, contrat, marchandises.
 *
 * @param kind la feuille visée ; sans effet pour livrer et abandonner
 */
public record BoardAction(BlockPos board, Verb verb, ContractKind kind) {

    public enum Verb { OPEN, ACCEPT, DELIVER, ABANDON }

    void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(board);
        buf.writeEnum(verb);
        buf.writeEnum(kind);
    }

    static BoardAction read(FriendlyByteBuf buf) {
        return new BoardAction(buf.readBlockPos(), buf.readEnum(Verb.class),
            buf.readEnum(ContractKind.class));
    }

    void run(ServerPlayer player) {
        if (!Ports.withinReach(player, board)) {
            return; // l'écran est resté ouvert alors que le joueur s'éloignait
        }
        if (verb == Verb.OPEN) {
            Ports.open(player, board);
            return;
        }
        Ports.act(player, board, switch (verb) {
            case OPEN -> throw new IllegalStateException("déjà traité");
            case ACCEPT -> Ports.accept(player, kind);
            case DELIVER -> Ports.deliver(player);
            case ABANDON -> Ports.abandon(player);
        });
    }
}
