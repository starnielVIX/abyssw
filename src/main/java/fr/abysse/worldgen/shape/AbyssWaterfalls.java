package fr.abysse.worldgen.shape;

import java.util.ArrayList;
import java.util.List;

/**
 * The decorative waterfalls of the first layer. Each one is a spring that comes out of an
 * alcove in the inner cliff, just below the island, falls along a groove in the wall and lands
 * in a stone basin hanging on the wall. The water network is closed (spring, column, basin), so
 * it never floods the Abyss.
 *
 * <p>Geometry is axis aligned in a local frame: {@code q} points from the void into the wall,
 * {@code s} runs along the wall. All values are in global depth {@code d}.
 */
public final class AbyssWaterfalls {
    public static final int COUNT = 10;

    /** What a waterfall forces at one block. */
    public enum Part {
        NONE,
        AIR,
        ROCK,
        WATER_SOURCE,
        /** Water spilling over the lip of the alcove. */
        WATER_LIP,
        WATER_FALLING
    }

    private static final int HALF_WIDTH = 4;
    private static final int POOL_DEPTH = 6;
    private static final int LINER_DEPTH = 45;
    private static final int ALCOVE_DEPTH = 5;
    /** Smallest distance (blocks along the wall) between a waterfall and a route. */
    private static final double ROUTE_CLEARANCE = 30.0;

    /**
     * @param px     X of the axis cell (the column of falling water)
     * @param pz     Z of the axis cell
     * @param ux     X component of the direction from the void into the wall (-1, 0 or 1)
     * @param uz     Z component of that direction
     * @param dTop   depth of the spring (the alcove floor water)
     * @param dBasin depth of the basin water
     */
    public record Waterfall(int px, int pz, int ux, int uz, int dTop, int dBasin) {
        private int q(int x, int z) {
            return (x - px) * ux + (z - pz) * uz;
        }

        private int s(int x, int z) {
            return -(x - px) * uz + (z - pz) * ux;
        }

        public int dMin() {
            return dTop - 4;
        }

        public int dMax() {
            return dBasin + 4;
        }

        public int minX() {
            return Math.min(px + ux * -POOL_DEPTH - Math.abs(uz) * HALF_WIDTH, px + ux * LINER_DEPTH + Math.abs(uz) * HALF_WIDTH);
        }

        public int maxX() {
            return Math.max(px + ux * -POOL_DEPTH + Math.abs(uz) * HALF_WIDTH, px + ux * LINER_DEPTH - Math.abs(uz) * HALF_WIDTH);
        }

        public int minZ() {
            return Math.min(pz + uz * -POOL_DEPTH - Math.abs(ux) * HALF_WIDTH, pz + uz * LINER_DEPTH + Math.abs(ux) * HALF_WIDTH);
        }

        public int maxZ() {
            return Math.max(pz + uz * -POOL_DEPTH + Math.abs(ux) * HALF_WIDTH, pz + uz * LINER_DEPTH - Math.abs(ux) * HALF_WIDTH);
        }

        public boolean intersects(int x0, int z0, int x1, int z1, int d0, int d1) {
            return x1 >= minX() && x0 <= maxX() && z1 >= minZ() && z0 <= maxZ() && d1 >= dMin() && d0 <= dMax();
        }

        /** What this waterfall forces at the block, or {@link Part#NONE}. */
        public Part at(int x, int d, int z) {
            if (d < dMin() || d > dMax()) {
                return Part.NONE;
            }
            int q = q(x, z);
            int s = s(x, z);
            if (q < -POOL_DEPTH || q > LINER_DEPTH || Math.abs(s) > HALF_WIDTH) {
                return Part.NONE;
            }
            boolean rim = q == -POOL_DEPTH || Math.abs(s) == HALF_WIDTH;
            if (q >= 1) {
                // Inside the wall: rock liner holding the alcove.
                if (q <= ALCOVE_DEPTH && Math.abs(s) <= 1) {
                    if (d == dTop) {
                        return Part.WATER_SOURCE;
                    }
                    if (d >= dTop - 2 && d < dTop) {
                        return Part.AIR;
                    }
                }
                return Part.ROCK;
            }
            // In front of the wall (q <= 0).
            if (d > dBasin) {
                // Ledge under the basin.
                return Part.ROCK;
            }
            if (d == dBasin) {
                return rim ? Part.ROCK : Part.WATER_SOURCE;
            }
            if (d == dBasin - 1 && rim) {
                return Part.ROCK;
            }
            if (q == 0 && Math.abs(s) <= 1 && d >= dTop) {
                return d == dTop ? Part.WATER_LIP : Part.WATER_FALLING;
            }
            return Part.AIR;
        }
    }

    private final List<Waterfall> waterfalls;

    public AbyssWaterfalls(long abyssSeed, AbyssShape shape) {
        List<Waterfall> list = new ArrayList<>(COUNT);
        AbyssLocation location = shape.location();
        long state = AbyssNoise.mix(abyssSeed ^ 0x7761746572L);
        for (int i = 0; i < COUNT; i++) {
            state = AbyssNoise.mix(state);
            double jitter = 0.15 + 0.7 * AbyssNoise.unit(state);
            state = AbyssNoise.mix(state);
            int dTop = 8 + (int) (AbyssNoise.unit(state) * 13);
            state = AbyssNoise.mix(state);
            int length = 45 + (int) (AbyssNoise.unit(state) * 51);
            double angle = (i + jitter) / COUNT * Math.PI * 2.0;
            // Keep clear of the routes: a waterfall must never pour onto a path.
            double margin = ROUTE_CLEARANCE / shape.voidRadius(dTop);
            for (int tries = 0; tries < 200 && shape.routes().clearance(angle, dTop - 6, dTop + length + 6) < margin; tries++) {
                angle += margin / 2.0;
            }
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            double rim = shape.voidRadius(dTop) - 4;
            int px = (int) Math.floor(location.centerX() + cos * rim);
            int pz = (int) Math.floor(location.centerZ() + sin * rim);
            int ux = 0;
            int uz = 0;
            if (Math.abs(cos) >= Math.abs(sin)) {
                ux = cos >= 0 ? 1 : -1;
            } else {
                uz = sin >= 0 ? 1 : -1;
            }
            list.add(new Waterfall(px, pz, ux, uz, dTop, dTop + length));
        }
        this.waterfalls = List.copyOf(list);
    }

    public List<Waterfall> all() {
        return waterfalls;
    }

    /** Waterfalls touching the box, usually none. */
    public List<Waterfall> intersecting(int x0, int z0, int x1, int z1, int d0, int d1) {
        List<Waterfall> result = null;
        for (Waterfall waterfall : waterfalls) {
            if (waterfall.intersects(x0, z0, x1, z1, d0, d1)) {
                if (result == null) {
                    result = new ArrayList<>(2);
                }
                result.add(waterfall);
            }
        }
        return result == null ? List.of() : result;
    }
}
