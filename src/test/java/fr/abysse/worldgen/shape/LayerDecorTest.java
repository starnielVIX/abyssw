package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LayerDecorTest {
    private static final AbyssShape SHAPE = new AbyssShape(42L, new AbyssLocation(0, 0), 1.0);
    private static final LayerDecor DECOR = new LayerDecor(42L, SHAPE);

    @Test
    void everyKindIsPlanted() {
        Map<LayerDecor.Kind, Integer> counts = new EnumMap<>(LayerDecor.Kind.class);
        for (LayerDecor.Feature f : DECOR.features()) {
            counts.merge(f.kind(), 1, Integer::sum);
        }
        assertTrue(counts.getOrDefault(LayerDecor.Kind.JUNGLE_TREE, 0) > 200, counts.toString());
        assertTrue(counts.getOrDefault(LayerDecor.Kind.INVERTED_TREE, 0) > 200, counts.toString());
        assertTrue(counts.getOrDefault(LayerDecor.Kind.GIANT_CUP, 0) > 500, counts.toString());
        assertTrue(counts.getOrDefault(LayerDecor.Kind.MILL_RUIN, 0) > 20, counts.toString());
        assertTrue(counts.getOrDefault(LayerDecor.Kind.HUT, 0) > 20, counts.toString());
    }

    @Test
    void decorationsKeepClearOfTheRoutes() {
        for (LayerDecor.Feature f : DECOR.features()) {
            assertFalse(SHAPE.routes().mayTouch(f.x0(), f.z0(), f.x1(), f.z1(), f.d0(), f.d1()), "feature at " + f.d0());
        }
    }

    @Test
    void cupWaterIsClosed() {
        int checked = 0;
        for (LayerDecor.Feature f : DECOR.features()) {
            if (f.kind() != LayerDecor.Kind.GIANT_CUP || checked >= 40) {
                continue;
            }
            checked++;
            for (int x = f.x0(); x <= f.x1(); x++) {
                for (int z = f.z0(); z <= f.z1(); z++) {
                    for (int d = f.d0(); d <= f.d1(); d++) {
                        if (DECOR.at(x, d, z) != LayerDecor.Part.HOT_WATER) {
                            continue;
                        }
                        int[][] around = {{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, 1, 0}};
                        for (int[] o : around) {
                            LayerDecor.Part next = DECOR.at(x + o[0], d + o[1], z + o[2]);
                            assertTrue(next == LayerDecor.Part.HOT_WATER || next.solid(),
                                    "water leaks at " + (x + o[0]) + " " + (d + o[1]) + " " + (z + o[2]) + ": " + next);
                        }
                    }
                }
            }
        }
        assertTrue(checked > 10);
    }

    @Test
    void treesReachIntoTheVoid() {
        int reaching = 0;
        int trees = 0;
        for (LayerDecor.Feature f : DECOR.features()) {
            if (f.kind() == LayerDecor.Kind.GIANT_CUP) {
                continue;
            }
            trees++;
            int x = (int) Math.floor(f.armX(f.r1()));
            int z = (int) Math.floor(f.armZ(f.r1()));
            if (SHAPE.sample(x, f.dEnd(), z) == AbyssShape.Material.VOID) {
                reaching++;
            }
        }
        assertTrue(reaching > trees * 0.8, reaching + " / " + trees);
    }

    /** About half the mill ruins and huts hold one chest, standing on their floor. */
    @Test
    void ruinsAndHutsHoldChests() {
        int features = 0;
        int withChest = 0;
        for (LayerDecor.Feature f : DECOR.features()) {
            if (f.kind() != LayerDecor.Kind.MILL_RUIN && f.kind() != LayerDecor.Kind.HUT) {
                continue;
            }
            features++;
            int chests = 0;
            for (int x = f.x0(); x <= f.x1(); x++) {
                for (int z = f.z0(); z <= f.z1(); z++) {
                    for (int d = f.d0(); d <= f.d1(); d++) {
                        if (DECOR.at(x, d, z) == LayerDecor.Part.CHEST) {
                            chests++;
                            LayerDecor.Part below = DECOR.at(x, d + 1, z);
                            assertTrue(below == LayerDecor.Part.RUIN_FLOOR || below == LayerDecor.Part.HUT_FLOOR, "chest over " + below);
                        }
                    }
                }
            }
            assertTrue(chests <= 1, "chests in one feature: " + chests);
            withChest += chests;
        }
        assertTrue(withChest > features / 4 && withChest < features * 3 / 4, withChest + " chests in " + features + " ruins and huts");
    }
}
