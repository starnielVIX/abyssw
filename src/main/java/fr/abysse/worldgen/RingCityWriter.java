package fr.abysse.worldgen;

import fr.abysse.worldgen.shape.OrthPart;
import fr.abysse.worldgen.shape.RingCity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.BeetrootBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FarmlandBlock;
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
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.StonecutterBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.entity.SignText;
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
import net.minecraft.world.level.material.Fluids;

/**
 * Writes the plan of one chunk of the town ({@link RingCity#plan}) into the chunk: block states, the
 * text of the signs and the designs of the banners. Every block of the plan is a function of the
 * plan alone, so chunks join without seams whatever order they are generated in.
 */
public final class RingCityWriter {
    private static final Direction[] DIRECTIONS = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final DyeColor[] COLOURS = {DyeColor.WHITE, DyeColor.RED, DyeColor.BLUE, DyeColor.YELLOW};
    private static final Block[] FLOWERS = {Blocks.POPPY, Blocks.DANDELION, Blocks.CORNFLOWER, Blocks.ALLIUM};
    private static final Block[] CROPS = {Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, Blocks.BEETROOTS};
    private static final WeatheringCopper.WeatherState[] WEATHER = WeatheringCopper.WeatherState.values();
    private static final BlockState[] STATES = new BlockState[OrthPart.values().length << 4];

    private RingCityWriter() {
    }

    /** Writes the town's blocks of {@code plan} into {@code chunk} (only the chunk's own columns). */
    public static void write(ChunkAccess chunk, RingCity.Plan plan) {
        int x0 = chunk.getPos().getMinBlockX();
        int z0 = chunk.getPos().getMinBlockZ();
        int minY = Math.max(RingCity.Y_LO, chunk.getMinY());
        int maxY = Math.min(RingCity.Y_HI, chunk.getMaxY());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int x = x0 + lx;
                int z = z0 + lz;
                for (int y = minY; y <= maxY; y++) {
                    int code = plan.code(x, y, z);
                    if (code == 0) {
                        continue;
                    }
                    pos.set(x, y, z);
                    BlockState state = state(plan, code, x, y, z);
                    if (chunk.getBlockState(pos) == state && !state.hasBlockEntity()) {
                        continue;
                    }
                    chunk.setBlockState(pos, state, 0);
                    if (state.hasBlockEntity()) {
                        chunk.setBlockEntityNbt(blockEntity(plan, OrthPart.of(code), state, pos));
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------------------- block entities

    private static CompoundTag blockEntity(RingCity.Plan plan, OrthPart part, BlockState state, BlockPos pos) {
        RingCity.Extra extra = plan.extras.get(RingCity.key(pos.getX(), pos.getY(), pos.getZ()));
        CompoundTag tag = new CompoundTag();
        tag.putInt("x", pos.getX());
        tag.putInt("y", pos.getY());
        tag.putInt("z", pos.getZ());
        if ((part == OrthPart.SIGN || part == OrthPart.HANGING_SIGN) && extra instanceof RingCity.Sign sign) {
            tag.putString("id", part == OrthPart.SIGN ? "minecraft:sign" : "minecraft:hanging_sign");
            SignText text = text(sign.lines());
            tag.put("front_text", SignText.CODEC.encodeStart(NbtOps.INSTANCE, text).getOrThrow());
            tag.put("back_text", SignText.CODEC.encodeStart(NbtOps.INSTANCE, sign.hanging() ? text : text(List.of())).getOrThrow());
            tag.putBoolean("is_waxed", true);
            return tag;
        }
        if (part == OrthPart.BANNER && extra instanceof RingCity.Banner banner) {
            tag.putString("id", "minecraft:banner");
            ListTag layers = new ListTag();
            for (String[] layer : design(banner.design()).layers) {
                CompoundTag entry = new CompoundTag();
                entry.putString("pattern", "minecraft:" + layer[0]);
                entry.putString("color", layer[1]);
                layers.add(entry);
            }
            tag.put("patterns", layers);
            return tag;
        }
        // Created from the block state when the chunk is promoted (as WorldGenRegion does).
        tag.putString("id", "DUMMY");
        return tag;
    }

    private static SignText text(List<RingCity.Line> lines) {
        Component[] out = new Component[4];
        for (int i = 0; i < 4; i++) {
            out[i] = i < lines.size() ? line(lines.get(i)) : Component.empty();
        }
        List<Component> list = List.of(out);
        return new SignText(list, list, DyeColor.BLACK, false);
    }

    private static Component line(RingCity.Line line) {
        MutableComponent c = Component.literal(line.arrow().isEmpty() ? "" : line.arrow() + " ");
        if (line.key() != null) {
            c.append(Component.translatable(line.key()));
        }
        if (!line.literal().isEmpty()) {
            c.append(Component.literal(line.literal()));
        }
        return c;
    }

    /** The banner of each building of the centre: its colour and its symbol. */
    private record Design(DyeColor base, List<String[]> layers) {
    }

    private static Design design(String place) {
        List<String[]> layers = new ArrayList<>();
        DyeColor base;
        switch (place) {
            case "guild" -> {
                // A white whistle on blue.
                base = DyeColor.BLUE;
                layers.add(new String[] {"stripe_center", "white"});
                layers.add(new String[] {"circle", "white"});
                layers.add(new String[] {"border", "yellow"});
            }
            case "market" -> {
                base = DyeColor.YELLOW;
                layers.add(new String[] {"rhombus", "red"});
                layers.add(new String[] {"circle", "yellow"});
                layers.add(new String[] {"border", "brown"});
            }
            case "museum" -> {
                // A copper dome on its columns.
                base = DyeColor.WHITE;
                layers.add(new String[] {"triangle_top", "cyan"});
                layers.add(new String[] {"small_stripes", "light_gray"});
                layers.add(new String[] {"border", "cyan"});
            }
            case "forge" -> {
                base = DyeColor.BLACK;
                layers.add(new String[] {"gradient_up", "orange"});
                layers.add(new String[] {"triangles_bottom", "red"});
            }
            case "inn" -> {
                // A tankard with its foam.
                base = DyeColor.BROWN;
                layers.add(new String[] {"circle", "yellow"});
                layers.add(new String[] {"stripe_top", "white"});
                layers.add(new String[] {"border", "orange"});
            }
            case "orphanage" -> {
                base = DyeColor.PINK;
                layers.add(new String[] {"flower", "white"});
                layers.add(new String[] {"border", "magenta"});
            }
            case "mill" -> {
                base = DyeColor.LIME;
                layers.add(new String[] {"cross", "white"});
                layers.add(new String[] {"circle", "brown"});
            }
            case "harbour" -> {
                base = DyeColor.LIGHT_BLUE;
                layers.add(new String[] {"triangles_bottom", "blue"});
                layers.add(new String[] {"stripe_center", "brown"});
            }
            default -> base = DyeColor.WHITE;
        }
        return new Design(base, layers);
    }

    // ------------------------------------------------------------------------------- states

    private static final Block[] PLANKS = {Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.OAK_PLANKS, Blocks.BIRCH_PLANKS};
    private static final Block[] PLANKS_B = {Blocks.JUNGLE_PLANKS, Blocks.ACACIA_PLANKS, Blocks.MANGROVE_PLANKS, Blocks.PALE_OAK_PLANKS};
    private static final Block[] WOOD_STAIRS = {Blocks.SPRUCE_STAIRS, Blocks.DARK_OAK_STAIRS, Blocks.OAK_STAIRS, Blocks.BIRCH_STAIRS};
    private static final Block[] WOOD_SLABS = {Blocks.SPRUCE_SLAB, Blocks.DARK_OAK_SLAB, Blocks.OAK_SLAB, Blocks.BIRCH_SLAB};
    private static final Block[] DOORS = {Blocks.SPRUCE_DOOR, Blocks.DARK_OAK_DOOR, Blocks.OAK_DOOR, Blocks.BIRCH_DOOR};
    private static final Block[] FENCES = {Blocks.SPRUCE_FENCE, Blocks.DARK_OAK_FENCE, Blocks.OAK_FENCE, Blocks.BIRCH_FENCE};
    private static final Block[] TRAPDOORS = {Blocks.SPRUCE_TRAPDOOR, Blocks.DARK_OAK_TRAPDOOR, Blocks.OAK_TRAPDOOR, Blocks.IRON_TRAPDOOR};
    private static final Block[] TIMBER = {Blocks.SPRUCE_LOG, Blocks.DARK_OAK_LOG, Blocks.OAK_LOG, Blocks.STRIPPED_DARK_OAK_LOG};
    private static final Block[] TRUNKS = {Blocks.OAK_LOG, Blocks.BIRCH_LOG, Blocks.SPRUCE_LOG, Blocks.DARK_OAK_LOG};
    private static final Block[] LEAVES = {Blocks.OAK_LEAVES, Blocks.BIRCH_LEAVES, Blocks.AZALEA_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES};
    private static final Block[] ROOF_A_STAIRS = {Blocks.BRICK_STAIRS, Blocks.MANGROVE_STAIRS, Blocks.POLISHED_GRANITE_STAIRS, Blocks.MUD_BRICK_STAIRS};
    private static final Block[] ROOF_A_SLABS = {Blocks.BRICK_SLAB, Blocks.MANGROVE_SLAB, Blocks.POLISHED_GRANITE_SLAB, Blocks.MUD_BRICK_SLAB};
    private static final Block[] ROOF_A_FULL = {Blocks.BRICKS, Blocks.MANGROVE_PLANKS, Blocks.POLISHED_GRANITE, Blocks.MUD_BRICKS};
    private static final Block[] ROOF_B_STAIRS = {Blocks.SPRUCE_STAIRS, Blocks.DARK_OAK_STAIRS, Blocks.DEEPSLATE_TILE_STAIRS,
        Blocks.CUT_COPPER_STAIRS.waxed().pick(WeatheringCopper.WeatherState.OXIDIZED)};
    private static final Block[] ROOF_B_SLABS = {Blocks.SPRUCE_SLAB, Blocks.DARK_OAK_SLAB, Blocks.DEEPSLATE_TILE_SLAB,
        Blocks.CUT_COPPER_SLAB.waxed().pick(WeatheringCopper.WeatherState.OXIDIZED)};
    private static final Block[] ROOF_B_FULL = {Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.DEEPSLATE_TILES,
        Blocks.CUT_COPPER.waxed().pick(WeatheringCopper.WeatherState.OXIDIZED)};
    private static final Block[] POTS = {Blocks.POTTED_POPPY, Blocks.POTTED_DANDELION, Blocks.POTTED_FERN, Blocks.POTTED_AZALEA};
    private static final Block[] PLANTS = {Blocks.SHORT_GRASS, Blocks.FERN, Blocks.BUSH, Blocks.FLOWERING_AZALEA};
    private static final Block[] SOILS = {Blocks.COARSE_DIRT, Blocks.PACKED_MUD, Blocks.GRAVEL, Blocks.MUD};

    private static BlockState state(RingCity.Plan plan, int code, int x, int y, int z) {
        OrthPart part = OrthPart.of(code);
        int variant = OrthPart.variant(code);
        switch (part) {
            case PAVING, WALL, SOCLE, PLASTER, DARK_WALL -> {
                return mixed(part, variant, hash(x, y, z));
            }
            case FENCE, PARAPET, DARK_PARAPET, WINDOW, IRON_BARS, BRICK_WALL, COPPER_BARS -> {
                return connected(plan, part, variant, x, y, z);
            }
            case SIGN -> {
                RingCity.Extra extra = plan.extras.get(RingCity.key(x, y, z));
                int rotation = extra instanceof RingCity.Sign sign ? sign.rotation() : 0;
                return Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, rotation);
            }
            case BANNER -> {
                RingCity.Extra extra = plan.extras.get(RingCity.key(x, y, z));
                DyeColor base = extra instanceof RingCity.Banner banner ? design(banner.design()).base : DyeColor.WHITE;
                return Blocks.WALL_BANNER.pick(base).defaultBlockState().setValue(WallBannerBlock.FACING, DIRECTIONS[OrthPart.direction(code)]);
            }
            default -> {
                BlockState state = STATES[code];
                if (state == null) {
                    state = build(part, variant, OrthPart.direction(code));
                    STATES[code] = state;
                }
                return state;
            }
        }
    }

    /** Blocks drawn from a mix, so that no wall or street is of one flat block. */
    private static BlockState mixed(OrthPart part, int variant, long h) {
        int roll = (int) (h % 100);
        Block block = switch (part) {
            case PAVING -> switch (variant) {
                case 0 -> roll < 70 ? Blocks.STONE_BRICKS : roll < 85 ? Blocks.CRACKED_STONE_BRICKS : roll < 95 ? Blocks.MOSSY_STONE_BRICKS : Blocks.ANDESITE;
                case 1 -> roll < 60 ? Blocks.COBBLESTONE : roll < 80 ? Blocks.STONE : roll < 92 ? Blocks.MOSSY_COBBLESTONE : Blocks.GRAVEL;
                case 2 -> roll < 60 ? Blocks.POLISHED_ANDESITE : roll < 85 ? Blocks.SMOOTH_STONE : Blocks.STONE_BRICKS;
                default -> roll < 40 ? Blocks.PACKED_MUD : roll < 65 ? Blocks.COARSE_DIRT : roll < 85 ? Blocks.MUD_BRICKS : Blocks.GRAVEL;
            };
            case WALL -> roll < 70 ? Blocks.STONE_BRICKS : roll < 85 ? Blocks.CRACKED_STONE_BRICKS : Blocks.MOSSY_STONE_BRICKS;
            case SOCLE -> switch (variant) {
                case 0 -> roll < 70 ? Blocks.STONE_BRICKS : roll < 90 ? Blocks.CRACKED_STONE_BRICKS : Blocks.MOSSY_STONE_BRICKS;
                case 1 -> roll < 70 ? Blocks.COBBLESTONE : roll < 90 ? Blocks.MOSSY_COBBLESTONE : Blocks.STONE;
                case 2 -> roll < 60 ? Blocks.MOSSY_STONE_BRICKS : roll < 85 ? Blocks.MOSSY_COBBLESTONE : Blocks.STONE_BRICKS;
                default -> roll < 70 ? Blocks.TUFF_BRICKS : roll < 90 ? Blocks.POLISHED_TUFF : Blocks.STONE_BRICKS;
            };
            case PLASTER -> switch (variant) {
                case 0 -> roll < 70 ? Blocks.CALCITE : roll < 90 ? Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE) : Blocks.SMOOTH_SANDSTONE;
                case 1 -> roll < 70 ? Blocks.SMOOTH_SANDSTONE : roll < 90 ? Blocks.SANDSTONE : Blocks.CALCITE;
                case 2 -> roll < 70 ? Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE) : roll < 90 ? Blocks.CALCITE : Blocks.DYED_TERRACOTTA.pick(DyeColor.LIGHT_GRAY);
                default -> roll < 70 ? Blocks.POLISHED_DIORITE : roll < 90 ? Blocks.CALCITE : Blocks.DIORITE;
            };
            default -> switch (variant) {
                case 0 -> roll < 70 ? Blocks.DEEPSLATE_BRICKS : roll < 90 ? Blocks.CRACKED_DEEPSLATE_BRICKS : Blocks.COBBLED_DEEPSLATE;
                case 1 -> roll < 70 ? Blocks.COBBLED_DEEPSLATE : roll < 90 ? Blocks.DEEPSLATE_BRICKS : Blocks.MOSSY_COBBLESTONE;
                case 2 -> roll < 70 ? Blocks.POLISHED_BLACKSTONE_BRICKS : roll < 90 ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS : Blocks.DEEPSLATE_BRICKS;
                default -> roll < 70 ? Blocks.TUFF_BRICKS : roll < 90 ? Blocks.DEEPSLATE_BRICKS : Blocks.MOSSY_STONE_BRICKS;
            };
        };
        return block.defaultBlockState();
    }

    private static long hash(int x, int y, int z) {
        long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L;
        h = (h ^ (h >>> 31)) * 0xBF58476D1CE4E5B9L;
        return (h ^ (h >>> 29)) & Long.MAX_VALUE;
    }

    /** Fences, walls, panes and bars join their own kind and the full blocks of the plan. */
    private static BlockState connected(RingCity.Plan plan, OrthPart part, int variant, int x, int y, int z) {
        boolean[] link = new boolean[4];
        boolean wall = part == OrthPart.PARAPET || part == OrthPart.DARK_PARAPET || part == OrthPart.BRICK_WALL;
        for (int d = 0; d < 4; d++) {
            int code = plan.code(x + DIRECTIONS[d].getStepX(), y, z + DIRECTIONS[d].getStepZ());
            if (code != 0) {
                OrthPart other = OrthPart.of(code);
                boolean otherWall = other == OrthPart.PARAPET || other == OrthPart.DARK_PARAPET || other == OrthPart.BRICK_WALL;
                link[d] = other == part || other.full() || wall && otherWall
                        || (part == OrthPart.WINDOW || part == OrthPart.IRON_BARS || part == OrthPart.COPPER_BARS)
                        && (other == OrthPart.WINDOW || other == OrthPart.IRON_BARS || other == OrthPart.COPPER_BARS);
            }
        }
        if (wall) {
            Block block = part == OrthPart.PARAPET ? Blocks.STONE_BRICK_WALL : part == OrthPart.DARK_PARAPET ? Blocks.COBBLED_DEEPSLATE_WALL : Blocks.BRICK_WALL;
            BlockState state = block.defaultBlockState();
            for (int d = 0; d < 4; d++) {
                state = state.setValue(WallBlock.PROPERTY_BY_DIRECTION.get(DIRECTIONS[d]), link[d] ? WallSide.LOW : WallSide.NONE);
            }
            boolean straight = link[0] && link[2] && !link[1] && !link[3] || link[1] && link[3] && !link[0] && !link[2];
            int above = plan.code(x, y + 1, z);
            return state.setValue(WallBlock.UP, !straight || above != 0 && OrthPart.of(above) != OrthPart.AIR);
        }
        Block block = switch (part) {
            case FENCE -> FENCES[variant];
            case IRON_BARS -> Blocks.IRON_BARS;
            case COPPER_BARS -> Blocks.COPPER_BARS.waxed().pick(WeatheringCopper.WeatherState.UNAFFECTED);
            default -> Blocks.GLASS_PANE;
        };
        BlockState state = block.defaultBlockState();
        for (int d = 0; d < 4; d++) {
            state = state.setValue(CrossCollisionBlock.PROPERTY_BY_DIRECTION.get(DIRECTIONS[d]), link[d]);
        }
        return state;
    }

    private static BlockState stairs(Block block, Direction dir, boolean top) {
        return block.defaultBlockState().setValue(StairBlock.FACING, dir).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
    }

    private static BlockState slab(Block block, boolean top) {
        return block.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
    }

    private static Direction.Axis axis(int direction) {
        return direction == 1 ? Direction.Axis.X : direction == 2 ? Direction.Axis.Z : Direction.Axis.Y;
    }

    private static BlockState build(OrthPart part, int variant, int direction) {
        Direction dir = DIRECTIONS[direction];
        DyeColor colour = COLOURS[variant];
        return switch (part) {
            case NONE, AIR -> Blocks.AIR.defaultBlockState();
            case STONE -> Blocks.STONE.defaultBlockState();
            case DIRT -> Blocks.DIRT.defaultBlockState();
            case GRASS -> Blocks.GRASS_BLOCK.defaultBlockState();
            case PAVING, WALL, SOCLE, PLASTER, DARK_WALL -> mixed(part, variant, 0);
            case COBBLE -> Blocks.COBBLESTONE.defaultBlockState();
            case CHISELED -> Blocks.CHISELED_STONE_BRICKS.defaultBlockState();
            case POLISHED -> Blocks.POLISHED_ANDESITE.defaultBlockState();
            case SLAB -> slab(Blocks.STONE_BRICK_SLAB, false);
            case STAIR -> stairs(variant == 1 ? Blocks.COBBLESTONE_STAIRS : Blocks.STONE_BRICK_STAIRS, dir, false);
            case STAIR_TOP -> stairs(Blocks.STONE_BRICK_STAIRS, dir, true);
            case PARAPET -> Blocks.STONE_BRICK_WALL.defaultBlockState();
            case DARK_PARAPET -> Blocks.COBBLED_DEEPSLATE_WALL.defaultBlockState();
            case TIMBER -> TIMBER[variant].defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis(direction));
            case PLANKS -> PLANKS[variant].defaultBlockState();
            case PLANKS_B -> PLANKS_B[variant].defaultBlockState();
            case FLOOR -> Blocks.OAK_PLANKS.defaultBlockState();
            case DECK -> Blocks.DARK_OAK_PLANKS.defaultBlockState();
            case ROOF_A_STAIR -> stairs(ROOF_A_STAIRS[variant], dir, false);
            case ROOF_A_STAIR_TOP -> stairs(ROOF_A_STAIRS[variant], dir, true);
            case ROOF_A_SLAB -> slab(ROOF_A_SLABS[variant], false);
            case ROOF_A_FULL -> ROOF_A_FULL[variant].defaultBlockState();
            case ROOF_B_STAIR -> stairs(ROOF_B_STAIRS[variant], dir, false);
            case ROOF_B_STAIR_TOP -> stairs(ROOF_B_STAIRS[variant], dir, true);
            case ROOF_B_SLAB -> slab(ROOF_B_SLABS[variant], false);
            case ROOF_B_FULL -> ROOF_B_FULL[variant].defaultBlockState();
            case WOOD_STAIR -> stairs(WOOD_STAIRS[variant], dir, false);
            case WOOD_STAIR_TOP -> stairs(WOOD_STAIRS[variant], dir, true);
            case WOOD_SLAB_TOP -> slab(WOOD_SLABS[variant], true);
            case WOOD_SLAB -> slab(WOOD_SLABS[variant], false);
            case SPRUCE_TOP_SLAB -> slab(Blocks.SPRUCE_SLAB, true);
            case WINDOW -> Blocks.GLASS_PANE.defaultBlockState();
            case GLASS -> Blocks.GLASS.defaultBlockState();
            case DOOR_LOWER, DOOR_UPPER -> DOORS[variant].defaultBlockState().setValue(DoorBlock.FACING, dir)
                    .setValue(DoorBlock.HALF, part == OrthPart.DOOR_LOWER ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER)
                    .setValue(DoorBlock.HINGE, DoorHingeSide.LEFT);
            case FENCE -> FENCES[variant].defaultBlockState();
            case LADDER -> Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, dir);
            case SHUTTER -> TRAPDOORS[variant].defaultBlockState().setValue(TrapDoorBlock.FACING, dir)
                    .setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.HALF, Half.TOP);
            // Patched sheets of rusty metal (iron trapdoors read as white grates from above).
            case TIN -> slab(Blocks.CUT_COPPER_SLAB.waxed().pick(WeatheringCopper.WeatherState.EXPOSED), false);
            case LANTERN -> Blocks.LANTERN.defaultBlockState();
            case HANGING_LANTERN -> Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
            case SOUL_LANTERN -> Blocks.SOUL_LANTERN.defaultBlockState();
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
            case FLOWER_POT -> POTS[variant].defaultBlockState();
            case CARPET -> Blocks.CARPET.pick(colour).defaultBlockState();
            case WOOL -> Blocks.WOOL.pick(colour).defaultBlockState();
            case CAMPFIRE -> Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.SIGNAL_FIRE, variant == 1);
            case LEAVES -> LEAVES[variant].defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            case FLOWER -> FLOWERS[variant].defaultBlockState();
            case PLANT -> PLANTS[variant].defaultBlockState();
            case TRUNK -> TRUNKS[variant].defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis(direction));
            case BREWING -> Blocks.BREWING_STAND.defaultBlockState();
            case STONECUTTER -> Blocks.STONECUTTER.defaultBlockState().setValue(StonecutterBlock.FACING, dir);
            case QUARTZ_PILLAR -> Blocks.QUARTZ_PILLAR.defaultBlockState();
            case SMOOTH_QUARTZ -> Blocks.SMOOTH_QUARTZ.defaultBlockState();
            case COPPER -> Blocks.COPPER_BLOCK.waxed().pick(WEATHER[variant]).defaultBlockState();
            case CUT_COPPER -> Blocks.CUT_COPPER.waxed().pick(WEATHER[variant]).defaultBlockState();
            case COPPER_BARS -> Blocks.COPPER_BARS.waxed().pick(WeatheringCopper.WeatherState.UNAFFECTED).defaultBlockState();
            case LIGHTNING_ROD -> Blocks.LIGHTNING_ROD.waxed().pick(WeatheringCopper.WeatherState.UNAFFECTED).defaultBlockState();
            case GOLD -> Blocks.GOLD_BLOCK.defaultBlockState();
            case IRON_BARS -> Blocks.IRON_BARS.defaultBlockState();
            case MAGMA -> Blocks.MAGMA_BLOCK.defaultBlockState();
            case LAVA -> Blocks.LAVA.defaultBlockState();
            case WATER -> Blocks.WATER.defaultBlockState();
            case MOSAIC -> Blocks.CONCRETE.pick(DyeColor.byId(variant * 4 + direction)).defaultBlockState();
            case PATH -> Blocks.DIRT_PATH.defaultBlockState();
            case FARMLAND -> Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, FarmlandBlock.MAX_MOISTURE);
            case CROP -> variant == 3
                    ? Blocks.BEETROOTS.defaultBlockState().setValue(BeetrootBlock.AGE, direction)
                    : CROPS[variant].defaultBlockState().setValue(CropBlock.AGE, 1 + 2 * direction);
            case BANNER -> Blocks.WALL_BANNER.pick(DyeColor.WHITE).defaultBlockState().setValue(WallBannerBlock.FACING, dir);
            case CLOTH -> Blocks.BANNER.pick(DyeColor.byId(variant * 4 + direction)).defaultBlockState().setValue(BannerBlock.ROTATION, (variant * 4 + direction) & 15);
            case SIGN -> Blocks.OAK_SIGN.defaultBlockState();
            case HANGING_SIGN -> Blocks.OAK_HANGING_SIGN.defaultBlockState()
                    .setValue(CeilingHangingSignBlock.ROTATION, (direction * 4 + 8) & 15)
                    .setValue(CeilingHangingSignBlock.ATTACHED, false);
            case SEA_LANTERN -> Blocks.SEA_LANTERN.defaultBlockState();
            case BRICKS -> Blocks.BRICKS.defaultBlockState();
            case BRICK_WALL -> Blocks.BRICK_WALL.defaultBlockState();
            case MOSSY_COBBLE -> Blocks.MOSSY_COBBLESTONE.defaultBlockState();
            case SLAB_TOP -> slab(Blocks.STONE_BRICK_SLAB, true);
            case CAKE -> Blocks.CAKE.defaultBlockState();
            case CANDLE -> Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 1 + variant).setValue(CandleBlock.LIT, true);
            case IRON_BLOCK -> Blocks.IRON_BLOCK.defaultBlockState();
            case FLOWER_BOX -> Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            case VINE -> Blocks.VINE.defaultBlockState().setValue(VineBlock.PROPERTY_BY_DIRECTION.get(dir), true);
            case MOSS -> Blocks.MOSS_BLOCK.defaultBlockState();
            case MOSS_CARPET -> Blocks.MOSS_CARPET.defaultBlockState();
            case SOIL -> SOILS[variant].defaultBlockState();
            case SAND -> Blocks.SAND.defaultBlockState();
            case SMOOTH_STONE -> Blocks.SMOOTH_STONE.defaultBlockState();
            case STRING -> Blocks.TRIPWIRE.defaultBlockState();
            case GLOWSTONE -> Blocks.GLOWSTONE.defaultBlockState();
            case END_ROD -> Blocks.END_ROD.defaultBlockState();
            case TARGET -> Blocks.TARGET.defaultBlockState();
            case HONEY -> Blocks.HONEY_BLOCK.defaultBlockState();
        };
    }
}
