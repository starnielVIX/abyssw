package fr.abysse.worldgen;

import fr.abysse.depth.AbyssSegment;
import fr.abysse.worldgen.shape.AbyssLocation;
import fr.abysse.worldgen.shape.AbyssShape;
import fr.abysse.worldgen.shape.AbyssShape.Material;
import fr.abysse.worldgen.shape.AbyssShape.Region;
import fr.abysse.worldgen.shape.AbyssWaterfalls.Part;
import fr.abysse.worldgen.shape.AbyssWaterfalls.Waterfall;
import fr.abysse.worldgen.shape.CaveGrid;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;

/**
 * Writes the Abyss into chunk sections, shared by the overworld generator and the segment
 * generator. Everything is computed from global depth {@code d}, so a block that exists in two
 * dimensions (overlap zones) is written identically in both: this is what makes the
 * transitions invisible.
 *
 * <p>Every 16×16×16 section is first classified with {@link AbyssShape#classify}: sections that
 * are all void, all rock or outside are handled in one go (fresh single-value sections, no
 * per-block work); mixed sections are split into 4×4×4 sub-boxes classified the same way, and
 * only mixed sub-boxes are evaluated block by block, writing straight into the section.
 */
public final class AbyssTerrain {
    /** Fluids closer than this to the void are turned into rock so the Abyss never floods. */
    public static final int FLUID_SEAL_DISTANCE = 4;
    /** Vanilla floor value meaning "no vanilla terrain in this dimension". */
    public static final int NO_VANILLA = Integer.MAX_VALUE / 2;
    /** Vanilla bedrock occupies the first rows above the noise floor. */
    private static final int BEDROCK_ROWS = 6;

    private static final Strategy<BlockState> STATES = Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY);
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState DEEP_ROCK = Blocks.DEEPSLATE.defaultBlockState();
    private static final BlockState SHELL = Blocks.BEDROCK.defaultBlockState();
    private static final BlockState LANTERN = Blocks.LANTERN.defaultBlockState();
    private static final BlockState WORKBENCH = Blocks.CRAFTING_TABLE.defaultBlockState();
    private static final BlockState PLANKS = Blocks.SPRUCE_PLANKS.defaultBlockState();
    private static final BlockState CAP = Blocks.BROWN_MUSHROOM_BLOCK.defaultBlockState();
    private static final BlockState STEM = Blocks.MUSHROOM_STEM.defaultBlockState();
    private static final BlockState TRUNK = Blocks.DARK_OAK_LOG.defaultBlockState();
    private static final BlockState LADDER_NORTH = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH);
    private static final BlockState LADDER_SOUTH = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH);
    private static final BlockState LADDER_WEST = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST);
    private static final BlockState LADDER_EAST = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST);
    private static final BlockState WATER_SOURCE = Blocks.WATER.defaultBlockState();
    private static final BlockState WATER_LIP = Fluids.WATER.getFlowing(7, false).createLegacyBlock();
    private static final BlockState WATER_FALLING = Fluids.WATER.getFlowing(8, true).createLegacyBlock();

    private AbyssTerrain() {
    }

    /** Block of a material below the vanilla floor (where chunks start empty). */
    public static BlockState deepBlock(Material material) {
        return switch (material) {
            case ROCK, PATH_FLOOR -> DEEP_ROCK;
            case SHELL -> SHELL;
            case LANTERN -> LANTERN;
            case WORKBENCH -> WORKBENCH;
            case PLANKS -> PLANKS;
            case CAP -> CAP;
            case STEM -> STEM;
            case TRUNK -> TRUNK;
            case LADDER_NORTH -> LADDER_NORTH;
            case LADDER_SOUTH -> LADDER_SOUTH;
            case LADDER_WEST -> LADDER_WEST;
            case LADDER_EAST -> LADDER_EAST;
            case VOID, CAVE, OUTSIDE, PATH -> AIR;
        };
    }

    /** Rock placed by the Abyss at depth {@code d}: stone near the surface, deepslate below (d &gt; 64, i.e. Y &lt; 0 in the overworld). */
    public static BlockState rockAt(int d) {
        return d <= 64 ? STONE : DEEP_ROCK;
    }

    /**
     * Shapes the Abyss into a chunk of {@code segment}. Rows at or above {@code vanillaFloor}
     * hold vanilla terrain that is carved; rows below it start empty and are filled from
     * {@link AbyssShape} alone (pass {@link #NO_VANILLA} for a segment dimension).
     */
    public static void shapeChunk(ChunkAccess chunk, AbyssWorld world, AbyssSegment segment, int vanillaFloor) {
        AbyssShape shape = world.shape();
        AbyssLocation location = shape.location();
        ChunkPos pos = chunk.getPos();
        int x0 = pos.getMinBlockX();
        int z0 = pos.getMinBlockZ();
        int minY = chunk.getMinY();
        int maxY = chunk.getMaxY();
        int floor = vanillaFloor;
        CaveGrid grid = shape.caveGrid(x0, z0, segment.toDepth(maxY), segment.toDepth(minY));
        double[] distance = new double[256];
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                distance[lz * 16 + lx] = location.distance(x0 + lx + 0.5, z0 + lz + 0.5);
            }
        }

        boolean changedSurface = false;
        LevelChunkSection[] sections = chunk.getSections();
        for (int index = 0; index < sections.length; index++) {
            int sectionMinY = minY + index * 16;
            int sectionMaxY = sectionMinY + 15;
            int dTop = segment.toDepth(sectionMaxY);
            int dBottom = segment.toDepth(sectionMinY);
            List<Waterfall> waterfalls = world.waterfalls().intersecting(x0 - 2, z0 - 2, x0 + 17, z0 + 17, dTop - 2, dBottom + 2);
            Region region = waterfalls.isEmpty() ? shape.classify(x0, z0, x0 + 15, z0 + 15, dTop, dBottom, grid) : Region.MIXED;
            boolean vanilla = sectionMinY >= floor;
            boolean bedrockRows = vanilla && sectionMinY < floor + BEDROCK_ROWS;
            LevelChunkSection section = sections[index];

            switch (region) {
                case ALL_VOID -> {
                    if (!section.hasOnlyAir()) {
                        sections[index] = new LevelChunkSection(new PalettedContainer<>(AIR, STATES), section.getBiomes());
                        changedSurface = true;
                    }
                }
                case ALL_OUTSIDE -> {
                    // Vanilla terrain above the floor, nothing below it.
                }
                case ALL_ROCK -> {
                    if (!vanilla) {
                        sections[index] = new LevelChunkSection(new PalettedContainer<>(DEEP_ROCK, STATES), section.getBiomes());
                    } else if (bedrockRows) {
                        replaceBedrock(section, sectionMinY, floor);
                    }
                }
                case MIXED -> changedSurface |= shapeSection(section, shape, grid, waterfalls, distance, segment, x0, z0, sectionMinY, vanilla, floor);
            }
        }
        if (changedSurface || vanillaFloor == NO_VANILLA) {
            rebuildHeightmaps(chunk);
        }
    }

    private static void replaceBedrock(LevelChunkSection section, int sectionMinY, int floor) {
        for (int y = sectionMinY; y < floor + BEDROCK_ROWS; y++) {
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    if (section.getBlockState(lx, y - sectionMinY, lz).is(Blocks.BEDROCK)) {
                        section.setBlockState(lx, y - sectionMinY, lz, DEEP_ROCK, false);
                    }
                }
            }
        }
    }

    /** Side of the sub-boxes a mixed section is split into before shaping block by block. */
    private static final int SUB_BOX = 4;

    /**
     * Shaping of a mixed section. Each 4×4×4 sub-box is classified first (exactly, see
     * {@link AbyssShape#classify}); only mixed sub-boxes, waterfalls and vanilla terrain are shaped
     * block by block. Returns whether vanilla blocks were removed.
     */
    private static boolean shapeSection(
            LevelChunkSection section,
            AbyssShape shape,
            CaveGrid grid,
            List<Waterfall> waterfalls,
            double[] distance,
            AbyssSegment segment,
            int x0,
            int z0,
            int sectionMinY,
            boolean vanilla,
            int floor) {
        boolean removed = false;
        for (int by = 0; by < 16; by += SUB_BOX) {
            int dTop = segment.toDepth(sectionMinY + by + SUB_BOX - 1);
            int dBottom = segment.toDepth(sectionMinY + by);
            for (int bz = 0; bz < 16; bz += SUB_BOX) {
                for (int bx = 0; bx < 16; bx += SUB_BOX) {
                    Region region = waterfalls.isEmpty()
                            ? shape.classify(x0 + bx, z0 + bz, x0 + bx + SUB_BOX - 1, z0 + bz + SUB_BOX - 1, dTop, dBottom, grid)
                            : Region.MIXED;
                    if (!vanilla && region != Region.MIXED) {
                        // Below the floor the section starts empty: only rock has to be written.
                        if (region == Region.ALL_ROCK) {
                            fillBox(section, bx, by, bz, DEEP_ROCK);
                        }
                        continue;
                    }
                    if (vanilla && region == Region.ALL_OUTSIDE) {
                        continue;
                    }
                    for (int ly = by; ly < by + SUB_BOX; ly++) {
                        for (int lz = bz; lz < bz + SUB_BOX; lz++) {
                            for (int lx = bx; lx < bx + SUB_BOX; lx++) {
                                removed |= shapeBlock(section, shape, grid, waterfalls, distance[lz * 16 + lx],
                                        segment, x0, z0, sectionMinY, lx, ly, lz, vanilla, floor);
                            }
                        }
                    }
                }
            }
        }
        return removed;
    }

    private static void fillBox(LevelChunkSection section, int bx, int by, int bz, BlockState state) {
        for (int ly = by; ly < by + SUB_BOX; ly++) {
            for (int lz = bz; lz < bz + SUB_BOX; lz++) {
                for (int lx = bx; lx < bx + SUB_BOX; lx++) {
                    section.setBlockState(lx, ly, lz, state, false);
                }
            }
        }
    }

    /** Shapes one block of a mixed section. Returns whether a vanilla block was removed. */
    private static boolean shapeBlock(
            LevelChunkSection section,
            AbyssShape shape,
            CaveGrid grid,
            List<Waterfall> waterfalls,
            double r,
            AbyssSegment segment,
            int x0,
            int z0,
            int sectionMinY,
            int lx,
            int ly,
            int lz,
            boolean vanilla,
            int floor) {
        int x = x0 + lx;
        int y = sectionMinY + ly;
        int z = z0 + lz;
        int d = segment.toDepth(y);
        BlockState rock = rockAt(d);

        Part part = Part.NONE;
        boolean nearWaterfall = false;
        for (Waterfall waterfall : waterfalls) {
            Part p = waterfall.at(x, d, z);
            if (p != Part.NONE) {
                part = p;
                break;
            }
            nearWaterfall |= waterfall.intersects(x - 2, z - 2, x + 2, z + 2, d - 2, d + 2);
        }
        if (part != Part.NONE) {
            BlockState forced = switch (part) {
                case AIR -> AIR;
                case ROCK -> rock;
                case WATER_SOURCE -> WATER_SOURCE;
                case WATER_LIP -> WATER_LIP;
                case WATER_FALLING -> WATER_FALLING;
                case NONE -> throw new IllegalStateException();
            };
            if (section.getBlockState(lx, ly, lz) != forced) {
                section.setBlockState(lx, ly, lz, forced, false);
                return true;
            }
            return false;
        }

        Material material = shape.sample(x, d, z, r, grid);
        if (vanilla) {
            BlockState current = section.getBlockState(lx, ly, lz);
            if (material == Material.VOID || material == Material.PATH) {
                if (!current.isAir()) {
                    section.setBlockState(lx, ly, lz, AIR, false);
                    return true;
                }
            } else if (material.routeSolid()) {
                BlockState wanted = material == Material.PATH_FLOOR ? rock : deepBlock(material);
                if (current != wanted) {
                    section.setBlockState(lx, ly, lz, wanted, false);
                    return true;
                }
            } else if (y < floor + BEDROCK_ROWS && current.is(Blocks.BEDROCK)
                    && (material == Material.ROCK || material == Material.CAVE)) {
                section.setBlockState(lx, ly, lz, DEEP_ROCK, false);
            } else if (!current.getFluidState().isEmpty()
                    && (nearWaterfall || nearVoid(shape, x, d, z, r, shape.voidRadius(d)) || shape.routes().near(x, d, z))) {
                section.setBlockState(lx, ly, lz, rock, false);
            }
            return false;
        }
        BlockState placed = deepBlock(material);
        if (!placed.isAir()) {
            section.setBlockState(lx, ly, lz, placed, false);
        }
        return false;
    }

    /** Whether a non-void block is within {@link #FLUID_SEAL_DISTANCE} of the void. */
    static boolean nearVoid(AbyssShape shape, int x, int d, int z, double r, float voidRadius) {
        if (r >= voidRadius + AbyssShape.WALL_AMPLITUDE + FLUID_SEAL_DISTANCE) {
            return false;
        }
        return r < voidRadius + AbyssShape.WALL_AMPLITUDE * shape.wallNoise(x, d, z) + FLUID_SEAL_DISTANCE;
    }

    /** Recomputes the world-generation heightmaps, skipping empty sections. */
    static void rebuildHeightmaps(ChunkAccess chunk) {
        for (Heightmap.Types type : EnumSet.of(Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG)) {
            Heightmap heightmap = new Heightmap(chunk, type);
            LevelChunkSection[] sections = chunk.getSections();
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    column:
                    for (int index = sections.length - 1; index >= 0; index--) {
                        LevelChunkSection section = sections[index];
                        if (section.hasOnlyAir()) {
                            continue;
                        }
                        for (int ly = 15; ly >= 0; ly--) {
                            BlockState state = section.getBlockState(lx, ly, lz);
                            if (type.isOpaque().test(state)) {
                                heightmap.update(lx, chunk.getMinY() + index * 16 + ly, lz, state);
                                break column;
                            }
                        }
                    }
                }
            }
            chunk.setHeightmap(type, heightmap.getRawData());
        }
    }
}
