package fr.abysse.client;

import fr.abysse.depth.AbyssDepth;
import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client-side camouflage of the seams between segments.
 *
 * <ul>
 *   <li>Mist: inside an overlap zone visibility drops to {@link #SEAM_FOG_END} blocks, so the
 *       top or bottom edge of the dimension (always at least 95 blocks away there) is never
 *       seen, and the sky itself disappears in it. It thins out over {@link #SEAM_FOG_RAMP}
 *       blocks. The mist depends on the depth alone, so it is the same on both sides of a
 *       passage.</li>
 *   <li>Sky: the overworld darkens the lower half of the sky below sea level. Every segment is
 *       below sea level, so the segments always do the same (vanilla decides from the raw Y).</li>
 * </ul>
 */
public final class AbyssClientEffects {
    /** Visibility (blocks) inside an overlap zone. */
    public static final float SEAM_FOG_END = 64.0F;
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
        double clearness = seamClearness(segment.toDepth(event.getCamera().position().y));
        if (clearness >= 1.0) {
            return;
        }
        FogData fog = event.getFogData();
        float end = (float) (SEAM_FOG_END + clearness * (fog.environmentalEnd - SEAM_FOG_END));
        float start = (float) (end * 0.1F + clearness * (fog.environmentalStart - end * 0.1F));
        fog.environmentalStart = Math.min(fog.environmentalStart, start);
        fog.environmentalEnd = Math.min(fog.environmentalEnd, end);
        float skyEnd = (float) (SEAM_SKY_END + clearness * (fog.skyEnd - SEAM_SKY_END));
        fog.skyEnd = Math.min(fog.skyEnd, skyEnd);
        fog.cloudEnd = Math.min(fog.cloudEnd, skyEnd);
    }

    private static void onFogColor(ViewportEvent.ComputeFogColor event) {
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
