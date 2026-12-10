package fr.abysse.worldgen;

import fr.abysse.depth.AbyssSegment;
import fr.abysse.worldgen.shape.AbyssShape;
import fr.abysse.worldgen.shape.OrthPart;
import fr.abysse.worldgen.shape.OrthTown;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.StonecutterBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Copies the plan of Orth ({@link OrthTown}) into the chunks of the overworld at decoration. Vanilla
 * features of a chunk may write into its neighbours (trees, rocks), so the decoration of every chunk
 * rewrites the town in the 3×3 chunks around it: the last decoration that can touch a chunk leaves
 * the town whole in it. Around the town, slopes cut the land down to it or fill up to it.
 */
public final class OrthWriter {
    private static final Direction[] DIRECTIONS = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final DyeColor[] COLOURS = {DyeColor.WHITE, DyeColor.RED, DyeColor.BLUE, DyeColor.YELLOW};
    private static final Block[] ROOF_STAIRS = {Blocks.BRICK_STAIRS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.SPRUCE_STAIRS, Blocks.DARK_OAK_STAIRS};
    private static final Block[] ROOF_SLABS = {Blocks.BRICK_SLAB, Blocks.DEEPSLATE_TILE_SLAB, Blocks.SPRUCE_SLAB, Blocks.DARK_OAK_SLAB};
    private static final Block[] ROOF_BLOCKS = {Blocks.BRICKS, Blocks.DEEPSLATE_TILES, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS};
    private static final Block[] FLOWERS = {Blocks.POPPY, Blocks.DANDELION, Blocks.CORNFLOWER, Blocks.ALLIUM};
    /** Deepest a column is filled under the town. */
    private static final int MAX_FILL = 48;

    private static final BlockState[] STATES = new BlockState[OrthPart.values().length << 4];

    private OrthWriter() {
    }

    /** Writes the town into the chunks around {@code center} that it touches. */
    public static void write(WorldGenLevel level, ChunkAccess center, OrthTown town, AbyssShape shape) {
        int cx = center.getPos().x();
        int cz = center.getPos().z();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (town.touches(cx + dx, cz + dz)) {
                    writeChunk(level.getChunk(cx + dx, cz + dz), town, shape);
                }
            }
        }
    }

    private static void writeChunk(ChunkAccess chunk, OrthTown town, AbyssShape shape) {
        int chunkX = chunk.getPos().x();
        int chunkZ = chunk.getPos().z();
        short[] codes = town.chunk(chunkX, chunkZ);
        int yLo = town.yLo();
        int yHi = town.yHi();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int x = (chunkX << 4) + lx;
                int z = (chunkZ << 4) + lz;
                int kind = town.kind(x, z);
                if (kind == OrthTown.NONE) {
                    continue;
                }
                int top = Math.max(chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, lx, lz), yHi);
                if (kind == OrthTown.SLOPE) {
                    slope(chunk, pos, x, z, lx, lz, town.ground(x, z), town.distance(x, z), top, shape);
                    continue;
                }
                int ground = town.ground(x, z);
                for (int y = yLo; y <= yHi; y++) {
                    int code = codes == null ? 0 : codes[town.voxelIndex(lx, y, lz)];
                    pos.set(x, y, z);
                    if (code != 0) {
                        place(chunk, pos, state(town, code, x, y, z));
                    } else if (y > ground) {
                        clear(chunk, pos);
                    }
                }
                for (int y = yHi + 1; y <= top; y++) {
                    clear(chunk, pos.set(x, y, z));
                }
                int fill = town.fill(x, z);
                if (fill != 0) {
                    int y = ground - 1;
                    while (y > yLo && codes != null && codes[town.voxelIndex(lx, y, lz)] != 0) {
                        y--;
                    }
                    BlockState state = state(town, fill, x, y, z);
                    for (int n = 0; n < MAX_FILL && y > chunk.getMinY(); n++, y--) {
                        pos.set(x, y, z);
                        if (!loose(chunk.getBlockState(pos)) || shape.sample(x, AbyssSegment.OVERWORLD.toDepth(y), z) == AbyssShape.Material.VOID) {
                            break;
                        }
                        chunk.setBlockState(pos, state, 0);
                    }
                }
            }
        }
    }

    /** Blends the land into the town: cut down to one block per block of distance above it, filled up to it below. */
    private static void slope(ChunkAccess chunk, BlockPos.MutableBlockPos pos, int x, int z, int lx, int lz, int ground, int distance,
            int top, AbyssShape shape) {
        int surface = top;
        while (surface > chunk.getMinY()) {
            BlockState state = chunk.getBlockState(pos.set(x, surface, z));
            if (!loose(state)) {
                break;
            }
            surface--;
        }
        int cut = ground + 1 + distance;
        if (surface > cut) {
            for (int y = cut + 1; y <= top; y++) {
                clear(chunk, pos.set(x, y, z));
            }
            BlockState below = chunk.getBlockState(pos.set(x, cut, z));
            if (below.is(Blocks.DIRT)) {
                chunk.setBlockState(pos, Blocks.GRASS_BLOCK.defaultBlockState(), 0);
            }
            return;
        }
        int raise = ground - distance;
        if (surface < raise) {
            for (int y = surface + 1; y <= raise; y++) {
                if (shape.sample(x, AbyssSegment.OVERWORLD.toDepth(y), z) == AbyssShape.Material.VOID) {
                    return;
                }
            }
            BlockState old = chunk.getBlockState(pos.set(x, surface, z));
            if (old.is(Blocks.GRASS_BLOCK)) {
                chunk.setBlockState(pos, Blocks.DIRT.defaultBlockState(), 0);
            }
            for (int y = surface + 1; y <= raise; y++) {
                chunk.setBlockState(pos.set(x, y, z), (y == raise ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), 0);
            }
        }
    }

    /** Whether the terrain at a block is loose: air, water, plants, trees. */
    private static boolean loose(BlockState state) {
        return state.isAir() || !state.getFluidState().isEmpty() || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS)
                || state.canBeReplaced() || state.is(BlockTags.SNOW) || state.is(Blocks.BAMBOO) || state.is(Blocks.CACTUS)
                || state.is(Blocks.SUGAR_CANE) || state.is(Blocks.MUSHROOM_STEM) || state.is(Blocks.BROWN_MUSHROOM_BLOCK)
                || state.is(Blocks.RED_MUSHROOM_BLOCK) || state.is(Blocks.BEE_NEST) || state.is(Blocks.PUMPKIN) || state.is(Blocks.MELON);
    }

    private static void clear(ChunkAccess chunk, BlockPos pos) {
        if (!chunk.getBlockState(pos).isAir()) {
            chunk.setBlockState(pos, Blocks.AIR.defaultBlockState(), 0);
        }
    }

    private static void place(ChunkAccess chunk, BlockPos pos, BlockState state) {
        if (chunk.getBlockState(pos) == state) {
            return;
        }
        chunk.setBlockState(pos, state, 0);
        if (state.hasBlockEntity()) {
            // Created from the block state when the chunk is promoted (as WorldGenRegion does).
            CompoundTag tag = new CompoundTag();
            tag.putInt("x", pos.getX());
            tag.putInt("y", pos.getY());
            tag.putInt("z", pos.getZ());
            tag.putString("id", "DUMMY");
            chunk.setBlockEntityNbt(tag);
        }
    }

    // ------------------------------------------------------------------------------- states

    private static BlockState state(OrthTown town, int code, int x, int y, int z) {
        OrthPart part = OrthPart.of(code);
        switch (part) {
            case PAVING, WALL -> {
                int roll = (int) (hash(x, y, z) % 100);
                if (roll < (part == OrthPart.PAVING ? 12 : 10)) {
                    return Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
                }
                if (roll < (part == OrthPart.PAVING ? 20 : 15)) {
                    return Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
                }
                return Blocks.STONE_BRICKS.defaultBlockState();
            }
            case FENCE, PARAPET, WINDOW -> {
                return connected(town, part, x, y, z);
            }
            default -> {
                BlockState state = STATES[code];
                if (state == null) {
                    state = build(part, OrthPart.variant(code), DIRECTIONS[OrthPart.direction(code)]);
                    STATES[code] = state;
                }
                return state;
            }
        }
    }

    private static long hash(int x, int y, int z) {
        long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L;
        h = (h ^ (h >>> 31)) * 0xBF58476D1CE4E5B9L;
        return (h ^ (h >>> 29)) & Long.MAX_VALUE;
    }

    /** Fences, parapets and panes join their own kind and full blocks of the plan. */
    private static BlockState connected(OrthTown town, OrthPart part, int x, int y, int z) {
        boolean[] link = new boolean[4];
        for (int d = 0; d < 4; d++) {
            int code = town.code(x + DIRECTIONS[d].getStepX(), y, z + DIRECTIONS[d].getStepZ());
            if (code != 0) {
                OrthPart other = OrthPart.of(code);
                link[d] = other == part || other.full();
            }
        }
        if (part == OrthPart.PARAPET) {
            BlockState state = Blocks.STONE_BRICK_WALL.defaultBlockState();
            for (int d = 0; d < 4; d++) {
                state = state.setValue(WallBlock.PROPERTY_BY_DIRECTION.get(DIRECTIONS[d]), link[d] ? WallSide.LOW : WallSide.NONE);
            }
            boolean straight = link[0] && link[2] && !link[1] && !link[3] || link[1] && link[3] && !link[0] && !link[2];
            return state.setValue(WallBlock.UP, !straight);
        }
        BlockState state = (part == OrthPart.FENCE ? Blocks.SPRUCE_FENCE : Blocks.GLASS_PANE).defaultBlockState();
        for (int d = 0; d < 4; d++) {
            state = state.setValue(CrossCollisionBlock.PROPERTY_BY_DIRECTION.get(DIRECTIONS[d]), link[d]);
        }
        return state;
    }

    private static BlockState build(OrthPart part, int variant, Direction dir) {
        DyeColor colour = COLOURS[variant];
        return switch (part) {
            case NONE, AIR -> Blocks.AIR.defaultBlockState();
            case STONE -> Blocks.STONE.defaultBlockState();
            case DIRT -> Blocks.DIRT.defaultBlockState();
            case GRASS -> Blocks.GRASS_BLOCK.defaultBlockState();
            case PAVING, WALL -> Blocks.STONE_BRICKS.defaultBlockState();
            case COBBLE -> Blocks.COBBLESTONE.defaultBlockState();
            case CHISELED -> Blocks.CHISELED_STONE_BRICKS.defaultBlockState();
            case POLISHED -> Blocks.POLISHED_ANDESITE.defaultBlockState();
            case SLAB -> Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
            case STAIR -> Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, dir).setValue(StairBlock.HALF, Half.BOTTOM);
            case PARAPET -> Blocks.STONE_BRICK_WALL.defaultBlockState();
            case PLASTER -> switch (variant) {
                case 0 -> Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE).defaultBlockState();
                case 1 -> Blocks.SMOOTH_SANDSTONE.defaultBlockState();
                case 2 -> Blocks.CALCITE.defaultBlockState();
                default -> Blocks.DYED_TERRACOTTA.pick(DyeColor.LIGHT_BLUE).defaultBlockState();
            };
            case LOG -> Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,
                    variant == 1 ? Direction.Axis.X : variant == 2 ? Direction.Axis.Z : Direction.Axis.Y);
            case PLANKS -> Blocks.SPRUCE_PLANKS.defaultBlockState();
            case FLOOR -> Blocks.OAK_PLANKS.defaultBlockState();
            case DECK -> Blocks.DARK_OAK_PLANKS.defaultBlockState();
            case ROOF_STAIR -> ROOF_STAIRS[variant].defaultBlockState().setValue(StairBlock.FACING, dir).setValue(StairBlock.HALF, Half.BOTTOM);
            case ROOF_SLAB -> ROOF_SLABS[variant].defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
            case ROOF_FULL -> ROOF_BLOCKS[variant].defaultBlockState();
            case WINDOW -> Blocks.GLASS_PANE.defaultBlockState();
            case GLASS -> Blocks.GLASS.defaultBlockState();
            case DOOR_LOWER, DOOR_UPPER -> Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, dir)
                    .setValue(DoorBlock.HALF, part == OrthPart.DOOR_LOWER ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER)
                    .setValue(DoorBlock.HINGE, DoorHingeSide.LEFT);
            case FENCE -> Blocks.SPRUCE_FENCE.defaultBlockState();
            case LADDER -> Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, dir);
            case SEAT -> Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, dir).setValue(StairBlock.HALF, Half.BOTTOM);
            case TABLE -> Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
            case LANTERN -> Blocks.LANTERN.defaultBlockState();
            case HANGING_LANTERN -> Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
            case CHAIN -> Blocks.IRON_CHAIN.defaultBlockState();
            case BED_FOOT, BED_HEAD -> Blocks.BED.pick(colour).defaultBlockState().setValue(BedBlock.FACING, dir)
                    .setValue(BedBlock.PART, part == OrthPart.BED_FOOT ? BedPart.FOOT : BedPart.HEAD);
            case CHEST -> Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, dir);
            case BARREL -> Blocks.BARREL.defaultBlockState();
            case CRAFTING -> Blocks.CRAFTING_TABLE.defaultBlockState();
            case FURNACE -> Blocks.FURNACE.defaultBlockState().setValue(AbstractFurnaceBlock.FACING, dir);
            case SMOKER -> Blocks.SMOKER.defaultBlockState().setValue(AbstractFurnaceBlock.FACING, dir);
            case BLAST_FURNACE -> Blocks.BLAST_FURNACE.defaultBlockState().setValue(AbstractFurnaceBlock.FACING, dir);
            case ANVIL -> Blocks.ANVIL.defaultBlockState().setValue(AnvilBlock.FACING, dir);
            case SMITHING -> Blocks.SMITHING_TABLE.defaultBlockState();
            case GRINDSTONE -> Blocks.GRINDSTONE.defaultBlockState().setValue(GrindstoneBlock.FACE, AttachFace.FLOOR).setValue(GrindstoneBlock.FACING, dir);
            case LECTERN -> Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, dir);
            case BOOKSHELF -> Blocks.BOOKSHELF.defaultBlockState();
            case CARTOGRAPHY -> Blocks.CARTOGRAPHY_TABLE.defaultBlockState();
            case LOOM -> Blocks.LOOM.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, dir);
            case COMPOSTER -> Blocks.COMPOSTER.defaultBlockState();
            case HAY -> Blocks.HAY_BLOCK.defaultBlockState();
            case CAULDRON -> Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3);
            case LAVA_CAULDRON -> Blocks.LAVA_CAULDRON.defaultBlockState();
            case BELL -> Blocks.BELL.defaultBlockState().setValue(BellBlock.FACING, dir).setValue(BellBlock.ATTACHMENT, BellAttachType.FLOOR);
            case FLOWER_POT -> Blocks.POTTED_POPPY.defaultBlockState();
            case CARPET -> Blocks.CARPET.pick(colour).defaultBlockState();
            case WOOL -> Blocks.WOOL.pick(colour).defaultBlockState();
            case CAMPFIRE -> Blocks.CAMPFIRE.defaultBlockState();
            case LEAVES -> Blocks.AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            case FLOWER -> FLOWERS[variant].defaultBlockState();
            case BREWING -> Blocks.BREWING_STAND.defaultBlockState();
            case STONECUTTER -> Blocks.STONECUTTER.defaultBlockState().setValue(StonecutterBlock.FACING, dir);
        };
    }
}
