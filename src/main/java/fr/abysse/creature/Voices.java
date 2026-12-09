package fr.abysse.creature;

import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.ServerChatEvent;
import org.jspecify.annotations.Nullable;

/**
 * What the Corpse-Weepers overhear: the last words said in the chat inside the Abyss, with who said
 * them and where. Kept in memory only (a voice heard before a restart is forgotten).
 */
final class Voices {
    record Heard(String name, String text, ResourceKey<Level> dimension, Vec3 where, long time) {
    }

    private static final int KEPT = 32;
    private static final Deque<Heard> HEARD = new ArrayDeque<>();

    private Voices() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(ServerChatEvent.class, event -> {
            ServerPlayer player = event.getPlayer();
            if (fr.abysse.descent.AbyssZone.contains(player.level(), player.getX(), player.getY(), player.getZ())) {
                synchronized (HEARD) {
                    HEARD.addFirst(new Heard(player.getGameProfile().name(), event.getRawText(), player.level().dimension(),
                            player.position(), player.level().getGameTime()));
                    while (HEARD.size() > KEPT) {
                        HEARD.removeLast();
                    }
                }
            }
        });
    }

    /** Something said within {@code range} blocks of {@code where}, at random among the last ones; null if none. */
    static @Nullable Heard near(Level level, Vec3 where, double range, net.minecraft.util.RandomSource random) {
        synchronized (HEARD) {
            Heard[] found = HEARD.stream().filter(h -> h.dimension() == level.dimension() && h.where().distanceTo(where) < range)
                    .toArray(Heard[]::new);
            return found.length == 0 ? null : found[random.nextInt(found.length)];
        }
    }
}
