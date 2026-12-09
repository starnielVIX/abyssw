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

    @Test
    void nothingAtNineMetresEffectAtTen() {
        for (int layer = 1; layer <= 7; layer++) {
            assertEquals(0.0, CurseRules.severity(9.0, T), "layer " + layer);
            assertEquals(0.0, CurseRules.hearts(layer, 9.9, T), "layer " + layer);
            assertTrue(CurseRules.severity(10.0, T) > 0.0, "layer " + layer);
            double d = MIDDLE[layer - 1];
            CurseState state = new CurseState();
            state.tick(d, false, false, T);
            climb(state, d, 9.0, false);
            assertEquals(0, state.cursedHalves(), "layer " + layer);
            assertTrue(state.ascent() >= 8.9 && state.ascent() < 10.0, "ascent " + state.ascent());
        }
        // Layer 4 takes one heart right at 10 m.
        CurseState state = new CurseState();
        state.tick(9500, false, false, T);
        assertEquals(CurseState.Result.HEARTS, climb(state, 9500, 10.0, false));
        assertEquals(2, state.cursedHalves());
    }

    @Test
    void tableAtEachStep() {
        double[][] expected = {{0, 0, 0, 0}, {0, 0, 1, 2}, {0, 1, 2, 4}, {1, 2, 4, 7}, {2, 4, 6, 9}, {3, 5, 8, CurseRules.FATAL},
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
        // Halfway between 25 m (2) and 50 m (4) in layer 4: 3 hearts.
        assertEquals(3.0, CurseRules.hearts(4, 37.5, T), 1e-9);
        // The threshold scales every step.
        assertEquals(0.0, CurseRules.hearts(4, 19.9, 20.0));
        assertEquals(1.0, CurseRules.hearts(4, 20.0, 20.0));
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
    void ascentFadesOnlyInTheFirstFourLayers() {
        double[] perMinute = {10, 5, 2, 1, 0, 0, 0};
        for (int layer = 1; layer <= 7; layer++) {
            double d = MIDDLE[layer - 1];
            CurseState state = new CurseState();
            state.tick(d, false, false, T);
            climb(state, d, 8.0, false);
            double before = state.ascent();
            for (int tick = 0; tick < 600; tick++) {
                state.tick(d - 8.0, false, false, T);
            }
            double expected = Math.max(0.0, before - perMinute[layer - 1] / 2.0);
            assertEquals(expected, state.ascent(), 0.05, "layer " + layer);
        }
    }

    @Test
    void ascentAddsUpAcrossTriggersAndGoingDownLowersIt() {
        CurseState state = new CurseState();
        state.tick(4800, false, false, T);
        climb(state, 4800, 10.0, false);
        assertEquals(0, state.cursedHalves());
        climb(state, 4790, 28.0, false);
        // 38 m in layer 3: 1.5 hearts (1 at 25 m, 2 at 50 m).
        assertEquals(3, state.cursedHalves());
        // Back down 20 m: the ascent drops, the hearts stay.
        for (double d = 4762; d <= 4782; d += 0.5) {
            state.tick(d, false, false, T);
        }
        assertTrue(state.ascent() < 19.0);
        assertEquals(3, state.cursedHalves());
    }

    @Test
    void weakFieldHoldsTheCurseBack() {
        CurseState state = new CurseState();
        state.tick(9500, false, false, T);
        climb(state, 9500, 6.0, false);
        double before = state.ascent();
        climb(state, 9494, 40.0, true);
        assertEquals(before, state.ascent(), 0.3);
        assertEquals(0, state.cursedHalves());
    }

    @Test
    void restInACampBringsHeartsBackOneAtATime() {
        CurseState state = new CurseState(14250, 6, false);
        state.tick(14250, false, false, T);
        int recovered = 0;
        for (int tick = 0; tick < 20 * 1200; tick++) {
            if (state.tick(14250, false, true, T) == CurseState.Result.RECOVERED) {
                recovered++;
            }
        }
        // Layer 6: one heart per 10 minutes.
        assertEquals(2, recovered);
        assertEquals(2, state.cursedHalves());
        // Layer 1: one per 2 minutes; leaving the camp restarts the count.
        state = new CurseState(700, 4, false);
        for (int tick = 0; tick < 2 * 1200 - 1; tick++) {
            state.tick(700, false, true, T);
        }
        state.tick(700, false, false, T);
        assertEquals(4, state.cursedHalves());
        for (int tick = 0; tick < 2 * 1200; tick++) {
            state.tick(700, false, true, T);
        }
        assertEquals(2, state.cursedHalves());
    }

    @Test
    void fatalSteps() {
        CurseState state = new CurseState();
        state.tick(17500, false, false, T);
        assertEquals(CurseState.Result.HEARTS, climb(state, 17500, 49.0, false));
        assertEquals(CurseState.Result.FATAL, climb(state, 17451, 1.2, false));
        state = new CurseState();
        state.tick(14250, false, false, T);
        assertEquals(CurseState.Result.HEARTS, climb(state, 14250, 99.0, false));
        assertEquals(CurseState.Result.FATAL, climb(state, 14151, 1.2, false));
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
        assertEquals(CurseState.Result.HEARTS, climb(state, 9500, 10.0, false));
        state.ward();
        assertEquals(0, state.cursedHalves());
        assertTrue(state.ascent() < 0.01);
        // Teleporting up counts as climbing, at the curse of the place it started from.
        state.tick(9400, false, false, T);
        // 90 m in layer 4: 4 + 0.8 × 3 = 6.4 hearts.
        assertEquals(12, state.cursedHalves());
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
