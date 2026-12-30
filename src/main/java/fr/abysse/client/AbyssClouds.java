package fr.abysse.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.abysse.Abysse;
import fr.abysse.config.AbysseClientConfig;
import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.layer.ForestLight;
import fr.abysse.layer.AbyssCentre;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The clouds of the first layer, drawn by the client only (nothing to collide with): a sea of
 * clouds 150–250 m under the player that follows them down and hides the bottom of the hole (seen
 * from Orth already), and banks drifting slowly round the shaft at several depths. Textured
 * translucent quads submitted with the entity render types, so shader packs draw them too; the
 * texture scrolls and the banks turn for the animation. Rock in front of them hides them as usual.
 * The sea of clouds comes back in the cavern of the inverted forest (layer 2), under the hanging trees, 60–120 m
 * under the player and never below d {@link #FOREST_FLOOR}.
 */
public final class AbyssClouds {
    private static final Identifier SEA_TEXTURE = Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "textures/environment/abyss_clouds.png");
    private static final Identifier BANK_TEXTURE = Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "textures/environment/cloud_bank.png");
    /** Depth range of the first layer, where the clouds live. */
    private static final double LAYER_END = 1350.0;
    /** Radius of the sea of clouds around the centre (the rock hides what lies beyond the walls). */
    private static final double SEA_RADIUS = 900.0;
    private static final double TILE = 60.0;
    /** Blocks covered by one repeat of the sea texture. */
    private static final double SEA_SCALE = 220.0;
    /** Lowest and highest depth of the sea of clouds of the inverted forest. */
    private static final double FOREST_CLOUDS = 2200.0;
    private static final double FOREST_FLOOR = 2540.0;

    /** Depth of the sea of clouds as drawn, eased towards its target each frame. */
    private static double seaDepth = Double.NaN;
    private static long lastNanos;

    private AbyssClouds() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(SubmitCustomGeometryEvent.class, AbyssClouds::onSubmit);
    }

    private static void onSubmit(SubmitCustomGeometryEvent event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        AbyssSegment segment = level == null ? null : AbyssDimensions.segmentOf(level.dimension());
        if (segment == null || mc.player == null || !AbysseClientConfig.SHOW_ABYSS_CLOUDS.getAsBoolean()) {
            seaDepth = Double.NaN;
            return;
        }
        AbyssCentre.Centre centre = mc.player.getData(AbyssCentre.DATA);
        if (!centre.known()) {
            return;
        }
        Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
        double cx = centre.x() + 0.5;
        double cz = centre.z() + 0.5;
        double fromCentre = Math.hypot(camera.x - cx, camera.z - cz);
        if (fromCentre > 2200) {
            seaDepth = Double.NaN;
            return;
        }
        double depth = segment.toDepth(camera.y);
        double forest = ForestLight.weight(depth) * Math.max(0.0, Math.min(1.0, (FOREST_FLOOR + 40 - depth) / 60.0));
        if (depth > LAYER_END + 150 && forest <= 0.0) {
            seaDepth = Double.NaN;
            return;
        }
        long now = System.nanoTime();
        double seconds = now / 1e9;
        double dt = lastNanos == 0 ? 0.05 : Math.min(0.25, (now - lastNanos) / 1e9);
        lastNanos = now;
        double target = forest > 0.0 ? Math.max(FOREST_CLOUDS, Math.min(FOREST_FLOOR, depth + 90.0))
                : Math.max(140.0, Math.min(LAYER_END - 8.0, depth + 200.0));
        if (Double.isNaN(seaDepth) || Math.abs(seaDepth - target) > 400) {
            seaDepth = target;
        } else {
            seaDepth += (target - seaDepth) * Math.min(1.0, dt * 0.6);
        }
        // Daylight on the clouds: the sky darkens 0 (day) → 11 (night).
        float light = 1.0F - level.getSkyDarken() / 14.0F;
        float fade = (float) (forest > 0.0 ? forest : Math.max(0.0, Math.min(1.0, (LAYER_END - 30 - depth) / 150.0)));
        PoseStack poseStack = event.getPoseStack();
        if (fade > 0.0F) {
            RenderType sea = RenderTypes.entityTranslucent(SEA_TEXTURE);
            for (int layer = 0; layer < 3; layer++) {
                double y = segment.toY(seaDepth) + layer * 3.0;
                double drift = seconds * (0.6 + layer * 0.35);
                double scale = SEA_SCALE * (1.0 + layer * 0.37);
                float alpha = fade * (layer == 0 ? 0.95F : 0.7F);
                submitSea(event, poseStack, sea, camera, cx, cz, y, drift, scale, layer, light, alpha);
            }
        }
        if (segment.isOverworld()) {
            submitBanks(event, poseStack, camera, cx, cz, depth, seconds, light);
        }
    }

    private static void submitSea(SubmitCustomGeometryEvent event, PoseStack poseStack, RenderType type, Vec3 camera, double cx, double cz,
            double y, double drift, double scale, int layer, float light, float alpha) {
        float shade = light * (0.92F + 0.04F * layer);
        event.getSubmitNodeCollector().submitCustomGeometry(poseStack, type, (pose, buffer) -> {
            int n = (int) Math.ceil(SEA_RADIUS / TILE);
            float yy = (float) (y - camera.y);
            for (int i = -n; i < n; i++) {
                for (int j = -n; j < n; j++) {
                    double x0 = i * TILE;
                    double z0 = j * TILE;
                    double near = Math.hypot(Math.max(0, Math.max(x0, -(x0 + TILE))), Math.max(0, Math.max(z0, -(z0 + TILE))));
                    if (near > SEA_RADIUS) {
                        continue;
                    }
                    double x1 = x0 + TILE;
                    double z1 = z0 + TILE;
                    vertex(buffer, pose, camera, cx + x0, yy, cz + z0, (x0 + drift) / scale + layer * 0.31, z0 / scale + layer * 0.17, shade, edge(x0, z0, alpha));
                    vertex(buffer, pose, camera, cx + x0, yy, cz + z1, (x0 + drift) / scale + layer * 0.31, z1 / scale + layer * 0.17, shade, edge(x0, z1, alpha));
                    vertex(buffer, pose, camera, cx + x1, yy, cz + z1, (x1 + drift) / scale + layer * 0.31, z1 / scale + layer * 0.17, shade, edge(x1, z1, alpha));
                    vertex(buffer, pose, camera, cx + x1, yy, cz + z0, (x1 + drift) / scale + layer * 0.31, z0 / scale + layer * 0.17, shade, edge(x1, z0, alpha));
                }
            }
        });
    }

    /** Alpha of the sea at a point: full in the hole, thinning out towards the rim of the disc. */
    private static float edge(double x, double z, float alpha) {
        double r = Math.hypot(x, z);
        return (float) (alpha * Math.max(0.0, Math.min(1.0, (SEA_RADIUS - r) / 120.0)));
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, Vec3 camera, double x, float y, double z, double u, double v,
            float shade, float alpha) {
        buffer.addVertex(pose, (float) (x - camera.x), y, (float) (z - camera.z))
                .setColor(shade, shade, Math.min(1.0F, shade * 1.02F), alpha)
                .setUv((float) u, (float) v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightCoordsUtil.FULL_BRIGHT)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    /**
     * Drifting banks: eleven heights from d 170 to 1,250, four or five banks each, placed from a hash
     * of the centre, turning slowly round the shaft (alternate ways by height). Each bank is three
     * stacked soft quads, so it has some thickness seen from the side.
     */
    private static void submitBanks(SubmitCustomGeometryEvent event, PoseStack poseStack, Vec3 camera, double cx, double cz, double depth,
            double seconds, float light) {
        RenderType type = RenderTypes.entityTranslucent(BANK_TEXTURE);
        event.getSubmitNodeCollector().submitCustomGeometry(poseStack, type, (pose, buffer) -> {
            long seed = 0x9E3779B97F4A7C15L * (Math.round(cx) * 31 + Math.round(cz));
            for (int k = 0; k < 11; k++) {
                double bankDepth = 170 + k * 108 + (unit(seed, k, 0) - 0.5) * 40;
                if (Math.abs(bankDepth - depth) > 520) {
                    continue;
                }
                int count = 4 + (int) (unit(seed, k, 1) * 2);
                double spin = (k % 2 == 0 ? 1 : -1) * (0.0012 + unit(seed, k, 2) * 0.0010);
                for (int b = 0; b < count; b++) {
                    double angle = unit(seed, k, 10 + b) * Math.PI * 2 + seconds * spin;
                    double radius = 170 + unit(seed, k, 20 + b) * 300;
                    double size = 40 + unit(seed, k, 30 + b) * 80;
                    double bx = cx + Math.cos(angle) * radius;
                    double bz = cz + Math.sin(angle) * radius;
                    double turn = unit(seed, k, 40 + b) * Math.PI;
                    float alpha = 0.55F + (float) unit(seed, k, 50 + b) * 0.3F;
                    for (int s = 0; s < 3; s++) {
                        float y = (float) (64.0 - bankDepth + s * 2.5 - camera.y);
                        double half = size * (1.0 - s * 0.18) / 2;
                        double ca = Math.cos(turn + s * 0.7);
                        double sa = Math.sin(turn + s * 0.7);
                        double hx = half;
                        double hz = half * 0.62;
                        double[][] corners = {{-hx, -hz, 0, 0}, {-hx, hz, 0, 1}, {hx, hz, 1, 1}, {hx, -hz, 1, 0}};
                        for (double[] c : corners) {
                            double x = bx + c[0] * ca - c[1] * sa;
                            double z = bz + c[0] * sa + c[1] * ca;
                            vertex(buffer, pose, camera, x, y, z, c[2], c[3], light * (0.95F - s * 0.04F), alpha * (s == 0 ? 1.0F : 0.75F));
                        }
                    }
                }
            }
        });
    }

    private static double unit(long seed, int a, int b) {
        long h = seed ^ (a * 0xC2B2AE3D27D4EB4FL) ^ (b * 0x165667B19E3779F9L);
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return (h >>> 11) * 0x1.0p-53;
    }
}
