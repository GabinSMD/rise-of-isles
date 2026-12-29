package fr.gabinsimond.waterline.mc.net;

import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

/**
 * La prochaine chose à faire, montrée dans un coin de l'écran.
 *
 * @param number 0 pour ne plus rien montrer
 * @param hint   ce qu'il faut faire ; un composant, pour y nommer les touches du joueur
 * @param target où aller, le client en tire le cap
 */
public record StepView(int number, Component hint, Optional<ContractView.Target> target) {

    public static final StepView NOTHING = new StepView(0, Component.empty(), Optional.empty());

    void write(FriendlyByteBuf buf) {
        buf.writeVarInt(number).writeComponent(hint);
        buf.writeOptional(target, (out, to) -> to.write(out));
    }

    static StepView read(FriendlyByteBuf buf) {
        return new StepView(buf.readVarInt(), buf.readComponent(),
            buf.readOptional(ContractView.Target::read));
    }
}
