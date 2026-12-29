package fr.gabinsimond.waterline.mc.mixin;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Qui voit quoi : la liste de Minecraft, pour y revoir un joueur qui se cache ou reparaît. */
@Mixin(ChunkMap.class)
public interface AccessChunkMap {

    @Accessor("entityMap")
    Int2ObjectMap<?> waterline$tracked();
}
