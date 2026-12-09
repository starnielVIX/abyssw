package fr.abysse.worldgen.shape;

/**
 * Cave density sampled on an 8-block grid over one chunk column, interpolated trilinearly.
 * Because the field is a trilinear interpolation, its minimum over any box is the minimum of
 * the nodes of the cells that box touches, which makes section classification exact.
 *
 * <p>Nodes are aligned on multiples of {@link AbyssShape#CAVE_CELL} in X, Z and global depth,
 * so two dimensions that share a depth range produce the same nodes.
 */
public final class CaveGrid {
    private static final int CELL = AbyssShape.CAVE_CELL;

    private final int nodeX0;
    private final int nodeZ0;
    private final int nodeD0;
    private final int countX;
    private final int countZ;
    private final int countD;
    private final float[] nodes;

    CaveGrid(AbyssShape shape, int chunkMinX, int chunkMinZ, int d0, int d1) {
        this(shape, chunkMinX, chunkMinZ, chunkMinX + 15, chunkMinZ + 15, d0, d1);
    }

    /** Nodes covering the blocks [x0, x1] × [z0, z1] between depths d0 and d1. */
    CaveGrid(AbyssShape shape, int x0, int z0, int x1, int z1, int d0, int d1) {
        this.nodeX0 = Math.floorDiv(x0, CELL) * CELL;
        this.nodeZ0 = Math.floorDiv(z0, CELL) * CELL;
        this.nodeD0 = Math.floorDiv(Math.min(d0, d1), CELL) * CELL;
        int nodeX1 = Math.floorDiv(x1, CELL) * CELL + CELL;
        int nodeZ1 = Math.floorDiv(z1, CELL) * CELL + CELL;
        int nodeD1 = Math.floorDiv(Math.max(d0, d1), CELL) * CELL + CELL;
        this.countX = (nodeX1 - nodeX0) / CELL + 1;
        this.countZ = (nodeZ1 - nodeZ0) / CELL + 1;
        this.countD = (nodeD1 - nodeD0) / CELL + 1;
        this.nodes = new float[countX * countZ * countD];
        for (int ix = 0; ix < countX; ix++) {
            for (int iz = 0; iz < countZ; iz++) {
                for (int id = 0; id < countD; id++) {
                    nodes[index(ix, iz, id)] = (float) shape.caveDensity(nodeX0 + ix * CELL, nodeD0 + id * CELL, nodeZ0 + iz * CELL);
                }
            }
        }
    }

    private int index(int ix, int iz, int id) {
        return (id * countZ + iz) * countX + ix;
    }

    /** Interpolated cave density at a block inside the grid. */
    public double density(int x, int d, int z) {
        int rx = x - nodeX0;
        int rz = z - nodeZ0;
        int rd = d - nodeD0;
        int ix = rx / CELL;
        int iz = rz / CELL;
        int id = rd / CELL;
        double fx = (rx - ix * CELL) / (double) CELL;
        double fz = (rz - iz * CELL) / (double) CELL;
        double fd = (rd - id * CELL) / (double) CELL;
        double c000 = nodes[index(ix, iz, id)];
        double c100 = nodes[index(ix + 1, iz, id)];
        double c010 = nodes[index(ix, iz + 1, id)];
        double c110 = nodes[index(ix + 1, iz + 1, id)];
        double c001 = nodes[index(ix, iz, id + 1)];
        double c101 = nodes[index(ix + 1, iz, id + 1)];
        double c011 = nodes[index(ix, iz + 1, id + 1)];
        double c111 = nodes[index(ix + 1, iz + 1, id + 1)];
        double c00 = c000 + fx * (c100 - c000);
        double c10 = c010 + fx * (c110 - c010);
        double c01 = c001 + fx * (c101 - c001);
        double c11 = c011 + fx * (c111 - c011);
        double c0 = c00 + fz * (c10 - c00);
        double c1 = c01 + fz * (c11 - c01);
        return c0 + fd * (c1 - c0);
    }

    /** Lower bound (exact minimum over nodes) of the density in the box. */
    public double minDensity(int x0, int z0, int x1, int z1, int d0, int d1) {
        int ix0 = (x0 - nodeX0) / CELL;
        int ix1 = Math.min(countX - 1, (x1 - nodeX0) / CELL + 1);
        int iz0 = (z0 - nodeZ0) / CELL;
        int iz1 = Math.min(countZ - 1, (z1 - nodeZ0) / CELL + 1);
        int id0 = (d0 - nodeD0) / CELL;
        int id1 = Math.min(countD - 1, (d1 - nodeD0) / CELL + 1);
        double min = Double.MAX_VALUE;
        for (int id = id0; id <= id1; id++) {
            for (int iz = iz0; iz <= iz1; iz++) {
                for (int ix = ix0; ix <= ix1; ix++) {
                    min = Math.min(min, nodes[index(ix, iz, id)]);
                }
            }
        }
        return min;
    }
}
