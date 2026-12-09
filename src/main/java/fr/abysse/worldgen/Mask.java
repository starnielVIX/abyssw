package fr.abysse.worldgen;

import fr.abysse.depth.AbyssSegment;
import fr.abysse.worldgen.shape.AbyssShape;
import fr.abysse.worldgen.shape.AbyssShape.Material;
import fr.abysse.worldgen.shape.AbyssWaterfalls;
import fr.abysse.worldgen.shape.CaveGrid;
import java.util.Arrays;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * What each block of a chunk is in the shape of the Abyss, before any dressing: open air, rock,
 * route, or something else. The dressing passes read their neighbours here, never in the
 * blocks they are writing, and sample the shape for neighbours outside the chunk, so their
 * result does not depend on the dimension or on the order of the work.
 */
final class Mask {
    /** Void or cave. */
    static final byte AIR = 0;
    /** Rock of the walls. */
    static final byte SOLID = 1;
    /** Anything a route places (air of a path included): never dressed. */
    static final byte ROUTE = 2;
    /** Shell, outside, waterfalls. */
    static final byte OTHER = 3;
    /** Vanilla terrain: read the block itself. */
    static final byte VANILLA = 4;
    /** Still water of the Sea of Corpses. */
    static final byte WATER = 5;

    private final ChunkAccess chunk;
    private final AbyssWorld world;
    private final AbyssSegment segment;
    private final CaveGrid grid;
    private final int x0;
    private final int z0;
    private final int minY;
    private final int maxY;
    final int floor;
    /** Codes of the mixed sections below the floor, by section index (null elsewhere). */
    final byte[][] sections;
    /** Code of every block of the sections without their own array. */
    final byte[] uniform;
    /** Sampled codes of the ring of blocks around the chunk, by section index, filled on demand (-1: not yet). */
    private final byte[][] margin;

    Mask(ChunkAccess chunk, AbyssWorld world, AbyssSegment segment, CaveGrid grid, int floor) {
        this.chunk = chunk;
        this.world = world;
        this.segment = segment;
        this.grid = grid;
        this.x0 = chunk.getPos().getMinBlockX();
        this.z0 = chunk.getPos().getMinBlockZ();
        this.minY = chunk.getMinY();
        this.maxY = chunk.getMaxY();
        this.floor = floor;
        this.sections = new byte[chunk.getSections().length][];
        this.uniform = new byte[chunk.getSections().length];
        this.margin = new byte[chunk.getSections().length][];
    }

    static int index(int lx, int ly, int lz) {
        return (ly << 8) | (lz << 4) | lx;
    }

    static byte code(Material material) {
        return switch (material) {
            case VOID, CAVE -> AIR;
            case WATER -> WATER;
            case ROCK -> SOLID;
            case SHELL, OUTSIDE -> OTHER;
            default -> ROUTE;
        };
    }

    static void fillBox(byte[] codes, int bx, int by, int bz, int size, byte code) {
        for (int ly = by; ly < by + size; ly++) {
            for (int lz = bz; lz < bz + size; lz++) {
                for (int lx = bx; lx < bx + size; lx++) {
                    codes[index(lx, ly, lz)] = code;
                }
            }
        }
    }

    /** Code at local (lx, lz) of this chunk (any value: neighbours outside are sampled) and absolute y. */
    byte at(int lx, int y, int lz) {
        if (lx >= 0 && lx < 16 && lz >= 0 && lz < 16 && y >= minY && y <= maxY) {
            int index = (y - minY) >> 4;
            byte[] codes = sections[index];
            if (codes != null) {
                return codes[index(lx, (y - minY) & 15, lz)];
            }
            byte code = uniform[index];
            if (code != VANILLA) {
                return code;
            }
            BlockState state = chunk.getSections()[index].getBlockState(lx, (y - minY) & 15, lz);
            if (state.isAir()) {
                return AIR;
            }
            return state.getFluidState().isEmpty() ? SOLID : OTHER;
        }
        if (lx >= -1 && lx <= 16 && lz >= -1 && lz <= 16 && y >= minY && y <= maxY) {
            int index = (y - minY) >> 4;
            byte[] ring = margin[index];
            if (ring == null) {
                ring = new byte[RING * 16];
                Arrays.fill(ring, (byte) -1);
                margin[index] = ring;
            }
            int slot = ringSlot(lx, lz) * 16 + ((y - minY) & 15);
            byte code = ring[slot];
            if (code < 0) {
                code = sampled(x0 + lx, y, z0 + lz);
                ring[slot] = code;
            }
            return code;
        }
        return sampled(x0 + lx, y, z0 + lz);
    }

    /** Columns in the ring around the chunk. */
    private static final int RING = 68;

    /** Slot of a column of the ring (lx or lz is -1 or 16). */
    private static int ringSlot(int lx, int lz) {
        if (lz == -1) {
            return lx + 1;
        } else if (lz == 16) {
            return 18 + lx + 1;
        } else if (lx == -1) {
            return 36 + lz;
        }
        return 52 + lz;
    }

    private byte sampled(int x, int y, int z) {
        int d = segment.toDepth(y);
        for (AbyssWaterfalls.Waterfall waterfall : world.waterfalls().intersecting(x, z, x, z, d, d)) {
            if (waterfall.at(x, d, z) != AbyssWaterfalls.Part.NONE) {
                return OTHER;
            }
        }
        AbyssShape shape = world.shape();
        return code(shape.sample(x, d, z, shape.location().distance(x + 0.5, z + 0.5), grid));
    }
}
