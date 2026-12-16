package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.function.IntBinaryOperator;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Top-down map of the island of Orth, one pixel per block: {@code ./gradlew test -PorthMap} writes
 * {@code docs/carte_orth.png} (seed 42). The colour of a column is the highest block of the town plan,
 * else the terrain of {@link RingTerrain}, shaded by the slope.
 */
class OrthMapTest {
    private static final long SEED = 42L;
    private static final int HALF = 1150;
    private static final IntBinaryOperator SEA_FLOOR = (x, z) -> 40;

    @Test
    @EnabledIfSystemProperty(named = "abysse.orthMap", matches = "true")
    void writeTheMap() throws IOException {
        RingCity city = new RingCity(new AbyssShape(SEED, AbyssLocation.fromSeed(SEED, AbyssLocation.DEFAULT_DISTANCE), 1.0));
        RingTerrain ring = city.ring();
        int cx = city.location.centerX();
        int cz = city.location.centerZ();
        int size = 2 * HALF;
        int[] heights = new int[size * size];
        int[] colours = new int[size * size];
        boolean[] planned = new boolean[size * size];
        long start = System.nanoTime();
        int chunks = 0;
        for (int chunkX = Math.floorDiv(cx - HALF, 16); chunkX <= Math.floorDiv(cx + HALF - 1, 16); chunkX++) {
            for (int chunkZ = Math.floorDiv(cz - HALF, 16); chunkZ <= Math.floorDiv(cz + HALF - 1, 16); chunkZ++) {
                double r = Math.hypot(chunkX * 16 + 8 - cx, chunkZ * 16 + 8 - cz);
                if (r > ring.reach() + 24) {
                    continue;
                }
                RingCity.Plan plan = city.plan(chunkX, chunkZ);
                chunks++;
                for (int lx = 0; lx < 16; lx++) {
                    for (int lz = 0; lz < 16; lz++) {
                        int x = chunkX * 16 + lx;
                        int z = chunkZ * 16 + lz;
                        int px = x - cx + HALF;
                        int pz = z - cz + HALF;
                        if (px < 0 || pz < 0 || px >= size || pz >= size) {
                            continue;
                        }
                        int i = pz * size + px;
                        if (plan != null && !plan.empty()) {
                            int ground = ring.top(x, z, SEA_FLOOR);
                            boolean cut = false;
                            for (int y = RingCity.Y_HI; y >= RingCity.Y_LO; y--) {
                                int code = plan.code(x, y, z);
                                if (code == 0) {
                                    continue;
                                }
                                OrthPart part = OrthPart.of(code);
                                if (part == OrthPart.AIR || part == OrthPart.NONE) {
                                    cut = true;
                                    continue;
                                }
                                // Below the terrain and not uncovered by a cut: foundations, hidden.
                                if (y < ground && !cut && ring.zone(x, z) != RingTerrain.Zone.HOLE) {
                                    break;
                                }
                                heights[i] = y;
                                colours[i] = colour(part, OrthPart.variant(code));
                                planned[i] = true;
                                break;
                            }
                        }
                    }
                }
            }
        }
        long planMs = (System.nanoTime() - start) / 1_000_000;
        for (int pz = 0; pz < size; pz++) {
            for (int px = 0; px < size; px++) {
                int i = pz * size + px;
                if (planned[i]) {
                    continue;
                }
                int x = px - HALF + cx;
                int z = pz - HALF + cz;
                RingTerrain.Zone zone = ring.zone(x, z);
                if (zone == RingTerrain.Zone.HOLE) {
                    heights[i] = -2000;
                    colours[i] = 0x0b0a10;
                    continue;
                }
                if (zone == RingTerrain.Zone.VANILLA) {
                    heights[i] = 30;
                    colours[i] = 0x1d3f7a;
                    continue;
                }
                int top = ring.top(x, z, SEA_FLOOR);
                heights[i] = Math.max(top, RingTerrain.SEA);
                colours[i] = terrain(ring, zone, x, z, top);
            }
        }
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int pz = 0; pz < size; pz++) {
            for (int px = 0; px < size; px++) {
                int i = pz * size + px;
                int h = heights[i];
                int west = px > 0 ? heights[i - 1] : h;
                int north = pz > 0 ? heights[i - size] : h;
                double shade = h < -1000 ? 0.0 : Math.max(-0.35, Math.min(0.35, (h - west + h - north) * 0.06));
                image.setRGB(px, pz, shadeColour(colours[i], shade));
            }
        }
        File out = new File(System.getProperty("abysse.docs", "docs"), "carte_orth.png");
        out.getParentFile().mkdirs();
        ImageIO.write(image, "png", out);
        System.out.println("map: " + out.getAbsolutePath() + ", " + chunks + " chunks planned in " + planMs + " ms ("
                + String.format("%.2f", planMs / (double) Math.max(1, chunks)) + " ms a chunk)");
        assertTrue(out.length() > 0);
    }

    private static int shadeColour(int rgb, double shade) {
        int r = rgb >> 16 & 255;
        int g = rgb >> 8 & 255;
        int b = rgb & 255;
        if (shade > 0) {
            r += (int) ((255 - r) * shade);
            g += (int) ((255 - g) * shade);
            b += (int) ((255 - b) * shade);
        } else {
            r = (int) (r * (1 + shade));
            g = (int) (g * (1 + shade));
            b = (int) (b * (1 + shade));
        }
        return r << 16 | g << 8 | b;
    }

    private static int terrain(RingTerrain ring, RingTerrain.Zone zone, int x, int z, int top) {
        if (top < RingTerrain.SEA) {
            int depth = RingTerrain.SEA - top;
            if (ring.nearShore(x, z) && depth < 12) {
                return depth < 3 ? 0x5fd0c8 : 0x2aa3b8;
            }
            return depth < 20 ? 0x2a6fb0 : 0x1d4f92;
        }
        if (zone == RingTerrain.Zone.MOUNTAIN) {
            if (top > 175) {
                return 0xc8c1b0;
            }
            return top > 150 ? 0x8f9a6a : 0x6f8f4a;
        }
        if (zone == RingTerrain.Zone.HILLS && top <= RingTerrain.SEA + 2) {
            return 0xe2d6a2;
        }
        double woods = ring.woods(x, z);
        return woods > 0.15 ? 0x2f6b2a : 0x5c9a3c;
    }

    /** Colour of a block of the plan seen from above (close to the colours used by the writer). */
    private static int colour(OrthPart part, int variant) {
        return switch (part) {
            case ROOF_A_STAIR, ROOF_A_STAIR_TOP, ROOF_A_SLAB, ROOF_A_FULL -> switch (variant) {
                case 0 -> 0x965040;
                case 1 -> 0x7a3434;
                case 2 -> 0x9a6a58;
                default -> 0x8a6a50;
            };
            case ROOF_B_STAIR, ROOF_B_STAIR_TOP, ROOF_B_SLAB, ROOF_B_FULL -> switch (variant) {
                case 0 -> 0x6b4a30;
                case 1 -> 0x4a3220;
                case 2 -> 0x4a4a50;
                default -> 0x4fa58a;
            };
            case PAVING, SLAB, STAIR, STAIR_TOP, SLAB_TOP, POLISHED, CHISELED, SMOOTH_STONE -> 0xa7a29a;
            case COBBLE, MOSSY_COBBLE -> 0x7f7d78;
            case WALL, PARAPET, SOCLE -> 0x9b958a;
            case DARK_WALL, DARK_PARAPET -> 0x4a4a52;
            case PLASTER -> 0xe8dfc8;
            case TIMBER, PLANKS, PLANKS_B, FLOOR, DECK, WOOD_STAIR, WOOD_STAIR_TOP, WOOD_SLAB, WOOD_SLAB_TOP, FENCE -> 0x8a6a44;
            case LEAVES, VINE, MOSS, MOSS_CARPET -> 0x3f7a2e;
            case GRASS, PLANT, FLOWER, CROP, FARMLAND -> 0x5f9a3e;
            case DIRT, SOIL, PATH -> 0x8b6b45;
            case SAND -> 0xdccf9c;
            case STONE -> 0x8a8a8a;
            case WATER -> 0x3f76e4;
            case GLASS, WINDOW -> 0xbfe0e8;
            case COPPER, CUT_COPPER, COPPER_BARS, LIGHTNING_ROD -> 0x5aa38a;
            case GOLD -> 0xf0c844;
            case QUARTZ_PILLAR, SMOOTH_QUARTZ -> 0xece6dc;
            case MOSAIC -> 0xd0b080;
            case BRICKS, BRICK_WALL -> 0x96503c;
            case CARPET, WOOL, CLOTH -> 0xb03030;
            case TRUNK -> 0x6b5132;
            case LAVA, MAGMA -> 0xe06010;
            case TIN -> 0xa87458;
            case IRON_BARS, IRON_BLOCK -> 0xb4b4b4;
            default -> 0x9a8f80;
        };
    }
}
