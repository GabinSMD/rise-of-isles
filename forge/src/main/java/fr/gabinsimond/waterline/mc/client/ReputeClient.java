package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.core.repute.Standing;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.net.ReputeMark;
import fr.gabinsimond.waterline.mc.repute.Reputation;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Au-dessus des têtes, ce qu'on dit de chacun : un forban se reconnaît avant qu'il aborde. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT)
public final class ReputeClient {

    private static final Map<UUID, Standing> MARKS = new ConcurrentHashMap<>();

    private ReputeClient() {}

    public static void receive(ReputeMark mark) {
        MARKS.put(mark.player(), mark.standing());
    }

    @SubscribeEvent
    public static void onNameTag(RenderNameTagEvent event) {
        if (event.getEntity() instanceof Player player) {
            Standing standing = MARKS.getOrDefault(player.getUUID(), Standing.LIBRE);
            if (standing != Standing.LIBRE) {
                event.setContent(event.getContent().copy().append(Component.literal(standing.after(""))
                    .withStyle(style -> style.withColor(Reputation.colour(standing)))));
            }
        }
    }

    @SubscribeEvent
    public static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        MARKS.clear();
    }
}
