package fr.abysse.client;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.abysse.gear.GrappleHook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.state.ThrownItemRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** The hook (its item) and a rope from it to the thrower's hand. */
public class GrappleRenderer extends ThrownItemRenderer<GrappleHook> {
    private static final int ROPE_COLOUR = 0xFF6B4E32;

    public GrappleRenderer(EntityRendererProvider.Context context) {
        super(context, 0.8F, false);
    }

    public static class State extends ThrownItemRenderState {
        Vec3 rope = Vec3.ZERO;
    }

    @Override
    public ThrownItemRenderState createRenderState() {
        return new State();
    }

    @Override
    public boolean shouldRender(GrappleHook entity, Frustum culler, double camX, double camY, double camZ, float partialTicks) {
        return entity.getOwner() != null;
    }

    @Override
    protected boolean affectedByCulling(GrappleHook entity) {
        return false;
    }

    @Override
    public void extractRenderState(GrappleHook entity, ThrownItemRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        Entity owner = entity.getOwner();
        if (state instanceof State rope) {
            rope.rope = owner instanceof Player player ? hand(player, partialTicks).subtract(entity.getPosition(partialTicks)) : Vec3.ZERO;
        }
    }

    /** Roughly where the rope leaves the thrower: at the hand, below and in front of the eyes. */
    private static Vec3 hand(Player player, float partialTicks) {
        float yaw = Mth.lerp(partialTicks, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
        double sin = Mth.sin(yaw);
        double cos = Mth.cos(yaw);
        return player.getEyePosition(partialTicks).add(-cos * 0.35 - sin * 0.6, -0.5, -sin * 0.35 + cos * 0.6);
    }

    @Override
    public void submit(ThrownItemRenderState state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, CameraRenderState camera) {
        super.submit(state, poseStack, submitNodeCollector, camera);
        if (!(state instanceof State rope) || rope.rope.lengthSqr() < 0.01) {
            return;
        }
        float x = (float) rope.rope.x;
        float y = (float) rope.rope.y;
        float z = (float) rope.rope.z;
        float length = Mth.sqrt(x * x + y * y + z * z);
        float width = Minecraft.getInstance().gameRenderer.gameRenderState().windowRenderState.appropriateLineWidth;
        submitNodeCollector.submitCustomGeometry(poseStack, RenderTypes.lines(), (pose, buffer) -> {
            buffer.addVertex(pose, 0.0F, 0.0F, 0.0F).setColor(ROPE_COLOUR).setNormal(pose, x / length, y / length, z / length).setLineWidth(width);
            buffer.addVertex(pose, x, y, z).setColor(ROPE_COLOUR).setNormal(pose, x / length, y / length, z / length).setLineWidth(width);
        });
    }
}
