package fr.abysse.descent;

import fr.abysse.Abysse;
import fr.abysse.creature.SeaDweller;
import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.worldgen.AbyssWorld;
import fr.abysse.worldgen.shape.AbyssShape;
import fr.abysse.worldgen.shape.IdoFront;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Rules of the Sea of Corpses. The water hides creatures (their bodies come with phase 7):
 * whatever swims in it is brushed, then seized and dragged to the bottom, dead in less than ten
 * seconds whatever it wears or drinks; boats are pulled under; blocks put on or in the water
 * are torn away; the floor and the walls under the surface cannot be broken, nor the Ido Front.
 */
public final class SeaRules {
    public static final ResourceKey<DamageType> DRAGGED = ResourceKey.create(Registries.DAMAGE_TYPE,
            Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "dragged_under"));

    /** Ticks in the water before something brushes past. */
    static final int BRUSH = 20;
    /** Ticks in the water before the creatures seize. */
    static final int SEIZE = 40;
    /** Ticks in the water at which the seized body is gone, whatever happened in between (9 s). */
    static final int DEATH = 180;
    /** Ticks out of the water that make the creatures lose a body they had not seized yet. */
    static final int FORGET = 10;
    /** Ticks a boat lasts on the sea. */
    static final int BOAT = 60;
    /** Delay before a block put on or in the water is torn away. */
    static final int TEAR_MIN = 15;
    static final int TEAR_SPREAD = 30;

    private static final class Grip {
        int inWater;
        int outOfWater;
    }

    private static final Map<Entity, Grip> GRIPS = new WeakHashMap<>();
    private static final Map<ServerLevel, List<long[]>> TORN = new WeakHashMap<>();

    private SeaRules() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EntityTickEvent.Post.class, SeaRules::onEntityTick);
        NeoForge.EVENT_BUS.addListener(LevelTickEvent.Post.class, SeaRules::onLevelTick);
        NeoForge.EVENT_BUS.addListener(BlockEvent.EntityPlaceEvent.class, SeaRules::onPlace);
        NeoForge.EVENT_BUS.addListener(BlockEvent.FluidPlaceBlockEvent.class, SeaRules::onFluidPlace);
        NeoForge.EVENT_BUS.addListener(BreakBlockEvent.class, SeaRules::onBreak);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.BreakSpeed.class, SeaRules::onBreakSpeed);
        NeoForge.EVENT_BUS.addListener(ExplosionEvent.Detonate.class, SeaRules::onExplosion);
    }

    /** Segment of a level that can hold the sea, or null. */
    private static AbyssSegment segment(Level level) {
        AbyssSegment segment = AbyssDimensions.segmentOf(level.dimension());
        if (segment == null) {
            return null;
        }
        int top = segment.toDepth(level.getMaxY());
        int bottom = segment.toDepth(level.getMinY());
        return top <= AbyssShape.SEA_FLOOR_BOTTOM && bottom >= AbyssShape.SEA_SURFACE ? segment : null;
    }

    /** Whether a position (feet) is in the sea: the water between the surface and the floor, inside the shell. */
    private static boolean inSea(AbyssWorld world, double x, double d, double z) {
        if (d < AbyssShape.SEA_SURFACE - 0.6 || d >= AbyssShape.SEA_FLOOR) {
            return false;
        }
        AbyssShape shape = world.shape();
        int depth = (int) Math.floor(Math.max(d, AbyssShape.SEA_SURFACE));
        return shape.location().distance(x, z) < shape.shellRadius(depth);
    }

    // ------------------------------------------------------------------- swimmers and boats

    private static void onEntityTick(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level) || !entity.isAlive()) {
            return;
        }
        boolean living = entity instanceof LivingEntity;
        if ((!living && !(entity instanceof AbstractBoat)) || entity instanceof SeaDweller) {
            // The creatures of the sea are what drags; the sea does not drag them.
            return;
        }
        AbyssSegment segment = segment(level);
        if (segment == null) {
            return;
        }
        AbyssWorld world = AbyssZone.world(level.getServer());
        if (world == null) {
            return;
        }
        if (entity instanceof Player player && (player.isCreative() || player.isSpectator())) {
            GRIPS.remove(entity);
            return;
        }
        boolean wet = entity.isInWater() && inSea(world, entity.getX(), segment.toDepth(entity.getY()), entity.getZ());
        Grip grip = GRIPS.get(entity);
        if (!wet) {
            if (grip != null && ++grip.outOfWater > FORGET && grip.inWater < SEIZE) {
                GRIPS.remove(entity);
            } else if (grip != null && grip.inWater >= SEIZE && entity instanceof LivingEntity body) {
                // Seized: out of the water is not out of reach.
                grip.inWater++;
                drag(level, body, grip.inWater);
            }
            return;
        }
        if (grip == null) {
            grip = new Grip();
            GRIPS.put(entity, grip);
        }
        grip.outOfWater = 0;
        grip.inWater++;
        if (entity instanceof AbstractBoat boat) {
            sink(level, boat, grip.inWater);
        } else {
            drag(level, (LivingEntity) entity, grip.inWater);
        }
    }

    private static void drag(ServerLevel level, LivingEntity body, int ticks) {
        if (ticks == BRUSH) {
            level.playSound(null, body.getX(), body.getY() - 3.0, body.getZ(), SoundEvents.ELDER_GUARDIAN_AMBIENT, SoundSource.HOSTILE, 1.5F, 0.5F);
            if (body instanceof ServerPlayer player) {
                player.sendOverlayMessage(Component.translatable("abysse.sea.brush"));
            }
        }
        if (ticks < SEIZE) {
            return;
        }
        if (ticks == SEIZE) {
            level.playSound(null, body.getX(), body.getY(), body.getZ(), SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.HOSTILE, 1.2F, 0.6F);
            if (body instanceof ServerPlayer player) {
                player.sendOverlayMessage(Component.translatable("abysse.sea.seized"));
            }
        }
        // Pulled down, held still.
        Vec3 motion = body.getDeltaMovement();
        body.setDeltaMovement(motion.x * 0.2, Math.min(motion.y, -0.45), motion.z * 0.2);
        if (body instanceof ServerPlayer player) {
            player.syncVelocity = true;
        } else {
            body.needsSync = true;
        }
        body.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false));
        if (ticks % 4 == 0) {
            level.sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, body.getX(), body.getY() + 0.5, body.getZ(), 12, 0.6, 0.8, 0.6, 0.1);
        }
        if (ticks % 20 == 0) {
            level.playSound(null, body.getX(), body.getY(), body.getZ(), SoundEvents.CONDUIT_ATTACK_TARGET, SoundSource.HOSTILE, 1.4F, 0.5F);
            body.hurtServer(level, level.damageSources().source(DRAGGED), 2.0F + (ticks - SEIZE) / 10.0F);
        }
        if (ticks >= DEATH && body.isAlive()) {
            body.hurtServer(level, level.damageSources().source(DRAGGED), Float.MAX_VALUE);
        }
    }

    private static void sink(ServerLevel level, AbstractBoat boat, int ticks) {
        if (ticks == BOAT / 2) {
            level.playSound(null, boat.getX(), boat.getY(), boat.getZ(), SoundEvents.WOOD_BREAK, SoundSource.NEUTRAL, 1.2F, 0.5F);
        }
        if (ticks < BOAT) {
            return;
        }
        level.playSound(null, boat.getX(), boat.getY(), boat.getZ(), SoundEvents.GENERIC_SPLASH, SoundSource.NEUTRAL, 1.5F, 0.6F);
        level.sendParticles(ParticleTypes.SPLASH, boat.getX(), boat.getY() + 0.5, boat.getZ(), 40, 1.0, 0.2, 1.0, 0.2);
        for (Entity passenger : boat.getPassengers()) {
            if (passenger instanceof ServerPlayer player) {
                player.sendOverlayMessage(Component.translatable("abysse.sea.boat"));
            }
        }
        boat.ejectPassengers();
        boat.discard();
        GRIPS.remove(boat);
    }

    // -------------------------------------------------------------------------------- blocks

    /** Whether the sea tears a block put at this position: in the water, or right on its surface. */
    private static boolean onTheWater(ServerLevel level, AbyssSegment segment, AbyssWorld world, BlockPos pos, BlockState replaced) {
        int d = segment.toDepth(pos.getY());
        if (d < AbyssShape.SEA_SURFACE - 1 || d >= AbyssShape.SEA_FLOOR) {
            return false;
        }
        if (world.shape().routes().front().at(pos.getX(), d, pos.getZ()) != IdoFront.Part.NONE) {
            return false;
        }
        if (!inSea(world, pos.getX() + 0.5, Math.max(d, AbyssShape.SEA_SURFACE), pos.getZ() + 0.5)) {
            return false;
        }
        if (d >= AbyssShape.SEA_SURFACE) {
            return !replaced.getFluidState().isEmpty() || level.getFluidState(pos.below()).isSource();
        }
        return level.getFluidState(pos.below()).isSource();
    }

    private static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            schedule(level, event.getPos(), event.getBlockSnapshot().getState());
        }
    }

    private static void onFluidPlace(BlockEvent.FluidPlaceBlockEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            schedule(level, event.getPos(), event.getOriginalState());
        }
    }

    private static void schedule(ServerLevel level, BlockPos pos, BlockState replaced) {
        AbyssSegment segment = segment(level);
        AbyssWorld world = segment == null ? null : AbyssZone.world(level.getServer());
        if (world == null || !onTheWater(level, segment, world, pos, replaced)) {
            return;
        }
        long due = level.getGameTime() + TEAR_MIN + level.getRandom().nextInt(TEAR_SPREAD);
        TORN.computeIfAbsent(level, k -> new ArrayList<>()).add(new long[] {pos.asLong(), due});
    }

    private static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        List<long[]> torn = TORN.get(level);
        if (torn == null || torn.isEmpty()) {
            return;
        }
        AbyssSegment segment = segment(level);
        long now = level.getGameTime();
        for (Iterator<long[]> it = torn.iterator(); it.hasNext(); ) {
            long[] entry = it.next();
            if (entry[1] > now) {
                continue;
            }
            it.remove();
            BlockPos pos = BlockPos.of(entry[0]);
            if (segment == null || !level.isLoaded(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.is(Blocks.WATER)) {
                continue;
            }
            boolean under = segment.toDepth(pos.getY()) >= AbyssShape.SEA_SURFACE;
            level.levelEvent(2001, pos, Block.getId(state));
            level.setBlock(pos, under ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
            level.playSound(null, pos, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 1.0F, 0.5F);
            level.sendParticles(ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 20, 0.5, 0.2, 0.5, 0.1);
        }
    }

    /**
     * Whether a block cannot be broken: anything in the water or the rock floor of the sea
     * (walls and floor under the surface, down to layer 6) and the solid parts of the Ido Front.
     */
    public static boolean unbreakable(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) {
            return false;
        }
        AbyssSegment segment = segment(level);
        if (segment == null) {
            return false;
        }
        AbyssWorld world = AbyssZone.world(server.getServer());
        if (world == null) {
            return false;
        }
        int d = segment.toDepth(pos.getY());
        if (world.shape().routes().front().protects(pos.getX(), d, pos.getZ())) {
            return true;
        }
        if (d < AbyssShape.SEA_SURFACE || d >= AbyssShape.SEA_FLOOR_BOTTOM) {
            return false;
        }
        for (long[] entry : TORN.getOrDefault(server, List.of())) {
            if (entry[0] == pos.asLong()) {
                return false;
            }
        }
        return world.shape().location().distance(pos.getX() + 0.5, pos.getZ() + 0.5) < world.shape().shellRadius(d);
    }

    private static void onBreak(BreakBlockEvent event) {
        if (unbreakable(event.getPlayer().level(), event.getPos())) {
            event.setCanceled(true);
            event.setNotifyClient(true);
            if (event.getPlayer() instanceof ServerPlayer player) {
                player.sendOverlayMessage(Component.translatable("abysse.sea.unbreakable"));
            }
        }
    }

    private static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        event.getPosition().filter(pos -> unbreakable(player.level(), pos)).ifPresent(pos -> event.setNewSpeed(0.0F));
    }

    private static void onExplosion(ExplosionEvent.Detonate event) {
        event.getAffectedBlocks().removeIf(pos -> unbreakable(event.getLevel(), pos));
    }
}
