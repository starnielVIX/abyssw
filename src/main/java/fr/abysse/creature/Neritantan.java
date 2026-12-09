package fr.abysse.creature;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * Neritantan (layers 3 and 7): a small peaceful rodent of the ledges with huge ears and a long
 * curled tail. It harms nobody and keeps away from walkers. Its ears are its worth: when a hunting
 * creature comes within 20 blocks it stands up and shrieks, and every neritantan around flees
 * from it. A walker who hears that cry knows something is near. Good to eat.
 */
public class Neritantan extends AbyssCreature {
    private static final double HEARING = 20.0;
    private int alarmCooldown;

    public Neritantan(EntityType<? extends Neritantan> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 6.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override
    public String creature() {
        return "neritantan";
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new PanicGoal(this, 1.7));
        this.goalSelector.addGoal(2, new AvoidEntityGoal<>(this, AbyssCreature.class, creature -> creature instanceof Enemy,
                (float) HEARING, 1.3, 1.7, creature -> true));
        this.goalSelector.addGoal(3, new AvoidEntityGoal<>(this, Player.class, 7.0F, 1.1, 1.5));
        this.goalSelector.addGoal(4, new RandomStrollGoal(this, 0.8));
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 10.0F));
        this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (alarmCooldown > 0) {
            alarmCooldown--;
            return;
        }
        if (this.tickCount % 10 != 0) {
            return;
        }
        AABB around = this.getBoundingBox().inflate(HEARING);
        if (level.getEntitiesOfClass(AbyssCreature.class, around, creature -> creature instanceof Enemy && creature.isAlive()).isEmpty()) {
            return;
        }
        // The alarm: one cry for the whole group, then they all run.
        act("special");
        specialSound(2.5F);
        for (Neritantan other : level.getEntitiesOfClass(Neritantan.class, this.getBoundingBox().inflate(12.0))) {
            other.alarmCooldown = 160 + other.getRandom().nextInt(80);
        }
    }
}
