package fr.abysse.worldgen;

import fr.abysse.depth.AbyssSegment;
import fr.abysse.block.AbysseBlocks;
import fr.abysse.worldgen.shape.AbyssShape;
import fr.abysse.worldgen.shape.EdgeDecor;
import fr.abysse.worldgen.shape.EdgeDress;
import fr.abysse.worldgen.shape.EdgeTerrain;
import java.util.EnumMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import java.util.Map;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.material.Fluids;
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

    private static final Map<EdgeDecor.Part, BlockState> DECOR = new EnumMap<>(EdgeDecor.Part.class);

    static {
        DECOR.put(EdgeDecor.Part.CLEAR, Blocks.AIR.defaultBlockState());
        DECOR.put(EdgeDecor.Part.AIR, Blocks.CAVE_AIR.defaultBlockState());
        DECOR.put(EdgeDecor.Part.WATER, Blocks.WATER.defaultBlockState());
        DECOR.put(EdgeDecor.Part.FALLING_WATER, Fluids.WATER.getFlowing(8, true).createLegacyBlock());
        DECOR.put(EdgeDecor.Part.SEAGRASS, Blocks.SEAGRASS.defaultBlockState());
        DECOR.put(EdgeDecor.Part.LILY_PAD, Blocks.LILY_PAD.defaultBlockState());
        DECOR.put(EdgeDecor.Part.SPRAY, AbysseBlocks.WATERFALL_SPRAY.get().defaultBlockState());
        DECOR.put(EdgeDecor.Part.POT, Blocks.DECORATED_POT.defaultBlockState());
        DECOR.put(EdgeDecor.Part.HAY, Blocks.HAY_BLOCK.defaultBlockState());
        DECOR.put(EdgeDecor.Part.TWIGS, Blocks.MANGROVE_ROOTS.defaultBlockState());
        DECOR.put(EdgeDecor.Part.EGG, Blocks.TURTLE_EGG.defaultBlockState());
        DECOR.put(EdgeDecor.Part.STEM, Blocks.MUSHROOM_STEM.defaultBlockState());
        DECOR.put(EdgeDecor.Part.CAP_BEIGE, Blocks.SMOOTH_SANDSTONE.defaultBlockState());
        DECOR.put(EdgeDecor.Part.CAP_BROWN, Blocks.BROWN_MUSHROOM_BLOCK.defaultBlockState());
        DECOR.put(EdgeDecor.Part.CAP_OCHRE, Blocks.DYED_TERRACOTTA.pick(net.minecraft.world.item.DyeColor.ORANGE).defaultBlockState());
        BlockState gills = Blocks.BROWN_MUSHROOM_BLOCK.defaultBlockState();
        for (var face : new net.minecraft.world.level.block.state.properties.BooleanProperty[] {HugeMushroomBlock.NORTH,
                HugeMushroomBlock.EAST, HugeMushroomBlock.SOUTH, HugeMushroomBlock.WEST, HugeMushroomBlock.UP, HugeMushroomBlock.DOWN}) {
            gills = gills.setValue(face, false);
        }
        DECOR.put(EdgeDecor.Part.GILLS, gills);
        DECOR.put(EdgeDecor.Part.MOSS_BLOCK, Blocks.MOSS_BLOCK.defaultBlockState());
        DECOR.put(EdgeDecor.Part.MOSS_CARPET, Blocks.MOSS_CARPET.defaultBlockState());
        DECOR.put(EdgeDecor.Part.RED_MUSHROOM, Blocks.RED_MUSHROOM.defaultBlockState());
        DECOR.put(EdgeDecor.Part.BROWN_MUSHROOM, Blocks.BROWN_MUSHROOM.defaultBlockState());
        DECOR.put(EdgeDecor.Part.LOG_SPRUCE, Blocks.SPRUCE_LOG.defaultBlockState());
        DECOR.put(EdgeDecor.Part.LOG_DARK_OAK, Blocks.DARK_OAK_LOG.defaultBlockState());
        DECOR.put(EdgeDecor.Part.LOG_JUNGLE, Blocks.JUNGLE_LOG.defaultBlockState());
        DECOR.put(EdgeDecor.Part.WOOD_SPRUCE, Blocks.SPRUCE_WOOD.defaultBlockState());
        DECOR.put(EdgeDecor.Part.WOOD_DARK_OAK, Blocks.DARK_OAK_WOOD.defaultBlockState());
        DECOR.put(EdgeDecor.Part.WOOD_JUNGLE, Blocks.JUNGLE_WOOD.defaultBlockState());
        DECOR.put(EdgeDecor.Part.LEAVES_AZALEA, Blocks.AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
        DECOR.put(EdgeDecor.Part.LEAVES_DARK_OAK, Blocks.DARK_OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
        DECOR.put(EdgeDecor.Part.LEAVES_JUNGLE, Blocks.JUNGLE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
        DECOR.put(EdgeDecor.Part.BRACKET, Blocks.BROWN_MUSHROOM_BLOCK.defaultBlockState());
        DECOR.put(EdgeDecor.Part.CALCITE, Blocks.CALCITE.defaultBlockState());
        DECOR.put(EdgeDecor.Part.DIORITE, Blocks.DIORITE.defaultBlockState());
        DECOR.put(EdgeDecor.Part.TUFF, Blocks.TUFF.defaultBlockState());
        DECOR.put(EdgeDecor.Part.ANDESITE, Blocks.ANDESITE.defaultBlockState());
        DECOR.put(EdgeDecor.Part.STONE, Blocks.STONE.defaultBlockState());
        DECOR.put(EdgeDecor.Part.GRASS_BLOCK, Blocks.GRASS_BLOCK.defaultBlockState());
        DECOR.put(EdgeDecor.Part.DIRT, Blocks.DIRT.defaultBlockState());
        DECOR.put(EdgeDecor.Part.GRASS_TUFT, Blocks.SHORT_GRASS.defaultBlockState());
        DECOR.put(EdgeDecor.Part.MOSSY_BRICKS, Blocks.MOSSY_STONE_BRICKS.defaultBlockState());
        DECOR.put(EdgeDecor.Part.BRICKS, Blocks.CRACKED_STONE_BRICKS.defaultBlockState());
        DECOR.put(EdgeDecor.Part.COBBLE, Blocks.COBBLESTONE.defaultBlockState());
        DECOR.put(EdgeDecor.Part.MOSSY_COBBLE, Blocks.MOSSY_COBBLESTONE.defaultBlockState());
        DECOR.put(EdgeDecor.Part.CAMPFIRE_OUT, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
        DECOR.put(EdgeDecor.Part.TENT, Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE).defaultBlockState());
        DECOR.put(EdgeDecor.Part.BARREL, Blocks.BARREL.defaultBlockState());
        DECOR.put(EdgeDecor.Part.SEAT_LOG, Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        DECOR.put(EdgeDecor.Part.LOG_OAK, Blocks.OAK_LOG.defaultBlockState());
        DECOR.put(EdgeDecor.Part.LOG_BIRCH, Blocks.BIRCH_LOG.defaultBlockState());
        DECOR.put(EdgeDecor.Part.LEAVES_OAK, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
        DECOR.put(EdgeDecor.Part.LEAVES_BIRCH, Blocks.BIRCH_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
        DECOR.put(EdgeDecor.Part.LEAVES_SPRUCE, Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
        DECOR.put(EdgeDecor.Part.PLANKS, Blocks.SPRUCE_PLANKS.defaultBlockState());
        // Oriented parts are drawn in the feature's own frame (u east, v south) and turned by the writer.
        DECOR.put(EdgeDecor.Part.ROOF_E, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
        DECOR.put(EdgeDecor.Part.ROOF_W, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
        DECOR.put(EdgeDecor.Part.ROOF_TOP, Blocks.SPRUCE_SLAB.defaultBlockState());
        DECOR.put(EdgeDecor.Part.DOOR_LOWER, Blocks.SPRUCE_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        DECOR.put(EdgeDecor.Part.DOOR_UPPER, Blocks.SPRUCE_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        DECOR.put(EdgeDecor.Part.LANTERN, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
        DECOR.put(EdgeDecor.Part.LANTERN_HANGING, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        DECOR.put(EdgeDecor.Part.WORKBENCH, Blocks.CRAFTING_TABLE.defaultBlockState());
        BlockState bed = Blocks.BED.pick(net.minecraft.world.item.DyeColor.BROWN).defaultBlockState()
                .setValue(AbstractBedBlock.FACING, Direction.EAST);
        DECOR.put(EdgeDecor.Part.BED_FOOT, bed.setValue(AbstractBedBlock.PART, BedPart.FOOT));
        DECOR.put(EdgeDecor.Part.BED_HEAD, bed.setValue(AbstractBedBlock.PART, BedPart.HEAD));
        DECOR.put(EdgeDecor.Part.CAMPFIRE_LIT, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        DECOR.put(EdgeDecor.Part.POST, Blocks.SPRUCE_FENCE.defaultBlockState().setValue(CrossCollisionBlock.WATERLOGGED, true));
        DECOR.put(EdgeDecor.Part.COBWEB, Blocks.COBWEB.defaultBlockState());
        DECOR.put(EdgeDecor.Part.LADDER, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH));
        DECOR.put(EdgeDecor.Part.FENCE, Blocks.SPRUCE_FENCE.defaultBlockState());
        DECOR.put(EdgeDecor.Part.STONE_BRICKS, Blocks.STONE_BRICKS.defaultBlockState());
        // Layer 2: the giant leaves are wool and moss (veins), their trunks dark oak with bare patches.
        DECOR.put(EdgeDecor.Part.LEAF_GREEN, Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.GREEN).defaultBlockState());
        DECOR.put(EdgeDecor.Part.LEAF_DARK, Blocks.DYED_TERRACOTTA.pick(net.minecraft.world.item.DyeColor.GREEN).defaultBlockState());
        DECOR.put(EdgeDecor.Part.STRIPPED_WOOD, Blocks.STRIPPED_OAK_WOOD.defaultBlockState());
        DECOR.put(EdgeDecor.Part.VINE_N, Blocks.VINE.defaultBlockState().setValue(VineBlock.NORTH, true));
        DECOR.put(EdgeDecor.Part.VINE_E, Blocks.VINE.defaultBlockState().setValue(VineBlock.EAST, true));
        DECOR.put(EdgeDecor.Part.VINE_S, Blocks.VINE.defaultBlockState().setValue(VineBlock.SOUTH, true));
        DECOR.put(EdgeDecor.Part.VINE_W, Blocks.VINE.defaultBlockState().setValue(VineBlock.WEST, true));
        DECOR.put(EdgeDecor.Part.LOG_X, Blocks.JUNGLE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        DECOR.put(EdgeDecor.Part.HANGING_ROOTS, Blocks.HANGING_ROOTS.defaultBlockState());
        DECOR.put(EdgeDecor.Part.SHROOMLIGHT, Blocks.SHROOMLIGHT.defaultBlockState());
        DECOR.put(EdgeDecor.Part.ROOTED_DIRT, Blocks.ROOTED_DIRT.defaultBlockState());
        DECOR.put(EdgeDecor.Part.FERN, Blocks.FERN.defaultBlockState());
        DECOR.put(EdgeDecor.Part.FIREFLY_BUSH, Blocks.FIREFLY_BUSH.defaultBlockState());
        DECOR.put(EdgeDecor.Part.CHAIN, Blocks.IRON_CHAIN.defaultBlockState());
        DECOR.put(EdgeDecor.Part.LINK, Blocks.IRON_BLOCK.defaultBlockState());
        DECOR.put(EdgeDecor.Part.ROTTEN_PLANKS, AbysseBlocks.ROTTEN_PLANKS.get().defaultBlockState());
        DECOR.put(EdgeDecor.Part.ROPE, AbysseBlocks.CLIMBING_ROPE.get().defaultBlockState());
        DECOR.put(EdgeDecor.Part.LOG_Z, Blocks.JUNGLE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
    }

    private EdgeWriter() {
    }

    /**
     * Writes the decor of layer 1 ({@link EdgeDecor}) held by this chunk. Soft parts (leaves, ivy,
     * small plants, spray, clearing) only take air or replaceable plants. Returns whether anything changed.
     */
    static boolean decorate(ChunkAccess chunk, AbyssWorld world, AbyssSegment segment) {
        EdgeDecor decor = world.shape().routes().edgeDecor();
        ChunkPos pos = chunk.getPos();
        boolean changed = write(chunk, segment, decor.inChunk(pos.x(), pos.z()), decor);
        changed |= write(chunk, segment, world.shape().routes().funnelDecor().inChunk(pos.x(), pos.z()), null);
        return changed;
    }

    /** Writes features held by this chunk; {@code ivy} finds the faces of the IVY part (none without it). */
    static boolean write(ChunkAccess chunk, AbyssSegment segment, java.util.List<EdgeDecor.Feature> features, EdgeDecor ivy) {
        if (features.isEmpty()) {
            return false;
        }
        ChunkPos pos = chunk.getPos();
        int x0 = pos.getMinBlockX();
        int z0 = pos.getMinBlockZ();
        boolean changed = false;
        for (EdgeDecor.Feature f : features) {
            int ax = Math.max(f.x0, x0);
            int bx = Math.min(f.x1, x0 + 15);
            int az = Math.max(f.z0, z0);
            int bz = Math.min(f.z1, z0 + 15);
            for (int d = f.d0; d <= f.d1; d++) {
                int y = segment.toY(d);
                if (y < chunk.getMinY() || y > chunk.getMaxY()) {
                    continue;
                }
                LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y));
                for (int x = ax; x <= bx; x++) {
                    for (int z = az; z <= bz; z++) {
                        EdgeDecor.Part part = f.at(x, d, z);
                        if (part == EdgeDecor.Part.NONE) {
                            continue;
                        }
                        BlockState state = part == EdgeDecor.Part.IVY ? (ivy == null ? null : ivy(ivy, x, d, z)) : DECOR.get(part);
                        if (state == null) {
                            continue;
                        }
                        if (part.oriented() && (f.turns & 3) != 0) {
                            state = state.rotate(Rotation.values()[f.turns & 3]);
                        }
                        if (part.soft()) {
                            BlockState current = section.getBlockState(x & 15, y & 15, z & 15);
                            if (!current.isAir() && !current.canBeReplaced()) {
                                continue;
                            }
                        }
                        section.setBlockState(x & 15, y & 15, z & 15, state, false);
                        if (part == EdgeDecor.Part.POT) {
                            chunk.setBlockEntityNbt(relicPot(new BlockPos(x, y, z), f.kind.forest() ? FOREST_CACHE_LOOT_TABLE : RELIC_CACHE_LOOT_TABLE));
                        }
                        changed = true;
                    }
                }
            }
        }
        return changed;
    }

    /** Loot of the relic caches of layer 1: one relic of the fourth grade. */
    static final String RELIC_CACHE_LOOT_TABLE = "abysse:chests/relic_cache";

    /** Loot of the caches of the forest of layer 2: one of its six relics (fourth or third grade). */
    static final String FOREST_CACHE_LOOT_TABLE = "abysse:chests/forest_cache";

    /** Block entity data of the pot of a relic cache: its loot table, seeded by the place. */
    private static CompoundTag relicPot(BlockPos pos, String table) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:decorated_pot");
        tag.putInt("x", pos.getX());
        tag.putInt("y", pos.getY());
        tag.putInt("z", pos.getZ());
        tag.putString("LootTable", table);
        tag.putLong("LootTableSeed", (pos.getX() * 0x632BE59BD9B4E019L) ^ (pos.getZ() * 0x85157AF5L) ^ ((long) pos.getY() << 40));
        return tag;
    }

    /** Ivy on every face of the decor (trunk, roots) around the air block. */
    private static BlockState ivy(EdgeDecor decor, int x, int d, int z) {
        BlockState state = Blocks.VINE.defaultBlockState();
        boolean any = false;
        if (decor.at(x, d, z - 1).solid()) {
            state = state.setValue(VineBlock.NORTH, true);
            any = true;
        }
        if (decor.at(x, d, z + 1).solid()) {
            state = state.setValue(VineBlock.SOUTH, true);
            any = true;
        }
        if (decor.at(x - 1, d, z).solid()) {
            state = state.setValue(VineBlock.WEST, true);
            any = true;
        }
        if (decor.at(x + 1, d, z).solid()) {
            state = state.setValue(VineBlock.EAST, true);
            any = true;
        }
        return any ? state : null;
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
        // The ways of layer 1 win over the dressing: no plant, vine or grass in their carved air, on their ropes.
        fr.abysse.worldgen.shape.AbyssRoutes routes = shape.routes();
        boolean ways = routes.mayTouch(x0, z0, x0 + 15, z0 + 15, segment.toDepth(yTop), segment.toDepth(yBottom));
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
                    if (ways && routes.at(x, d, z, r) != fr.abysse.worldgen.shape.RoutePart.NONE) {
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
