package fr.gabinsimond.waterline.mc.isle;

import fr.gabinsimond.waterline.core.conquest.Conquest.Crown;
import fr.gabinsimond.waterline.mc.crew.CrewBanner;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.FireworkRocketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Le soir du couronnement : le nom du roi à l'écran de tous, et des fusées là où se tient son équipage. */
final class Coronation {

    private Coronation() {}

    static void celebrate(MinecraftServer server, Crown crown) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.connection.send(new ClientboundSetTitlesAnimationPacket(20, 100, 40));
            player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(
                "Roi des mers, saison " + crown.season()).withStyle(ChatFormatting.GRAY)));
            player.connection.send(new ClientboundSetTitleTextPacket(
                Component.literal(crown.crew()).withStyle(ChatFormatting.GOLD)));
            player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1, 1);
            boolean king = CrewLedger.of(server).roster().of(player.getUUID())
                .filter(crew -> crew.id() == crown.id()).isPresent();
            if (king) {
                salute(player.serverLevel(), player.blockPosition());
            }
        }
        CrewBanner.refresh(server);
        Stele.engrave(server);
    }

    /** Trois fusées, à ciel ouvert seulement : elles blessent qui se tient trop près de leur éclat. */
    private static void salute(ServerLevel level, BlockPos from) {
        if (!level.canSeeSky(from.above())) {
            return;
        }
        for (int i = -1; i <= 1; i++) {
            level.addFreshEntity(new FireworkRocketEntity(level, from.getX() + 0.5 + 3 * i,
                from.getY() + 3, from.getZ() + 0.5, rocket()));
        }
    }

    private static ItemStack rocket() {
        CompoundTag star = new CompoundTag();
        star.putByte("Type", (byte) 1);
        star.putBoolean("Trail", true);
        star.putIntArray("Colors", new int[] {DyeColor.YELLOW.getFireworkColor(),
            DyeColor.ORANGE.getFireworkColor()});
        ListTag stars = new ListTag();
        stars.add(star);
        ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
        CompoundTag fireworks = rocket.getOrCreateTagElement("Fireworks");
        fireworks.put("Explosions", stars);
        FireworkRocketItem.setDuration(rocket, (byte) 2);
        return rocket;
    }
}
