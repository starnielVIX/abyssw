package fr.abysse.worldgen;

import fr.abysse.worldgen.shape.AbyssLocation;
import fr.abysse.worldgen.shape.RingTerrain;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Writes {@link RingTerrain} over the vanilla terrain of a chunk (vanilla rows only, before the
 * hole is carved): rock up to the ground of the island, still water up to the sea, air above. Caves,
 * aquifers and lakes of the vanilla noise disappear inside the ring, so the island is watertight.
 * The faces of the cliffs towards the town are pale rock in bands (calcite, diorite, tuff, stone), their
 * tops stay stone so that the surface rules grow grass on the ledges; the hills get their grass and dirt here;
 * beaches and the shallow sea floor
 * are sand.
 */
final class RingWriter {
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState DEEPSLATE = Blocks.DEEPSLATE.defaultBlockState();
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState SAND = Blocks.SAND.defaultBlockState();
    private static final BlockState SANDSTONE = Blocks.SANDSTONE.defaultBlockState();
    private static final BlockState GRAVEL = Blocks.GRAVEL.defaultBlockState();
    private static final BlockState GRASS = Blocks.GRASS_BLOCK.defaultBlockState();
    private static final BlockState DIRT = Blocks.DIRT.defaultBlockState();
    private static final BlockState MOSS = Blocks.MOSS_BLOCK.defaultBlockState();
    private static final BlockState[] PALE = {
            Blocks.CALCITE.defaultBlockState(), Blocks.DIORITE.defaultBlockState(), Blocks.CALCITE.defaultBlockState(),
            Blocks.TUFF.defaultBlockState(), STONE, Blocks.DIORITE.defaultBlockState(), Blocks.CALCITE.defaultBlockState(),
            Blocks.ANDESITE.defaultBlockState()};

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

    private static final int SANDY = 1;
    private static final int PALE_FACE = 2;
    private static final int GREEN = 3;
    private static final int GREEN_ROCK = 4;

    static void write(ChunkAccess chunk, RingTerrain ring, AbyssLocation location, int floor) {
        ChunkPos pos = chunk.getPos();
        int x0 = pos.getMinBlockX();
        int z0 = pos.getMinBlockZ();
        // Tops of the chunk and a margin of one column (cliff faces look at their neighbours).
        int[] tops = new int[18 * 18];
        boolean any = false;
        for (int lz = -1; lz <= 16; lz++) {
            for (int lx = -1; lx <= 16; lx++) {
                int x = x0 + lx;
                int z = z0 + lz;
                int i = (lz + 1) * 18 + lx + 1;
                if (location.distance(x + 0.5, z + 0.5) >= ring.reach()) {
                    tops[i] = Integer.MIN_VALUE;
                    continue;
                }
                boolean inside = lx >= 0 && lz >= 0 && lx < 16 && lz < 16;
                any |= inside;
                tops[i] = ring.top(x, z, (vx, vz) -> inside || chunkHolds(pos, vx, vz) ? vanillaFloor(chunk, vx, vz, floor) : RingTerrain.SEA - 20);
            }
        }
        if (!any) {
            return;
        }
        int[] kind = new int[256];
        int[] faceFrom = new int[256];
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int i = (lz + 1) * 18 + lx + 1;
                int top = tops[i];
                if (top == Integer.MIN_VALUE) {
                    continue;
                }
                int x = x0 + lx;
                int z = z0 + lz;
                RingTerrain.Zone zone = ring.zone(x, z);
                int low = top;
                for (int n : new int[] {i - 1, i + 1, i - 18, i + 18}) {
                    if (tops[n] != Integer.MIN_VALUE) {
                        low = Math.min(low, tops[n]);
                    }
                }
                if (zone == RingTerrain.Zone.MOUNTAIN && top - low >= 3 && top > RingTerrain.FOOT_TOP) {
                    kind[lz * 16 + lx] = PALE_FACE;
                    faceFrom[lz * 16 + lx] = low;
                } else if (zone == RingTerrain.Zone.SEA || zone == RingTerrain.Zone.HILLS && top <= RingTerrain.SEA + 2
                        && ring.beach(ring.angle(x, z))) {
                    kind[lz * 16 + lx] = SANDY;
                } else if (zone == RingTerrain.Zone.MOUNTAIN && top - low <= 2 && top < GRASS_LINE + grassLine(x, z)) {
                    // Grassy ledges and slopes of the mountain over rock (no dirt in the faces of the steps);
                    // steep faces and the summits stay bare.
                    kind[lz * 16 + lx] = GREEN_ROCK;
                    faceFrom[lz * 16 + lx] = top - low;
                } else if (zone == RingTerrain.Zone.HILLS && top >= RingTerrain.SEA) {
                    // Grass written here: the surface rules leave the slopes round the cove as bare stone.
                    kind[lz * 16 + lx] = GREEN;
                }
            }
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
                        int top = tops[(lz + 1) * 18 + lx + 1];
                        if (top == Integer.MIN_VALUE) {
                            continue;
                        }
                        int k = kind[lz * 16 + lx];
                        BlockState want;
                        if (y <= top) {
                            if (k == SANDY && y > top - 4) {
                                want = top < RingTerrain.SEA - 8 && ((x0 + lx) * 31 + (z0 + lz) * 17 & 7) == 0 ? GRAVEL : SAND;
                            } else if (k == SANDY && y > top - 7) {
                                want = SANDSTONE;
                            } else if (k == GREEN && y > top - 4) {
                                want = y == top ? GRASS : DIRT;
                            } else if (k == GREEN_ROCK && y == top) {
                                // Moss where a step shows its side (grass sides read brown from below).
                                want = faceFrom[lz * 16 + lx] == 0 ? GRASS : MOSS;
                            } else if (k == GREEN_ROCK && y == top - 1 && faceFrom[lz * 16 + lx] >= 2) {
                                want = MOSS;
                            } else if (k == PALE_FACE && y < top && y >= faceFrom[lz * 16 + lx] - 1) {
                                want = pale(x0 + lx, y, z0 + lz);
                            } else {
                                BlockState current = section.getBlockState(lx, ly, lz);
                                if (!current.isAir() && current.getFluidState().isEmpty()) {
                                    continue;
                                }
                                want = y < 8 ? DEEPSLATE : STONE;
                            }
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

    /** Above this height (± a few blocks) the mountain is bare rock. */
    private static final int GRASS_LINE = 200;

    private static int grassLine(int x, int z) {
        long h = (Math.floorDiv(x, 5) * 0x9E3779B97F4A7C15L) ^ (Math.floorDiv(z, 5) * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 31;
        return (int) Math.floorMod(h, 13L) - 6;
    }

    private static boolean chunkHolds(ChunkPos pos, int x, int z) {
        return x >= pos.getMinBlockX() && x <= pos.getMaxBlockX() && z >= pos.getMinBlockZ() && z <= pos.getMaxBlockZ();
    }

    /** Pale rock of the cliffs in tilted bands of 4 blocks. */
    private static BlockState pale(int x, int y, int z) {
        int band = Math.floorDiv(y + ((x * 7 + z * 3) >> 4), 4);
        long h = band * 0x9E3779B97F4A7C15L;
        h ^= h >>> 29;
        return PALE[(int) Math.floorMod(h * 0xBF58476D1CE4E5B9L >>> 40, (long) PALE.length)];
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
