package fr.abysse.worldgen.shape;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Pictures of layer 1 for the docs: {@code ./gradlew test -PedgeView --tests '*EdgeViewTest'} writes
 * {@code docs/couche1_coupe.png} (three vertical slices from the centre of the hole to the rock, d -60 to
 * 1,380, one pixel per block) and {@code docs/couche1_dessus_*.png} (each zone seen from above, the first
 * floor under the top of the zone, one pixel per two blocks), seed 42.
 */
class EdgeViewTest {
    private static final long SEED = 42L;
    private static final int R_MAX = 900;
    private static final int D_TOP = -60;
    private static final int D_BOTTOM = 1400;
    private static final Map<EdgeDress.Part, Integer> COLOURS = new EnumMap<>(EdgeDress.Part.class);

    static {
        COLOURS.put(EdgeDress.Part.GRASS, 0x5f9f3c);
        COLOURS.put(EdgeDress.Part.DIRT, 0x7a5a3a);
        COLOURS.put(EdgeDress.Part.COARSE_DIRT, 0x6e5238);
        COLOURS.put(EdgeDress.Part.ROOTED_DIRT, 0x8a6a48);
        COLOURS.put(EdgeDress.Part.MOSS, 0x5a7d2c);
        COLOURS.put(EdgeDress.Part.MOSSY_COBBLE, 0x6f7a62);
        COLOURS.put(EdgeDress.Part.CALCITE, 0xe6e6df);
        COLOURS.put(EdgeDress.Part.DIORITE, 0xcdcdc8);
        COLOURS.put(EdgeDress.Part.POLISHED_DIORITE, 0xd6d6d2);
        COLOURS.put(EdgeDress.Part.ANDESITE, 0x9c9c9a);
        COLOURS.put(EdgeDress.Part.POLISHED_ANDESITE, 0xa4a4a2);
        COLOURS.put(EdgeDress.Part.TUFF, 0x8a8c80);
        COLOURS.put(EdgeDress.Part.STONE, 0x8c8c8c);
        COLOURS.put(EdgeDress.Part.VINE, 0x3e7a28);
        COLOURS.put(EdgeDress.Part.HANGING_ROOTS, 0x9a7a5a);
    }

    @Test
    @EnabledIfSystemProperty(named = "abysse.edgeView", matches = "true")
    void writePictures() throws IOException {
        AbyssShape shape = new AbyssShape(SEED, AbyssLocation.fromSeed(SEED, AbyssLocation.DEFAULT_DISTANCE), 1.0);
        EdgeTerrain edge = shape.edge();
        Frame frame = edge.frame();
        File docs = new File(System.getProperty("abysse.docs"));
        docs.mkdirs();
        double[] angles = {0.3, 2.4, -1.9};
        int gap = 12;
        int height = D_BOTTOM - D_TOP;
        BufferedImage cut = new BufferedImage(angles.length * (R_MAX + gap), height, BufferedImage.TYPE_INT_RGB);
        for (int k = 0; k < angles.length; k++) {
            int left = k * (R_MAX + gap);
            for (int px = 0; px < R_MAX; px++) {
                int x = frame.blockX(angles[k], px + 0.5);
                int z = frame.blockZ(angles[k], px + 0.5);
                for (int py = 0; py < height; py++) {
                    int d = D_TOP + py;
                    cut.setRGB(left + px, py, colour(shape, edge, x, d, z, d / 100 != (d + 1) / 100 || px % 100 == 0));
                }
            }
            for (int px = R_MAX; px < R_MAX + gap; px++) {
                for (int py = 0; py < height; py++) {
                    cut.setRGB(left + px, py, 0x202020);
                }
            }
        }
        ImageIO.write(cut, "png", new File(docs, "couche1_coupe.png"));
        top(shape, edge, docs, "prairies", 60, EdgeTerrain.MEADOWS_END);
        top(shape, edge, docs, "falaises", EdgeTerrain.MEADOWS_END, EdgeTerrain.CLIFFS_END);
        top(shape, edge, docs, "troncs", EdgeTerrain.CLIFFS_END, EdgeTerrain.END);
    }

    private static int colour(AbyssShape shape, EdgeTerrain edge, int x, int d, int z, boolean grid) {
        AbyssShape.Material material = shape.sample(x, d, z);
        int rgb;
        if (material == AbyssShape.Material.VOID || material == AbyssShape.Material.PATH) {
            rgb = d >= 0 && d < EdgeTerrain.END ? sky(edge, x, d, z) : 0xc8dcec;
        } else if (material == AbyssShape.Material.SHELL) {
            rgb = 0x303030;
        } else if (material == AbyssShape.Material.OUTSIDE) {
            rgb = 0x101418;
        } else if (d >= 0 && d < EdgeTerrain.END) {
            EdgeDress.Part part = EdgeDress.at(edge, x, d, z);
            rgb = COLOURS.getOrDefault(part, 0x6c675e);
        } else {
            rgb = 0x6c675e;
        }
        if (grid) {
            rgb = blend(rgb, 0xff4040, 0.35);
        }
        return rgb;
    }

    /** Open air: pale where the sky is straight above, greyer under an overhang. */
    private static int sky(EdgeTerrain edge, int x, int d, int z) {
        EdgeTerrain.Column c = edge.column(x, z);
        for (int up = d - 1; up >= 0; up--) {
            if (c.rock(up)) {
                return 0x8a9aa6;
            }
        }
        return 0xd4e6f2;
    }

    private static void top(AbyssShape shape, EdgeTerrain edge, File docs, String name, int dFrom, int dTo) throws IOException {
        Frame frame = edge.frame();
        int size = R_MAX;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int py = 0; py < size; py++) {
            for (int px = 0; px < size; px++) {
                int x = (int) Math.floor(frame.centerX() + (px - size / 2.0) * 2);
                int z = (int) Math.floor(frame.centerZ() + (py - size / 2.0) * 2);
                double r = frame.radius(x, z);
                int rgb;
                if (r > R_MAX) {
                    rgb = 0x101418;
                } else {
                    EdgeTerrain.Column c = edge.column(x, z);
                    rgb = c.rock(dFrom) ? 0x4a4640 : 0xc8dcec;
                    for (int d = dFrom; d < dTo; d++) {
                        if (c.rock(d) && !c.rock(d - 1)) {
                            EdgeDress.Part part = EdgeDress.at(edge, x, d, z);
                            int base = COLOURS.getOrDefault(part, 0x6c675e);
                            double shade = 1.0 - 0.55 * (d - dFrom) / (double) (dTo - dFrom);
                            rgb = scale(base, shade);
                            break;
                        }
                    }
                }
                image.setRGB(px, py, rgb);
            }
        }
        ImageIO.write(image, "png", new File(docs, "couche1_dessus_" + name + ".png"));
    }

    private static int scale(int rgb, double k) {
        int r = (int) (((rgb >> 16) & 255) * k);
        int g = (int) (((rgb >> 8) & 255) * k);
        int b = (int) ((rgb & 255) * k);
        return r << 16 | g << 8 | b;
    }

    private static int blend(int a, int b, double t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return r << 16 | g << 8 | bl;
    }
}
