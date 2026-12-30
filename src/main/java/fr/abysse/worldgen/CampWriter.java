package fr.abysse.worldgen;

import fr.abysse.depth.AbyssSegment;
import fr.abysse.worldgen.shape.SeekersCamp;
import fr.abysse.worldgen.shape.SeekersCamp.Part;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.CaveVinesPlantBlock;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.EndRodBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Writes the Seekers' Camp ({@link SeekersCamp}) into a chunk, after the forest, so the ball and its trunks win over
 * anything the forest put there. Every block is a function of the plan and the depth: identical in every dimension
 * that holds it.
 */
final class CampWriter {
    private static final Map<Part, BlockState> STATES = new EnumMap<>(Part.class);

    static {
        STATES.put(Part.MOSS, Blocks.MOSS_BLOCK.defaultBlockState());
        STATES.put(Part.MOSS_CARPET, Blocks.MOSS_CARPET.defaultBlockState());
        STATES.put(Part.AZALEA_LEAVES, Blocks.AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
        STATES.put(Part.FLOWERING_AZALEA, Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
        STATES.put(Part.HANGING_ROOTS, Blocks.HANGING_ROOTS.defaultBlockState());
        STATES.put(Part.CAVE_VINES, Blocks.CAVE_VINES_PLANT.defaultBlockState());
        STATES.put(Part.CAVE_VINES_LIT, Blocks.CAVE_VINES_PLANT.defaultBlockState().setValue(CaveVinesPlantBlock.BERRIES, true));
        STATES.put(Part.WALL, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        STATES.put(Part.WALL_LOG, Blocks.STRIPPED_SPRUCE_WOOD.defaultBlockState());
        STATES.put(Part.FLOOR, Blocks.SPRUCE_PLANKS.defaultBlockState());
        STATES.put(Part.POST, Blocks.DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y));
        STATES.put(Part.STAIRS, Blocks.OAK_STAIRS.defaultBlockState());
        STATES.put(Part.FENCE, Blocks.SPRUCE_FENCE.defaultBlockState());
        STATES.put(Part.LANTERN, Blocks.LANTERN.defaultBlockState());
        STATES.put(Part.HANGING_LANTERN, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        STATES.put(Part.GLASS, Blocks.GLASS.defaultBlockState());
        STATES.put(Part.BRASS, Blocks.CUT_COPPER.waxed().unaffected().defaultBlockState());
        STATES.put(Part.BRASS_BLOCK, Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState());
        STATES.put(Part.TINTED_GLASS, Blocks.TINTED_GLASS.defaultBlockState());
        STATES.put(Part.LIGHTNING_ROD, Blocks.LIGHTNING_ROD.waxed().unaffected().defaultBlockState());
        STATES.put(Part.END_ROD, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP));
        STATES.put(Part.IRON_BARS, Blocks.IRON_BARS.defaultBlockState());
        STATES.put(Part.BRICKS, Blocks.BRICKS.defaultBlockState());
        STATES.put(Part.CAMPFIRE, Blocks.CAMPFIRE.defaultBlockState());
        STATES.put(Part.CHAIN, Blocks.IRON_CHAIN.defaultBlockState());
        STATES.put(Part.TRUNK, Blocks.SPRUCE_WOOD.defaultBlockState());
        STATES.put(Part.TRUNK_DARK, Blocks.DARK_OAK_WOOD.defaultBlockState());
        STATES.put(Part.SOUL_SAND, Blocks.SOUL_SAND.defaultBlockState());
        STATES.put(Part.BUBBLES, Blocks.BUBBLE_COLUMN.defaultBlockState().setValue(BubbleColumnBlock.DRAG_DOWN, false));
        STATES.put(Part.SIGN, Blocks.OAK_SIGN.defaultBlockState());
        STATES.put(Part.HANGING_SIGN, Blocks.OAK_HANGING_SIGN.defaultBlockState().setValue(CeilingHangingSignBlock.ATTACHED, true));
        STATES.put(Part.BED_FOOT, Blocks.BED.pick(net.minecraft.world.item.DyeColor.GREEN).defaultBlockState().setValue(net.minecraft.world.level.block.AbstractBedBlock.PART, BedPart.FOOT));
        STATES.put(Part.BED_HEAD, Blocks.BED.pick(net.minecraft.world.item.DyeColor.GREEN).defaultBlockState().setValue(net.minecraft.world.level.block.AbstractBedBlock.PART, BedPart.HEAD));
        STATES.put(Part.WHITE_BED_FOOT, Blocks.BED.pick(net.minecraft.world.item.DyeColor.WHITE).defaultBlockState().setValue(net.minecraft.world.level.block.AbstractBedBlock.PART, BedPart.FOOT));
        STATES.put(Part.WHITE_BED_HEAD, Blocks.BED.pick(net.minecraft.world.item.DyeColor.WHITE).defaultBlockState().setValue(net.minecraft.world.level.block.AbstractBedBlock.PART, BedPart.HEAD));
        STATES.put(Part.BARREL, Blocks.BARREL.defaultBlockState());
        STATES.put(Part.CHEST, Blocks.CHEST.defaultBlockState());
        STATES.put(Part.CRAFTING_TABLE, Blocks.CRAFTING_TABLE.defaultBlockState());
        STATES.put(Part.SMITHING_TABLE, Blocks.SMITHING_TABLE.defaultBlockState());
        STATES.put(Part.ANVIL, Blocks.ANVIL.defaultBlockState());
        STATES.put(Part.GRINDSTONE, Blocks.GRINDSTONE.defaultBlockState().setValue(GrindstoneBlock.FACE, AttachFace.FLOOR));
        STATES.put(Part.LOOM, Blocks.LOOM.defaultBlockState());
        STATES.put(Part.STONECUTTER, Blocks.STONECUTTER.defaultBlockState());
        STATES.put(Part.CARTOGRAPHY_TABLE, Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
        STATES.put(Part.LECTERN, Blocks.LECTERN.defaultBlockState());
        STATES.put(Part.BREWING_STAND, Blocks.BREWING_STAND.defaultBlockState());
        STATES.put(Part.CAULDRON, Blocks.CAULDRON.defaultBlockState());
        STATES.put(Part.SMOKER, Blocks.SMOKER.defaultBlockState());
        STATES.put(Part.FURNACE, Blocks.FURNACE.defaultBlockState());
        STATES.put(Part.BOOKSHELF, Blocks.BOOKSHELF.defaultBlockState());
        STATES.put(Part.BELL, Blocks.BELL.defaultBlockState().setValue(BellBlock.ATTACHMENT, BellAttachType.FLOOR));
        STATES.put(Part.CHAIR, Blocks.SPRUCE_STAIRS.defaultBlockState());
        STATES.put(Part.TABLE, Blocks.SPRUCE_FENCE.defaultBlockState());
        STATES.put(Part.TABLE_TOP, Blocks.SPRUCE_PRESSURE_PLATE.defaultBlockState());
        STATES.put(Part.SPYGLASS_STAND, Blocks.COPPER_LANTERN.waxed().unaffected().defaultBlockState());
        STATES.put(Part.AIR, Blocks.AIR.defaultBlockState());
    }

    private CampWriter() {
    }

    /** The state of a part of the camp, turned to its facing where it has one. */
    static BlockState state(int code) {
        Part part = SeekersCamp.part(code);
        BlockState state = STATES.get(part);
        Direction facing = Direction.from2DDataValue(SeekersCamp.facing(code));
        if (part == Part.SIGN) {
            return state.setValue(StandingSignBlock.ROTATION, facing.get2DDataValue() * 4);
        }
        if (part == Part.HANGING_SIGN) {
            return state.setValue(CeilingHangingSignBlock.ROTATION, facing.get2DDataValue() * 4);
        }
        if (state.hasProperty(HorizontalDirectionalBlock.FACING)) {
            return state.setValue(HorizontalDirectionalBlock.FACING, facing);
        }
        if (state.hasProperty(StairBlock.FACING)) {
            return state.setValue(StairBlock.FACING, facing);
        }
        if (state.hasProperty(BlockStateProperties.FACING) && part != Part.END_ROD && part != Part.LIGHTNING_ROD) {
            return state.setValue(BlockStateProperties.FACING, facing);
        }
        return state;
    }

    static boolean write(ChunkAccess chunk, AbyssWorld world, AbyssSegment segment) {
        SeekersCamp camp = world.shape().routes().funnelDecor().camp();
        ChunkPos pos = chunk.getPos();
        List<int[]> blocks = camp.inChunk(pos.x(), pos.z());
        boolean changed = false;
        for (int[] b : blocks) {
            int y = segment.toY(b[1]);
            if (y < chunk.getMinY() || y > chunk.getMaxY()) {
                continue;
            }
            LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y));
            section.setBlockState(b[0] & 15, y & 15, b[2] & 15, state(b[3]), false);
            changed = true;
        }
        return changed;
    }
}
