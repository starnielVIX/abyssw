package fr.abysse.creature;

import java.util.EnumSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** What the flying creatures share: their navigation and a swooping melee attack. */
final class Flight {
    private Flight() {
    }

    static PathNavigation navigation(Mob mob, Level level) {
        FlyingPathNavigation navigation = new FlyingPathNavigation(mob, level);
        navigation.setCanOpenDoors(false);
        navigation.setCanFloat(true);
        return navigation;
    }

    /**
     * Flies at the target, strikes when it touches it, then pulls away upward and comes back: a flyer
     * never hovers in reach of a sword.
     */
    static final class SwoopGoal extends Goal {
        private final AbyssCreature flyer;
        private final double speed;
        private int retreat;
        private Vec3 away = Vec3.ZERO;

        SwoopGoal(AbyssCreature flyer, double speed) {
            this.flyer = flyer;
            this.speed = speed;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = flyer.getTarget();
            return target != null && target.isAlive();
        }

        @Override
        public void start() {
            retreat = 0;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity target = flyer.getTarget();
            if (target == null) {
                return;
            }
            flyer.getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (retreat > 0) {
                retreat--;
                flyer.getMoveControl().setWantedPosition(away.x, away.y, away.z, speed);
                return;
            }
            flyer.getMoveControl().setWantedPosition(target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), speed);
            if (flyer.getBoundingBox().inflate(0.5).intersects(target.getBoundingBox()) && flyer.level() instanceof ServerLevel level) {
                flyer.doHurtTarget(level, target);
                Vec3 from = flyer.position().subtract(target.position()).multiply(1, 0, 1);
                Vec3 side = from.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : from.normalize();
                away = target.position().add(side.scale(5.0)).add(0, 4.0 + flyer.getRandom().nextInt(3), 0);
                retreat = 25 + flyer.getRandom().nextInt(20);
            }
        }
    }
}
