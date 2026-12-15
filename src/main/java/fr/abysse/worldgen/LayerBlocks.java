package fr.abysse.worldgen;

import fr.abysse.block.AbysseBlocks;
import fr.abysse.layer.LayerPalette;
import fr.abysse.worldgen.shape.LayerDecor;
import fr.abysse.worldgen.shape.RouteDress;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SpeleothemBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SpeleothemThickness;

/**
 * Block states of the layer decoration ({@link LayerPalette}, {@link LayerDecor}). Built on first
 * use, after the registries are frozen (the mod's own blocks are included).
 */
final class LayerBlocks {
    /** Horizontal directions in the order of {@link LayerPalette#side}: north, east, south, west. */
    static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    private static volatile LayerBlocks instance;

    final Map<LayerPalette.Rock, BlockState> rock = new EnumMap<>(LayerPalette.Rock.class);
    final Map<LayerPalette.Cover, BlockState> cover = new EnumMap<>(LayerPalette.Cover.class);
    final Map<LayerPalette.Plant, BlockState> plant = new EnumMap<>(LayerPalette.Plant.class);
    final Map<LayerDecor.Part, BlockState> decor = new EnumMap<>(LayerDecor.Part.class);
    final BlockState hangingRoots = Blocks.HANGING_ROOTS.defaultBlockState();
    /** Route dressing (vines and fence connections are set by the writer). */
    final Map<RouteDress, BlockState> route = new EnumMap<>(RouteDress.class);
    final BlockState[] vine = new BlockState[4];
    final BlockState[] lichen = new BlockState[4];
    /** Amethyst clusters growing out of a face, pointing away from the rock (index of the rock side). */
    final BlockState[] crystal = new BlockState[4];
    private final BlockState caveVinesHead;
    private final BlockState caveVinesBody;
    private final BlockState dripstoneTip;
    private final BlockState dripstoneFrustum;

    private LayerBlocks() {
        rock.put(LayerPalette.Rock.STONE, Blocks.STONE.defaultBlockState());
        rock.put(LayerPalette.Rock.ANDESITE, Blocks.ANDESITE.defaultBlockState());
        rock.put(LayerPalette.Rock.DIORITE, Blocks.DIORITE.defaultBlockState());
        rock.put(LayerPalette.Rock.TUFF, Blocks.TUFF.defaultBlockState());
        rock.put(LayerPalette.Rock.DEEPSLATE, Blocks.DEEPSLATE.defaultBlockState());
        rock.put(LayerPalette.Rock.SMOOTH_BASALT, Blocks.SMOOTH_BASALT.defaultBlockState());
        rock.put(LayerPalette.Rock.CALCITE, Blocks.CALCITE.defaultBlockState());
        rock.put(LayerPalette.Rock.DRIPSTONE, Blocks.DRIPSTONE_BLOCK.defaultBlockState());
        rock.put(LayerPalette.Rock.BLACKSTONE, Blocks.BLACKSTONE.defaultBlockState());
        rock.put(LayerPalette.Rock.BASALT, Blocks.BASALT.defaultBlockState());
        rock.put(LayerPalette.Rock.PACKED_MUD, Blocks.PACKED_MUD.defaultBlockState());
        rock.put(LayerPalette.Rock.BROWN_TERRACOTTA, Blocks.DYED_TERRACOTTA.pick(DyeColor.BROWN).defaultBlockState());
        rock.put(LayerPalette.Rock.TERRACOTTA, Blocks.TERRACOTTA.defaultBlockState());

        cover.put(LayerPalette.Cover.GRASS_BLOCK, Blocks.GRASS_BLOCK.defaultBlockState());
        cover.put(LayerPalette.Cover.MOSS_BLOCK, Blocks.MOSS_BLOCK.defaultBlockState());
        cover.put(LayerPalette.Cover.ROOTED_DIRT, Blocks.ROOTED_DIRT.defaultBlockState());
        cover.put(LayerPalette.Cover.COARSE_DIRT, Blocks.COARSE_DIRT.defaultBlockState());
        cover.put(LayerPalette.Cover.GRAVEL, Blocks.GRAVEL.defaultBlockState());
        cover.put(LayerPalette.Cover.COBBLED_DEEPSLATE, Blocks.COBBLED_DEEPSLATE.defaultBlockState());
        cover.put(LayerPalette.Cover.MUD, Blocks.MUD.defaultBlockState());
        cover.put(LayerPalette.Cover.BONE_BLOCK, Blocks.BONE_BLOCK.defaultBlockState());
        cover.put(LayerPalette.Cover.SOUL_SOIL, Blocks.SOUL_SOIL.defaultBlockState());

        plant.put(LayerPalette.Plant.SHORT_GRASS, Blocks.SHORT_GRASS.defaultBlockState());
        plant.put(LayerPalette.Plant.FERN, Blocks.FERN.defaultBlockState());
        plant.put(LayerPalette.Plant.DANDELION, Blocks.DANDELION.defaultBlockState());
        plant.put(LayerPalette.Plant.POPPY, Blocks.POPPY.defaultBlockState());
        plant.put(LayerPalette.Plant.CORNFLOWER, Blocks.CORNFLOWER.defaultBlockState());
        plant.put(LayerPalette.Plant.OXEYE_DAISY, Blocks.OXEYE_DAISY.defaultBlockState());
        plant.put(LayerPalette.Plant.LILY_OF_THE_VALLEY, Blocks.LILY_OF_THE_VALLEY.defaultBlockState());
        plant.put(LayerPalette.Plant.MOSS_CARPET, Blocks.MOSS_CARPET.defaultBlockState());
        plant.put(LayerPalette.Plant.AZALEA, Blocks.AZALEA.defaultBlockState());
        plant.put(LayerPalette.Plant.ETERNAL_FLOWER, AbysseBlocks.ETERNAL_FLOWER.get().defaultBlockState());

        for (int i = 0; i < 4; i++) {
            vine[i] = Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(SIDES[i]), true);
            lichen[i] = Blocks.GLOW_LICHEN.defaultBlockState().setValue(MultifaceBlock.getFaceProperty(SIDES[i]), true);
            crystal[i] = Blocks.AMETHYST_CLUSTER.defaultBlockState().setValue(AmethystClusterBlock.FACING, SIDES[i].getOpposite());
        }
        caveVinesHead = Blocks.CAVE_VINES.defaultBlockState().setValue(GrowingPlantHeadBlock.AGE, GrowingPlantHeadBlock.MAX_AGE);
        caveVinesBody = Blocks.CAVE_VINES_PLANT.defaultBlockState();
        dripstoneTip = Blocks.POINTED_DRIPSTONE.defaultBlockState()
                .setValue(SpeleothemBlock.TIP_DIRECTION, Direction.DOWN).setValue(SpeleothemBlock.THICKNESS, SpeleothemThickness.TIP);
        dripstoneFrustum = dripstoneTip.setValue(SpeleothemBlock.THICKNESS, SpeleothemThickness.FRUSTUM);

        decor.put(LayerDecor.Part.JUNGLE_LOG_X, log(Blocks.JUNGLE_LOG, Direction.Axis.X));
        decor.put(LayerDecor.Part.JUNGLE_LOG_Y, log(Blocks.JUNGLE_LOG, Direction.Axis.Y));
        decor.put(LayerDecor.Part.JUNGLE_LOG_Z, log(Blocks.JUNGLE_LOG, Direction.Axis.Z));
        decor.put(LayerDecor.Part.JUNGLE_LEAVES, leaves(Blocks.JUNGLE_LEAVES));
        decor.put(LayerDecor.Part.DARK_LOG_X, log(Blocks.DARK_OAK_LOG, Direction.Axis.X));
        decor.put(LayerDecor.Part.DARK_LOG_Y, log(Blocks.DARK_OAK_LOG, Direction.Axis.Y));
        decor.put(LayerDecor.Part.DARK_LOG_Z, log(Blocks.DARK_OAK_LOG, Direction.Axis.Z));
        decor.put(LayerDecor.Part.AZALEA_LEAVES, leaves(Blocks.AZALEA_LEAVES));
        decor.put(LayerDecor.Part.FLOWERING_AZALEA_LEAVES, leaves(Blocks.FLOWERING_AZALEA_LEAVES));
        decor.put(LayerDecor.Part.CUP_STEM, Blocks.MUSHROOM_STEM.defaultBlockState());
        decor.put(LayerDecor.Part.CUP_BOWL, Blocks.BROWN_MUSHROOM_BLOCK.defaultBlockState());
        decor.put(LayerDecor.Part.HOT_WATER, Blocks.WATER.defaultBlockState());
        decor.put(LayerDecor.Part.STEAM_VENT, AbysseBlocks.STEAM_VENT.get().defaultBlockState());
        decor.put(LayerDecor.Part.RUIN_FLOOR, Blocks.STONE_BRICKS.defaultBlockState());
        decor.put(LayerDecor.Part.RUIN_WALL, Blocks.COBBLESTONE.defaultBlockState());
        decor.put(LayerDecor.Part.RUIN_MOSSY, Blocks.MOSSY_COBBLESTONE.defaultBlockState());
        decor.put(LayerDecor.Part.WHEEL, Blocks.SPRUCE_PLANKS.defaultBlockState());
        decor.put(LayerDecor.Part.HUT_FLOOR, Blocks.SPRUCE_PLANKS.defaultBlockState());
        decor.put(LayerDecor.Part.HUT_WALL, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        decor.put(LayerDecor.Part.HUT_ROOF, Blocks.MOSS_BLOCK.defaultBlockState());
        decor.put(LayerDecor.Part.CHEST, Blocks.CHEST.defaultBlockState());

        route.put(RouteDress.DIRT_PATH, Blocks.DIRT_PATH.defaultBlockState());
        route.put(RouteDress.COARSE_DIRT, Blocks.COARSE_DIRT.defaultBlockState());
        route.put(RouteDress.ROOTED_DIRT, Blocks.ROOTED_DIRT.defaultBlockState());
        route.put(RouteDress.MARK, Blocks.CHISELED_DEEPSLATE.defaultBlockState());
        route.put(RouteDress.ROTTEN_PLANKS, AbysseBlocks.ROTTEN_PLANKS.get().defaultBlockState());
        route.put(RouteDress.BOUNCY_CAP, AbysseBlocks.BOUNCY_CAP.get().defaultBlockState());
        route.put(RouteDress.FRAGILE_CAP, AbysseBlocks.FRAGILE_CAP.get().defaultBlockState());
        route.put(RouteDress.HOT_WATER, Blocks.WATER.defaultBlockState());
        route.put(RouteDress.CUP_FLOOR, Blocks.BROWN_MUSHROOM_BLOCK.defaultBlockState());
        route.put(RouteDress.STEAM_VENT, AbysseBlocks.STEAM_VENT.get().defaultBlockState());
        route.put(RouteDress.FENCE, Blocks.SPRUCE_FENCE.defaultBlockState());
        route.put(RouteDress.LANTERN, Blocks.LANTERN.defaultBlockState());
        route.put(RouteDress.LOG_X, log(Blocks.JUNGLE_LOG, Direction.Axis.X));
        route.put(RouteDress.LOG_Z, log(Blocks.JUNGLE_LOG, Direction.Axis.Z));
        route.put(RouteDress.BURNT_TORCH, AbysseBlocks.BURNT_TORCH.get().defaultBlockState());
        route.put(RouteDress.SKULL, Blocks.SKELETON_SKULL.defaultBlockState());
        route.put(RouteDress.CACHE, Blocks.CHEST.defaultBlockState());
        route.put(RouteDress.SIGN, Blocks.SPRUCE_WALL_SIGN.defaultBlockState());
        route.put(RouteDress.SEEKERS_SIGN, Blocks.SPRUCE_WALL_SIGN.defaultBlockState());
        route.put(RouteDress.HANGING_ROOTS, Blocks.HANGING_ROOTS.defaultBlockState());
        for (LayerDecor.Part part : LayerDecor.Part.values()) {
            if (part != LayerDecor.Part.NONE && !decor.containsKey(part)) {
                throw new IllegalStateException("No block for decoration " + part);
            }
        }
        for (RouteDress dress : RouteDress.values()) {
            if (dress != RouteDress.NONE && dress != RouteDress.VINE && !route.containsKey(dress)) {
                throw new IllegalStateException("No block for route dressing " + dress);
            }
        }
    }

    static LayerBlocks get() {
        LayerBlocks current = instance;
        if (current == null) {
            synchronized (LayerBlocks.class) {
                current = instance;
                if (current == null) {
                    current = new LayerBlocks();
                    instance = current;
                }
            }
        }
        return current;
    }

    private static BlockState log(Block block, Direction.Axis axis) {
        return block.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
    }

    private static BlockState leaves(Block block) {
        return block.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true).setValue(LeavesBlock.DISTANCE, 1);
    }

    /** Segment {@code k} (1 = just under the rock) of a hanging plant of the given length. */
    BlockState hang(LayerPalette.Hang kind, int k, int length, boolean berries) {
        return switch (kind) {
            case HANGING_ROOTS -> hangingRoots;
            case CAVE_VINES -> (k == length ? caveVinesHead : caveVinesBody).setValue(BlockStateProperties.BERRIES, berries);
            case DRIPSTONE -> k == length ? dripstoneTip : dripstoneFrustum;
            case NONE -> throw new IllegalArgumentException();
        };
    }
}
