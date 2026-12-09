package fr.abysse.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LayerPaletteTest {
    private final LayerPalette palette = new LayerPalette(42L);

    @Test
    void sameAnswerForTheSamePosition() {
        LayerPalette other = new LayerPalette(42L);
        for (int d = 0; d < 12_000; d += 37) {
            assertEquals(palette.faceRock(d), other.faceRock(d));
            assertEquals(palette.cover(13, d, -7), other.cover(13, d, -7));
            assertEquals(palette.plant(13, d, -7), other.plant(13, d, -7));
            assertEquals(palette.hanger(5, d, 9), other.hanger(5, d, 9));
            assertEquals(palette.side(5, d, 9, 2), other.side(5, d, 9, 2));
        }
    }

    @Test
    void eachLayerHasItsRock() {
        assertEquals(LayerPalette.Rock.STONE, palette.baseRock(600));
        assertEquals(LayerPalette.Rock.TUFF, palette.baseRock(2300));
        assertEquals(LayerPalette.Rock.DEEPSLATE, palette.baseRock(4000));
        assertEquals(LayerPalette.Rock.CALCITE, palette.baseRock(9000));
        assertEquals(LayerPalette.Rock.DEEPSLATE, palette.baseRock(12500));
        assertEquals(LayerPalette.Rock.TUFF, palette.baseRock(14000));
        assertEquals(LayerPalette.Rock.BLACKSTONE, palette.baseRock(18000));
    }

    @Test
    void zoneEdgesAreDithered() {
        int jungleRock = 0;
        int tuff = 0;
        for (int d = 2100 - LayerPalette.BLEND; d < 2100 + LayerPalette.BLEND; d += LayerPalette.SLAB) {
            if (palette.baseRock(d) == LayerPalette.Rock.TUFF) {
                tuff++;
            } else {
                jungleRock++;
            }
        }
        assertTrue(tuff > 0 && jungleRock > 0, "edge should mix both rocks");
    }

    @Test
    void flowerFieldIsWhite() {
        int flowers = 0;
        int soil = 0;
        for (int x = 0; x < 200; x++) {
            int d = 9800;
            if (palette.cover(x, d + 1, 3).soil()) {
                soil++;
                if (palette.plant(x, d, 3) == LayerPalette.Plant.ETERNAL_FLOWER) {
                    flowers++;
                }
            }
        }
        assertTrue(soil > 80, "soil " + soil);
        assertTrue(flowers > soil / 3, "flowers " + flowers + " / " + soil);
    }

    @Test
    void nothingGrowsInTheFaultAndBelowTheSea() {
        int crystals = 0;
        for (int x = 0; x < 300; x++) {
            assertEquals(LayerPalette.Plant.NONE, palette.plant(x, 4000, 1));
            assertEquals(LayerPalette.Plant.NONE, palette.plant(x, 14000, 1));
            assertEquals(LayerPalette.Plant.NONE, palette.plant(x, 18000, 1));
            LayerPalette.Hang hang = palette.hanger(x, 14000, 1).kind();
            assertTrue(hang == LayerPalette.Hang.NONE || hang == LayerPalette.Hang.DRIPSTONE, hang.toString());
            for (int side = 0; side < 4; side++) {
                crystals += palette.side(x, 14000, 1, side) == LayerPalette.Side.CRYSTAL ? 1 : 0;
                assertNotEquals(LayerPalette.Side.CRYSTAL, palette.side(x, 9000, 1, side));
            }
            assertEquals(LayerPalette.Side.NONE, palette.side(x, 3000, 1, 0) == LayerPalette.Side.VINE ? LayerPalette.Side.VINE : LayerPalette.Side.NONE);
        }
        assertTrue(crystals > 10, "crystals in the capital: " + crystals);
    }

    @Test
    void theSeaBedHoldsBones() {
        int bones = 0;
        for (int x = 0; x < 1000; x++) {
            bones += palette.seabed(x, 12980, 3) == LayerPalette.Cover.BONE_BLOCK ? 1 : 0;
        }
        assertTrue(bones > 40 && bones < 140, "bones " + bones);
    }

    @Test
    void vinesHangInRuns() {
        int runs = 0;
        for (int x = 0; x < 400; x++) {
            boolean previous = false;
            for (int d = 1400; d < 1500; d++) {
                boolean vine = palette.side(x, d, 0, 1) == LayerPalette.Side.VINE;
                if (vine && !previous) {
                    runs++;
                }
                previous = vine;
            }
        }
        int cells = 0;
        for (int x = 0; x < 400; x++) {
            for (int d = 1400; d < 1500; d++) {
                if (palette.side(x, d, 0, 1) == LayerPalette.Side.VINE) {
                    cells++;
                }
            }
        }
        assertTrue(runs > 100, "runs " + runs);
        assertTrue(cells > runs * 2, "a run is several blocks long: " + cells + " / " + runs);
    }
}
