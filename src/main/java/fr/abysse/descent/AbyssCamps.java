package fr.abysse.descent;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;

/**
 * In the Abyss a bed (or any other spawn point) only holds inside a camp of the routes; anywhere
 * else the Abyss does not let the player settle. Forced spawn points (commands) are not affected.
 */
public final class AbyssCamps {
    public static final String MESSAGE_KEY = "abysse.camp.only";

    private AbyssCamps() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(PlayerSetSpawnEvent.class, AbyssCamps::onSetSpawn);
    }

    private static void onSetSpawn(PlayerSetSpawnEvent event) {
        BlockPos pos = event.getNewSpawn();
        if (event.isForced() || pos == null || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ServerLevel level = player.level().getServer().getLevel(event.getSpawnLevel());
        if (level == null || !AbyssZone.contains(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5)) {
            return;
        }
        if (!AbyssZone.inCamp(level, pos) && !AbyssZone.inCamp(level, pos.above())) {
            event.setCanceled(true);
            player.sendOverlayMessage(Component.translatable(MESSAGE_KEY));
        }
    }
}
