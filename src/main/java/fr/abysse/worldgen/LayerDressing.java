package fr.abysse.worldgen;

import fr.abysse.depth.AbyssSegment;
import fr.abysse.layer.LayerPalette;
import fr.abysse.worldgen.shape.AbyssShape;
import fr.abysse.worldgen.shape.EdgeTerrain;
import fr.abysse.worldgen.shape.LayerDecor;
import fr.abysse.depth.AbyssLayer;
import fr.abysse.worldgen.shape.AbyssRoutes;
import fr.abysse.worldgen.shape.RouteDress;
import fr.abysse.worldgen.shape.RoutePart;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Dressing of the layer walls after the shape is written: strata on the faces, ground cover,
 * plants, hanging and climbing plants ({@link LayerPalette}), then the large decorations
 * ({@link LayerDecor}). Every decision reads the {@link Mask}, so it is the same in every
 * dimension that shows the block.
 */
final class LayerDressing {
    /** Faces farther than this behind the mean wall are not dressed (caves deep in the rock stay bare). */
    private static final int WALL_REACH = AbyssShape.WALL_AMPLITUDE + 3;

    private LayerDressing() {
    }

    static void dress(ChunkAccess chunk, AbyssWorld world, AbyssSegment segment, Mask mask, double[] distance) {
        AbyssShape shape = world.shape();
        LayerPalette palette = world.palette();
        LayerBlocks blocks = LayerBlocks.get();
        int x0 = chunk.getPos().getMinBlockX();
        int z0 = chunk.getPos().getMinBlockZ();
        LevelChunkSection[] sections = chunk.getSections();
        for (int index = 0; index < sections.length; index++) {
            if (mask.sections[index] == null) {
                continue;
            }
            int sectionMinY = chunk.getMinY() + index * 16;
            LevelChunkSection section = sections[index];
            double[] reach = new double[16];
            for (int ly = 0; ly < 16; ly++) {
                reach[ly] = shape.voidRadius(segment.toDepth(sectionMinY + ly)) + WALL_REACH;
            }
            // Column by column from the top, carrying how far up the rock is (for hanging plants).
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    double r = distance[lz * 16 + lx];
                    if (r >= reach[0] && r >= reach[15]) {
                        continue;
                    }
                    int top = sectionMinY + 15;
                    byte aboveCode = mask.at(lx, top + 1, lz);
                    int aboveK = rockAbove(mask, lx, top + 1, lz);
                    for (int ly = 15; ly >= 0; ly--) {
                        int y = sectionMinY + ly;
                        int k = aboveCode == Mask.SOLID ? 1
                                : aboveCode == Mask.AIR && aboveK > 0 && aboveK < LayerPalette.MAX_HANG ? aboveK + 1 : 0;
                        byte code = mask.at(lx, y, lz);
                        aboveCode = code;
                        aboveK = k;
                        if (r >= reach[ly]) {
                            continue;
                        }
                        int d = segment.toDepth(y);
                        if (d >= 0 && d < EdgeTerrain.END) {
                            // Layer 1 is dressed by EdgeWriter.
                            continue;
                        }
                        BlockState state = null;
                        if (code == Mask.SOLID) {
                            state = face(mask, palette, blocks, x0 + lx, y, d, z0 + lz, lx, lz);
                        } else if (code == Mask.AIR) {
                            state = air(mask, palette, blocks, x0 + lx, y, d, z0 + lz, lx, lz, k);
                        }
                        if (state != null) {
                            section.setBlockState(lx, ly, lz, state, false);
                        }
                    }
                }
            }
        }
    }

    /**
     * Steps up from block y to the first rock above it through open air only (1 = rock right
     * above), or 0 if something else or more than {@link LayerPalette#MAX_HANG} blocks of air come first.
     */
    private static int rockAbove(Mask mask, int lx, int y, int lz) {
        for (int step = 1; step <= LayerPalette.MAX_HANG; step++) {
            byte above = mask.at(lx, y + step, lz);
            if (above == Mask.AIR) {
                continue;
            }
            return above == Mask.SOLID ? step : 0;
        }
        return 0;
    }

    /** New state of a rock block, or null to keep the base rock. */
    private static BlockState face(Mask mask, LayerPalette palette, LayerBlocks blocks, int x, int y, int d, int z, int lx, int lz) {
        byte above = mask.at(lx, y + 1, lz);
        boolean openAbove = above == Mask.AIR;
        boolean exposed = openAbove || above == Mask.WATER
                || open(mask.at(lx, y - 1, lz))
                || open(mask.at(lx - 1, y, lz))
                || open(mask.at(lx + 1, y, lz))
                || open(mask.at(lx, y, lz - 1))
                || open(mask.at(lx, y, lz + 1));
        if (!exposed) {
            return null;
        }
        if (above == Mask.WATER) {
            LayerPalette.Cover bed = palette.seabed(x, d, z);
            if (bed != LayerPalette.Cover.NONE && (bed != LayerPalette.Cover.GRAVEL || mask.at(lx, y - 1, lz) == Mask.SOLID)) {
                return blocks.cover.get(bed);
            }
        }
        if (openAbove) {
            LayerPalette.Cover cover = palette.cover(x, d, z);
            boolean loose = cover == LayerPalette.Cover.GRAVEL;
            if (cover != LayerPalette.Cover.NONE && (!loose || mask.at(lx, y - 1, lz) == Mask.SOLID)) {
                return blocks.cover.get(cover);
            }
        }
        LayerPalette.Rock rock = palette.faceRock(d);
        return rock == palette.baseRock(d) ? null : blocks.rock.get(rock);
    }

    /** Open air or the water of the sea: a face there shows its strata. */
    private static boolean open(byte code) {
        return code == Mask.AIR || code == Mask.WATER;
    }

    /** What grows in an open block, or null. */
    private static BlockState air(Mask mask, LayerPalette palette, LayerBlocks blocks, int x, int y, int d, int z, int lx, int lz, int k) {
        if (mask.at(lx, y - 1, lz) == Mask.SOLID) {
            LayerPalette.Cover below = palette.cover(x, d + 1, z);
            if (below == LayerPalette.Cover.GRAVEL && mask.at(lx, y - 2, lz) != Mask.SOLID) {
                return null;
            }
            LayerPalette.Plant plant = palette.plant(x, d, z);
            return plant == LayerPalette.Plant.NONE ? null : blocks.plant.get(plant);
        }
        BlockState hanging = k == 0 ? null : hanging(mask, palette, blocks, x, y, d, z, lx, lz, k);
        if (hanging != null) {
            return hanging;
        }
        for (int i = 0; i < 4; i++) {
            int nx = lx + LayerBlocks.SIDES[i].getStepX();
            int nz = lz + LayerBlocks.SIDES[i].getStepZ();
            if (mask.at(nx, y, nz) != Mask.SOLID) {
                continue;
            }
            LayerPalette.Side side = palette.side(x, d, z, i);
            if (side == LayerPalette.Side.VINE) {
                return blocks.vine[i];
            }
            if (side == LayerPalette.Side.GLOW_LICHEN) {
                return blocks.lichen[i];
            }
            if (side == LayerPalette.Side.CRYSTAL) {
                return blocks.crystal[i];
            }
        }
        return null;
    }

    /** Segment of a hanging plant in this open block, {@code k} blocks under the rock, or null. */
    private static BlockState hanging(Mask mask, LayerPalette palette, LayerBlocks blocks, int x, int y, int d, int z, int lx, int lz, int k) {
        int d0 = d - k;
        LayerPalette.Hanger hanger = palette.hanger(x, d0, z);
        if (hanger.kind() == LayerPalette.Hang.NONE || k > hanger.length()) {
            return null;
        }
        // The whole plant and the block under its tip must be open air.
        for (int j = 1; j <= hanger.length() - k + 1; j++) {
            if (mask.at(lx, y - j, lz) != Mask.AIR) {
                return null;
            }
        }
        return blocks.hang(hanger.kind(), k, hanger.length(), palette.berries(x, d, z));
    }

    /** Writes the large decorations. Returns whether anything was written. */
    static boolean decorate(ChunkAccess chunk, AbyssWorld world, AbyssSegment segment, Mask mask) {
        LayerDecor decor = world.decor();
        int x0 = chunk.getPos().getMinBlockX();
        int z0 = chunk.getPos().getMinBlockZ();
        int minY = chunk.getMinY();
        int maxY = chunk.getMaxY();
        if (!decor.mayTouch(x0, z0, x0 + 15, z0 + 15, segment.toDepth(maxY), segment.toDepth(minY))) {
            return false;
        }
        LayerBlocks blocks = LayerBlocks.get();
        LevelChunkSection[] sections = chunk.getSections();
        boolean written = false;
        for (int index = 0; index < sections.length; index++) {
            int sectionMinY = minY + index * 16;
            if (sectionMinY >= mask.floor
                    || !decor.mayTouch(x0, z0, x0 + 15, z0 + 15, segment.toDepth(sectionMinY + 15), segment.toDepth(sectionMinY))) {
                continue;
            }
            LevelChunkSection section = sections[index];
            for (int ly = 0; ly < 16; ly++) {
                int y = sectionMinY + ly;
                int d = segment.toDepth(y);
                for (int lz = 0; lz < 16; lz++) {
                    for (int lx = 0; lx < 16; lx++) {
                        LayerDecor.Part part = decor.at(x0 + lx, d, z0 + lz);
                        if (part == LayerDecor.Part.NONE) {
                            continue;
                        }
                        byte code = mask.at(lx, y, lz);
                        if (code == Mask.ROUTE || code == Mask.OTHER) {
                            continue;
                        }
                        if (part == LayerDecor.Part.HOT_WATER && code != Mask.AIR) {
                            part = LayerDecor.Part.CUP_BOWL;
                        }
                        section.setBlockState(lx, ly, lz, blocks.decor.get(part), false);
                        if (part == LayerDecor.Part.CHEST) {
                            chunk.setBlockEntityNbt(cache(new BlockPos(x0 + lx, y, z0 + lz), d));
                        }
                        written = true;
                    }
                }
            }
        }
        return written;
    }

    /**
     * Writes the dressing of the routes ({@link RouteDress}): every kind is only applied where the
     * route really put the block it replaces, so it never cuts another piece. Returns whether a
     * block of the vanilla rows changed.
     */
    static boolean routes(ChunkAccess chunk, AbyssWorld world, AbyssSegment segment, Mask mask, double[] distance) {
        AbyssRoutes routes = world.shape().routes();
        int x0 = chunk.getPos().getMinBlockX();
        int z0 = chunk.getPos().getMinBlockZ();
        int minY = chunk.getMinY();
        if (!routes.mayTouch(x0, z0, x0 + 15, z0 + 15, segment.toDepth(chunk.getMaxY()) - 1, segment.toDepth(minY))) {
            return false;
        }
        LayerBlocks blocks = LayerBlocks.get();
        LevelChunkSection[] sections = chunk.getSections();
        boolean vanillaChanged = false;
        for (int index = 0; index < sections.length; index++) {
            int sectionMinY = minY + index * 16;
            if (!routes.mayTouch(x0, z0, x0 + 15, z0 + 15, segment.toDepth(sectionMinY + 15) - 1, segment.toDepth(sectionMinY))) {
                continue;
            }
            LevelChunkSection section = sections[index];
            for (int ly = 0; ly < 16; ly++) {
                int y = sectionMinY + ly;
                int d = segment.toDepth(y);
                for (int lz = 0; lz < 16; lz++) {
                    for (int lx = 0; lx < 16; lx++) {
                        int x = x0 + lx;
                        int z = z0 + lz;
                        double r = distance[lz * 16 + lx];
                        RouteDress dress = routes.dressAt(x, d, z, r);
                        if (dress == RouteDress.NONE) {
                            continue;
                        }
                        RoutePart part = routes.at(x, d, z, r);
                        if (!accepts(routes, mask, dress, part, x, y, d, z, r, lx, lz)) {
                            continue;
                        }
                        BlockState state = routeState(routes, blocks, world, dress, part, x, d, z, r);
                        section.setBlockState(lx, ly, lz, state, false);
                        if (dress == RouteDress.SIGN || dress == RouteDress.SEEKERS_SIGN) {
                            chunk.setBlockEntityNbt(sign(new BlockPos(x, y, z), d, dress == RouteDress.SEEKERS_SIGN));
                        } else if (dress == RouteDress.LIMIT_SIGN || dress == RouteDress.WAY_SIGN) {
                            chunk.setBlockEntityNbt(waySign(new BlockPos(x, y, z), d, dress, routes.marker(x, d, z)));
                        } else if (dress == RouteDress.CACHE) {
                            chunk.setBlockEntityNbt(cache(new BlockPos(x, y, z), d));
                        }
                        vanillaChanged |= y >= mask.floor;
                    }
                }
            }
        }
        return vanillaChanged;
    }

    /** Whether the route really put, at this block, the kind of block the dressing replaces. */
    private static boolean accepts(AbyssRoutes routes, Mask mask, RouteDress dress, RoutePart part,
            int x, int y, int d, int z, double r, int lx, int lz) {
        return switch (dress.target()) {
            case NONE -> false;
            case FLOOR -> part == RoutePart.FLOOR;
            case PLANKS -> part == RoutePart.PLANKS;
            case CAP -> part == RoutePart.CAP && (dress != RouteDress.HOT_WATER || holdsWater(routes, mask, x, y, d, z, r, lx, lz));
            case UNDER -> part == RoutePart.CAP || part == RoutePart.STEM
                    || (part == RoutePart.NONE && mask.at(lx, y, lz) == Mask.AIR);
            case LADDER -> part.isLadder();
            case AIR -> part == RoutePart.AIR && standing(routes, dress, x, d, z, r);
            case OPEN -> part == RoutePart.NONE && mask.at(lx, y, lz) == Mask.AIR && floor(routes.at(x, d - 1, z, r));
        };
    }

    /** Whether the block under hot water will be solid: a cap, a stem, a path floor, the basin floor or rock. */
    private static boolean holdsWater(AbyssRoutes routes, Mask mask, int x, int y, int d, int z, double r, int lx, int lz) {
        RoutePart below = routes.at(x, d + 1, z, r);
        if (below == RoutePart.CAP || below == RoutePart.STEM || below == RoutePart.FLOOR) {
            return true;
        }
        byte code = mask.at(lx, y - 1, lz);
        return below == RoutePart.NONE && (code == Mask.AIR || code == Mask.SOLID);
    }

    /** Whether a dressing in the air of the route has what it stands on (a wall sign hangs on the wall). */
    private static boolean standing(AbyssRoutes routes, RouteDress dress, int x, int d, int z, double r) {
        if (dress == RouteDress.SIGN || dress == RouteDress.SEEKERS_SIGN) {
            return true;
        }
        if (dress == RouteDress.LANTERN) {
            return routes.dressAt(x, d + 1, z, r) == RouteDress.FENCE && routes.at(x, d + 1, z, r) == RoutePart.AIR
                    && floor(routes.at(x, d + 2, z, r));
        }
        return floor(routes.at(x, d + 1, z, r));
    }

    private static boolean floor(RoutePart part) {
        return part == RoutePart.FLOOR || part == RoutePart.PLANKS || part == RoutePart.CAP;
    }

    private static BlockState routeState(AbyssRoutes routes, LayerBlocks blocks, AbyssWorld world, RouteDress dress,
            RoutePart part, int x, int d, int z, double r) {
        return switch (dress) {
            case VINE -> blocks.vine[supportSide(part)];
            case FENCE -> {
                BlockState fence = blocks.route.get(RouteDress.FENCE);
                for (int i = 0; i < 4; i++) {
                    Direction side = LayerBlocks.SIDES[i];
                    int nx = x + side.getStepX();
                    int nz = z + side.getStepZ();
                    double nr = world.location().distance(nx + 0.5, nz + 0.5);
                    if (routes.dressAt(nx, d, nz, nr) == RouteDress.FENCE && routes.at(nx, d, nz, nr) == RoutePart.AIR) {
                        fence = fence.setValue(CrossCollisionBlock.PROPERTY_BY_DIRECTION.get(side), true);
                    }
                }
                yield fence;
            }
            case SKULL -> blocks.route.get(RouteDress.SKULL).setValue(SkullBlock.ROTATION, Math.floorMod(x * 7 + z * 13 + d, 16));
            case CACHE -> {
                double dx = world.location().centerX() - (x + 0.5);
                double dz = world.location().centerZ() - (z + 0.5);
                yield blocks.route.get(RouteDress.CACHE).setValue(ChestBlock.FACING, Direction.getApproximateNearest(dx, 0.0, dz));
            }
            case SIGN, SEEKERS_SIGN -> {
                double dx = world.location().centerX() - (x + 0.5);
                double dz = world.location().centerZ() - (z + 0.5);
                Direction facing = Direction.getApproximateNearest(dx, 0.0, dz);
                yield blocks.route.get(RouteDress.SIGN).setValue(WallSignBlock.FACING, facing);
            }
            case LIMIT_SIGN, WAY_SIGN -> {
                // The text faces the void, where the walker comes along the edge.
                double dx = (x + 0.5) - world.location().centerX();
                double dz = (z + 0.5) - world.location().centerZ();
                double yaw = Math.toDegrees(Math.atan2(-dx, dz));
                int rotation = Math.floorMod((int) Math.floor((yaw + 180.0) * 16.0 / 360.0 + 0.5), 16);
                yield blocks.route.get(dress).setValue(StandingSignBlock.ROTATION, rotation);
            }
            default -> blocks.route.get(dress);
        };
    }

    /** Block entity data of a sign of layer 1: the red whistle limit, or a way post (way number, gallery). */
    private static CompoundTag waySign(BlockPos pos, int d, RouteDress dress, int[] marker) {
        int way = marker == null ? 0 : marker[0] + 1;
        List<Component> lines;
        if (dress == RouteDress.LIMIT_SIGN) {
            lines = List.of(
                    Component.translatable("abysse.sign.red_limit"),
                    Component.literal(d + " m"),
                    Component.translatable("abysse.sign.red_limit.below"),
                    Component.empty());
        } else if (marker != null && marker[1] >= 0) {
            lines = List.of(
                    Component.translatable("abysse.sign.way", way),
                    Component.literal(d + " m"),
                    Component.translatable("abysse.sign.gallery", marker[1] + 1),
                    Component.empty());
        } else {
            lines = List.of(
                    Component.translatable("abysse.sign.way", way),
                    Component.literal(d + " m"),
                    Component.translatable("abysse.sign.orth"),
                    Component.empty());
        }
        SignText text = new SignText(lines, lines, dress == RouteDress.LIMIT_SIGN ? DyeColor.RED : DyeColor.BLACK, false);
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:sign");
        tag.putInt("x", pos.getX());
        tag.putInt("y", pos.getY());
        tag.putInt("z", pos.getZ());
        tag.put("front_text", SignText.CODEC.encodeStart(NbtOps.INSTANCE, text).getOrThrow());
        tag.put("back_text", SignText.CODEC.encodeStart(NbtOps.INSTANCE, text).getOrThrow());
        tag.putBoolean("is_waxed", true);
        return tag;
    }

    /** Index in {@link LayerBlocks#SIDES} of the support of a ladder (opposite to the way it faces). */
    private static int supportSide(RoutePart ladder) {
        return switch (ladder) {
            case LADDER_NORTH -> 2;
            case LADDER_EAST -> 3;
            case LADDER_SOUTH -> 0;
            case LADDER_WEST -> 1;
            default -> throw new IllegalArgumentException(ladder.name());
        };
    }

    /** Loot of the explorers' caches and of the chests left in ruins: richer below layer 3. */
    static final String CACHE_LOOT_TABLE = "abysse:chests/explorer_cache";
    static final String DEEP_CACHE_LOOT_TABLE = "abysse:chests/deep_cache";
    static final int DEEP_CACHE = 7000;

    /** Block entity data of an explorer's cache or of a chest left in a ruin: a loot table by depth, seeded by the place. */
    private static CompoundTag cache(BlockPos pos, int d) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:chest");
        tag.putInt("x", pos.getX());
        tag.putInt("y", pos.getY());
        tag.putInt("z", pos.getZ());
        tag.putString("LootTable", d < DEEP_CACHE ? CACHE_LOOT_TABLE : DEEP_CACHE_LOOT_TABLE);
        tag.putLong("LootTableSeed", (pos.getX() * 0x632BE59BD9B4E019L) ^ (pos.getZ() * 0x85157AF5L) ^ ((long) d << 40));
        return tag;
    }

    /** Block entity data of a camp sign: "Camp", the depth, the layer. Waxed, so nobody edits it. */
    private static CompoundTag sign(BlockPos pos, int d, boolean seekers) {
        List<Component> lines = List.of(
                Component.translatable(seekers ? "abysse.sign.seekers_camp" : "abysse.sign.camp"),
                Component.literal(d + " m"),
                Component.translatable("abysse.layer." + AbyssLayer.at(d).number()),
                Component.empty());
        SignText text = new SignText(lines, lines, DyeColor.BLACK, false);
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:sign");
        tag.putInt("x", pos.getX());
        tag.putInt("y", pos.getY());
        tag.putInt("z", pos.getZ());
        tag.put("front_text", SignText.CODEC.encodeStart(NbtOps.INSTANCE, text).getOrThrow());
        tag.putBoolean("is_waxed", true);
        return tag;
    }
}
