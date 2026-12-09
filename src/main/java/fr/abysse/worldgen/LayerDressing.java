package fr.abysse.worldgen;

import fr.abysse.depth.AbyssSegment;
import fr.abysse.layer.LayerAmbiance;
import fr.abysse.layer.LayerPalette;
import fr.abysse.worldgen.shape.AbyssShape;
import fr.abysse.worldgen.shape.LayerDecor;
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
    /** No dressing below this depth (layers 5 to 7 come with phase 6). */
    private static final int LAST_DEPTH = LayerAmbiance.Zone.DEEP.minDepth + LayerPalette.BLEND;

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
            if (segment.toDepth(sectionMinY + 15) >= LAST_DEPTH) {
                continue;
            }
            LevelChunkSection section = sections[index];
            for (int ly = 0; ly < 16; ly++) {
                int y = sectionMinY + ly;
                int d = segment.toDepth(y);
                double reach = shape.voidRadius(d) + WALL_REACH;
                for (int lz = 0; lz < 16; lz++) {
                    for (int lx = 0; lx < 16; lx++) {
                        if (distance[lz * 16 + lx] >= reach) {
                            continue;
                        }
                        byte code = mask.at(lx, y, lz);
                        BlockState state = null;
                        if (code == Mask.SOLID) {
                            state = face(mask, palette, blocks, x0 + lx, y, d, z0 + lz, lx, lz);
                        } else if (code == Mask.AIR) {
                            state = air(mask, palette, blocks, x0 + lx, y, d, z0 + lz, lx, lz);
                        }
                        if (state != null) {
                            section.setBlockState(lx, ly, lz, state, false);
                        }
                    }
                }
            }
        }
    }

    /** New state of a rock block, or null to keep the base rock. */
    private static BlockState face(Mask mask, LayerPalette palette, LayerBlocks blocks, int x, int y, int d, int z, int lx, int lz) {
        boolean openAbove = mask.at(lx, y + 1, lz) == Mask.AIR;
        boolean exposed = openAbove
                || mask.at(lx, y - 1, lz) == Mask.AIR
                || mask.at(lx - 1, y, lz) == Mask.AIR
                || mask.at(lx + 1, y, lz) == Mask.AIR
                || mask.at(lx, y, lz - 1) == Mask.AIR
                || mask.at(lx, y, lz + 1) == Mask.AIR;
        if (!exposed) {
            return null;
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

    /** What grows in an open block, or null. */
    private static BlockState air(Mask mask, LayerPalette palette, LayerBlocks blocks, int x, int y, int d, int z, int lx, int lz) {
        if (mask.at(lx, y - 1, lz) == Mask.SOLID) {
            LayerPalette.Cover below = palette.cover(x, d + 1, z);
            if (below == LayerPalette.Cover.GRAVEL && mask.at(lx, y - 2, lz) != Mask.SOLID) {
                return null;
            }
            LayerPalette.Plant plant = palette.plant(x, d, z);
            return plant == LayerPalette.Plant.NONE ? null : blocks.plant.get(plant);
        }
        BlockState hanging = hanging(mask, palette, blocks, x, y, d, z, lx, lz);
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
        }
        return null;
    }

    /** Segment of a hanging plant in this open block, or null. */
    private static BlockState hanging(Mask mask, LayerPalette palette, LayerBlocks blocks, int x, int y, int d, int z, int lx, int lz) {
        int k = 0;
        for (int step = 1; step <= LayerPalette.MAX_HANG; step++) {
            byte above = mask.at(lx, y + step, lz);
            if (above == Mask.AIR) {
                continue;
            }
            if (above == Mask.SOLID) {
                k = step;
            }
            break;
        }
        if (k == 0) {
            return null;
        }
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
                        written = true;
                    }
                }
            }
        }
        return written;
    }
}
