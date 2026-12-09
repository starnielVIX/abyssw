package fr.abysse.descent;

import fr.abysse.Abysse;
import fr.abysse.config.AbysseConfig;
import fr.abysse.elevator.ElevatorCabin;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.level.ExplosionKnockbackEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Inside the Abyss nothing lets a player skip the descent: elytra, slow falling, levitation,
 * ender pearls, chorus fruit, wind charges (and any explosion knockback), riptide, flying mounts
 * and attribute-based modded flight have no effect. Creative and spectator players are exempt,
 * and the sky above the hole stays free.
 *
 * <p>Gliding and creative flight are disabled with NeoForge's boolean flight attributes (a
 * "multiply total by 0" modifier), which are synced to the client: the client then refuses to
 * glide by itself, and both sides know the player is grounded (used for riptide, whose push is
 * computed on the client).
 */
public final class AbyssFlight {
    public static final String MESSAGE_KEY = "abysse.flight.blocked";
    /** Modifier forcing the flight attributes off while a player is in the Abyss. */
    public static final Identifier NO_FLIGHT = Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "abyss_no_flight");

    private static final AttributeModifier GROUNDED = new AttributeModifier(NO_FLIGHT, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    private AbyssFlight() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, AbyssFlight::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(MobEffectEvent.Applicable.class, AbyssFlight::onEffectApplicable);
        NeoForge.EVENT_BUS.addListener(LivingEntityUseItemEvent.Stop.class, AbyssFlight::onUseItemStop);
        NeoForge.EVENT_BUS.addListener(EntityTeleportEvent.EnderPearl.class, AbyssFlight::onEnderPearl);
        NeoForge.EVENT_BUS.addListener(EntityTeleportEvent.ItemConsumption.class, AbyssFlight::onItemTeleport);
        NeoForge.EVENT_BUS.addListener(ExplosionKnockbackEvent.class, AbyssFlight::onExplosionKnockback);
    }

    /** Whether flight is currently forbidden to this player (true on both sides). */
    public static boolean isGrounded(Player player) {
        AttributeInstance gliding = player.getAttribute(NeoForgeMod.GLIDING_FLIGHT);
        return gliding != null && gliding.hasModifier(NO_FLIGHT);
    }

    /** Whether the rules forbid flight to this player at its current position (server only). */
    private static boolean mustBeGrounded(Player player) {
        return !AbysseConfig.FLIGHT_ALLOWED.getAsBoolean() && AbyssZone.appliesTo(player);
    }

    private static void warn(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.sendOverlayMessage(Component.translatable(MESSAGE_KEY));
        }
    }

    private static void setModifier(Player player, Holder<Attribute> attribute, boolean grounded) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        if (grounded && !instance.hasModifier(NO_FLIGHT)) {
            instance.addTransientModifier(GROUNDED);
        } else if (!grounded && instance.hasModifier(NO_FLIGHT)) {
            instance.removeModifier(NO_FLIGHT);
        }
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        boolean grounded = mustBeGrounded(player);
        setModifier(player, NeoForgeMod.GLIDING_FLIGHT, grounded);
        setModifier(player, NeoForgeMod.CREATIVE_FLIGHT, grounded);
        if (!grounded) {
            return;
        }
        if (player.isFallFlying()) {
            player.stopFallFlying();
            warn(player);
        }
        if (player.getAbilities().flying) {
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
            warn(player);
        }
        if (player.hasEffect(MobEffects.SLOW_FALLING) || player.hasEffect(MobEffects.LEVITATION)) {
            player.removeEffect(MobEffects.SLOW_FALLING);
            player.removeEffect(MobEffects.LEVITATION);
            warn(player);
        }
        Entity mount = player.getRootVehicle();
        if (mount != player && isFlyingMount(mount)) {
            player.stopRiding();
            warn(player);
        }
    }

    /** Mounts that do not fall: happy ghasts and any modded mount without gravity (the elevator cabin excepted). */
    private static boolean isFlyingMount(Entity mount) {
        if (mount instanceof ElevatorCabin) {
            return false;
        }
        return mount instanceof HappyGhast || mount.isNoGravity() || mount.getGravity() <= 0.0;
    }

    private static void onEffectApplicable(MobEffectEvent.Applicable event) {
        Holder<MobEffect> effect = event.getEffectInstance().getEffect();
        if ((effect.is(MobEffects.SLOW_FALLING) || effect.is(MobEffects.LEVITATION))
                && event.getEntity() instanceof Player player && isGrounded(player)) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }

    /** Riptide pushes the player when the trident is released: in the Abyss the release does nothing. */
    private static void onUseItemStop(LivingEntityUseItemEvent.Stop event) {
        if (event.getEntity() instanceof Player player && isGrounded(player)
                && EnchantmentHelper.getTridentSpinAttackStrength(event.getItem(), player) > 0.0F) {
            event.setCanceled(true);
            warn(player);
        }
    }

    private static void onEnderPearl(EntityTeleportEvent.EnderPearl event) {
        ServerPlayer player = event.getPlayer();
        boolean targetInAbyss = !player.isCreative() && !player.isSpectator() && !AbysseConfig.FLIGHT_ALLOWED.getAsBoolean()
                && AbyssZone.contains(player.level(), event.getTargetX(), event.getTargetY(), event.getTargetZ());
        if (mustBeGrounded(player) || targetInAbyss) {
            event.setCanceled(true);
            warn(player);
        }
    }

    private static void onItemTeleport(EntityTeleportEvent.ItemConsumption event) {
        if (event.getEntityLiving() instanceof Player player && mustBeGrounded(player)) {
            event.setCanceled(true);
            warn(player);
        }
    }

    private static void onExplosionKnockback(ExplosionKnockbackEvent event) {
        if (event.getAffectedEntity() instanceof Player player && mustBeGrounded(player)) {
            event.setKnockbackVelocity(Vec3.ZERO);
        }
    }
}
