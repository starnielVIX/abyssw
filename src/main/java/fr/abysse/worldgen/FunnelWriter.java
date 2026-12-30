package fr.abysse.worldgen;

import fr.abysse.depth.AbyssSegment;
import fr.abysse.worldgen.shape.AbyssShape;
import fr.abysse.worldgen.shape.FunnelDress;
import fr.abysse.worldgen.shape.FunnelTerrain;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Dresses layer 2 in a chunk ({@link FunnelDress}): the jungle floor of the plateaus, mossy cliffs, vines, roots and
 * glowing cave vines under the roof and the ceiling of the cavern. Only blocks next to air change.
 */
final class FunnelWriter {
    private static final Map<FunnelDress.Part, BlockState> STATES = new EnumMap<>(FunnelDress.Part.class);

    static {
        STATES.put(FunnelDress.Part.GRASS, Blocks.GRASS_BLOCK.defaultBlockState());
        STATES.put(FunnelDress.Part.PODZOL, Blocks.PODZOL.defaultBlockState());
        STATES.put(FunnelDress.Part.MOSS, Blocks.MOSS_BLOCK.defaultBlockState());
        STATES.put(FunnelDress.Part.ROOTED_DIRT, Blocks.ROOTED_DIRT.defaultBlockState());
        STATES.put(FunnelDress.Part.COARSE_DIRT, Blocks.COARSE_DIRT.defaultBlockState());
        STATES.put(FunnelDress.Part.DIRT, Blocks.DIRT.defaultBlockState());
        STATES.put(FunnelDress.Part.STONE, Blocks.STONE.defaultBlockState());
        STATES.put(FunnelDress.Part.ANDESITE, Blocks.ANDESITE.defaultBlockState());
        STATES.put(FunnelDress.Part.TUFF, Blocks.TUFF.defaultBlockState());
        STATES.put(FunnelDress.Part.DEEPSLATE, Blocks.DEEPSLATE.defaultBlockState());
        STATES.put(FunnelDress.Part.MOSSY_COBBLE, Blocks.MOSSY_COBBLESTONE.defaultBlockState());
        STATES.put(FunnelDress.Part.MOSSY_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS.defaultBlockState());
        STATES.put(FunnelDress.Part.MUDDY_ROOTS, Blocks.MUDDY_MANGROVE_ROOTS.defaultBlockState());
        STATES.put(FunnelDress.Part.SHORT_GRASS, Blocks.SHORT_GRASS.defaultBlockState());
        STATES.put(FunnelDress.Part.TALL_GRASS, Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER));
        STATES.put(FunnelDress.Part.TALL_GRASS_TOP, Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
        STATES.put(FunnelDress.Part.FERN, Blocks.FERN.defaultBlockState());
        STATES.put(FunnelDress.Part.LARGE_FERN, Blocks.LARGE_FERN.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER));
        STATES.put(FunnelDress.Part.LARGE_FERN_TOP, Blocks.LARGE_FERN.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
        STATES.put(FunnelDress.Part.BUSH, Blocks.BUSH.defaultBlockState());
        STATES.put(FunnelDress.Part.FIREFLY_BUSH, Blocks.FIREFLY_BUSH.defaultBlockState());
        STATES.put(FunnelDress.Part.MOSS_CARPET, Blocks.MOSS_CARPET.defaultBlockState());
        STATES.put(FunnelDress.Part.AZALEA, Blocks.AZALEA.defaultBlockState());
        STATES.put(FunnelDress.Part.FLOWERING_AZALEA, Blocks.FLOWERING_AZALEA.defaultBlockState());
        STATES.put(FunnelDress.Part.BROWN_MUSHROOM, Blocks.BROWN_MUSHROOM.defaultBlockState());
        STATES.put(FunnelDress.Part.RED_MUSHROOM, Blocks.RED_MUSHROOM.defaultBlockState());
        STATES.put(FunnelDress.Part.LEAF_LITTER, Blocks.LEAF_LITTER.defaultBlockState().setValue(BlockStateProperties.SEGMENT_AMOUNT, 3));
        STATES.put(FunnelDress.Part.SMALL_DRIPLEAF, Blocks.SMALL_DRIPLEAF.defaultBlockState()
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
        STATES.put(FunnelDress.Part.HANGING_ROOTS, Blocks.HANGING_ROOTS.defaultBlockState());
        STATES.put(FunnelDress.Part.CAVE_VINES, Blocks.CAVE_VINES_PLANT.defaultBlockState().setValue(CaveVines.BERRIES, false));
        STATES.put(FunnelDress.Part.CAVE_VINES_BERRIES, Blocks.CAVE_VINES.defaultBlockState()
                .setValue(CaveVines.BERRIES, true).setValue(GrowingPlantHeadBlock.AGE, GrowingPlantHeadBlock.MAX_AGE));
        STATES.put(FunnelDress.Part.CAVE_VINES_HEAD, Blocks.CAVE_VINES.defaultBlockState()
                .setValue(CaveVines.BERRIES, false).setValue(GrowingPlantHeadBlock.AGE, GrowingPlantHeadBlock.MAX_AGE));
        STATES.put(FunnelDress.Part.SPORE_BLOSSOM, Blocks.SPORE_BLOSSOM.defaultBlockState());
    }

    private FunnelWriter() {
    }

    /** Dresses the part of layer 2 held by this chunk. Returns whether anything changed. */
    static boolean dress(ChunkAccess chunk, AbyssWorld world, AbyssSegment segment, double[] distance) {
        AbyssShape shape = world.shape();
        FunnelTerrain funnel = shape.funnel();
        ChunkPos pos = chunk.getPos();
        int x0 = pos.getMinBlockX();
        int z0 = pos.getMinBlockZ();
        int yTop = Math.min(chunk.getMaxY(), segment.toY(FunnelTerrain.TOP));
        int yBottom = Math.max(chunk.getMinY(), segment.toY(FunnelTerrain.END - 1));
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
        double shaftMin = Double.MAX_VALUE;
        for (int d = segment.toDepth(yTop); d <= segment.toDepth(yBottom); d++) {
            wallMax = Math.max(wallMax, funnel.maxWall(d));
            shaftMin = Math.min(shaftMin, funnel.shaft(d));
        }
        if (rMax < shaftMin - 2 || rMin > wallMax + 2) {
            return false;
        }
        boolean changed = false;
        fr.abysse.worldgen.shape.AbyssRoutes routes = shape.routes();
        boolean ways = routes.mayTouch(x0, z0, x0 + 15, z0 + 15, segment.toDepth(yTop), segment.toDepth(yBottom));
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                double r = distance[lz * 16 + lx];
                if (r < shaftMin - 2 || r > wallMax + 2) {
                    continue;
                }
                int x = x0 + lx;
                int z = z0 + lz;
                for (int y = yTop; y >= yBottom; y--) {
                    int d = segment.toDepth(y);
                    if (r >= shape.shellRadius(d) - AbyssShape.SHELL_FRINGE) {
                        continue;
                    }
                    FunnelDress.Part part = FunnelDress.at(funnel, x, d, z);
                    if (part == FunnelDress.Part.NONE) {
                        continue;
                    }
                    if (ways && routes.at(x, d, z, r) != fr.abysse.worldgen.shape.RoutePart.NONE) {
                        continue;
                    }
                    BlockState state = switch (part) {
                        case VINE -> vine(funnel, x, d, z);
                        case GLOW_LICHEN -> lichen(funnel, x, d, z);
                        default -> STATES.get(part);
                    };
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

    private static BlockState vine(FunnelTerrain funnel, int x, int d, int z) {
        BlockState state = Blocks.VINE.defaultBlockState();
        boolean any = false;
        if (funnel.solid(x, d, z - 1)) {
            state = state.setValue(VineBlock.NORTH, true);
            any = true;
        }
        if (funnel.solid(x, d, z + 1)) {
            state = state.setValue(VineBlock.SOUTH, true);
            any = true;
        }
        if (funnel.solid(x - 1, d, z)) {
            state = state.setValue(VineBlock.WEST, true);
            any = true;
        }
        if (funnel.solid(x + 1, d, z)) {
            state = state.setValue(VineBlock.EAST, true);
            any = true;
        }
        return any ? state : null;
    }

    private static BlockState lichen(FunnelTerrain funnel, int x, int d, int z) {
        BlockState state = Blocks.GLOW_LICHEN.defaultBlockState();
        boolean any = false;
        int[][] around = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
        Direction[] faces = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
        for (int i = 0; i < 4; i++) {
            if (funnel.solid(x + around[i][0], d, z + around[i][1])) {
                state = state.setValue(MultifaceBlock.getFaceProperty(faces[i]), true);
                any = true;
            }
        }
        return any ? state : null;
    }
}
