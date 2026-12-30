package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

/** The shape of layer 2: funnel of plateaus, hole, cavern of the inverted forest, closed shell (3 seeds). */
class FunnelTerrainTest {
    private static final long[] SEEDS = {42L, -987654321L, 123456789L};
    private static final AbyssShape[] SHAPES = new AbyssShape[SEEDS.length];

    private static AbyssShape shape(int i) {
        if (SHAPES[i] == null) {
            SHAPES[i] = new AbyssShape(SEEDS[i], new AbyssLocation(0, 0), 1.0);
        }
        return SHAPES[i];
    }

    private static boolean open(AbyssShape.Material m) {
        return m == AbyssShape.Material.VOID || m == AbyssShape.Material.PATH;
    }

    /** Plateaus: a few broad ones among many small terraces, cliffs of 10–40, the rim of the hole near d 1,955–1,990. */
    @Test
    void tiersFollowTheDesign() {
        for (int i = 0; i < SEEDS.length; i++) {
            FunnelTerrain funnel = shape(i).funnel();
            int broad = 0;
            int small = 0;
            for (FunnelTerrain.Sector sector : funnel.sectors()) {
                FunnelTerrain.Tier[] tiers = sector.tiers;
                for (int t = 0; t < tiers.length; t++) {
                    if (tiers[t].broad) {
                        broad++;
                    } else {
                        small++;
                    }
                    if (t + 1 < tiers.length) {
                        int cliff = tiers[t + 1].top - tiers[t].top;
                        assertTrue(cliff >= 10 && cliff <= 40, "seed " + SEEDS[i] + " cliff " + cliff);
                    }
                }
                int rim = sector.rim();
                assertTrue(rim >= 1955 && rim <= 1990, "rim at " + rim);
                assertTrue(tiers[0].top >= FunnelTerrain.TOP + 4, "first floor at " + tiers[0].top);
            }
            assertTrue(funnel.sectorCount() >= 12 && funnel.sectorCount() <= 17);
            assertTrue(small > 3 * broad && broad >= funnel.sectorCount() / 2, "broad " + broad + ", small " + small);
        }
    }

    /** Open over the hole, in the cavern and down the shaft: whatever {@link FunnelTerrain#shaft} promises. */
    @Test
    void shaftAndCavernAreFree() {
        for (int i = 0; i < SEEDS.length; i++) {
            AbyssShape shape = shape(i);
            FunnelTerrain funnel = shape.funnel();
            SplittableRandom random = new SplittableRandom(SEEDS[i]);
            for (int k = 0; k < 20000; k++) {
                int d = FunnelTerrain.TOP + random.nextInt(FunnelTerrain.END - FunnelTerrain.TOP);
                double a = random.nextDouble() * Math.PI * 2;
                double r = random.nextDouble() * (funnel.shaft(d) - 1);
                int x = (int) Math.floor(Math.cos(a) * r);
                int z = (int) Math.floor(Math.sin(a) * r);
                assertTrue(open(shape.sample(x, d, z)), "seed " + SEEDS[i] + " rock at r " + r + " d " + d);
            }
            // The cavern under the hole is wide: at d 2,250 it is open 560 blocks out in every direction.
            for (int k = 0; k < 64; k++) {
                double a = k * Math.PI / 32;
                assertTrue(open(shape.sample((int) (Math.cos(a) * 560), 2250, (int) (Math.sin(a) * 560))));
                assertTrue(!open(shape.sample((int) (Math.cos(a) * 660), 2250, (int) (Math.sin(a) * 660))));
            }
        }
    }

    /** Air never touches the outside: the rock and the bedrock shell close the layer everywhere. */
    @Test
    void shellIsClosed() {
        int[][] around = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int i = 0; i < SEEDS.length; i++) {
            AbyssShape shape = shape(i);
            SplittableRandom random = new SplittableRandom(SEEDS[i] + 1);
            int checked = 0;
            for (int k = 0; k < 400000 && checked < 40000; k++) {
                int d = FunnelTerrain.TOP - 30 + random.nextInt(FunnelTerrain.END - FunnelTerrain.TOP + 60);
                double a = random.nextDouble() * Math.PI * 2;
                double r = 100 + random.nextDouble() * 650;
                int x = (int) Math.floor(Math.cos(a) * r);
                int z = (int) Math.floor(Math.sin(a) * r);
                if (!open(shape.sample(x, d, z))) {
                    continue;
                }
                checked++;
                for (int[] o : around) {
                    AbyssShape.Material next = shape.sample(x + o[0], d + o[1], z + o[2]);
                    assertNotEquals(AbyssShape.Material.OUTSIDE, next, "seed " + SEEDS[i] + " air at " + x + " " + d + " " + z);
                    assertNotEquals(AbyssShape.Material.SHELL, next, "seed " + SEEDS[i] + " air on the shell at " + x + " " + d + " " + z);
                }
            }
            assertTrue(checked > 20000, checked + " air blocks");
        }
    }

    /** Boxes classified without per-block sampling are exactly what sampling gives. */
    @Test
    void classifyIsExact() {
        AbyssShape shape = shape(0);
        SplittableRandom random = new SplittableRandom(7);
        int exact = 0;
        for (int k = 0; k < 6000; k++) {
            int x0 = (random.nextInt(2000) - 1000) & ~3;
            int z0 = (random.nextInt(2000) - 1000) & ~3;
            int d0 = (FunnelTerrain.TOP + random.nextInt(FunnelTerrain.END - FunnelTerrain.TOP - 4)) & ~3;
            AbyssShape.Region region = shape.classify(x0, z0, x0 + 3, z0 + 3, d0, d0 + 3);
            if (region == AbyssShape.Region.MIXED) {
                continue;
            }
            exact++;
            for (int x = x0; x < x0 + 4; x++) {
                for (int z = z0; z < z0 + 4; z++) {
                    for (int d = d0; d < d0 + 4; d++) {
                        AbyssShape.Material m = shape.sample(x, d, z);
                        switch (region) {
                            case ALL_VOID -> assertEquals(AbyssShape.Material.VOID, m);
                            case ALL_ROCK -> assertEquals(AbyssShape.Material.ROCK, m);
                            case ALL_OUTSIDE -> assertEquals(AbyssShape.Material.OUTSIDE, m);
                            default -> {
                            }
                        }
                    }
                }
            }
        }
        assertTrue(exact > 2000, exact + " exact boxes");
    }

    /** From the bowl, columns going inwards descend: the floor of the bowl converges on the hole. */
    @Test
    void floorsDescendTowardsTheHole() {
        AbyssShape shape = shape(0);
        FunnelTerrain funnel = shape.funnel();
        Frame frame = funnel.frame();
        int lines = 0;
        for (int k = 0; k < 180; k++) {
            double a = -Math.PI + k * Math.PI / 90;
            int outer = funnel.column(frame.blockX(a, 400), frame.blockZ(a, 400)).floor();
            int middle = funnel.column(frame.blockX(a, 300), frame.blockZ(a, 300)).floor();
            int inner = funnel.column(frame.blockX(a, 200), frame.blockZ(a, 200)).floor();
            if (outer > 0 && middle > outer && inner > middle) {
                lines++;
            }
            assertTrue(funnel.column(frame.blockX(a, 130), frame.blockZ(a, 130)).floor() < 0, "the neck is open at r 130");
        }
        assertTrue(lines > 170, lines + " / 180 radial lines descend");
    }
}
