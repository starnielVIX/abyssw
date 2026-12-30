package fr.abysse.client;

import fr.abysse.depth.AbyssDepth;
import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.layer.ForestLight;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client-side camouflage of the seams between segments.
 *
 * <ul>
 *   <li>Mist: near a seam the fog ends {@link #EDGE_MARGIN} blocks before the nearest top or
 *       bottom edge of the dimension ({@link AbyssDepth#edgeRoom}, at least 95 blocks), never
 *       closer than {@link #SEAM_FOG_END}, so the edge is never seen; the sky melts into the fog
 *       inside an overlap zone and comes back over {@link #SEAM_FOG_RAMP} blocks. The mist
 *       depends on the depth alone, so it is the same on both sides of a passage.</li>
 *   <li>Sky: the overworld darkens the lower half of the sky below sea level. Every segment is
 *       below sea level, so the segments always do the same (vanilla decides from the raw Y).</li>
 * </ul>
 */
public final class AbyssClientEffects {
    /** Least visibility (blocks) near a seam. */
    public static final float SEAM_FOG_END = 64.0F;
    /** Blocks of full fog kept before the edge of the dimension. */
    public static final double EDGE_MARGIN = 8.0;
    /**
     * Sky fog distance inside an overlap zone. The sky dome is drawn 16 blocks above the camera,
     * so anything larger leaves the zenith visible above the mist, and with it the place where
     * the terrain of the dimension stops.
     */
    public static final float SEAM_SKY_END = 8.0F;
    /** Distance (blocks) over which the mist fades out away from an overlap zone. */
    public static final double SEAM_FOG_RAMP = 256.0;

    private static volatile int mistColor = ARGB.color(255, 192, 216, 255);

    private AbyssClientEffects() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ViewportEvent.RenderFog.class, AbyssClientEffects::onRenderFog);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFogColor.class, AbyssClientEffects::onFogColor);
        NeoForge.EVENT_BUS.addListener(ExtractLevelRenderStateEvent.class, AbyssClientEffects::onExtractLevel);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> fireflies());
    }

    /** Depth of the camera's eyes, or NaN outside the Abyss levels. */
    private static double cameraDepth() {
        AbyssSegment segment = currentSegment();
        LocalPlayer player = Minecraft.getInstance().player;
        return segment == null || player == null ? Double.NaN : segment.toDepth(player.getEyeY());
    }

    /** Fireflies drifting around the player in the inverted forest at night. */
    private static void fireflies() {
        ClientLevel level = Minecraft.getInstance().level;
        LocalPlayer player = Minecraft.getInstance().player;
        double d = cameraDepth();
        if (level == null || player == null || Double.isNaN(d) || Minecraft.getInstance().isPaused()) {
            return;
        }
        double count = ForestLight.fireflies(d, level.getSkyDarken());
        var random = level.getRandom();
        while (count > 0) {
            if (random.nextDouble() < count) {
                level.addParticle(ParticleTypes.FIREFLY, player.getX() + (random.nextDouble() - 0.5) * 24.0,
                        player.getY() + (random.nextDouble() - 0.4) * 10.0, player.getZ() + (random.nextDouble() - 0.5) * 24.0,
                        0.0, 0.0, 0.0);
            }
            count -= 1.0;
        }
    }

    /** Fog colour of the last frame, used to paint the passage screen. */
    public static int mistColor() {
        return mistColor;
    }

    /** 0 inside an overlap zone (full mist), 1 far from any (no effect). */
    public static double seamClearness(double d) {
        double t = Math.min(1.0, AbyssDepth.distanceToOverlap(d) / SEAM_FOG_RAMP);
        return t * t * (3.0 - 2.0 * t);
    }

    private static AbyssSegment currentSegment() {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? null : AbyssDimensions.segmentOf(level.dimension());
    }

    private static void onRenderFog(ViewportEvent.RenderFog event) {
        if (event.getType() != FogType.ATMOSPHERIC) {
            return;
        }
        AbyssSegment segment = currentSegment();
        if (segment == null) {
            return;
        }
        double d = segment.toDepth(event.getCamera().position().y);
        FogData fog = event.getFogData();
        // The world is hidden just before the nearest edge of the dimension: the mist is only as thick as it must be.
        float end = (float) Math.max(SEAM_FOG_END, AbyssDepth.edgeRoom(d) - EDGE_MARGIN);
        if (end < fog.environmentalEnd) {
            fog.environmentalStart = Math.min(fog.environmentalStart, fog.environmentalStart * end / fog.environmentalEnd);
            fog.environmentalEnd = end;
        }
        // The sky dome sits right above the camera: near a seam it melts into the fog, so the place where the
        // terrain of the dimension stops never shows against it.
        double clearness = seamClearness(d);
        if (clearness < 1.0) {
            float skyEnd = (float) (SEAM_SKY_END + clearness * (fog.skyEnd - SEAM_SKY_END));
            fog.skyEnd = Math.min(fog.skyEnd, skyEnd);
            fog.cloudEnd = Math.min(fog.cloudEnd, skyEnd);
        }
        // Night mist in the inverted forest.
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            float factor = (float) ForestLight.fogFactor(d, level.getSkyDarken());
            fog.environmentalStart *= factor;
            fog.environmentalEnd *= factor;
        }
    }

    private static void onFogColor(ViewportEvent.ComputeFogColor event) {
        // The light of the inverted forest by the time of day (pure function of the depth and the sky darkening).
        ClientLevel level = Minecraft.getInstance().level;
        AbyssSegment segment = currentSegment();
        if (level != null && segment != null) {
            double d = segment.toDepth(event.getCamera().position().y);
            int vanilla = ARGB.colorFromFloat(1.0F, event.getRed(), event.getGreen(), event.getBlue()) & 0xFFFFFF;
            int forest = ForestLight.blend(vanilla, d, level.getSkyDarken());
            if (forest != vanilla) {
                event.setRed(((forest >> 16) & 255) / 255.0F);
                event.setGreen(((forest >> 8) & 255) / 255.0F);
                event.setBlue((forest & 255) / 255.0F);
            }
        }
        mistColor = ARGB.colorFromFloat(1.0F, event.getRed(), event.getGreen(), event.getBlue());
    }

    private static void onExtractLevel(ExtractLevelRenderStateEvent event) {
        AbyssSegment segment = AbyssDimensions.segmentOf(event.getLevel().dimension());
        if (segment == null || segment.isOverworld()) {
            return;
        }
        SkyRenderState sky = event.getRenderState().skyRenderState;
        LocalPlayer player = Minecraft.getInstance().player;
        if (sky.skybox == DimensionType.Skybox.OVERWORLD && player != null) {
            sky.shouldRenderDarkDisc = !player.isUnderWater();
        }
    }
}
