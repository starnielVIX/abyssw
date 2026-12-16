package fr.abysse.worldgen;

import fr.abysse.depth.AbyssSegment;
import fr.abysse.worldgen.shape.AbyssShape;
import fr.abysse.worldgen.shape.EdgeDress;
import fr.abysse.worldgen.shape.EdgeTerrain;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.FlowerBedBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Dresses the terraces of layer 1 in a chunk ({@link EdgeDress}): grass, dirt, pale striped
 * cliffs, moss, ivy, roots and plants. Called after the shape is written; only blocks next to air
 * change, inner rock stays as the terrain wrote it.
 */
final class EdgeWriter {
    private static final Map<EdgeDress.Part, BlockState> STATES = new EnumMap<>(EdgeDress.Part.class);

    static {
        STATES.put(EdgeDress.Part.GRASS, Blocks.GRASS_BLOCK.defaultBlockState());
        STATES.put(EdgeDress.Part.DIRT, Blocks.DIRT.defaultBlockState());
        STATES.put(EdgeDress.Part.COARSE_DIRT, Blocks.COARSE_DIRT.defaultBlockState());
        STATES.put(EdgeDress.Part.ROOTED_DIRT, Blocks.ROOTED_DIRT.defaultBlockState());
        STATES.put(EdgeDress.Part.MOSS, Blocks.MOSS_BLOCK.defaultBlockState());
        STATES.put(EdgeDress.Part.CALCITE, Blocks.CALCITE.defaultBlockState());
        STATES.put(EdgeDress.Part.DIORITE, Blocks.DIORITE.defaultBlockState());
        STATES.put(EdgeDress.Part.POLISHED_DIORITE, Blocks.POLISHED_DIORITE.defaultBlockState());
        STATES.put(EdgeDress.Part.ANDESITE, Blocks.ANDESITE.defaultBlockState());
        STATES.put(EdgeDress.Part.POLISHED_ANDESITE, Blocks.POLISHED_ANDESITE.defaultBlockState());
        STATES.put(EdgeDress.Part.TUFF, Blocks.TUFF.defaultBlockState());
        STATES.put(EdgeDress.Part.STONE, Blocks.STONE.defaultBlockState());
        STATES.put(EdgeDress.Part.MOSSY_COBBLE, Blocks.MOSSY_COBBLESTONE.defaultBlockState());
        STATES.put(EdgeDress.Part.SHORT_GRASS, Blocks.SHORT_GRASS.defaultBlockState());
        STATES.put(EdgeDress.Part.TALL_GRASS, Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER));
        STATES.put(EdgeDress.Part.TALL_GRASS_TOP, Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
        STATES.put(EdgeDress.Part.FERN, Blocks.FERN.defaultBlockState());
        STATES.put(EdgeDress.Part.LARGE_FERN, Blocks.LARGE_FERN.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER));
        STATES.put(EdgeDress.Part.LARGE_FERN_TOP, Blocks.LARGE_FERN.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
        STATES.put(EdgeDress.Part.BUSH, Blocks.BUSH.defaultBlockState());
        STATES.put(EdgeDress.Part.DANDELION, Blocks.DANDELION.defaultBlockState());
        STATES.put(EdgeDress.Part.POPPY, Blocks.POPPY.defaultBlockState());
        STATES.put(EdgeDress.Part.AZURE_BLUET, Blocks.AZURE_BLUET.defaultBlockState());
        STATES.put(EdgeDress.Part.OXEYE_DAISY, Blocks.OXEYE_DAISY.defaultBlockState());
        STATES.put(EdgeDress.Part.CORNFLOWER, Blocks.CORNFLOWER.defaultBlockState());
        STATES.put(EdgeDress.Part.WILDFLOWERS, Blocks.WILDFLOWERS.defaultBlockState().setValue(FlowerBedBlock.AMOUNT, 3));
        STATES.put(EdgeDress.Part.MOSS_CARPET, Blocks.MOSS_CARPET.defaultBlockState());
        STATES.put(EdgeDress.Part.HANGING_ROOTS, Blocks.HANGING_ROOTS.defaultBlockState());
    }

    private EdgeWriter() {
    }

    /** Dresses the part of layer 1 held by this chunk. Returns whether anything changed. */
    static boolean dress(ChunkAccess chunk, AbyssWorld world, AbyssSegment segment, double[] distance) {
        AbyssShape shape = world.shape();
        EdgeTerrain edge = shape.edge();
        ChunkPos pos = chunk.getPos();
        int x0 = pos.getMinBlockX();
        int z0 = pos.getMinBlockZ();
        int yTop = Math.min(chunk.getMaxY(), segment.toY(0));
        int yBottom = Math.max(chunk.getMinY(), segment.toY(EdgeTerrain.END - 1));
        if (yTop < yBottom) {
            return false;
        }
        double rMin = Double.MAX_VALUE;
        double rMax = 0;
        for (double r : distance) {
            rMin = Math.min(rMin, r);
            rMax = Math.max(rMax, r);
        }
        double wallMax = 0;
        for (int d = 0; d < EdgeTerrain.END; d++) {
            wallMax = Math.max(wallMax, edge.maxWall(d));
        }
        if (rMax < edge.shaft() - 2 || rMin > wallMax + 2) {
            return false;
        }
        boolean changed = false;
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                double r = distance[lz * 16 + lx];
                if (r < edge.shaft() - 2 || r > wallMax + 2) {
                    continue;
                }
                int x = x0 + lx;
                int z = z0 + lz;
                for (int y = yTop; y >= yBottom; y--) {
                    int d = segment.toDepth(y);
                    if (r >= shape.shellRadius(d) - AbyssShape.SHELL_FRINGE) {
                        continue;
                    }
                    EdgeDress.Part part = EdgeDress.at(edge, x, d, z);
                    if (part == EdgeDress.Part.NONE) {
                        continue;
                    }
                    BlockState state = part == EdgeDress.Part.VINE ? vine(edge, x, d, z) : STATES.get(part);
                    if (state == null) {
                        continue;
                    }
                    LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y));
                    section.setBlockState(lx, y & 15, lz, state, false);
                    changed = true;
                }
            }
        }
        return changed;
    }

    /** Vine on every face of rock around the air block (x, d, z). */
    private static BlockState vine(EdgeTerrain edge, int x, int d, int z) {
        BlockState state = Blocks.VINE.defaultBlockState();
        boolean any = false;
        if (edge.solid(x, d, z - 1)) {
            state = state.setValue(VineBlock.NORTH, true);
            any = true;
        }
        if (edge.solid(x, d, z + 1)) {
            state = state.setValue(VineBlock.SOUTH, true);
            any = true;
        }
        if (edge.solid(x - 1, d, z)) {
            state = state.setValue(VineBlock.WEST, true);
            any = true;
        }
        if (edge.solid(x + 1, d, z)) {
            state = state.setValue(VineBlock.EAST, true);
            any = true;
        }
        return any ? state : null;
    }
}
