package fr.gabinsimond.waterline.mc.mixin;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Une entité suivie : {@code updatePlayers} revoit pour chacun s'il a le droit de la voir. */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public interface AccessTrackedEntity {

    @Invoker("updatePlayers")
    void waterline$review(List<ServerPlayer> watchers);
}
