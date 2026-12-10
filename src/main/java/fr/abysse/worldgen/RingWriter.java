package fr.abysse.worldgen;

import fr.abysse.worldgen.shape.AbyssLocation;
import fr.abysse.worldgen.shape.AbyssShape;
import fr.abysse.worldgen.shape.RingTerrain;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;

/**
 * Writes {@link RingTerrain} over the vanilla terrain of a chunk (vanilla rows only, before the
 * hole is carved): rock up to the ground of the ring, still water up to the sea, air above. Caves,
 * aquifers and lakes of the vanilla noise disappear inside the ring, so the mountain is watertight.
 * After the hole is carved, {@link #falls} adds the spouts and hanging basins of the streams.
 */
final class RingWriter {
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState DEEPSLATE = Blocks.DEEPSLATE.defaultBlockState();
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState FALLING = Fluids.WATER.getFlowing(8, true).createLegacyBlock();
    private static final BlockState BASIN = Blocks.MOSSY_COBBLESTONE.defaultBlockState();

    private RingWriter() {
    }

    /** Whether the chunk holds any column of the ring. */
    static boolean touches(RingTerrain ring, AbyssLocation location, ChunkPos pos) {
        return location.minDistance(pos.getMinBlockX() + 0.5, pos.getMinBlockZ() + 0.5, pos.getMaxBlockX() + 0.5, pos.getMaxBlockZ() + 0.5) < ring.reach();
    }

    /** Top of the vanilla sea floor of a column built by the vanilla noise (rock under the water). */
    static int vanillaFloor(ChunkAccess chunk, int x, int z, int floor) {
        for (int y = RingTerrain.SEA - 1; y > floor; y--) {
            BlockState state = chunk.getBlockState(new net.minecraft.core.BlockPos(x, y, z));
            if (!state.isAir() && state.getFluidState().isEmpty()) {
                return y;
            }
        }
        return floor;
    }

    static void write(ChunkAccess chunk, RingTerrain ring, AbyssLocation location, int floor) {
        ChunkPos pos = chunk.getPos();
        int x0 = pos.getMinBlockX();
        int z0 = pos.getMinBlockZ();
        int[] tops = new int[256];
        boolean[] streams = new boolean[256];
        boolean any = false;
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int x = x0 + lx;
                int z = z0 + lz;
                int i = lz * 16 + lx;
                if (location.distance(x + 0.5, z + 0.5) >= ring.reach()) {
                    tops[i] = Integer.MIN_VALUE;
                    continue;
                }
                any = true;
                tops[i] = ring.top(x, z, (vx, vz) -> vanillaFloor(chunk, vx, vz, floor));
                streams[i] = ring.streamAt(x, z) != null;
            }
        }
        if (!any) {
            return;
        }
        LevelChunkSection[] sections = chunk.getSections();
        int minY = chunk.getMinY();
        for (int index = 0; index < sections.length; index++) {
            int sectionMinY = minY + index * 16;
            if (sectionMinY + 15 < floor) {
                continue;
            }
            LevelChunkSection section = sections[index];
            for (int ly = 0; ly < 16; ly++) {
                int y = sectionMinY + ly;
                if (y <= floor) {
                    // Bedrock rows of the vanilla floor stay as they are.
                    continue;
                }
                for (int lz = 0; lz < 16; lz++) {
                    for (int lx = 0; lx < 16; lx++) {
                        int i = lz * 16 + lx;
                        int top = tops[i];
                        if (top == Integer.MIN_VALUE) {
                            continue;
                        }
                        int solidTop = streams[i] ? top - 2 : top;
                        BlockState want;
                        if (y <= solidTop) {
                            BlockState current = section.getBlockState(lx, ly, lz);
                            if (!current.isAir() && current.getFluidState().isEmpty()) {
                                continue;
                            }
                            want = y < 8 ? DEEPSLATE : STONE;
                        } else if (y == top - 1 && streams[i]) {
                            // Stream bed: one block deep, still water.
                            want = WATER;
                        } else if (y < RingTerrain.SEA) {
                            want = WATER;
                        } else {
                            want = AIR;
                        }
                        if (section.getBlockState(lx, ly, lz) != want) {
                            section.setBlockState(lx, ly, lz, want, false);
                        }
                    }
                }
            }
        }
    }

    /**
     * Where each stream reaches the rim: a stone spout over the void, a column of falling water
     * {@link RingTerrain#FALL} blocks down the wall and a hanging basin. Written after the hole is carved,
     * never over a route.
     */
    static void falls(ChunkAccess chunk, AbyssShape shape) {
        RingTerrain ring = shape.ring();
        AbyssLocation location = shape.location();
        ChunkPos pos = chunk.getPos();
        double reach = ring.rim() + 4.0;
        if (location.minDistance(pos.getMinBlockX() + 0.5, pos.getMinBlockZ() + 0.5, pos.getMaxBlockX() + 0.5, pos.getMaxBlockZ() + 0.5) > reach) {
            return;
        }
        for (RingTerrain.Stream stream : ring.streams()) {
            double a = ring.streamAngle(stream, ring.rim());
            double ux = Math.cos(a);
            double uz = Math.sin(a);
            int top = RingTerrain.RIM_TOP;
            // Spout: from the wall (the rim minus the largest wall offset) to the fall, water on stone.
            for (double r = ring.rim() + 2.0; r >= ring.rim() - 7.0; r -= 0.5) {
                int x = (int) Math.floor(location.centerX() + ux * r);
                int z = (int) Math.floor(location.centerZ() + uz * r);
                put(chunk, shape, x, top - 2, z, STONE);
                put(chunk, shape, x, top - 1, z, WATER);
                put(chunk, shape, x, top, z, AIR);
            }
            int fx = (int) Math.floor(location.centerX() + ux * (ring.rim() - 8.0));
            int fz = (int) Math.floor(location.centerZ() + uz * (ring.rim() - 8.0));
            for (int y = top - 1; y > top - RingTerrain.FALL; y--) {
                put(chunk, shape, fx, y, fz, FALLING);
            }
            int bottom = top - RingTerrain.FALL;
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    boolean rimBlock = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                    put(chunk, shape, fx + dx, bottom - 1, fz + dz, BASIN);
                    put(chunk, shape, fx + dx, bottom, fz + dz, rimBlock ? BASIN : WATER);
                }
            }
        }
    }

    /** Whether a fluid at this column belongs to a stream, its spout, fall or basin. */
    static boolean streamWater(AbyssShape shape, int x, int z) {
        RingTerrain ring = shape.ring();
        if (ring.streamAt(x, z) != null) {
            return true;
        }
        AbyssLocation location = shape.location();
        double r = location.distance(x + 0.5, z + 0.5);
        if (r > ring.rim() + 3.0 || r < ring.rim() - 12.0) {
            return false;
        }
        double a = Math.atan2(z + 0.5 - location.centerZ(), x + 0.5 - location.centerX());
        for (RingTerrain.Stream stream : ring.streams()) {
            double d = Math.abs(Math.IEEEremainder(a - ring.streamAngle(stream, ring.rim()), Math.PI * 2.0)) * r;
            if (d <= 3.5) {
                return true;
            }
        }
        return false;
    }

    private static void put(ChunkAccess chunk, AbyssShape shape, int x, int y, int z, BlockState state) {
        ChunkPos pos = chunk.getPos();
        if (x < pos.getMinBlockX() || x > pos.getMaxBlockX() || z < pos.getMinBlockZ() || z > pos.getMaxBlockZ()) {
            return;
        }
        if (shape.routes().at(x, 64 - y, z, shape.location().distance(x + 0.5, z + 0.5)) != fr.abysse.worldgen.shape.RoutePart.NONE) {
            return;
        }
        chunk.setBlockState(new net.minecraft.core.BlockPos(x, y, z), state, 0);
    }

    /** Height a heightmap of this type sees on a column of the ring whose top block is {@code top}. */
    static int height(Heightmap.Types type, int top) {
        int ground = top + 1;
        if (ground < RingTerrain.SEA && type.isOpaque().test(WATER)) {
            return RingTerrain.SEA;
        }
        return ground;
    }
}
