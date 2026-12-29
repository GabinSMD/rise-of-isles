package fr.gabinsimond.waterline.mc.net;

import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

/**
 * La prochaine chose à faire, montrée dans un coin de l'écran.
 *
 * @param title  de quoi il s'agit : les premiers pas, ou une quête
 * @param number 0 pour ne plus rien montrer
 * @param of     combien d'étapes en tout, 0 pour ne pas le dire
 * @param hint   ce qu'il faut faire ; un composant, pour y nommer les touches du joueur
 * @param target où aller, le client en tire le cap
 */
public record StepView(String title, int number, int of, Component hint, Optional<ContractView.Target> target) {

    public static final StepView NOTHING = new StepView("", 0, 0, Component.empty(), Optional.empty());

    void write(FriendlyByteBuf buf) {
        buf.writeUtf(title).writeVarInt(number).writeVarInt(of).writeComponent(hint);
        buf.writeOptional(target, (out, to) -> to.write(out));
    }

    static StepView read(FriendlyByteBuf buf) {
        return new StepView(buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readComponent(),
            buf.readOptional(ContractView.Target::read));
    }
}
