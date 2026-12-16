package fr.abysse.worldgen.shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.abysse.worldgen.shape.HouseBuilder.House;
import fr.abysse.worldgen.shape.OrthStreets.Column;
import fr.abysse.worldgen.shape.RingTerrain.District;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntBinaryOperator;
import org.junit.jupiter.api.Test;

/** The dense town of Orth (series 3): quarters, streets, houses, the civic axis, the walls of the South. */
class RingCityTest {
    private static final long[] SEEDS = {42L, -7_316_045_811L, 0x5EED_ABCDL};
    private static final IntBinaryOperator SEA_FLOOR = (x, z) -> 40;
    private static final Map<Long, RingCity> CITIES = new HashMap<>();

    private static synchronized RingCity city(long seed) {
        return CITIES.computeIfAbsent(seed, s -> new RingCity(new AbyssShape(s, AbyssLocation.fromSeed(s, AbyssLocation.DEFAULT_DISTANCE), 1.0)));
    }

    @Test
    void fourQuartersWithTheEastFacingTheSpawn() {
        for (long seed : SEEDS) {
            RingCity city = city(seed);
            RingTerrain ring = city.ring();
            AbyssLocation l = city.location;
            Set<District> seen = EnumSet.noneOf(District.class);
            for (int k = 0; k < 360; k++) {
                seen.add(ring.district(Math.toRadians(k)));
            }
            assertEquals(4, seen.size());
            double spawn = Math.atan2(-l.centerZ(), -l.centerX());
            assertEquals(District.EAST, ring.district(ring.eastAngle()));
            assertTrue(Math.abs(RingTerrain.wrap(ring.eastAngle() - spawn)) < Math.toRadians(70));
            int[] square = city.squareFeet();
            assertEquals(District.EAST, city.district(square[0], square[1], square[2]));
        }
    }

    @Test
    void thousandsOfHousesThatNeverOverlapAndStandOnTheGround() {
        for (long seed : SEEDS) {
            RingCity city = city(seed);
            List<House> houses = city.houses();
            System.out.println("seed " + seed + ": " + houses.size() + " houses");
            assertTrue(houses.size() >= 4000 && houses.size() <= 8500, "houses: " + houses.size());
            Map<Long, House> owner = new HashMap<>();
            Column c = new Column();
            for (House house : houses) {
                int minW = house.district == District.SOUTH ? 4 : 5;
                int minD = house.district == District.SOUTH ? 5 : 6;
                assertTrue(house.width() >= minW && house.width() <= 12 && house.depth() >= minD && house.depth() <= 14,
                        "size " + house.width() + "×" + house.depth());
                for (int x = house.x0; x <= house.x1; x++) {
                    for (int z = house.z0; z <= house.z1; z++) {
                        House other = owner.put((long) x << 32 ^ (z & 0xffffffffL), house);
                        assertTrue(other == null, "two houses on one column");
                        city.streets().classify(x, z, c);
                        assertEquals(OrthStreets.CELL, c.cls, "a house off its block");
                        // Nothing floats: the ground under every column of a house is its floor.
                        assertEquals(house.ground, city.ring().top(x, z, SEA_FLOOR), "house not on its ground");
                    }
                }
                assertTrue(house.doorDir >= 0 || house.upDir >= 0, "a house without a door");
            }
        }
    }

    @Test
    void quartersAreDenseAndNoPlotIsLeftEmpty() {
        for (long seed : SEEDS) {
            RingCity city = city(seed);
            for (District d : District.values()) {
                double coverage = city.coverage(d);
                System.out.printf("seed %d %s coverage %.3f%n", seed, d.id, coverage);
                assertTrue(coverage >= (d == District.SOUTH ? 0.85 : 0.65), d.id + " coverage " + coverage);
            }
            // No empty plot bigger than 8×8 (the gardens and little squares are planned, not empty).
            int biggest = biggestVacantSquare(city);
            assertTrue(biggest <= 8, "a vacant plot of " + biggest + "×" + biggest);
        }
    }

    /** Side of the largest square of block ground (CELL) with no house, garden or square on it. */
    private static int biggestVacantSquare(RingCity city) {
        AbyssLocation l = city.location;
        int reach = (int) Math.ceil(city.ring().plateauOuter() + 6);
        int size = 2 * reach + 1;
        int[] prev = new int[size];
        int[] cur = new int[size];
        int best = 0;
        Column c = new Column();
        for (int i = 0; i < size; i++) {
            int x = l.centerX() - reach + i;
            for (int j = 0; j < size; j++) {
                int z = l.centerZ() - reach + j;
                double r = l.distance(x + 0.5, z + 0.5);
                boolean vacant = false;
                if (r > city.rim && r < reach) {
                    city.streets().classify(x, z, c);
                    vacant = c.cls == OrthStreets.CELL && !city.built(x, z) && city.gardenAt(x, z) == null;
                }
                cur[j] = vacant ? 1 + Math.min(prev[j], Math.min(j > 0 ? cur[j - 1] : 0, j > 0 ? prev[j - 1] : 0)) : 0;
                best = Math.max(best, cur[j]);
            }
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return best;
    }

    @Test
    void neighbouringChunksAgreeOnTheirSharedBlocks() {
        for (long seed : SEEDS) {
            RingCity city = city(seed);
            AbyssLocation l = city.location;
            long h = seed;
            int compared = 0;
            for (int i = 0; i < 60; i++) {
                h = HouseBuilder.mix(h + i);
                double a = HouseBuilder.unit(h) * Math.PI * 2.0;
                double r = city.rim + 10 + HouseBuilder.unit(HouseBuilder.mix(h)) * 180;
                int cx = (int) Math.floor(l.centerX() + Math.cos(a) * r) >> 4;
                int cz = (int) Math.floor(l.centerZ() + Math.sin(a) * r) >> 4;
                RingCity.Plan p = city.plan(cx, cz);
                RingCity.Plan east = city.plan(cx + 1, cz);
                RingCity.Plan south = city.plan(cx, cz + 1);
                if (p == null || east == null || south == null) {
                    continue;
                }
                // The plan holds a margin of one block: both chunks must say the same there.
                for (int y = RingCity.Y_LO; y <= RingCity.Y_HI; y++) {
                    for (int k = 0; k < 16; k++) {
                        for (int x : new int[] {(cx << 4) + 15, (cx << 4) + 16}) {
                            int z = (cz << 4) + k;
                            assertEquals(p.code(x, y, z), east.code(x, y, z), "seam at " + x + " " + y + " " + z);
                        }
                        for (int z : new int[] {(cz << 4) + 15, (cz << 4) + 16}) {
                            int x = (cx << 4) + k;
                            assertEquals(p.code(x, y, z), south.code(x, y, z), "seam at " + x + " " + y + " " + z);
                        }
                    }
                }
                compared++;
            }
            assertTrue(compared > 30, "compared " + compared);
        }
    }

    @Test
    void ringRoadGoesAllRoundThroughBothGatesOfTheSouth() {
        for (long seed : SEEDS) {
            RingCity city = city(seed);
            RingTerrain ring = city.ring();
            OrthStreets streets = city.streets();
            AbyssLocation l = city.location;
            int k = streets.ringTerrace();
            int floor = ring.terraceFloor(k);
            Column c = new Column();
            Set<Integer> gates = new java.util.HashSet<>();
            int n = 8000;
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2.0 / n;
                double r = ring.terraceStart(k, a) + 2.5;
                int x = (int) Math.floor(l.centerX() + Math.cos(a) * r);
                int z = (int) Math.floor(l.centerZ() + Math.sin(a) * r);
                streets.classify(x, z, c);
                boolean way = c.cls == OrthStreets.RING || c.cls == OrthStreets.GATE || c.cls == OrthStreets.RADIAL
                        || c.cls == OrthStreets.ALLEY || c.cls == OrthStreets.PLAZA || streets.bridge(c)
                        || (c.cls == OrthStreets.AVENUE || c.cls == OrthStreets.KERB) && Math.abs(c.ground - floor) <= 1;
                assertTrue(way, "ring road broken at " + x + " " + z + " (class " + c.cls + ")");
                assertTrue(!city.built(x, z) || streets.bridge(c), "a building on the ring road at " + x + " " + z);
                if (!streets.bridge(c) && c.cls != OrthStreets.RADIAL && c.cls != OrthStreets.ALLEY && c.cls != OrthStreets.AVENUE
                        && c.cls != OrthStreets.KERB) {
                    assertEquals(floor, c.ground, "ring road not level at " + x + " " + z);
                }
                if (c.cls == OrthStreets.GATE) {
                    gates.add(ring.district(a + 0.05) == District.SOUTH ? 1 : 0);
                }
            }
            assertEquals(2, gates.size(), "the ring road must cross both walls of the South");
            assertEquals(2, streets.walls().length);
        }
    }

    @Test
    void tunnelAvenueSquareAndPlatformLieOnOneAxis() {
        for (long seed : SEEDS) {
            RingCity city = city(seed);
            RingTerrain ring = city.ring();
            for (int[] p : new int[][] {city.squareFeet(), city.platformEnd(), city.tunnelInner(), city.tunnelOuter()}) {
                int[] local = ring.local(p[0], p[2]);
                assertTrue(Math.abs(local[0]) <= 1, "off the axis: " + local[0]);
            }
            int platform = ring.local(city.platformEnd()[0], city.platformEnd()[2])[1];
            int square = ring.local(city.squareFeet()[0], city.squareFeet()[2])[1];
            int inner = ring.local(city.tunnelInner()[0], city.tunnelInner()[2])[1];
            int outer = ring.local(city.tunnelOuter()[0], city.tunnelOuter()[2])[1];
            assertTrue(platform < 0 && platform < square && square < inner && inner < outer, "order platform, square, tunnel, port");
            // Walkable along the axis: the avenue never climbs more than one block a step, the tunnel ditto.
            int last = (int) Math.floor(ring.axisHeight(0));
            for (int b = 1; b <= ring.headB(); b++) {
                int h = (int) Math.floor(ring.axisHeight(b));
                assertTrue(Math.abs(h - last) <= 1, "step of " + (h - last) + " on the axis at b=" + b);
                last = h;
            }
            // The platform starts the route down: a trailhead within 20 blocks of the bridge.
            int[] trail = ring.ramps().get(ring.trailheadIndex());
            int[] local = ring.local(trail[0], trail[2]);
            assertTrue(Math.abs(local[0]) <= 20 && Math.abs(local[1]) <= 20, "trailhead far from the square: " + local[0] + "," + local[1]);
        }
    }

    @Test
    void usefulPlacesAndCitizensAreInTheEast() {
        for (long seed : SEEDS) {
            RingCity city = city(seed);
            Set<String> ids = new java.util.HashSet<>();
            for (RingCity.Place p : city.places()) {
                ids.add(p.id());
            }
            for (String id : new String[] {"square", "platform", "tunnel", "guild", "market", "museum", "forge", "inn", "orphanage", "mill", "harbour"}) {
                assertTrue(ids.contains(id), "missing " + id);
            }
            assertEquals(8, city.spots().size());
            assertTrue(city.frames().size() >= 15);
            assertTrue(city.sails().size() >= 18, "mills: " + city.sails().size());
            for (String view : new String[] {"sea", "wall", "south", "rim", "mill"}) {
                assertNotNull(city.viewpoints().get(view), view);
            }
            for (RingCity.Place p : city.places()) {
                if (p.id().equals("mill") || p.id().equals("harbour") || p.id().equals("tunnel")) {
                    continue;
                }
                assertEquals(District.EAST, city.district(p.entry()[0], p.entry()[1], p.entry()[2]), p.id());
            }
        }
    }

    @Test
    void chunksArePlannedQuickly() {
        RingCity city = city(SEEDS[0]);
        AbyssLocation l = city.location;
        long total = 0;
        int n = 0;
        long worst = 0;
        for (int i = 0; i < 160; i++) {
            double a = i * 0.7;
            double r = city.rim + 5 + (i * 37 % 200);
            int cx = (int) Math.floor(l.centerX() + Math.cos(a) * r) >> 4;
            int cz = (int) Math.floor(l.centerZ() + Math.sin(a) * r) >> 4;
            long start = System.nanoTime();
            city.plan(cx, cz);
            long t = System.nanoTime() - start;
            if (i >= 10) {
                total += t;
                worst = Math.max(worst, t);
                n++;
            }
        }
        double avg = total / 1e6 / n;
        System.out.printf("city chunk plan: %.2f ms average, %.2f ms worst%n", avg, worst / 1e6);
        assertTrue(avg < 150.0, "plan too slow: " + avg + " ms");
    }
}
