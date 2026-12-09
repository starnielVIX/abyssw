package fr.abysse.creature;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.util.GeckoLibUtil;
import fr.abysse.Abysse;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * A creature of the Abyss: GeckoLib body (animations idle, move, attack, special), its own sounds,
 * and its own mechanic in the subclass. Ordinary creatures leave when no player is near; bosses
 * ({@link AbyssBoss}) stay for their encounter.
 */
public abstract class AbyssCreature extends PathfinderMob implements GeoEntity {
    static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    static final RawAnimation MOVE = RawAnimation.begin().thenLoop("move");
    static final RawAnimation ATTACK = RawAnimation.begin().thenPlay("attack");
    static final RawAnimation SPECIAL = RawAnimation.begin().thenPlay("special");
    /** Damage dealt while holding or feeding on a prey: no knockback (it would throw the prey off a ledge). */
    static final ResourceKey<DamageType> DEVOURED = ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "devoured"));

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    protected AbyssCreature(EntityType<? extends AbyssCreature> type, Level level) {
        super(type, level);
    }

    /** Name of the creature: model, texture, animations, sounds and lang keys. */
    public abstract String creature();

    /** Plays the attack or special animation on every client that sees the creature. */
    protected void act(String animation) {
        this.triggerAnim("action", animation);
    }

    /** Whether the looping animation is the movement one (flyers in the air always move). */
    protected boolean moving(boolean walking) {
        return walking;
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        act("attack");
        boolean hit = super.doHurtTarget(level, target);
        if (hit) {
            this.playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.ATTACK), 1.0F, this.getVoicePitch());
        }
        return hit;
    }

    /** Damage of a creature feeding on its prey, without knockback. */
    protected DamageSource devoured() {
        return this.damageSources().source(DEVOURED, this);
    }

    /** Plays the special sound of the creature (its mechanic). */
    protected void specialSound(float volume) {
        this.playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.SPECIAL), volume, this.getVoicePitch());
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return CreatureSounds.get(creature(), CreatureSounds.Kind.AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return CreatureSounds.get(creature(), CreatureSounds.Kind.HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return CreatureSounds.get(creature(), CreatureSounds.Kind.DEATH);
    }

    @Override
    public boolean removeWhenFarAway(double distanceSqr) {
        return true;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<AbyssCreature>("main", 4,
                test -> test.setAndContinue(test.animatable().moving(test.isMoving()) ? MOVE : IDLE)));
        controllers.add(new AnimationController<AbyssCreature>("action", 2, test -> com.geckolib.animation.object.PlayState.STOP)
                .triggerableAnim("attack", ATTACK).triggerableAnim("special", SPECIAL));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
