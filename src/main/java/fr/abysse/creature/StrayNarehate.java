package fr.abysse.creature;

import fr.abysse.curse.AbyssCurse;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Stray Narehate (layer 6, the ruined city): explorers the curse of the sixth layer bent into another
 * shape, who never found the living city. They wander the ruins in small bands, harmless while left
 * alone. Strike one and every stray within 16 blocks turns on the striker; they calm down 30 s after
 * the last blow. Now and then one mutters to whoever stands near: a walker who is a Narehate too
 * understands the words, anyone else only hears a broken voice.
 */
public class StrayNarehate extends AbyssCreature {
    private static final double RALLY = 16.0;
    private static final int ANGER = 600;
    /** Lines a stray can say (lang keys abysse.stray_narehate.say.N). */
    private static final int LINES = 6;

    private int anger;
    private int mutterIn = 200;

    public StrayNarehate(EntityType<? extends StrayNarehate> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 34.0)
                .add(Attributes.MOVEMENT_SPEED, 0.26)
                .add(Attributes.ATTACK_DAMAGE, 6.0)
                .add(Attributes.ARMOR, 2.0)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    @Override
    public String creature() {
        return "stray_narehate";
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2, true));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.7));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && this.isAlive() && source.getEntity() instanceof LivingEntity attacker && !(attacker instanceof StrayNarehate)
                && !(attacker instanceof Player player && (player.isCreative() || player.isSpectator()))) {
            // The whole band turns on whoever struck one of them.
            act("special");
            specialSound(1.6F);
            for (StrayNarehate other : level.getEntitiesOfClass(StrayNarehate.class, this.getBoundingBox().inflate(RALLY))) {
                other.setTarget(attacker);
                other.anger = ANGER;
            }
        }
        return hurt;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (anger > 0) {
            LivingEntity target = this.getTarget();
            if (--anger == 0 || target == null || !target.isAlive()
                    || (target instanceof Player player && (player.isCreative() || player.isSpectator()))) {
                anger = 0;
                this.setTarget(null);
            }
        } else if (this.getTarget() != null) {
            // Only anger makes a stray hunt.
            this.setTarget(null);
        }
        if (anger == 0 && --mutterIn <= 0) {
            mutterIn = 500 + this.random.nextInt(400);
            ServerPlayer near = null;
            for (ServerPlayer player : level.players()) {
                if (!player.isSpectator() && player.distanceToSqr(this) < 64.0) {
                    near = player;
                    break;
                }
            }
            if (near != null) {
                mutter(near);
            }
        }
    }

    /** A line for a fellow Narehate, a broken voice for anyone else. */
    private void mutter(ServerPlayer player) {
        this.playAmbientSound();
        Component line = AbyssCurse.of(player).narehate()
                ? Component.translatable("abysse.stray_narehate.voice", Component.translatable("abysse.stray_narehate.say." + this.random.nextInt(LINES)))
                : Component.translatable("abysse.stray_narehate.garbled");
        player.sendSystemMessage(line.copy().withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }
}
