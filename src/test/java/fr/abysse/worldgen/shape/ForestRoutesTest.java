package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The four main ways of layer 2 (3 seeds): down the plateaus and the neck, along a chain of clumps to a door of the
 * Seekers' Camp, out by another bridge to the ledges, down the ledges to J3; 25–40 minutes each, never the same means
 * twice in a row, no fault.
 */
class ForestRoutesTest {
    private static final long[] SEEDS = {42L, 123456789L, -987654321L};

    @Test
    void everyWayPassesByTheCampInHalfAnHour() {
        for (long seed : SEEDS) {
            AbyssShape shape = new AbyssShape(seed, AbyssLocation.fromSeed(seed, AbyssLocation.DEFAULT_DISTANCE), 1.0);
            AbyssRoutes routes = shape.routes();
            EdgeRoutes plateaus = routes.plateauRoutes();
            EdgeRoutes walls = routes.wallRoutes();
            InvertedForest forest = routes.funnelDecor().inverted();
            assertTrue(plateaus.faults.isEmpty(), "seed " + seed + " plateaus: " + plateaus.faults);
            assertTrue(walls.faults.isEmpty(), "seed " + seed + " ledges: " + walls.faults);
            for (int k = 0; k < EdgeRoutes.MAINS; k++) {
                assertTrue(forest.arrived(k), "seed " + seed + " way " + (k + 1) + " never reaches the camp");
                assertTrue(forest.ledge(k) != null, "seed " + seed + " way " + (k + 1) + " never leaves the camp");
                for (EdgeRoutes ways : List.of(plateaus, walls)) {
                    List<EdgeRoutes.Means> sequence = new ArrayList<>();
                    for (EdgeRoutes.Descent descent : ways.descents) {
                        if (descent.route() == k) {
                            sequence.add(descent.means());
                        }
                    }
                    for (int i = 1; i < sequence.size(); i++) {
                        assertTrue(sequence.get(i) != sequence.get(i - 1), "seed " + seed + " way " + (k + 1) + (ways == plateaus ? " (plateaus)" : " (ledges)")
                                + " repeats " + sequence.get(i) + " at " + i + ": " + sequence);
                    }
                }
                double minutes = (plateaus.seconds[k] + forest.seconds(k) + walls.seconds[k]) / 60;
                System.out.printf("seed %d way %d: plateaus %.0f s, clumps and camp %.0f s, ledges %.0f s, %.1f min%n", seed, k + 1,
                        plateaus.seconds[k], forest.seconds(k), walls.seconds[k], minutes);
                assertTrue(minutes >= 25 && minutes <= 40, "seed " + seed + " way " + (k + 1) + ": " + minutes + " min");
            }
        }
    }
}
