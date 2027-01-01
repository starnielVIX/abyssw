package fr.abysse.worldgen.shape;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Pictures of layer 2 for the docs: {@code ./gradlew test -PfunnelView --tests '*FunnelViewTest'} writes
 * {@code docs/couche2_coupe.png} (three vertical slices from the centre of the hole to the rock, d 1,300 to 2,700, one
 * pixel per block) and {@code docs/couche2_dessus.png} (the bowl seen from the sky: the first block under the open air
 * from the surface down, one pixel per two blocks) and {@code docs/couche2_routes.png} (the ways, see {@link #routes}), seed 42.
 */
class FunnelViewTest {
    private static final long SEED = 42L;
    private static final int R_MAX = 800;
    private static final int D_TOP = 1300;
    private static final int D_BOTTOM = 2700;

    @Test
    @EnabledIfSystemProperty(named = "abysse.funnelView", matches = "true")
    void writePictures() throws IOException {
        AbyssShape shape = new AbyssShape(SEED, AbyssLocation.fromSeed(SEED, AbyssLocation.DEFAULT_DISTANCE), 1.0);
        FunnelTerrain funnel = shape.funnel();
        Frame frame = funnel.frame();
        File docs = new File(System.getProperty("abysse.docs"));
        docs.mkdirs();
        cut(shape, frame, D_TOP, D_BOTTOM, new File(docs, "couche2_coupe.png"));
        cut(shape, frame, 1000, 1700, new File(docs, "transition_1_2.png"));
        top(shape, funnel, docs);
        routes(shape, funnel, docs);
    }

    /** Three vertical slices from the centre of the hole to the rock, d {@code dTop} to {@code dBottom}, one pixel per block. */
    private static void cut(AbyssShape shape, Frame frame, int dTop, int dBottom, File file) throws IOException {
        double[] angles = {0.3, 2.4, -1.9};
        int gap = 12;
        int height = dBottom - dTop;
        BufferedImage cut = new BufferedImage(angles.length * (R_MAX + gap), height, BufferedImage.TYPE_INT_RGB);
        for (int k = 0; k < angles.length; k++) {
            int left = k * (R_MAX + gap);
            for (int px = 0; px < R_MAX; px++) {
                int x = frame.blockX(angles[k], px + 0.5);
                int z = frame.blockZ(angles[k], px + 0.5);
                boolean covered = false;
                for (int py = 0; py < height; py++) {
                    int d = dTop + py;
                    AbyssShape.Material material = shape.sample(x, d, z);
                    boolean open = material == AbyssShape.Material.VOID || material == AbyssShape.Material.PATH;
                    int rgb;
                    if (open) {
                        rgb = covered ? 0x7f93a0 : 0xd4e6f2;
                    } else if (material == AbyssShape.Material.SHELL) {
                        rgb = 0x303030;
                    } else if (material == AbyssShape.Material.OUTSIDE) {
                        rgb = 0x101418;
                    } else {
                        boolean surface = d > dTop && isOpen(shape.sample(x, d - 1, z));
                        rgb = surface && d < FunnelTerrain.CEILING ? 0x4f8f34 : 0x6c675e;
                    }
                    if (!open) {
                        covered = true;
                    }
                    if (d % 100 == 0 || px % 100 == 0) {
                        rgb = blend(rgb, 0xff4040, 0.35);
                    }
                    cut.setRGB(left + px, py, rgb);
                }
            }
            for (int px = R_MAX; px < R_MAX + gap; px++) {
                for (int py = 0; py < height; py++) {
                    cut.setRGB(left + px, py, 0x202020);
                }
            }
        }
        ImageIO.write(cut, "png", file);
    }

    /**
     * {@code docs/couche2_routes.png}: the ways of layer 2 from the sky, one pixel per block (r ≤ 600): the plateaus
     * in green shades, the paths and ladders of the plateaus and of the rings in orange, the chains of clumps in
     * yellow (bridges as lines), the camp in white, pots of relics in red, inbyo dens in brown, the great nest in magenta.
     */
    private static void routes(AbyssShape shape, FunnelTerrain funnel, File docs) throws IOException {
        Frame frame = funnel.frame();
        int size = 1200;
        double cx = frame.centerX() - size / 2.0;
        double cz = frame.centerZ() - size / 2.0;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int py = 0; py < size; py++) {
            for (int px = 0; px < size; px++) {
                int x = (int) Math.floor(cx + px);
                int z = (int) Math.floor(cz + py);
                FunnelTerrain.Column c = funnel.column(x, z);
                int rgb = 0x14101a;
                if (c.floor() >= 0) {
                    double t = (c.floor() - FunnelTerrain.TOP) / (double) (2000 - FunnelTerrain.TOP);
                    rgb = scale(0x4a9030, 1.0 - 0.6 * t);
                }
                image.setRGB(px, py, rgb);
            }
        }
        AbyssRoutes routes = shape.routes();
        java.util.List<RoutePiece> pieces = new java.util.ArrayList<>(routes.plateauRoutes().pieces);
        pieces.addAll(routes.wallRoutes().pieces);
        for (RoutePiece piece : pieces) {
            if (piece.dHi < FunnelTerrain.TOP) {
                continue;
            }
            fill(image, piece.x0 - cx, piece.z0 - cz, piece.x1 - cx, piece.z1 - cz, piece.dLo >= FunnelTerrain.STEPS_TOP ? 0xff9a3c : 0xffb060);
        }
        for (java.util.List<InvertedForest.Node> chain : routes.funnelDecor().inverted().chains()) {
            for (int i = 1; i < chain.size(); i++) {
                InvertedForest.Node a = chain.get(i - 1);
                InvertedForest.Node b = chain.get(i);
                line(image, a.x() - cx, a.z() - cz, b.x() - cx, b.z() - cz, b.from() == InvertedForest.Means.WALKWAY ? 0xffe14a : 0xc8b030);
            }
        }
        SeekersCamp camp = routes.funnelDecor().camp();
        dot(image, camp.centreX() - cx, camp.centreZ() - cz, 20, 0xffffff);
        for (int[] pot : routes.funnelDecor().relics()) {
            dot(image, pot[0] - cx, pot[2] - cz, 3, 0xff3030);
        }
        for (int[] den : routes.funnelDecor().dens()) {
            dot(image, den[0] - cx, den[2] - cz, 4, 0x8a5a2a);
        }
        int[] nest = routes.funnelDecor().inverted().bossNest();
        if (nest != null) {
            dot(image, nest[0] - cx, nest[2] - cz, 7, 0xff40ff);
        }
        ImageIO.write(image, "png", new File(docs, "couche2_routes.png"));
    }

    private static void fill(BufferedImage image, double x0, double z0, double x1, double z1, int rgb) {
        for (int px = (int) Math.max(0, x0); px <= Math.min(image.getWidth() - 1, x1); px++) {
            for (int py = (int) Math.max(0, z0); py <= Math.min(image.getHeight() - 1, z1); py++) {
                image.setRGB(px, py, rgb);
            }
        }
    }

    private static void line(BufferedImage image, double x0, double z0, double x1, double z1, int rgb) {
        int n = (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(z1 - z0))) + 1;
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            fill(image, x0 + (x1 - x0) * t - 0.5, z0 + (z1 - z0) * t - 0.5, x0 + (x1 - x0) * t + 0.5, z0 + (z1 - z0) * t + 0.5, rgb);
        }
    }

    private static void dot(BufferedImage image, double x, double z, double radius, int rgb) {
        for (int px = (int) (x - radius); px <= x + radius; px++) {
            for (int py = (int) (z - radius); py <= z + radius; py++) {
                if (px >= 0 && py >= 0 && px < image.getWidth() && py < image.getHeight()
                        && (px - x) * (px - x) + (py - z) * (py - z) <= radius * radius) {
                    image.setRGB(px, py, rgb);
                }
            }
        }
    }

    private static boolean isOpen(AbyssShape.Material material) {
        return material == AbyssShape.Material.VOID || material == AbyssShape.Material.PATH;
    }

    /** The bowl from the sky: layer 1 in grey-green where it hides the bowl, the plateaus shaded by depth, the hole dark. */
    private static void top(AbyssShape shape, FunnelTerrain funnel, File docs) throws IOException {
        Frame frame = funnel.frame();
        EdgeTerrain edge = shape.edge();
        int size = R_MAX;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int py = 0; py < size; py++) {
            for (int px = 0; px < size; px++) {
                int x = (int) Math.floor(frame.centerX() + (px - size / 2.0) * 2);
                int z = (int) Math.floor(frame.centerZ() + (py - size / 2.0) * 2);
                double r = frame.radius(x, z);
                int rgb;
                EdgeTerrain.Column e = edge.column(x, z);
                int first = -1;
                for (int d = 1; d < EdgeTerrain.END; d++) {
                    if (e.rock(d)) {
                        first = d;
                        break;
                    }
                }
                if (r > R_MAX) {
                    rgb = 0x101418;
                } else if (first >= 0) {
                    rgb = scale(0x7f8a70, 1.0 - 0.5 * first / (double) EdgeTerrain.END);
                } else {
                    FunnelTerrain.Column c = funnel.column(x, z);
                    if (c.floor() < 0) {
                        rgb = 0x1c1620;
                    } else {
                        double t = (c.floor() - FunnelTerrain.TOP) / (double) (2000 - FunnelTerrain.TOP);
                        rgb = scale(c.broad() ? 0x5aa83c : 0x4a9030, 1.05 - 0.6 * t);
                        // Cliff edges: darker where the next column inwards is lower.
                        double ux = (x + 0.5 - frame.centerX()) / Math.max(1, r);
                        double uz = (z + 0.5 - frame.centerZ()) / Math.max(1, r);
                        FunnelTerrain.Column in = funnel.column((int) Math.floor(x - ux * 2), (int) Math.floor(z - uz * 2));
                        if (in.floor() < 0 || in.floor() > c.floor() + 4) {
                            rgb = scale(rgb, 0.6);
                        }
                    }
                }
                image.setRGB(px, py, rgb);
            }
        }
        ImageIO.write(image, "png", new File(docs, "couche2_dessus.png"));
    }

    private static int scale(int rgb, double k) {
        int r = (int) Math.min(255, ((rgb >> 16) & 255) * k);
        int g = (int) Math.min(255, ((rgb >> 8) & 255) * k);
        int b = (int) Math.min(255, (rgb & 255) * k);
        return r << 16 | g << 8 | b;
    }

    private static int blend(int a, int b, double t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return r << 16 | g << 8 | bl;
    }
}
