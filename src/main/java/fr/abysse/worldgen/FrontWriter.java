package fr.abysse.worldgen;

import fr.abysse.block.AbysseBlocks;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.worldgen.shape.IdoFront;
import fr.abysse.worldgen.shape.IdoFront.Part;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.jspecify.annotations.Nullable;

/**
 * Block states of the Ido Front ({@link IdoFront}) and its lectern with the warning book. The
 * orientations (lectern and lever towards the gate, rail connections) come from the plan, so
 * the Front is written the same way whichever chunk is generated first.
 */
public final class FrontWriter {
    /** Translation keys of the pages of the warning book « La dernière plongée ». */
    public static final List<String> PAGES = List.of(
            "abysse.book.last_dive.page1", "abysse.book.last_dive.page2",
            "abysse.book.last_dive.page3", "abysse.book.last_dive.page4");
    /** Title of the written book (a plain string in the book format; the item is also named by a translated name). */
    public static final String TITLE = "La dernière plongée";
    public static final String NAME_KEY = "abysse.book.last_dive.title";
    public static final String AUTHOR = "Ido Front";

    private static final Map<Part, BlockState> STATES = new EnumMap<>(Part.class);

    static {
        STATES.put(Part.AIR, Blocks.AIR.defaultBlockState());
        STATES.put(Part.DECK, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        STATES.put(Part.RAIL, Blocks.DARK_OAK_FENCE.defaultBlockState());
        STATES.put(Part.POST_LANTERN, Blocks.SOUL_LANTERN.defaultBlockState());
        STATES.put(Part.PILE, Blocks.DARK_OAK_LOG.defaultBlockState());
        STATES.put(Part.FLOOR, Blocks.POLISHED_ANDESITE.defaultBlockState());
        STATES.put(Part.WALL, Blocks.STONE_BRICKS.defaultBlockState());
        STATES.put(Part.SLIT, Blocks.POLISHED_BLACKSTONE.defaultBlockState());
        STATES.put(Part.COLUMN, Blocks.POLISHED_BASALT.defaultBlockState());
        STATES.put(Part.HOUSE_WALL, Blocks.CALCITE.defaultBlockState());
        STATES.put(Part.HOUSE_ROOF, Blocks.SMOOTH_STONE.defaultBlockState());
        STATES.put(Part.HOUSE_FLOOR, Blocks.SPRUCE_PLANKS.defaultBlockState());
        STATES.put(Part.HALL_WALL, Blocks.POLISHED_DIORITE.defaultBlockState());
        STATES.put(Part.HALL_PILLAR, Blocks.QUARTZ_PILLAR.defaultBlockState());
        STATES.put(Part.ROOF, Blocks.SMOOTH_STONE.defaultBlockState());
        STATES.put(Part.WINDOW, Blocks.STAINED_GLASS.pick(DyeColor.PURPLE).defaultBlockState());
        STATES.put(Part.LADDER, Blocks.LADDER.defaultBlockState());
        STATES.put(Part.CARPET, Blocks.CARPET.pick(DyeColor.PURPLE).defaultBlockState());
        STATES.put(Part.PLAZA_RING, Blocks.PURPUR_BLOCK.defaultBlockState());
        STATES.put(Part.BEACON_BASE, Blocks.AMETHYST_BLOCK.defaultBlockState());
        STATES.put(Part.LIGHT, Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState());
        STATES.put(Part.HANGING_LANTERN, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        STATES.put(Part.WORKBENCH, Blocks.CRAFTING_TABLE.defaultBlockState());
        STATES.put(Part.LECTERN, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.HAS_BOOK, true));
        STATES.put(Part.LEVER, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.WALL));
        STATES.put(Part.FRAME, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
        STATES.put(Part.GLASS, Blocks.GLASS.defaultBlockState());
        STATES.put(Part.CABIN_FLOOR, Blocks.GLASS.defaultBlockState());
        for (Part part : Part.values()) {
            if (part != Part.NONE && part != Part.BEACON && !STATES.containsKey(part)) {
                throw new IllegalStateException("No block for part " + part + " of the Ido Front");
            }
        }
    }

    private FrontWriter() {
    }

    private static Direction gate(IdoFront front) {
        int[] axis = front.gateAxis();
        return Direction.getApproximateNearest(axis[0], 0, axis[1]);
    }

    /** Block of the Front at (x, d, z) (its part must not be {@link Part#NONE}). */
    static BlockState state(IdoFront front, int x, int d, int z) {
        Part part = front.at(x, d, z);
        if (part == Part.BEACON) {
            return AbysseBlocks.FRONT_BEACON.get().defaultBlockState();
        }
        BlockState state = STATES.get(part);
        return switch (part) {
            case LECTERN -> state.setValue(LecternBlock.FACING, gate(front));
            case LEVER -> {
                int[] facing = front.leverFacing();
                yield state.setValue(LeverBlock.FACING, Direction.getApproximateNearest(facing[0], 0, facing[1]));
            }
            case RAIL -> {
                for (Direction side : LayerBlocks.SIDES) {
                    if (front.at(x + side.getStepX(), d, z + side.getStepZ()) == Part.RAIL) {
                        state = state.setValue(CrossCollisionBlock.PROPERTY_BY_DIRECTION.get(side), true);
                    }
                }
                yield state;
            }
            case LADDER -> {
                // Against the house wall beside it.
                for (Direction side : LayerBlocks.SIDES) {
                    if (front.at(x + side.getStepX(), d, z + side.getStepZ()) == Part.HOUSE_WALL) {
                        yield state.setValue(LadderBlock.FACING, side.getOpposite());
                    }
                }
                yield state;
            }
            default -> state;
        };
    }

    /** The warning book on the lectern of the Front. */
    public static ItemStack warningBook() {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        List<Filterable<Component>> pages = PAGES.stream()
                .map(key -> Filterable.passThrough((Component) Component.translatable(key)))
                .toList();
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(TITLE), AUTHOR, 0, pages, true));
        book.set(DataComponents.CUSTOM_NAME, Component.translatable(NAME_KEY));
        return book;
    }

    /** Whether a stack is the warning book of the Front. */
    public static boolean isWarningBook(ItemStack stack) {
        WrittenBookContent content = stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
        return content != null && TITLE.equals(content.title().raw()) && AUTHOR.equals(content.author());
    }

    /** Writes the block entities of the lectern and of the beacon if they lie in this chunk. */
    static void blockEntities(ChunkAccess chunk, AbyssWorld world, AbyssSegment segment) {
        IdoFront front = world.shape().routes().front();
        CompoundTag lectern = blockEntity(chunk, segment, front.lectern(), "minecraft:lectern");
        if (lectern != null) {
            Tag book = ItemStack.CODEC.encodeStart(NbtOps.INSTANCE, warningBook()).getOrThrow();
            lectern.put("Book", book);
            lectern.putInt("Page", 0);
            chunk.setBlockEntityNbt(lectern);
        }
        CompoundTag beacon = blockEntity(chunk, segment, front.beacon(), "abysse:front_beacon");
        if (beacon != null) {
            chunk.setBlockEntityNbt(beacon);
        }
    }

    /** The tag of a block entity at {x, d, z}, or null if it lies outside this chunk. */
    private static @Nullable CompoundTag blockEntity(ChunkAccess chunk, AbyssSegment segment, int[] at, String id) {
        int x0 = chunk.getPos().getMinBlockX();
        int z0 = chunk.getPos().getMinBlockZ();
        if (at[0] < x0 || at[0] > x0 + 15 || at[2] < z0 || at[2] > z0 + 15) {
            return null;
        }
        int y = segment.toY(at[1]);
        if (y < chunk.getMinY() || y > chunk.getMaxY()) {
            return null;
        }
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        tag.putInt("x", at[0]);
        tag.putInt("y", y);
        tag.putInt("z", at[2]);
        return tag;
    }

    /** Position of the lectern in a segment dimension. */
    public static BlockPos lecternPos(IdoFront front, AbyssSegment segment) {
        int[] lectern = front.lectern();
        return new BlockPos(lectern[0], segment.toY(lectern[1]), lectern[2]);
    }
}
