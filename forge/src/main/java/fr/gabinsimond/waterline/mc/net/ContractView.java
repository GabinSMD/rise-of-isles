package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.core.port.ContractKind;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Le contrat en cours, où que soit le joueur.
 *
 * @param kind     vide sans contrat : l'écran montre alors le port le plus proche
 * @param text     ce qu'il reste à faire
 * @param honoured contrats déjà honorés
 * @param target   où aller, ou vide si rien dans ce monde n'y mène
 * @param ready    vrai si le port d'arrivée est à portée et qu'il y a de quoi livrer
 * @param open     vrai pour ouvrir l'écran, faux pour ne mettre à jour que s'il est déjà ouvert
 */
public record ContractView(Optional<ContractKind> kind, String title, String text, int delivered,
                           int quantity, int reward, int honoured, Optional<Target> target,
                           boolean ready, String footer, boolean open) {

    /** Un endroit du monde. Le client en tire le cap, qui change pendant que le navire avance. */
    public record Target(String name, int x, int z) {

        void write(FriendlyByteBuf buf) {
            buf.writeUtf(name).writeVarInt(x).writeVarInt(z);
        }

        static Target read(FriendlyByteBuf buf) {
            return new Target(buf.readUtf(), buf.readVarInt(), buf.readVarInt());
        }
    }

    void write(FriendlyByteBuf buf) {
        buf.writeOptional(kind, FriendlyByteBuf::writeEnum);
        buf.writeUtf(title).writeUtf(text);
        buf.writeVarInt(delivered).writeVarInt(quantity).writeVarInt(reward).writeVarInt(honoured);
        buf.writeOptional(target, (out, one) -> one.write(out));
        buf.writeBoolean(ready);
        buf.writeUtf(footer);
        buf.writeBoolean(open);
    }

    static ContractView read(FriendlyByteBuf buf) {
        return new ContractView(buf.readOptional(in -> in.readEnum(ContractKind.class)),
            buf.readUtf(), buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
            buf.readVarInt(), buf.readOptional(Target::read), buf.readBoolean(), buf.readUtf(),
            buf.readBoolean());
    }
}
