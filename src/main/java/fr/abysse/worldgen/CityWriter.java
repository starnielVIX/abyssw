package fr.abysse.worldgen;

import fr.abysse.block.AbysseBlocks;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.worldgen.shape.AbyssCity;
import fr.abysse.worldgen.shape.CityPart;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * Block states of the ruined city of layer 6 ({@link AbyssCity}). Each district is built in one of
 * four stones (golden sandstone, ochre terracotta, mud brick, pale sandstone); the megastructures in
 * golden stone with ochre bands, carved rings and glowing hearts; the rest (moss, wood, crystals,
 * lights, the great mushroom) is shared. Chests of relics get their loot table with the chunk.
 */
public final class CityWriter {
    public static final String LOOT_TABLE = "abysse:chests/capital_ruins";
    /** Chests of the dwellers of the living city: taking from them is theft. */
    public static final String DWELLER_LOOT_TABLE = "abysse:chests/narehate_home";

    private record Style(Block wall, Block cracked, Block trim, Block roof, Block paving, Block floor, Block stairs) {
    }

    private static final Style[] STYLES = {
            // Golden sandstone, ochre terracotta, mud brick, pale stone: the colours of the ruins.
            new Style(Blocks.CUT_SANDSTONE, Blocks.SANDSTONE, Blocks.CHISELED_SANDSTONE, Blocks.DYED_TERRACOTTA.pick(DyeColor.ORANGE),
                    Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE, Blocks.SANDSTONE_STAIRS),
            new Style(Blocks.DYED_TERRACOTTA.pick(DyeColor.YELLOW), Blocks.TERRACOTTA, Blocks.CUT_SANDSTONE, Blocks.DYED_TERRACOTTA.pick(DyeColor.BROWN),
                    Blocks.PACKED_MUD, Blocks.PACKED_MUD, Blocks.MUD_BRICK_STAIRS),
            new Style(Blocks.MUD_BRICKS, Blocks.PACKED_MUD, Blocks.CHISELED_SANDSTONE, Blocks.DRIPSTONE_BLOCK,
                    Blocks.SMOOTH_SANDSTONE, Blocks.MUD_BRICKS, Blocks.MUD_BRICK_STAIRS),
            new Style(Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE, Blocks.CHISELED_SANDSTONE, Blocks.DYED_TERRACOTTA.pick(DyeColor.YELLOW),
                    Blocks.CUT_SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.SMOOTH_SANDSTONE_STAIRS),
    };

    private static final Map<CityPart, BlockState> SHARED = new EnumMap<>(CityPart.class);

    static {
        SHARED.put(CityPart.AIR, Blocks.AIR.defaultBlockState());
        SHARED.put(CityPart.WOOD, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        SHARED.put(CityPart.POST, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState());
        SHARED.put(CityPart.RUBBLE, Blocks.SANDSTONE.defaultBlockState());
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
        // The living city.
        BlockState bed = Blocks.BED.pick(DyeColor.BROWN).defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
        SHARED.put(CityPart.BED_FOOT, bed.setValue(BedBlock.PART, BedPart.FOOT));
        SHARED.put(CityPart.BED_HEAD, bed.setValue(BedBlock.PART, BedPart.HEAD));
        SHARED.put(CityPart.VILLAGE_CHEST, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.EAST));
        SHARED.put(CityPart.FURNACE, Blocks.FURNACE.defaultBlockState().setValue(AbstractFurnaceBlock.FACING, Direction.SOUTH));
        SHARED.put(CityPart.SMOKER, Blocks.SMOKER.defaultBlockState().setValue(AbstractFurnaceBlock.FACING, Direction.SOUTH));
        SHARED.put(CityPart.CARTOGRAPHY, Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
        SHARED.put(CityPart.LECTERN, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.SOUTH));
        SHARED.put(CityPart.ANVIL, Blocks.ANVIL.defaultBlockState().setValue(AnvilBlock.FACING, Direction.EAST));
        SHARED.put(CityPart.BLAST_FURNACE, Blocks.BLAST_FURNACE.defaultBlockState().setValue(AbstractFurnaceBlock.FACING, Direction.SOUTH));
        SHARED.put(CityPart.BARREL, Blocks.BARREL.defaultBlockState());
        SHARED.put(CityPart.COMPOSTER, Blocks.COMPOSTER.defaultBlockState());
        SHARED.put(CityPart.FLOWER_POT, Blocks.POTTED_ALLIUM.defaultBlockState());
        SHARED.put(CityPart.CANDLE, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true));
        SHARED.put(CityPart.NOTE_BLOCK, Blocks.NOTE_BLOCK.defaultBlockState());
        SHARED.put(CityPart.JUKEBOX, Blocks.JUKEBOX.defaultBlockState());
        SHARED.put(CityPart.GRINDSTONE, Blocks.GRINDSTONE.defaultBlockState().setValue(GrindstoneBlock.FACE, AttachFace.FLOOR));
        SHARED.put(CityPart.BREWING_STAND, Blocks.BREWING_STAND.defaultBlockState());
        SHARED.put(CityPart.CAULDRON, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        SHARED.put(CityPart.BELL, Blocks.BELL.defaultBlockState());
        SHARED.put(CityPart.AWNING, Blocks.WOOL.pick(DyeColor.PURPLE).defaultBlockState());
        SHARED.put(CityPart.MOSS, Blocks.MOSS_CARPET.defaultBlockState());
        // The spiral and its megastructures.
        SHARED.put(CityPart.SOIL, Blocks.COARSE_DIRT.defaultBlockState());
        SHARED.put(CityPart.MUD, Blocks.PACKED_MUD.defaultBlockState());
        SHARED.put(CityPart.MOSS_BLOCK, Blocks.MOSS_BLOCK.defaultBlockState());
        SHARED.put(CityPart.GOLD_BAND, Blocks.DYED_TERRACOTTA.pick(DyeColor.YELLOW).defaultBlockState());
        SHARED.put(CityPart.GOLD_CARVING, Blocks.CHISELED_SANDSTONE.defaultBlockState());
        SHARED.put(CityPart.GOLD_LIGHT, Blocks.OCHRE_FROGLIGHT.defaultBlockState());
        SHARED.put(CityPart.TRAVERTINE, Blocks.CALCITE.defaultBlockState());
        SHARED.put(CityPart.TRUNK, Blocks.PALE_OAK_WOOD.defaultBlockState());
        SHARED.put(CityPart.TRUNK_ALT, Blocks.MUSHROOM_STEM.defaultBlockState());
        SHARED.put(CityPart.CAP, Blocks.BROWN_MUSHROOM_BLOCK.defaultBlockState());
        SHARED.put(CityPart.SHROOMLIGHT, Blocks.SHROOMLIGHT.defaultBlockState());
        SHARED.put(CityPart.GLOW_VINE, Blocks.CAVE_VINES_PLANT.defaultBlockState().setValue(CaveVines.BERRIES, true));
        SHARED.put(CityPart.GLOW_VINE_TIP, Blocks.CAVE_VINES.defaultBlockState().setValue(CaveVines.BERRIES, true));
        SHARED.put(CityPart.FLOOR_LICHEN, Blocks.GLOW_LICHEN.defaultBlockState().setValue(MultifaceBlock.getFaceProperty(Direction.DOWN), true));
    }

    /** Flowers of the gardens of the living city. */
    private static final BlockState[] FLOWERS = {
            Blocks.ALLIUM.defaultBlockState(), Blocks.AZURE_BLUET.defaultBlockState(), Blocks.LILY_OF_THE_VALLEY.defaultBlockState(),
    };

    private CityWriter() {
    }

    private static BlockState rubble(Direction high) {
        return Blocks.SANDSTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, high);
    }

    private static BlockState ladder(Direction facing) {
        return Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, facing);
    }

    /** Block of the city at (x, d, z) (the part is neither {@link CityPart#AIR} nor {@link CityPart#ROCK}). */
    static BlockState state(AbyssCity city, int x, int d, int z) {
        CityPart part = city.at(x, d, z);
        BlockState shared = SHARED.get(part);
        if (shared != null) {
            return shared;
        }
        if (part == CityPart.FLOWER) {
            return FLOWERS[Math.floorMod(x * 7 + z * 13, FLOWERS.length)];
        }
        int pick = Math.floorMod(x * 31 + d * 17 + z * 13, 11);
        if (part == CityPart.GOLD_WALL) {
            return (pick < 8 ? Blocks.SMOOTH_SANDSTONE : pick < 10 ? Blocks.CUT_SANDSTONE : Blocks.SANDSTONE).defaultBlockState();
        }
        if (part == CityPart.AZALEA) {
            return (pick < 6 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        }
        if (part == CityPart.STEAM_VENT) {
            return AbysseBlocks.STEAM_VENT.get().defaultBlockState();
        }
        Style style = STYLES[city.style(x, z)];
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
            // The city only stands in the void: a lot cut by the wall, a route or a seam has no chest.
            BlockPos pos = new BlockPos((int) chest[0], segment.toY((int) chest[1]), (int) chest[2]);
            if (!chunk.getBlockState(pos).is(Blocks.CHEST)) {
                continue;
            }
            CompoundTag tag = new CompoundTag();
            tag.putString("id", "minecraft:chest");
            tag.putInt("x", (int) chest[0]);
            tag.putInt("y", segment.toY((int) chest[1]));
            tag.putInt("z", (int) chest[2]);
            tag.putString("LootTable", chest[4] == 1 ? DWELLER_LOOT_TABLE : LOOT_TABLE);
            tag.putLong("LootTableSeed", chest[3]);
            chunk.setBlockEntityNbt(tag);
        }
    }
}
