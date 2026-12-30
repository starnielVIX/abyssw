package fr.abysse.worldgen.shape;

/**
 * Stacked terraces round the shaft, as the way planner ({@link EdgeRoutes}) sees them: layer 1 ({@link EdgeTerrain})
 * and the plateaus of layer 2 ({@link FunnelTerrain}, read through {@link #funnel}).
 */
interface Terraces {
    /** Whether the block is rock. */
    boolean solid(int x, int d, int z);

    /** Radius below which a column is always void at depth d. */
    double shaft(int d);

    /** Furthest air at depth d. */
    double maxWall(int d);

    /** First row below the terraces (exclusive end of the probes). */
    int end();

    /** Top row of the last floor of the terraces in the column (x, z): the ways end on it. */
    int lastFloor(int x, int z);

    /** Paths are 3 wide above this depth, 2 below. */
    int wideUntil();

    int sectorCount();

    /** Angle (relative to the frame) where sector i starts; sectors are in increasing order. */
    double sectorStart(int i);

    int tierCount(int i);

    /** Radius of the front edge of tier t of sector i. */
    double tierFront(int i, int t);

    /** Top row of tier t of sector i. */
    int tierTop(int i, int t);

    /** Sector holding the column (x, z). */
    int sectorAt(int x, int z);

    /** The plateaus of layer 2 under the last floor of layer 1: layer 1 above {@link FunnelTerrain#TOP}, then the funnel. */
    static Terraces funnel(EdgeTerrain edge, FunnelTerrain funnel) {
        return new Terraces() {
            @Override
            public boolean solid(int x, int d, int z) {
                return d < FunnelTerrain.TOP ? edge.solid(x, d, z) : funnel.solid(x, d, z);
            }

            @Override
            public double shaft(int d) {
                return d < FunnelTerrain.TOP ? edge.shaft() : funnel.shaft(d);
            }

            @Override
            public double maxWall(int d) {
                return d < FunnelTerrain.TOP ? edge.maxWall(d) : funnel.maxWall(d);
            }

            @Override
            public int end() {
                return FunnelTerrain.CEILING;
            }

            @Override
            public int lastFloor(int x, int z) {
                return funnel.rimTop(x, z);
            }

            @Override
            public int wideUntil() {
                return 0;
            }

            @Override
            public int sectorCount() {
                return funnel.sectorCount();
            }

            @Override
            public double sectorStart(int i) {
                return funnel.sectors()[i].start;
            }

            @Override
            public int tierCount(int i) {
                return funnel.sectors()[i].tiers.length;
            }

            @Override
            public double tierFront(int i, int t) {
                return funnel.sectors()[i].tiers[t].front;
            }

            @Override
            public int tierTop(int i, int t) {
                return funnel.sectors()[i].tiers[t].top;
            }

            @Override
            public int sectorAt(int x, int z) {
                return funnel.column(x, z).sector();
            }
        };
    }

    /** The rings of ledges at the bottom of the inverted forest ({@link FunnelTerrain#STEPS_TOP} to its end): one sector. */
    static Terraces rings(FunnelTerrain funnel) {
        int[] tops = funnel.stepTops();
        return new Terraces() {
            @Override
            public boolean solid(int x, int d, int z) {
                return d >= FunnelTerrain.END || funnel.solid(x, d, z);
            }

            @Override
            public double shaft(int d) {
                return funnel.shaft(d);
            }

            @Override
            public double maxWall(int d) {
                return funnel.maxWall(d);
            }

            @Override
            public int end() {
                return FunnelTerrain.END;
            }

            @Override
            public int lastFloor(int x, int z) {
                return tops[tops.length - 2];
            }

            @Override
            public int wideUntil() {
                return 0;
            }

            @Override
            public int sectorCount() {
                return 1;
            }

            @Override
            public double sectorStart(int i) {
                return -Math.PI;
            }

            @Override
            public int tierCount(int i) {
                return tops.length - 1;
            }

            @Override
            public double tierFront(int i, int t) {
                return funnel.ledgeRadius(t);
            }

            @Override
            public int tierTop(int i, int t) {
                return tops[t];
            }

            @Override
            public int sectorAt(int x, int z) {
                return 0;
            }
        };
    }
}
