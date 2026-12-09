package fr.abysse.creature;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

/**
 * Gravefin (layer 5, the Sea of Corpses): a long pale eyeless fish whose dorsal fin is a row of
 * flat grey plates, like a line of headstones cutting the water. Schools of one or two roam a few
 * metres under the surface. Whatever swims is found within seconds. Walkers on the ledges and the
 * walkway above the water are not safe either: when one stands within 10 blocks of where it lurks
 * under the surface, it leaps out in an arc and bites (6, no knockback) before falling back, every
 * 8–12 s. Out of the water it dries (1 damage a second) and flops back towards it.
 */
public class Gravefin extends AbyssCreature implements Enemy, SeaDweller {
    private static final double SWIM = 0.12;
    private static final double CHASE = 0.32;
    private static final int LEAP_TICKS = 14;
    private static final double LEAP_GRAVITY = 0.08;

    private @Nullable Vec3 wander;
    private int wanderFor;
    private @Nullable Vec3 ambush;
    private int ambushFor;
    private int leapCooldown = 100;
    private int biteCooldown;
    private boolean leaping;
    private boolean bitten;

    public Gravefin(EntityType<? extends Gravefin> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 30.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 6.0)
                .add(Attributes.ARMOR, 2.0)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    public String creature() {
        return "gravefin";
    }

    @Override
    protected boolean moving(boolean walking) {
        return true;
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public void travel(Vec3 input) {
        if (this.isInWater()) {
            this.move(MoverType.SELF, this.getDeltaMovement());
            this.setDeltaMovement(this.getDeltaMovement().scale(0.9));
        } else {
            super.travel(Vec3.ZERO);
        }
    }

    /** Y of the first block above the water column this fish is in (the air over the surface). */
    private int surface(ServerLevel level) {
        BlockPos.MutableBlockPos pos = this.blockPosition().mutable();
        for (int i = 0; i < 24 && !level.getFluidState(pos).isEmpty(); i++) {
            pos.move(0, 1, 0);
        }
        return pos.getY();
    }

    private void swimTowards(Vec3 point, double speed) {
        Vec3 to = point.subtract(this.position());
        if (to.lengthSqr() < 0.01) {
            return;
        }
        Vec3 want = to.normalize().scale(speed);
        this.setDeltaMovement(this.getDeltaMovement().lerp(want, 0.15));
    }

    private void face(Vec3 motion) {
        if (motion.horizontalDistanceSqr() > 1.0E-4) {
            float yaw = (float) (Mth.atan2(motion.z, motion.x) * Mth.RAD_TO_DEG) - 90.0F;
            this.setYRot(yaw);
            this.yBodyRot = yaw;
            this.yHeadRot = yaw;
        }
        this.setXRot((float) (-Mth.atan2(motion.y, motion.horizontalDistance()) * Mth.RAD_TO_DEG) * 0.6F);
    }

    /** A walker near the water within reach of a leap (once it has come up under the surface). */
    private @Nullable Player leapTarget(ServerLevel level, int surface) {
        Player nearest = null;
        double best = Double.MAX_VALUE;
        for (Player player : level.players()) {
            if (player.isCreative() || player.isSpectator() || player.isInWater()) {
                continue;
            }
            double dy = player.getY() - surface;
            double flat = player.position().subtract(this.position()).horizontalDistanceSqr();
            if (dy > -1.0 && dy < 10.0 && flat < 144.0 && flat < best) {
                nearest = player;
                best = flat;
            }
        }
        return nearest;
    }

    /** Whether the arc of a leap at the walker is clear of blocks, segment by segment, from the surface to its body. */
    private boolean clearArc(ServerLevel level, int surface, Vec3 start, Player player) {
        Vec3 velocity = leapVelocity(start, player);
        Vec3 at = start;
        for (int tick = 0; tick < LEAP_TICKS; tick++) {
            Vec3 next = at.add(velocity);
            velocity = velocity.add(0, -LEAP_GRAVITY, 0);
            if (next.y > surface) {
                Vec3 from = at.y < surface ? new Vec3(at.x, surface + 0.05, at.z) : at;
                if (level.clip(new ClipContext(from, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                        CollisionContext.empty())).getType() != HitResult.Type.MISS) {
                    return false;
                }
            }
            at = next;
        }
        return true;
    }

    /** The velocity that brings it onto the walker's body after LEAP_TICKS of free flight. */
    private static Vec3 leapVelocity(Vec3 start, Player walker) {
        Vec3 to = walker.position().add(0, walker.getBbHeight() * 0.5, 0).subtract(start);
        double t = LEAP_TICKS;
        return new Vec3(to.x / t, to.y / t + 0.5 * LEAP_GRAVITY * (t - 1), to.z / t);
    }

    /**
     * Where to come up for a leap at the walker: open water 3–5 blocks from it, under open air, from where the arc
     * is clear (never under the walker's own deck), the nearest such point to the fish.
     */
    private @Nullable Vec3 ambushPoint(ServerLevel level, int surface, Player walker) {
        Vec3 best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int ring = 3; ring <= 5; ring++) {
            for (int step = 0; step < 16; step++) {
                double angle = step * Math.PI / 8.0;
                Vec3 point = new Vec3(walker.getX() + Math.cos(angle) * ring, surface - 1.5, walker.getZ() + Math.sin(angle) * ring);
                double distance = point.distanceToSqr(this.position());
                if (distance >= bestDistance || level.getFluidState(BlockPos.containing(point)).isEmpty()
                        || !level.getFluidState(BlockPos.containing(point.x, surface, point.z)).isEmpty()
                        || !clearArc(level, surface, point, walker)) {
                    continue;
                }
                best = point;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** A swimmer in the sea within 32 blocks. */
    private @Nullable Player swimmer(ServerLevel level) {
        Player nearest = null;
        double best = 32.0 * 32.0;
        for (Player player : level.players()) {
            double distance = player.distanceToSqr(this);
            if (!player.isCreative() && !player.isSpectator() && player.isInWater() && distance < best) {
                nearest = player;
                best = distance;
            }
        }
        return nearest;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (leapCooldown > 0) {
            leapCooldown--;
        }
        if (biteCooldown > 0) {
            biteCooldown--;
        }
        if (leaping) {
            // In the air: one bite at whoever it meets, then back into the water.
            this.face(this.getDeltaMovement());
            if (!bitten) {
                for (Player player : level.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(0.8))) {
                    if (!player.isCreative() && !player.isSpectator()) {
                        act("attack");
                        this.playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.ATTACK), 1.2F, 1.0F);
                        player.hurtServer(level, devoured(), (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE));
                        bitten = true;
                        break;
                    }
                }
            }
            if (this.isInWater() && this.getDeltaMovement().y < 0.0) {
                leaping = false;
            }
            return;
        }
        if (!this.isInWater()) {
            // Stranded: it dries and flops towards the water.
            if (this.tickCount % 20 == 0) {
                this.hurtServer(level, this.damageSources().dryOut(), 1.0F);
                if (this.onGround()) {
                    this.setDeltaMovement((this.random.nextFloat() - 0.5F) * 0.4, 0.4, (this.random.nextFloat() - 0.5F) * 0.4);
                }
            }
            return;
        }
        int surface = surface(level);
        Player prey = swimmer(level);
        if (prey != null) {
            this.setTarget(prey);
            swimTowards(prey.position().add(0, 0.4, 0), CHASE);
            if (biteCooldown == 0 && this.distanceToSqr(prey) < 3.0) {
                doHurtTarget(level, prey);
                biteCooldown = 20;
            }
        } else {
            Player walker = leapCooldown == 0 ? leapTarget(level, surface) : null;
            if (walker != null) {
                // Comes up under open air a few blocks from the walker, then leaps when the arc is clear.
                if (ambush == null || --ambushFor <= 0) {
                    ambush = ambushPoint(level, surface, walker);
                    ambushFor = 20;
                }
                if (ambush != null) {
                    if (surface - this.getY() <= 4.0 && this.position().subtract(ambush).horizontalDistanceSqr() < 2.25
                            && clearArc(level, surface, this.position(), walker)) {
                        ambush = null;
                        leap(walker);
                        return;
                    }
                    swimTowards(ambush, CHASE);
                    this.face(this.getDeltaMovement());
                    return;
                }
            }
            if (wander == null || --wanderFor <= 0 || this.position().distanceToSqr(wander) < 2.0) {
                // Roam 2–12 blocks under the surface, near where it is.
                double y = surface - 2 - this.random.nextInt(11);
                wander = new Vec3(this.getX() + this.random.nextInt(33) - 16, y, this.getZ() + this.random.nextInt(33) - 16);
                wanderFor = 80 + this.random.nextInt(80);
            }
            BlockPos at = BlockPos.containing(wander);
            if (level.getFluidState(at).isEmpty()) {
                wander = null;
            } else {
                swimTowards(wander, SWIM);
            }
        }
        this.face(this.getDeltaMovement());
    }

    /** Out of the water in an arc that comes down on the walker. */
    private void leap(Player walker) {
        this.setDeltaMovement(leapVelocity(this.position(), walker));
        leaping = true;
        bitten = false;
        leapCooldown = 160 + this.random.nextInt(80);
        act("special");
        specialSound(1.5F);
    }
}
