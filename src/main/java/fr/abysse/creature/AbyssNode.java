package fr.abysse.creature;

import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A node of the Heart of the Abyss: a pillar of black flesh and crystal rooted in the floor, tied to
 * the Heart by a thread of light. While one node stands, the Heart cannot be hurt. A node does not
 * move; every 4 s it looses a shard of shadow at the nearest walker within 24 blocks it can see. It
 * withers when its Heart is gone.
 */
public class AbyssNode extends AbyssCreature implements Enemy {
    private @Nullable UUID heart;
    private int shootIn = 60;
    private int orphaned;

    public AbyssNode(EntityType<? extends AbyssNode> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.MOVEMENT_SPEED, 0.0)
                .add(Attributes.ARMOR, 4.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    public String creature() {
        return "abyss_node";
    }

    void bind(AbyssHeart owner) {
        this.heart = owner.getUUID();
    }

    boolean boundTo(AbyssHeart owner) {
        return owner.getUUID().equals(heart);
    }

    @Override
    protected boolean moving(boolean walking) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(Entity entity) {
    }

    @Override
    public void travel(Vec3 input) {
        super.travel(Vec3.ZERO);
    }

    @Override
    public boolean removeWhenFarAway(double distanceSqr) {
        return false;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        Entity owner = heart == null ? null : level.getEntity(heart);
        if (!(owner instanceof AbyssHeart living) || !living.isAlive()) {
            if (++orphaned > 100) {
                level.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 1.5, this.getZ(), 20, 0.3, 1.0, 0.3, 0.02);
                this.discard();
            }
            return;
        }
        orphaned = 0;
        if (this.tickCount % 4 == 0) {
            // The thread of light to the Heart.
            Vec3 from = this.position().add(0, this.getBbHeight(), 0);
            Vec3 to = living.position().add(0, living.getBbHeight() * 0.5, 0);
            int steps = (int) Math.min(40, from.distanceTo(to));
            int k = (this.tickCount / 4) % Math.max(1, steps);
            Vec3 at = from.lerp(to, k / (double) Math.max(1, steps));
            level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
        if (--shootIn > 0) {
            return;
        }
        shootIn = 80;
        ServerPlayer nearest = null;
        double best = 24.0 * 24.0;
        for (ServerPlayer player : level.players()) {
            double distance = player.distanceToSqr(this);
            if (!player.isCreative() && !player.isSpectator() && distance < best && this.hasLineOfSight(player)) {
                nearest = player;
                best = distance;
            }
        }
        if (nearest != null) {
            act("attack");
            CreatureProjectile.throwAt(this, nearest, Items.ECHO_SHARD, 1.2F, 2.0F);
            this.playSound(CreatureSounds.get(creature(), CreatureSounds.Kind.ATTACK), 1.0F, this.getVoicePitch());
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (heart != null) {
            output.store("heart", UUIDUtil.CODEC, heart);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        heart = input.read("heart", UUIDUtil.CODEC).orElse(null);
    }
}
