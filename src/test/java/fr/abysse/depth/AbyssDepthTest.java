package fr.abysse.depth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AbyssDepthTest {

    @Test
    void segmentRangesMatchSpecification() {
        // Values from the design table: segment -> d covered.
        assertEquals(2096, AbyssSegment.OVERWORLD.maxDepth());
        assertEquals(1841, AbyssSegment.SEGMENT_1.minDepth());
        assertEquals(5904, AbyssSegment.SEGMENT_1.maxDepth());
        assertEquals(5649, AbyssSegment.SEGMENT_2.minDepth());
        assertEquals(9712, AbyssSegment.SEGMENT_2.maxDepth());
        assertEquals(9457, AbyssSegment.SEGMENT_3.minDepth());
        assertEquals(13520, AbyssSegment.SEGMENT_3.maxDepth());
        assertEquals(13265, AbyssSegment.SEGMENT_4.minDepth());
        assertEquals(17328, AbyssSegment.SEGMENT_4.maxDepth());
        assertEquals(17073, AbyssSegment.SEGMENT_5.minDepth());
        assertEquals(AbyssDepth.MAX_DEPTH, AbyssSegment.SEGMENT_5.maxDepth());
    }

    @Test
    void overworldKeepsVanillaTopAndSeaLevel() {
        assertEquals(319, AbyssSegment.OVERWORLD.maxY());
        assertEquals(0, AbyssDepth.toDepth(AbyssSegment.OVERWORLD, 64));
    }

    @Test
    void dimensionHeightsAreValid() {
        for (AbyssSegment segment : AbyssSegment.values()) {
            // Minecraft requires min_y and height to be multiples of 16, within [-2032, 2031].
            assertEquals(0, Math.floorMod(segment.minY(), 16), segment.path());
            assertEquals(0, segment.height() % 16, segment.path());
            assertTrue(segment.minY() >= -2032, segment.path());
            assertTrue(segment.maxY() <= 2031, segment.path());
        }
    }

    @Test
    void consecutiveSegmentsOverlapBy256() {
        for (AbyssSegment s = AbyssSegment.OVERWORLD; s.below() != null; s = s.below()) {
            AbyssSegment next = s.below();
            assertEquals(AbyssDepth.OVERLAP, s.maxDepth() - next.minDepth() + 1, s.path());
            assertSame(s, next.above());
        }
        assertNull(AbyssSegment.SEGMENT_5.below());
        assertNull(AbyssSegment.OVERWORLD.above());
    }

    @Test
    void conversionRoundTripsExactlyEverywhere() {
        for (AbyssSegment segment : AbyssSegment.values()) {
            for (int y = segment.minY(); y <= segment.maxY(); y++) {
                int d = AbyssDepth.toDepth(segment, y);
                assertEquals(y, AbyssDepth.toY(segment, d));
                assertTrue(segment.containsDepth(d));
            }
            for (int d = segment.minDepth(); d <= segment.maxDepth(); d++) {
                assertEquals(d, AbyssDepth.toDepth(segment, AbyssDepth.toY(segment, d)));
            }
            assertEquals(1234.5, AbyssDepth.toDepth(segment, AbyssDepth.toY(segment, 1234.5)), 1e-9);
        }
    }

    @Test
    void thresholdsLieInsideBothSegmentsOfTheirOverlap() {
        for (AbyssSegment s = AbyssSegment.OVERWORLD; s.below() != null; s = s.below()) {
            AbyssSegment next = s.below();
            int down = s.descendThreshold();
            int up = next.ascendThreshold();
            assertTrue(up < down, "hysteresis " + s.path());
            assertEquals(64, down - up, s.path());
            for (int d : new int[] {down, up}) {
                assertTrue(s.containsDepth(d) && next.containsDepth(d), "threshold " + d);
                assertTrue(AbyssDepth.isInOverlap(d));
            }
            // A point in the overlap maps to the same X/Z in both dimensions, at two different Ys.
            assertEquals(down, next.toDepth(next.toY(down)));
            assertEquals(down, s.toDepth(s.toY(down)));
        }
    }

    @Test
    void canonicalSegmentFollowsDescendThresholds() {
        assertSame(AbyssSegment.OVERWORLD, AbyssDepth.canonicalSegment(-300));
        assertSame(AbyssSegment.OVERWORLD, AbyssDepth.canonicalSegment(1999.9));
        assertSame(AbyssSegment.SEGMENT_1, AbyssDepth.canonicalSegment(2000));
        assertSame(AbyssSegment.SEGMENT_1, AbyssDepth.canonicalSegment(5807));
        assertSame(AbyssSegment.SEGMENT_2, AbyssDepth.canonicalSegment(5808));
        assertSame(AbyssSegment.SEGMENT_3, AbyssDepth.canonicalSegment(9616));
        assertSame(AbyssSegment.SEGMENT_4, AbyssDepth.canonicalSegment(13424));
        assertSame(AbyssSegment.SEGMENT_5, AbyssDepth.canonicalSegment(17232));
        assertSame(AbyssSegment.SEGMENT_5, AbyssDepth.canonicalSegment(20000));
        for (int d = 0; d <= AbyssDepth.MAX_DEPTH; d++) {
            assertTrue(AbyssDepth.canonicalSegment(d).containsDepth(d), "d=" + d);
        }
    }

    @Test
    void overlapDetection() {
        assertFalse(AbyssDepth.isInOverlap(1840));
        assertTrue(AbyssDepth.isInOverlap(1841));
        assertTrue(AbyssDepth.isInOverlap(2096));
        assertFalse(AbyssDepth.isInOverlap(2097));
        assertFalse(AbyssDepth.isInOverlap(5648));
        assertTrue(AbyssDepth.isInOverlap(5649));
        assertTrue(AbyssDepth.isInOverlap(17328));
        assertFalse(AbyssDepth.isInOverlap(17329));
        assertFalse(AbyssDepth.isInOverlap(20000));
    }

    @Test
    void byPathLookup() {
        for (AbyssSegment segment : AbyssSegment.values()) {
            assertSame(segment, AbyssSegment.byPath(segment.path()));
        }
        assertNull(AbyssSegment.byPath("the_nether"));
    }

    @Test
    void transitionsHappenAtTheThresholdsOnly() {
        for (AbyssSegment segment : AbyssSegment.values()) {
            if (segment.below() != null) {
                assertEquals(segment.below(), AbyssDepth.transitionTarget(segment, segment.descendThreshold()));
                assertNull(AbyssDepth.transitionTarget(segment, segment.descendThreshold() - 0.01));
                // Arriving below, the entity is not sent back up.
                assertNull(AbyssDepth.transitionTarget(segment.below(), segment.descendThreshold()));
                // Thresholds lie inside the overlap, at least 95 blocks from the dimension edges.
                assertTrue(segment.maxDepth() - segment.descendThreshold() >= 95);
                assertTrue(segment.descendThreshold() - segment.below().minDepth() >= 95);
            }
            if (segment.above() != null) {
                assertEquals(segment.above(), AbyssDepth.transitionTarget(segment, segment.ascendThreshold()));
                assertNull(AbyssDepth.transitionTarget(segment, segment.ascendThreshold() + 0.01));
                assertNull(AbyssDepth.transitionTarget(segment.above(), segment.ascendThreshold()));
                assertTrue(segment.ascendThreshold() - segment.minDepth() >= 95);
                assertTrue(segment.above().maxDepth() - segment.ascendThreshold() >= 95);
            }
        }
        assertNull(AbyssDepth.transitionTarget(AbyssSegment.OVERWORLD, -300));
        assertNull(AbyssDepth.transitionTarget(AbyssSegment.SEGMENT_5, AbyssDepth.MAX_DEPTH));
    }

    @Test
    void edgeRoomNeverReachesTheEdgeOfTheDimension() {
        for (AbyssSegment segment : AbyssSegment.values()) {
            for (int d = Math.max(0, segment.minDepth()); d <= segment.maxDepth(); d++) {
                // Where a player can stand in this segment: between its ascend and descend thresholds.
                boolean reachable = (segment.above() == null || d > segment.ascendThreshold())
                        && (segment.below() == null || d < segment.descendThreshold());
                if (!reachable) {
                    continue;
                }
                double room = AbyssDepth.edgeRoom(d);
                if (segment.above() != null) {
                    assertTrue(room <= d - segment.minDepth(), segment + " top at " + d);
                }
                if (segment.below() != null) {
                    assertTrue(room <= segment.maxDepth() - d, segment + " bottom at " + d);
                }
            }
        }
        assertEquals(95, AbyssDepth.edgeRoom(13400), 1e-9);
        assertEquals(95 + 122, AbyssDepth.edgeRoom(13238), 1e-9);
        assertTrue(Math.abs(AbyssDepth.edgeRoom(13359.9) - AbyssDepth.edgeRoom(13360.1)) < 1);
    }

    @Test
    void distanceToOverlapIsZeroInsideAndGrowsOutside() {
        assertEquals(0, AbyssDepth.distanceToOverlap(1841));
        assertEquals(0, AbyssDepth.distanceToOverlap(2000));
        assertEquals(0, AbyssDepth.distanceToOverlap(2096));
        assertEquals(41, AbyssDepth.distanceToOverlap(1800), 1e-9);
        assertEquals(104, AbyssDepth.distanceToOverlap(2200), 1e-9);
        assertEquals(0, AbyssDepth.distanceToOverlap(17300));
        assertEquals(2672, AbyssDepth.distanceToOverlap(20000), 1e-9);
        // Every threshold is inside an overlap zone.
        for (AbyssSegment segment : AbyssSegment.values()) {
            if (segment.below() != null) {
                assertEquals(0, AbyssDepth.distanceToOverlap(segment.descendThreshold()));
            }
            if (segment.above() != null) {
                assertEquals(0, AbyssDepth.distanceToOverlap(segment.ascendThreshold()));
            }
        }
    }

    @Test
    void layersFollowTheLore() {
        assertEquals(AbyssLayer.EDGE, AbyssLayer.at(-50));
        assertEquals(AbyssLayer.EDGE, AbyssLayer.at(1349.9));
        assertEquals(AbyssLayer.FOREST_OF_TEMPTATION, AbyssLayer.at(1350));
        assertEquals(AbyssLayer.GREAT_FAULT, AbyssLayer.at(2600));
        assertEquals(AbyssLayer.GOBLET_OF_GIANTS, AbyssLayer.at(7000));
        assertEquals(AbyssLayer.SEA_OF_CORPSES, AbyssLayer.at(12000));
        assertEquals(AbyssLayer.CAPITAL_OF_THE_UNRETURNED, AbyssLayer.at(13000));
        assertEquals(AbyssLayer.FINAL_MAELSTROM, AbyssLayer.at(15500));
        assertEquals(AbyssLayer.FINAL_MAELSTROM, AbyssLayer.at(20000));
        for (AbyssLayer layer : AbyssLayer.values()) {
            assertEquals(layer.ordinal() + 1, layer.number());
            if (layer.ordinal() > 0) {
                assertEquals(AbyssLayer.values()[layer.ordinal() - 1].bottomDepth(), layer.topDepth());
            }
        }
    }
}
