package fr.abysse.curse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.abysse.depth.AbyssLayer;
import org.junit.jupiter.api.Test;

class CurseTest {
    private static final double T = 10.0;
    /** A depth in the middle of each layer, far from the margins. */
    private static final double[] MIDDLE = {700, 2000, 4800, 9500, 12500, 14250, 17500};

    /** Climbs {@code metres} at 0.2 m per tick from {@code depth}, then returns the last result. */
    private static CurseState.Result climb(CurseState state, double depth, double metres, boolean weak) {
        CurseState.Result worst = CurseState.Result.NONE;
        for (double d = depth; d >= depth - metres - 1e-9; d -= 0.2) {
            CurseState.Result result = state.tick(d, weak, false, T);
            if (result.ordinal() > worst.ordinal() && result != CurseState.Result.RECOVERED) {
                worst = result;
            }
        }
        return worst;
    }

    /** Stays still at {@code depth} for {@code ticks}, counting the hearts that come back. */
    private static int stay(CurseState state, double depth, int ticks, boolean camp) {
        int recovered = 0;
        for (int tick = 0; tick < ticks; tick++) {
            if (state.tick(depth, false, camp, T) == CurseState.Result.RECOVERED) {
                recovered++;
            }
        }
        return recovered;
    }

    @Test
    void nothingAtNineMetresEffectAtTen() {
        for (int layer = 1; layer <= 7; layer++) {
            assertEquals(0.0, CurseRules.severity(9.0, T), "layer " + layer);
            assertEquals(0.0, CurseRules.hearts(layer, 9.9, T), "layer " + layer);
            assertTrue(CurseRules.severity(10.0, T) > 0.0, "layer " + layer);
            assertEquals(0.0, CurseRules.warning(5.0, T));
            assertTrue(CurseRules.warning(5.5, T) > 0.0);
            double d = MIDDLE[layer - 1];
            CurseState state = new CurseState();
            state.tick(d, false, false, T);
            climb(state, d, 9.0, false);
            assertEquals(0, state.cursedHalves(), "layer " + layer);
            assertTrue(state.ascent() >= 8.9 && state.ascent() < 10.0, "ascent " + state.ascent());
        }
        // Layer 4 takes its first heart at 50 m.
        CurseState state = new CurseState();
        state.tick(9500, false, false, T);
        assertEquals(CurseState.Result.HEARTS, climb(state, 9500, 50.5, false));
        assertEquals(2, state.cursedHalves());
    }

    @Test
    void tableAtEachStep() {
        double[][] expected = {{0, 0, 0, 0}, {0, 0, 0, 0}, {0, 0, 0, 0}, {0, 0, 1, 3}, {0, 0, 2, 5}, {3, 5, CurseRules.FATAL, CurseRules.FATAL},
                {4, 7, CurseRules.FATAL, CurseRules.FATAL}};
        for (int layer = 1; layer <= 7; layer++) {
            for (int step = 0; step < 4; step++) {
                assertEquals(expected[layer - 1][step], CurseRules.hearts(layer, CurseRules.STEPS[step], T), "layer " + layer + " step " + step);
            }
            // Metre by metre, never less than before.
            double previous = 0;
            for (double ascent = 0; ascent < 140; ascent += 1) {
                double hearts = CurseRules.hearts(layer, ascent, T);
                assertTrue(hearts >= previous, "layer " + layer + " at " + ascent);
                if (hearts != CurseRules.FATAL) {
                    assertTrue(hearts <= CurseRules.MAX_HEARTS);
                }
                previous = hearts;
            }
        }
        // Halfway between 25 m (0) and 50 m (1) in layer 4: half a heart.
        assertEquals(0.5, CurseRules.hearts(4, 37.5, T), 1e-9);
        // The threshold scales every step.
        assertEquals(0.0, CurseRules.hearts(5, 49.9, 20.0));
        assertEquals(0.0, CurseRules.hearts(5, 50.0, 20.0));
        assertEquals(2.0, CurseRules.hearts(5, 100.0, 20.0));
    }

    @Test
    void deeperCurseNearTheTopOfALayer() {
        for (AbyssLayer layer : AbyssLayer.values()) {
            if (layer.number() == 1) {
                continue;
            }
            int top = layer.topDepth();
            assertEquals(layer.number(), CurseRules.curseLayer(top - 99.0));
            assertEquals(layer.number() - 1, CurseRules.curseLayer(top - 101.0));
        }
    }

    @Test
    void ascentFadesFasterNearTheSurface() {
        double[] perMinute = {20, 10, 6, 3, 1, 0, 0};
        for (int layer = 1; layer <= 7; layer++) {
            double d = MIDDLE[layer - 1];
            CurseState state = new CurseState();
            state.tick(d, false, false, T);
            climb(state, d, 30.0, false);
            double before = state.ascent();
            stay(state, d - 30.0, 600, false);
            double expected = Math.max(0.0, before - perMinute[layer - 1] / 2.0);
            assertEquals(expected, state.ascent(), 0.05, "layer " + layer);
        }
    }

    @Test
    void layersOneToThreeNeverHurt() {
        for (int layer = 1; layer <= 3; layer++) {
            assertTrue(!CurseRules.hurts(layer), "layer " + layer);
            for (double ascent = 0; ascent <= 1000; ascent += 5) {
                assertTrue(!CurseRules.canKill(layer, ascent, T));
                assertEquals(0.0, CurseRules.hearts(layer, ascent, T));
            }
        }
        // A whole climb from the bottom of layer 1 to the town: no heart, nothing fatal.
        CurseState state = new CurseState();
        state.tick(1340, false, false, T);
        CurseState.Result worst = climb(state, 1340, 1330.0, false);
        assertEquals(CurseState.Result.NONE, worst);
        assertEquals(0, state.cursedHalves());
        assertTrue(CurseRules.severity(state.ascent(), T) >= 1.0);
        // Layer 4 kills only past 100 m, layers 5 to 7 always may.
        assertTrue(CurseRules.hurts(4));
        assertTrue(!CurseRules.canKill(4, 100.0, T));
        assertTrue(CurseRules.canKill(4, 100.5, T));
        for (int layer = 5; layer <= 7; layer++) {
            assertTrue(CurseRules.canKill(layer, 10.0, T));
        }
    }

    @Test
    void ascentAddsUpAcrossTriggersAndGoingDownLowersIt() {
        CurseState state = new CurseState();
        state.tick(9500, false, false, T);
        climb(state, 9500, 10.0, false);
        assertEquals(0, state.cursedHalves());
        climb(state, 9490, 66.0, false);
        // 75 m in layer 4: 2 hearts (1 at 50 m, 3 at 100 m).
        assertEquals(4, state.cursedHalves());
        // Back down 20 m: the ascent drops, the hearts stay.
        for (double d = 9425; d <= 9445; d += 0.5) {
            state.tick(d, false, false, T);
        }
        assertTrue(state.ascent() < 56.0);
        assertEquals(4, state.cursedHalves());
        // Climbing those 20 m again costs again.
        climb(state, 9445, 20.0, false);
        assertTrue(state.cursedHalves() >= 5, "halves " + state.cursedHalves());
    }

    @Test
    void weakFieldHoldsTheCurseBack() {
        CurseState state = new CurseState();
        state.tick(9500, false, false, T);
        climb(state, 9500, 6.0, false);
        double before = state.ascent();
        climb(state, 9494, 80.0, true);
        assertEquals(before, state.ascent(), 0.3);
        assertEquals(0, state.cursedHalves());
    }

    @Test
    void heartsComeBackWithTime() {
        // Layer 4: one heart per 2 minutes anywhere, per minute in a camp.
        CurseState state = new CurseState(9500, 6, false);
        state.tick(9500, false, false, T);
        assertEquals(1, stay(state, 9500, 2 * 1200, false));
        assertEquals(4, state.cursedHalves());
        assertEquals(2, stay(state, 9500, 2 * 1200, true));
        assertEquals(0, state.cursedHalves());
        // Layer 5: one per 5 minutes, 2.5 in a camp.
        state = new CurseState(12500, 6, false);
        state.tick(12500, false, false, T);
        assertEquals(1, stay(state, 12500, 5 * 1200, false));
        assertEquals(2, stay(state, 12500, 5 * 1200, true));
        // Layer 6: only in a camp, one per 10 minutes.
        state = new CurseState(14250, 6, false);
        state.tick(14250, false, false, T);
        assertEquals(0, stay(state, 14250, 20 * 1200, false));
        assertEquals(2, stay(state, 14250, 20 * 1200, true));
        assertEquals(2, state.cursedHalves());
        // A heart given back is not taken again while the player stays put.
        state = new CurseState();
        state.tick(9500, false, false, T);
        climb(state, 9500, 76.0, false);
        assertEquals(4, state.cursedHalves());
        stay(state, 9424, 2 * 1200 + 10, false);
        assertEquals(2, state.cursedHalves());
    }

    @Test
    void visualsFadeAfterTheLastClimb() {
        assertEquals(1.0, CurseRules.fade(0));
        assertEquals(1.0, CurseRules.fade(60 * 20));
        assertEquals(0.5, CurseRules.fade(120 * 20), 1e-9);
        assertEquals(0.0, CurseRules.fade(180 * 20));
        CurseState state = new CurseState();
        state.tick(700, false, false, T);
        climb(state, 700, 20.0, false);
        assertEquals(1.0, state.fade());
        stay(state, 680, 120 * 20, false);
        assertEquals(0.5, state.fade(), 0.01);
        // Jumping on the spot is not a climb.
        for (int k = 0; k < 10; k++) {
            state.tick(678.8, false, false, T);
            state.tick(680, false, false, T);
        }
        assertTrue(state.fade() < 0.5);
        climb(state, 680, 3.0, false);
        assertEquals(1.0, state.fade());
    }

    @Test
    void fatalSteps() {
        CurseState state = new CurseState();
        state.tick(17500, false, false, T);
        assertEquals(CurseState.Result.HEARTS, climb(state, 17500, 49.0, false));
        assertEquals(CurseState.Result.FATAL, climb(state, 17451, 1.2, false));
        // Layer 6: fatal from 50 m too (three in four become Narehates).
        state = new CurseState();
        state.tick(14250, false, false, T);
        assertEquals(CurseState.Result.HEARTS, climb(state, 14250, 49.0, false));
        assertEquals(CurseState.Result.FATAL, climb(state, 14201, 1.2, false));
        assertEquals(0.75, CurseRules.NAREHATE_CHANCE);
        // A Narehate no longer suffers the curse of layer 6.
        state = new CurseState(Double.NaN, 0, true);
        state.tick(14250, false, false, T);
        assertEquals(CurseState.Result.NONE, climb(state, 14250, 150.0, false));
        assertEquals(0, state.cursedHalves());
    }

    @Test
    void wardingCancelsOneAscent() {
        CurseState state = new CurseState();
        state.tick(9500, false, false, T);
        // 45 m in layer 4: the first half-heart (one trigger).
        assertEquals(CurseState.Result.HEARTS, climb(state, 9500, 45.0, false));
        state.ward();
        assertEquals(0, state.cursedHalves());
        assertTrue(state.ascent() < 0.01);
        // Teleporting up counts as climbing, at the curse of the place it started from.
        state.tick(9365, false, false, T);
        // 90 m in layer 4: 1 + 0.8 × 2 = 2.6 hearts.
        assertEquals(5, state.cursedHalves());
        CurseState deep = new CurseState();
        deep.tick(17500, false, false, T);
        assertEquals(CurseState.Result.FATAL, deep.tick(0.0, false, false, T));
    }

    @Test
    void narehateSpeechIsTwistedButNotEmpty() {
        String text = "Bonjour, je descends vers la quatrieme couche";
        String twisted = NarehateSpeech.twist(text, 42L);
        assertTrue(!twisted.equals(text), twisted);
        assertTrue(twisted.length() > text.length() / 2, twisted);
        assertEquals(twisted, NarehateSpeech.twist(text, 42L));
        assertEquals("...", NarehateSpeech.twist("", 1L));
    }
}
