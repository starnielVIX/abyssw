package fr.abysse.descent;

import fr.abysse.Abysse;
import fr.abysse.creature.Madokajack;
import fr.abysse.gear.ExplorerGear;
import fr.abysse.worldgen.AbyssWorld;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * The central shaft is deadly (see {@link FreeFall}): beyond 40 blocks of free fall, gusts throw
 * the player against the walls and nothing softens the landing; beyond 120 blocks a flying
 * predator of the Abyss carries the player away. The predator is heard, its shadow darkens the
 * screen, and a madokajack rises out of the dark beside the player.
 */
public final class AbyssShaft {
    public static final ResourceKey<DamageType> IMPACT = key("shaft_impact");
    public static final ResourceKey<DamageType> GUST = key("gust");
    public static final ResourceKey<DamageType> SNATCHED = key("snatched");

    /** Within this distance of the wall a gust throws the player against it. */
    private static final double WALL_REACH = 48.0;
    private static final float GUST_DAMAGE = 3.0F;
    /** Ticks during which stillness after a dimension change is not a landing. */
    private static final int SETTLE_TICKS = 60;

    private static final Map<UUID, State> STATES = new ConcurrentHashMap<>();

    private static final class State {
        final FreeFall fall;
        ResourceKey<Level> dimension;
        int settle;

        State(FreeFall fall, ResourceKey<Level> dimension) {
            this.fall = fall;
            this.dimension = dimension;
        }
    }

    private AbyssShaft() {
    }

    private static ResourceKey<DamageType> key(String path) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(Abysse.MOD_ID, path));
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, AbyssShaft::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, event -> STATES.remove(event.getEntity().getUUID()));
    }

    /** Current free-fall height of a player, for {@code /abysse info} (0 when not falling). */
    public static double fallHeight(ServerPlayer player) {
        State state = STATES.get(player.getUUID());
        return state == null ? 0.0 : state.fall.height();
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        if (!AbyssZone.appliesTo(player) || !player.isAlive()) {
            State state = STATES.get(player.getUUID());
            if (state != null) {
                state.fall.reset();
            }
            return;
        }
        RandomSource random = player.getRandom();
        State state = STATES.computeIfAbsent(player.getUUID(), id -> new State(new FreeFall(random.nextDouble()), level.dimension()));
        if (state.dimension != level.dimension()) {
            state.dimension = level.dimension();
            state.settle = SETTLE_TICKS;
        } else if (state.settle > 0) {
            state.settle--;
        }
        boolean held = player.onGround() || player.isInLiquid() || player.onClimbable() || player.isPassenger()
                || player.isInPowderSnow || player.getAbilities().flying || ExplorerGear.supported(player);
        double depth = AbyssZone.depth(level, player.getY());
        FreeFall.Event fallEvent = state.fall.tick(depth, held, state.settle > 0, 12 + random.nextInt(16));
        switch (fallEvent) {
            case NONE -> {
            }
            case FALLING -> player.resetFallDistance();
            case GUST -> {
                player.resetFallDistance();
                gust(level, player, random);
            }
            case PREDATOR_NEAR -> {
                player.resetFallDistance();
                level.playSound(null, player.getX(), player.getY() - 12.0, player.getZ(), SoundEvents.PHANTOM_SWOOP, SoundSource.HOSTILE, 3.0F, 0.45F);
                level.playSound(null, player.getX(), player.getY() - 8.0, player.getZ(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.HOSTILE, 2.0F, 0.6F);
                player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0, false, false));
                // The predator itself: a madokajack rises out of the dark beside the falling player.
                Madokajack.rise(level, player);
            }
            case SNATCHED -> {
                level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PHANTOM_BITE, SoundSource.HOSTILE, 3.0F, 0.4F);
                level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 1.5F, 1.6F);
                player.hurtServer(level, level.damageSources().source(SNATCHED), Float.MAX_VALUE);
                // A totem or another mod could still have saved the player: the predator keeps it.
                if (player.isAlive()) {
                    player.kill(level);
                }
            }
            case IMPACT -> {
                player.resetFallDistance();
                player.hurtServer(level, level.damageSources().source(IMPACT), (float) state.fall.impactDamage());
            }
        }
    }

    /** A gust: pushed sideways, towards the wall when it is near, and hurt if it hits the wall. */
    private static void gust(ServerLevel level, ServerPlayer player, RandomSource random) {
        AbyssWorld world = AbyssZone.world(level.getServer());
        double angle = random.nextDouble() * Math.PI * 2.0;
        double dx = Math.cos(angle);
        double dz = Math.sin(angle);
        boolean nearWall = false;
        if (world != null) {
            int depth = (int) Math.floor(AbyssZone.depth(level, player.getY()));
            double cx = world.location().centerX() + 0.5;
            double cz = world.location().centerZ() + 0.5;
            double rx = player.getX() - cx;
            double rz = player.getZ() - cz;
            double r = Math.sqrt(rx * rx + rz * rz);
            if (r > 1.0 && r > world.shape().voidRadius(depth) - WALL_REACH) {
                dx = rx / r;
                dz = rz / r;
                nearWall = true;
            }
        }
        double strength = 0.9 + random.nextDouble() * 0.7;
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(dx * strength, Math.max(motion.y, -0.6), dz * strength);
        player.syncVelocity = true;
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BREEZE_WIND_CHARGE_BURST, SoundSource.AMBIENT, 1.2F, 0.5F + random.nextFloat() * 0.2F);
        if (nearWall && touchesWall(level, player, dx, dz)) {
            player.hurtServer(level, level.damageSources().source(GUST), GUST_DAMAGE);
        }
    }

    /** Whether rock lies within 2.5 blocks of the player in the gust direction. */
    private static boolean touchesWall(ServerLevel level, ServerPlayer player, double dx, double dz) {
        for (double step = 0.5; step <= 2.5; step += 0.5) {
            BlockPos pos = BlockPos.containing(player.getX() + dx * step, player.getY() + 0.5, player.getZ() + dz * step);
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                return true;
            }
        }
        return false;
    }
}
