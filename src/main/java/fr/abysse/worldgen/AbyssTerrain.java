package fr.abysse.worldgen;

import fr.abysse.depth.AbyssSegment;
import fr.abysse.layer.LayerPalette;
import fr.abysse.worldgen.shape.LayerDecor;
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
 *
 * <p>Below the vanilla floor the rock is the base rock of each layer ({@link LayerPalette}). A
 * second pass dresses the faces of mixed sections near the void (strata, cover, plants, hanging
 * and climbing plants), a third writes the large decorations ({@link LayerDecor}). Both decide
 * from the shape alone (a mask of what each block is, neighbours outside the chunk sampled), so
 * they are as deterministic as the rest.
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
    /** Stand-in for a block of the Ido Front where its exact part is not needed (base columns). */
    private static final BlockState FRONT = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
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
            case WATER -> WATER_SOURCE;
            case FRONT, CITY -> FRONT;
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
        LayerPalette palette = world.palette();
        ChunkPos pos = chunk.getPos();
        int x0 = pos.getMinBlockX();
        int z0 = pos.getMinBlockZ();
        int minY = chunk.getMinY();
        int maxY = chunk.getMaxY();
        int floor = vanillaFloor;
        // One block of margin around the chunk (and a few rows above and below) for the dressing.
        CaveGrid grid = shape.caveGrid(x0 - 1, z0 - 1, x0 + 16, z0 + 16,
                segment.toDepth(maxY) - LayerPalette.MAX_HANG - 2, segment.toDepth(minY) + LayerPalette.MAX_HANG + 2);
        Mask mask = new Mask(chunk, world, segment, grid, floor);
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
            mask.uniform[index] = vanilla ? Mask.VANILLA : switch (region) {
                case ALL_VOID -> Mask.AIR;
                case ALL_WATER -> Mask.WATER;
                case ALL_ROCK -> Mask.SOLID;
                case ALL_OUTSIDE -> Mask.OTHER;
                case MIXED -> Mask.SOLID;
            };

            switch (region) {
                case ALL_VOID -> {
                    if (!section.hasOnlyAir()) {
                        sections[index] = new LevelChunkSection(new PalettedContainer<>(AIR, STATES), section.getBiomes());
                        changedSurface = true;
                    }
                }
                case ALL_WATER -> {
                    // The sea is far below the vanilla floor: always a fresh section of still water.
                    sections[index] = new LevelChunkSection(new PalettedContainer<>(WATER_SOURCE, STATES), section.getBiomes());
                }
                case ALL_OUTSIDE -> {
                    // Vanilla terrain above the floor, nothing below it.
                }
                case ALL_ROCK -> {
                    if (!vanilla) {
                        sections[index] = rockSection(palette, segment, sectionMinY, section);
                    } else if (bedrockRows) {
                        replaceBedrock(section, sectionMinY, floor);
                    }
                }
                case MIXED -> {
                    byte[] codes = vanilla ? null : new byte[16 * 16 * 16];
                    mask.sections[index] = codes;
                    changedSurface |= shapeSection(section, shape, palette, grid, waterfalls, distance, segment, x0, z0, sectionMinY, vanilla, floor, codes);
                }
            }
        }
        FrontWriter.blockEntities(chunk, world, segment);
        CityWriter.blockEntities(chunk, world, segment);
        LayerDressing.dress(chunk, world, segment, mask, distance);
        changedSurface |= LayerDressing.decorate(chunk, world, segment, mask);
        changedSurface |= LayerDressing.routes(chunk, world, segment, mask, distance);
        if (changedSurface || vanillaFloor == NO_VANILLA) {
            rebuildHeightmaps(chunk);
        }
    }

    /** Base rock of the layer at depth d, below the vanilla floor. */
    static BlockState baseRock(LayerPalette palette, int d) {
        return LayerBlocks.get().rock.get(palette.baseRock(d));
    }

    /** A section of solid rock: one state when the 16 rows share the same base rock. */
    private static LevelChunkSection rockSection(LayerPalette palette, AbyssSegment segment, int sectionMinY, LevelChunkSection old) {
        BlockState[] rows = new BlockState[16];
        boolean same = true;
        for (int ly = 0; ly < 16; ly++) {
            rows[ly] = baseRock(palette, segment.toDepth(sectionMinY + ly));
            same &= rows[ly] == rows[0];
        }
        LevelChunkSection section = new LevelChunkSection(new PalettedContainer<>(rows[0], STATES), old.getBiomes());
        if (!same) {
            for (int ly = 0; ly < 16; ly++) {
                if (rows[ly] == rows[0]) {
                    continue;
                }
                for (int lz = 0; lz < 16; lz++) {
                    for (int lx = 0; lx < 16; lx++) {
                        section.setBlockState(lx, ly, lz, rows[ly], false);
                    }
                }
            }
        }
        return section;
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
            LayerPalette palette,
            CaveGrid grid,
            List<Waterfall> waterfalls,
            double[] distance,
            AbyssSegment segment,
            int x0,
            int z0,
            int sectionMinY,
            boolean vanilla,
            int floor,
            byte[] codes) {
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
                        byte code = switch (region) {
                            case ALL_ROCK -> Mask.SOLID;
                            case ALL_VOID -> Mask.AIR;
                            case ALL_WATER -> Mask.WATER;
                            default -> Mask.OTHER;
                        };
                        if (region == Region.ALL_ROCK) {
                            for (int ly = by; ly < by + SUB_BOX; ly++) {
                                fillRow(section, bx, ly, bz, baseRock(palette, segment.toDepth(sectionMinY + ly)));
                            }
                        } else if (region == Region.ALL_WATER) {
                            for (int ly = by; ly < by + SUB_BOX; ly++) {
                                fillRow(section, bx, ly, bz, WATER_SOURCE);
                            }
                        }
                        Mask.fillBox(codes, bx, by, bz, SUB_BOX, code);
                        continue;
                    }
                    if (vanilla && region == Region.ALL_OUTSIDE) {
                        continue;
                    }
                    for (int ly = by; ly < by + SUB_BOX; ly++) {
                        for (int lz = bz; lz < bz + SUB_BOX; lz++) {
                            for (int lx = bx; lx < bx + SUB_BOX; lx++) {
                                removed |= shapeBlock(section, shape, palette, grid, waterfalls, distance[lz * 16 + lx],
                                        segment, x0, z0, sectionMinY, lx, ly, lz, vanilla, floor, codes);
                            }
                        }
                    }
                }
            }
        }
        return removed;
    }

    private static void fillRow(LevelChunkSection section, int bx, int ly, int bz, BlockState state) {
        for (int lz = bz; lz < bz + SUB_BOX; lz++) {
            for (int lx = bx; lx < bx + SUB_BOX; lx++) {
                section.setBlockState(lx, ly, lz, state, false);
            }
        }
    }

    /** Shapes one block of a mixed section. Returns whether a vanilla block was removed. */
    private static boolean shapeBlock(
            LevelChunkSection section,
            AbyssShape shape,
            LayerPalette palette,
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
            int floor,
            byte[] codes) {
        int x = x0 + lx;
        int y = sectionMinY + ly;
        int z = z0 + lz;
        int d = segment.toDepth(y);
        BlockState rock = vanilla ? rockAt(d) : baseRock(palette, d);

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
            if (codes != null) {
                codes[Mask.index(lx, ly, lz)] = Mask.OTHER;
            }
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
        if (codes != null) {
            codes[Mask.index(lx, ly, lz)] = Mask.code(material);
        }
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
        BlockState placed = material == Material.ROCK || material == Material.PATH_FLOOR ? rock
                : material == Material.FRONT ? FrontWriter.state(shape.routes().front(), x, d, z)
                : material == Material.CITY ? CityWriter.state(shape.routes().city(), x, d, z)
                : deepBlock(material);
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
