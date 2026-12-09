package fr.abysse.worldgen;

import fr.abysse.depth.AbyssSegment;
import fr.abysse.worldgen.shape.AbyssCity;
import fr.abysse.worldgen.shape.CityPart;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * Block states of the ruined city of layer 6 ({@link AbyssCity}). Each group of three terraces
 * is built in one stone (tuff, deepslate, blackstone or stone bricks); the rest (wood, crystals,
 * lights, traces) is shared. Chests of relics get their loot table with the chunk.
 */
public final class CityWriter {
    public static final String LOOT_TABLE = "abysse:chests/capital_ruins";

    private record Style(Block wall, Block cracked, Block trim, Block roof, Block paving, Block floor, Block stairs) {
    }

    private static final Style[] STYLES = {
            new Style(Blocks.TUFF_BRICKS, Blocks.POLISHED_TUFF, Blocks.CHISELED_TUFF, Blocks.DEEPSLATE_TILES,
                    Blocks.POLISHED_TUFF, Blocks.TUFF, Blocks.TUFF_BRICK_STAIRS),
            new Style(Blocks.DEEPSLATE_BRICKS, Blocks.CRACKED_DEEPSLATE_BRICKS, Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_TILES,
                    Blocks.POLISHED_DEEPSLATE, Blocks.COBBLED_DEEPSLATE, Blocks.DEEPSLATE_BRICK_STAIRS),
            new Style(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.CHISELED_POLISHED_BLACKSTONE,
                    Blocks.BLACKSTONE, Blocks.POLISHED_BLACKSTONE, Blocks.BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS),
            new Style(Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS, Blocks.DEEPSLATE_TILES,
                    Blocks.POLISHED_ANDESITE, Blocks.COBBLESTONE, Blocks.STONE_BRICK_STAIRS),
    };

    private static final Map<CityPart, BlockState> SHARED = new EnumMap<>(CityPart.class);

    static {
        SHARED.put(CityPart.AIR, Blocks.AIR.defaultBlockState());
        SHARED.put(CityPart.WOOD, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        SHARED.put(CityPart.POST, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState());
        SHARED.put(CityPart.RUBBLE, Blocks.COBBLED_DEEPSLATE.defaultBlockState());
        SHARED.put(CityPart.CRYSTAL_BLOCK, Blocks.AMETHYST_BLOCK.defaultBlockState());
        SHARED.put(CityPart.CRYSTAL, Blocks.AMETHYST_CLUSTER.defaultBlockState());
        SHARED.put(CityPart.CRYSTAL_LIGHT, Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState());
        SHARED.put(CityPart.GLOW_LICHEN, Blocks.GLOW_LICHEN.defaultBlockState().setValue(MultifaceBlock.getFaceProperty(Direction.UP), true));
        SHARED.put(CityPart.CHAIN, Blocks.IRON_CHAIN.defaultBlockState());
        SHARED.put(CityPart.HANGING_LANTERN, Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        SHARED.put(CityPart.LANTERN, Blocks.LANTERN.defaultBlockState());
        SHARED.put(CityPart.WORKBENCH, Blocks.CRAFTING_TABLE.defaultBlockState());
        SHARED.put(CityPart.CHEST, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH));
        SHARED.put(CityPart.BONES, Blocks.BONE_BLOCK.defaultBlockState());
        SHARED.put(CityPart.SKULL, Blocks.SKELETON_SKULL.defaultBlockState());
        SHARED.put(CityPart.WATER, Blocks.WATER.defaultBlockState());
        SHARED.put(CityPart.RUBBLE_NORTH, rubble(Direction.NORTH));
        SHARED.put(CityPart.RUBBLE_SOUTH, rubble(Direction.SOUTH));
        SHARED.put(CityPart.RUBBLE_WEST, rubble(Direction.WEST));
        SHARED.put(CityPart.RUBBLE_EAST, rubble(Direction.EAST));
        SHARED.put(CityPart.LADDER_NORTH, ladder(Direction.NORTH));
        SHARED.put(CityPart.LADDER_SOUTH, ladder(Direction.SOUTH));
        SHARED.put(CityPart.LADDER_WEST, ladder(Direction.WEST));
        SHARED.put(CityPart.LADDER_EAST, ladder(Direction.EAST));
    }

    private CityWriter() {
    }

    private static BlockState rubble(Direction high) {
        return Blocks.COBBLED_DEEPSLATE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, high);
    }

    private static BlockState ladder(Direction facing) {
        return Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, facing);
    }

    /** Stone of terrace k: one style for three terraces in a row. */
    private static Style style(int level) {
        return STYLES[Math.floorMod(level / 3 * 7 + 1, STYLES.length)];
    }

    /** Block of the city at (x, d, z) (the part is neither {@link CityPart#AIR} nor {@link CityPart#ROCK}). */
    static BlockState state(AbyssCity city, int x, int d, int z) {
        CityPart part = city.at(x, d, z);
        BlockState shared = SHARED.get(part);
        if (shared != null) {
            return shared;
        }
        Style style = style(city.level(d));
        return switch (part) {
            case PAVING -> style.paving().defaultBlockState();
            case FLOOR -> style.floor().defaultBlockState();
            case WALL -> style.wall().defaultBlockState();
            case WALL_CRACKED -> style.cracked().defaultBlockState();
            case TRIM -> style.trim().defaultBlockState();
            case ROOF -> style.roof().defaultBlockState();
            case STAIR_NORTH -> style.stairs().defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);
            case STAIR_SOUTH -> style.stairs().defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH);
            case STAIR_WEST -> style.stairs().defaultBlockState().setValue(StairBlock.FACING, Direction.WEST);
            case STAIR_EAST -> style.stairs().defaultBlockState().setValue(StairBlock.FACING, Direction.EAST);
            default -> style.wall().defaultBlockState();
        };
    }

    /** Writes the loot tables of the chests of relics that lie in this chunk. */
    static void blockEntities(ChunkAccess chunk, AbyssWorld world, AbyssSegment segment) {
        AbyssCity city = world.shape().routes().city();
        int dTop = segment.toDepth(chunk.getMaxY());
        int dBottom = segment.toDepth(chunk.getMinY());
        if (dBottom < AbyssCity.TOP || dTop > city.bottom()) {
            return;
        }
        int x0 = chunk.getPos().getMinBlockX();
        int z0 = chunk.getPos().getMinBlockZ();
        for (long[] chest : city.chests(x0, z0, x0 + 15, z0 + 15, dTop, dBottom)) {
            CompoundTag tag = new CompoundTag();
            tag.putString("id", "minecraft:chest");
            tag.putInt("x", (int) chest[0]);
            tag.putInt("y", segment.toY((int) chest[1]));
            tag.putInt("z", (int) chest[2]);
            tag.putString("LootTable", LOOT_TABLE);
            tag.putLong("LootTableSeed", chest[3]);
            chunk.setBlockEntityNbt(tag);
        }
    }
}
