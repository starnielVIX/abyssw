package fr.abysse.village;

import java.util.Map;
import java.util.UUID;
import java.util.HashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

/**
 * The law of the living city. Hitting a dweller, killing one, breaking the city or taking from a
 * dweller's chest makes a player an outcast: three days per offence (six for a killing), Wither,
 * Slowness and Weakness at once, no talk and no barter, and the gatekeeper hunts them in the
 * city. Players in creative mode are not judged.
 */
public final class NarehateLaw {
    /** Ticks in a day. */
    static final long DAY = 24000L;

    enum Offence {
        HIT, THEFT, VANDALISM, MURDER
    }

    /** Items in the dweller's chest a player has open. */
    private static final Map<UUID, Integer> OPEN_CHESTS = new HashMap<>();

    private NarehateLaw() {
    }

    public static NarehateStanding standing(Player player) {
        return player.getData(NarehateCity.STANDING);
    }

    public static boolean outcast(Player player) {
        return standing(player).outcastUntil > player.level().getGameTime();
    }

    private static boolean judged(Player player) {
        return player instanceof ServerPlayer serverPlayer && !serverPlayer.isCreative() && !serverPlayer.isSpectator();
    }

    static void offence(ServerPlayer player, Offence offence) {
        NarehateStanding standing = standing(player);
        long now = player.level().getGameTime();
        // A flurry of blows, or of strokes of the pick, is one offence; a murder always counts.
        if (now - standing.lastOffence < 100 && offence != Offence.MURDER) {
            return;
        }
        standing.lastOffence = now;
        standing.offences++;
        long days = offence == Offence.MURDER ? 6 : 3;
        standing.outcastUntil = Math.max(standing.outcastUntil, now) + days * DAY;
        player.addEffect(new MobEffectInstance(MobEffects.WITHER, 300, 1));
        player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 600, 1));
        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 1200, 1));
        String kind = offence.name().toLowerCase(java.util.Locale.ROOT);
        player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("abysse.law." + kind).withStyle(ChatFormatting.DARK_RED)));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("abysse.law.outcast", days)));
        player.sendSystemMessage(Component.translatable("abysse.law." + kind + ".chat", days).withStyle(ChatFormatting.RED));
        player.level().playSound(null, player.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 2.0F, 0.6F);
        ServerLevel level = player.level();
        for (NarehateDweller dweller : level.getEntitiesOfClass(NarehateDweller.class, new AABB(player.blockPosition()).inflate(48.0))) {
            if (dweller.role() == fr.abysse.worldgen.shape.NarehateRole.FERROW) {
                dweller.setTarget(player);
            } else if (dweller.distanceTo(player) < 16.0F && !dweller.sleeping()) {
                dweller.gesture();
                player.sendSystemMessage(NarehateTalk.says(dweller, Component.translatable("abysse.law.shout." + dweller.getRandom().nextInt(3))));
            }
        }
    }

    // ------------------------------------------------------------------------------- events

    static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof NarehateDweller && event.getSource().getEntity() instanceof ServerPlayer player && judged(player)) {
            offence(player, Offence.HIT);
        }
    }

    static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof NarehateDweller dweller && dweller.level() instanceof ServerLevel level) {
            NarehateCity.died(level, dweller);
            if (event.getSource().getEntity() instanceof ServerPlayer player && judged(player)) {
                offence(player, Offence.MURDER);
            }
        }
    }

    static void onBreak(BreakBlockEvent event) {
        if (event.getLevel() instanceof ServerLevel level && judged(event.getPlayer())
                && NarehateCity.built(level, event.getPos())) {
            event.setCanceled(true);
            offence((ServerPlayer) event.getPlayer(), Offence.VANDALISM);
        }
    }

    private static Container dwellerChest(PlayerContainerEvent event) {
        if (event.getContainer() instanceof ChestMenu menu && menu.getContainer() instanceof BlockEntity chest
                && chest.getLevel() instanceof ServerLevel level && NarehateCity.dwellerChest(level, chest.getBlockPos())) {
            return menu.getContainer();
        }
        return null;
    }

    private static int count(Container container) {
        int n = 0;
        for (int i = 0; i < container.getContainerSize(); i++) {
            n += container.getItem(i).getCount();
        }
        return n;
    }

    static void onOpen(PlayerContainerEvent.Open event) {
        Container chest = dwellerChest(event);
        if (chest != null && judged(event.getEntity())) {
            OPEN_CHESTS.put(event.getEntity().getUUID(), count(chest));
        }
    }

    static void onClose(PlayerContainerEvent.Close event) {
        Integer before = OPEN_CHESTS.remove(event.getEntity().getUUID());
        Container chest = dwellerChest(event);
        if (before != null && chest != null && count(chest) < before && event.getEntity() instanceof ServerPlayer player) {
            offence(player, Offence.THEFT);
        }
    }
}
