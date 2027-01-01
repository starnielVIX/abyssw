package fr.abysse.worldgen;

import fr.abysse.block.AbysseBlocks;
import fr.abysse.block.ClimbingRopeBlock;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.worldgen.shape.AbyssNoise;
import fr.abysse.worldgen.shape.AbyssShape;
import fr.abysse.worldgen.shape.FaultNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.TurtleEggBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import fr.abysse.worldgen.shape.FaultShip;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Dresses the cave network of layer 3 in a chunk ({@link FaultNetwork}): the rock around its air turns to a pale
 * sandstone skin (sandstone, smooth sandstone, white terracotta, calcite) crossed by reddish-brown veins, floors get
 * gravel, coarse dirt, dry grass, leaf litter and a few bones; the cavities of the neritantans a bed of dry grass, balls
 * of hair and droppings near their rims; a few great halls glowing lichen. Then the furniture of the refuges, the marks
 * of the explorers, their skeletons and pots, and the eggs and bones in the nests of the madokajacks.
 * Everything is a function of the block and the network, so both sides of a seam get the same blocks.
 */
final class FaultWriter {
    private static final BlockState DEEPSLATE = Blocks.DEEPSLATE.defaultBlockState();
    private static final BlockState[] SKIN = {
            Blocks.SANDSTONE.defaultBlockState(),
            Blocks.SMOOTH_SANDSTONE.defaultBlockState(),
            Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE).defaultBlockState(),
            Blocks.CALCITE.defaultBlockState(),
    };
    private static final BlockState[] VEIN = {
            Blocks.DYED_TERRACOTTA.pick(DyeColor.RED).defaultBlockState(),
            Blocks.TERRACOTTA.defaultBlockState(),
            Blocks.DYED_TERRACOTTA.pick(DyeColor.BROWN).defaultBlockState(),
    };
    private static final BlockState GRAVEL = Blocks.GRAVEL.defaultBlockState();
    private static final BlockState COARSE_DIRT = Blocks.COARSE_DIRT.defaultBlockState();
    private static final BlockState BONE = Blocks.BONE_BLOCK.defaultBlockState();
    private static final BlockState MUD = Blocks.MUD.defaultBlockState();
    private static final BlockState DRY_GRASS = Blocks.SHORT_DRY_GRASS.defaultBlockState();
    private static final BlockState HAY = Blocks.HAY_BLOCK.defaultBlockState();
    private static final BlockState HAIR = Blocks.WOOL.pick(DyeColor.BROWN).defaultBlockState();
    private static final BlockState LITTER = Blocks.LEAF_LITTER.defaultBlockState().setValue(BlockStateProperties.SEGMENT_AMOUNT, 2);
    private static final BlockState LICHEN = Blocks.GLOW_LICHEN.defaultBlockState()
            .setValue(MultifaceBlock.getFaceProperty(Direction.UP), true);
    private static final BlockState CHISELED = Blocks.CHISELED_SANDSTONE.defaultBlockState();
    private static final BlockState POT = Blocks.DECORATED_POT.defaultBlockState();
    private static final BlockState EGG = Blocks.TURTLE_EGG.defaultBlockState().setValue(TurtleEggBlock.EGGS, 3);

    /** Loot of the relic pots of layer 3 (cavities and skeletons of explorers). */
    static final String FAULT_CACHE_LOOT_TABLE = "abysse:chests/fault_cache";
    /** One of the six curiosities of the Great Fault (third grade), with a few bones. */
    static final String FAULT_RELIC_LOOT_TABLE = "abysse:chests/fault_relic";
    /** Loot of the chests of the refuges. */
    static final String REFUGE_LOOT_TABLE = "abysse:chests/explorer_cache";

    private FaultWriter() {
    }

    /** Dresses the part of the network held by this chunk. Returns whether anything changed. */
    static boolean write(ChunkAccess chunk, AbyssWorld world, AbyssSegment segment, double[] distance) {
        AbyssShape shape = world.shape();
        FaultNetwork fault = shape.routes().fault();
        ChunkPos pos = chunk.getPos();
        int x0 = pos.getMinBlockX();
        int z0 = pos.getMinBlockZ();
        int yTop = Math.min(chunk.getMaxY(), segment.toY(FaultNetwork.TOP - 8));
        int yBottom = Math.max(chunk.getMinY(), segment.toY(FaultNetwork.BOTTOM + 8));
        if (yTop < yBottom || !fault.mayTouch(x0 - 1, z0 - 1, x0 + 16, z0 + 16, segment.toDepth(yTop), segment.toDepth(yBottom))) {
            return false;
        }
        boolean changed = false;
        for (int index = chunk.getSectionIndex(yBottom); index <= chunk.getSectionIndex(yTop); index++) {
            int sy = chunk.getSectionYFromSectionIndex(index) << 4;
            int dTop = segment.toDepth(sy + 15);
            int dBottom = segment.toDepth(sy);
            if (!fault.mayTouch(x0 - 1, z0 - 1, x0 + 16, z0 + 16, dTop - 1, dBottom + 1)) {
                continue;
            }
            changed |= skin(chunk, shape, fault, segment, index, sy, x0, z0, distance);
        }
        changed |= furniture(chunk, fault, segment, x0, z0);
        changed |= ship(chunk, fault.ship, segment, x0, z0);
        return changed;
    }

    /** Loot of the captain's chest is given by {@code fr.abysse.creature.ShipRewards}: the chest itself stays empty. */
    private static boolean ship(ChunkAccess chunk, FaultShip ship, AbyssSegment segment, int x0, int z0) {
        if (ship.x1 < x0 || ship.x0 > x0 + 15 || ship.z1 < z0 || ship.z0 > z0 + 15) {
            return false;
        }
        double[] along = ship.along();
        Direction bow = Math.abs(along[0]) > Math.abs(along[1]) ? (along[0] > 0 ? Direction.EAST : Direction.WEST)
                : (along[1] > 0 ? Direction.SOUTH : Direction.NORTH);
        boolean changed = false;
        for (int x = Math.max(x0, ship.x0); x <= Math.min(x0 + 15, ship.x1); x++) {
            for (int z = Math.max(z0, ship.z0); z <= Math.min(z0 + 15, ship.z1); z++) {
                for (int d = ship.dLo; d <= ship.dHi; d++) {
                    int code = ship.block(x, d, z);
                    if (code == FaultShip.NONE) {
                        continue;
                    }
                    BlockState state = switch (code) {
                        case FaultShip.AIR -> Blocks.AIR.defaultBlockState();
                        case FaultShip.HULL -> Blocks.SPRUCE_PLANKS.defaultBlockState();
                        case FaultShip.KEEL -> Blocks.DARK_OAK_PLANKS.defaultBlockState();
                        case FaultShip.DECK -> Blocks.SPRUCE_PLANKS.defaultBlockState();
                        case FaultShip.MAST -> Blocks.DARK_OAK_LOG.defaultBlockState();
                        case FaultShip.SAIL -> Blocks.WOOL.pick(DyeColor.BLACK).defaultBlockState();
                        case FaultShip.RAIL -> Blocks.DARK_OAK_FENCE.defaultBlockState();
                        case FaultShip.CABIN -> Blocks.DARK_OAK_PLANKS.defaultBlockState();
                        case FaultShip.DOOR_LOW, FaultShip.DOOR_HIGH -> Blocks.DARK_OAK_DOOR.defaultBlockState()
                                .setValue(DoorBlock.FACING, bow)
                                .setValue(DoorBlock.HALF, code == FaultShip.DOOR_LOW ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);
                        case FaultShip.CHEST -> Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, bow);
                        case FaultShip.LANTERN -> Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false);
                        case FaultShip.LADDER -> Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, bow);
                        case FaultShip.BARREL -> Blocks.BARREL.defaultBlockState();
                        default -> Blocks.COBWEB.defaultBlockState();
                    };
                    changed |= force(chunk, segment, x, d, z, state);
                }
            }
        }
        return changed;
    }

    /** The skin of one section: every rock block touching the air of the network. */
    private static boolean skin(ChunkAccess chunk, AbyssShape shape, FaultNetwork fault, AbyssSegment segment, int index, int sy,
                                int x0, int z0, double[] distance) {
        LevelChunkSection section = chunk.getSection(index);
        LevelChunkSection above = index + 1 < chunk.getSectionsCount() ? chunk.getSection(index + 1) : null;
        LevelChunkSection below = index > 0 ? chunk.getSection(index - 1) : null;
        boolean changed = false;
        for (int ly = 0; ly < 16; ly++) {
            int y = sy + ly;
            int d = segment.toDepth(y);
            if (d < FaultNetwork.TOP - 8 || d > FaultNetwork.BOTTOM + 8) {
                continue;
            }
            // The wall facing the void keeps its own look: only rock beyond the furthest wall is dressed.
            double inner = shape.voidRadius(d) + AbyssShape.WALL_AMPLITUDE + 1;
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    if (distance[lz * 16 + lx] < inner) {
                        continue;
                    }
                    BlockState state = section.getBlockState(lx, ly, lz);
                    if (state != DEEPSLATE) {
                        continue;
                    }
                    int x = x0 + lx;
                    int z = z0 + lz;
                    // Air above: a floor. Air below or beside: a wall or a roof.
                    boolean up = open(chunk, fault, segment, section, above, below, lx, ly, lz, x, d - 1, z, 0, 1, 0);
                    boolean side = up
                            || open(chunk, fault, segment, section, above, below, lx, ly, lz, x, d + 1, z, 0, -1, 0)
                            || open(chunk, fault, segment, section, above, below, lx, ly, lz, x - 1, d, z, -1, 0, 0)
                            || open(chunk, fault, segment, section, above, below, lx, ly, lz, x + 1, d, z, 1, 0, 0)
                            || open(chunk, fault, segment, section, above, below, lx, ly, lz, x, d, z - 1, 0, 0, -1)
                            || open(chunk, fault, segment, section, above, below, lx, ly, lz, x, d, z + 1, 0, 0, 1);
                    if (!side) {
                        continue;
                    }
                    long h = AbyssNoise.mix(((long) x * 0x9E3779B1L) ^ ((long) d * 0x85EBCA77L) ^ ((long) z * 0xC2B2AE3DL));
                    BlockState placed = up ? floor(fault, x, d, z, h) : rock(x, d, z, h);
                    section.setBlockState(lx, ly, lz, placed, false);
                    changed = true;
                    if (up) {
                        changed |= cover(chunk, fault, segment, x, d - 1, z, h);
                    } else if (open(chunk, fault, segment, section, above, below, lx, ly, lz, x, d + 1, z, 0, -1, 0)
                            && ((h >>> 50) & 15) == 0 && fault.litHall(x, d + 1, z)) {
                        changed |= put(chunk, segment, x, d + 1, z, LICHEN);
                    }
                }
            }
        }
        return changed;
    }

    /** Whether the neighbour (x, d, z) is air of the network (read in the chunk, or asked of the network beyond it). */
    private static boolean open(ChunkAccess chunk, FaultNetwork fault, AbyssSegment segment, LevelChunkSection section,
                                LevelChunkSection above, LevelChunkSection below, int lx, int ly, int lz,
                                int x, int d, int z, int dx, int dy, int dz) {
        int nx = lx + dx;
        int ny = ly + dy;
        int nz = lz + dz;
        if (nx < 0 || nx > 15 || nz < 0 || nz > 15) {
            FaultNetwork.Part part = fault.at(x, d, z);
            return part.open() || part == FaultNetwork.Part.NONE && fault.caveAir(x, d, z);
        }
        LevelChunkSection target = section;
        if (ny > 15) {
            target = above;
            ny -= 16;
        } else if (ny < 0) {
            target = below;
            ny += 16;
        }
        if (target == null) {
            return false;
        }
        return target.getBlockState(nx, ny, nz).isAir();
    }

    /** Pale rock with reddish-brown veins: thin slanting bands, broken by a lattice of cells. */
    static BlockState rock(int x, int d, int z, long h) {
        int band = Math.floorMod(x * 2 + d * 3 + z + (int) (AbyssNoise.mix(((long) (x >> 3) * 31L) ^ ((long) (d >> 4) * 17L) ^ (z >> 3)) & 7), 29);
        if (band == 0 || band == 1 && ((h >>> 20) & 1) == 0) {
            return VEIN[(int) ((h >>> 30) % VEIN.length)];
        }
        int roll = (int) ((h >>> 40) & 0xFF);
        return roll < 110 ? SKIN[0] : roll < 170 ? SKIN[1] : roll < 220 ? SKIN[2] : SKIN[3];
    }

    private static BlockState floor(FaultNetwork fault, int x, int d, int z, long h) {
        FaultNetwork.Kind room = fault.roomKind(x, d, z);
        int roll = (int) ((h >>> 40) & 0xFF);
        if (room == FaultNetwork.Kind.CAVITY) {
            if (fault.nearCavityRim(x, d, z) && roll < 40) {
                return roll < 20 ? MUD : COARSE_DIRT;
            }
            return roll < 150 ? HAY : roll < 200 ? COARSE_DIRT : rock(x, d, z, h);
        }
        if (roll < 60) {
            return GRAVEL;
        }
        if (roll < 95) {
            return COARSE_DIRT;
        }
        if (roll < 100) {
            return BONE;
        }
        return rock(x, d, z, h);
    }

    /** What lies on a floor: dry grass, leaf litter; in the cavities hair balls. */
    private static boolean cover(ChunkAccess chunk, FaultNetwork fault, AbyssSegment segment, int x, int d, int z, long h) {
        int roll = (int) ((h >>> 12) & 0xFF);
        FaultNetwork.Kind room = fault.roomKind(x, d, z);
        BlockState state;
        if (room == FaultNetwork.Kind.CAVITY) {
            state = roll < 90 ? DRY_GRASS : roll < 100 ? HAIR : roll < 130 ? LITTER : null;
        } else if (room == FaultNetwork.Kind.REFUGE) {
            state = null;
        } else {
            state = roll < 24 ? DRY_GRASS : roll < 44 ? LITTER : null;
        }
        if (state == null || fault.at(x, d, z) != FaultNetwork.Part.AIR) {
            return false;
        }
        return put(chunk, segment, x, d, z, state);
    }

    /** Sets a block of this chunk if it is in it and still air. */
    private static boolean put(ChunkAccess chunk, AbyssSegment segment, int x, int d, int z, BlockState state) {
        ChunkPos pos = chunk.getPos();
        if (x < pos.getMinBlockX() || x > pos.getMaxBlockX() || z < pos.getMinBlockZ() || z > pos.getMaxBlockZ()) {
            return false;
        }
        int y = segment.toY(d);
        if (y < chunk.getMinY() || y > chunk.getMaxY()) {
            return false;
        }
        LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y));
        if (!section.getBlockState(x & 15, y & 15, z & 15).isAir()) {
            return false;
        }
        section.setBlockState(x & 15, y & 15, z & 15, state, false);
        return true;
    }

    /** Sets a block of this chunk whatever was there (in the chunk only). */
    private static boolean force(ChunkAccess chunk, AbyssSegment segment, int x, int d, int z, BlockState state) {
        ChunkPos pos = chunk.getPos();
        if (x < pos.getMinBlockX() || x > pos.getMaxBlockX() || z < pos.getMinBlockZ() || z > pos.getMaxBlockZ()) {
            return false;
        }
        int y = segment.toY(d);
        if (y < chunk.getMinY() || y > chunk.getMaxY()) {
            return false;
        }
        chunk.getSection(chunk.getSectionIndex(y)).setBlockState(x & 15, y & 15, z & 15, state, false);
        return true;
    }

    private static boolean inChunk(ChunkAccess chunk, AbyssSegment segment, int x, int d, int z) {
        ChunkPos pos = chunk.getPos();
        int y = segment.toY(d);
        return x >= pos.getMinBlockX() && x <= pos.getMaxBlockX() && z >= pos.getMinBlockZ() && z <= pos.getMaxBlockZ()
                && y >= chunk.getMinY() && y <= chunk.getMaxY();
    }

    private static Direction direction(int dx, int dz) {
        return dx > 0 ? Direction.EAST : dx < 0 ? Direction.WEST : dz > 0 ? Direction.SOUTH : Direction.NORTH;
    }

    /** Refuges, marks, skeletons, pots and the nests of the madokajacks in this chunk. */
    private static boolean furniture(ChunkAccess chunk, FaultNetwork fault, AbyssSegment segment, int x0, int z0) {
        boolean changed = false;
        for (int[] f : fault.furniture()) {
            if (!inChunk(chunk, segment, f[0], f[1], f[2])) {
                continue;
            }
            Direction along = direction(f[4], f[5]);
            BlockState state = switch (f[3]) {
                case FaultNetwork.BED_FOOT, FaultNetwork.BED_HEAD -> Blocks.BED.pick(DyeColor.BROWN).defaultBlockState()
                        .setValue(AbstractBedBlock.FACING, along)
                        .setValue(AbstractBedBlock.PART, f[3] == FaultNetwork.BED_HEAD ? BedPart.HEAD : BedPart.FOOT);
                case FaultNetwork.CHEST -> Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, along.getOpposite());
                case FaultNetwork.LANTERN -> Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false);
                case FaultNetwork.WORKBENCH -> Blocks.CRAFTING_TABLE.defaultBlockState();
                default -> Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true);
            };
            force(chunk, segment, f[0], f[1], f[2], state);
            if (f[3] == FaultNetwork.CHEST) {
                chunk.setBlockEntityNbt(lootTag("minecraft:chest", new BlockPos(f[0], segment.toY(f[1]), f[2]), REFUGE_LOOT_TABLE));
            }
            changed = true;
        }
        for (int[] m : fault.marks()) {
            if (!inChunk(chunk, segment, m[0], m[1], m[2])) {
                continue;
            }
            Direction along = direction(m[5], m[6]);
            changed |= switch (m[3]) {
                case FaultNetwork.MARK_CHISEL -> force(chunk, segment, m[0], m[1], m[2], CHISELED);
                case FaultNetwork.MARK_TORCH -> put(chunk, segment, m[0], m[1], m[2], AbysseBlocks.BURNT_TORCH.get().defaultBlockState());
                case FaultNetwork.MARK_ROPE -> put(chunk, segment, m[0], m[1], m[2], AbysseBlocks.CLIMBING_ROPE.get().defaultBlockState()
                        .setValue(ClimbingRopeBlock.WORN, true));
                default -> put(chunk, segment, m[0], m[1], m[2], Blocks.SKELETON_SKULL.defaultBlockState()
                        .setValue(SkullBlock.ROTATION, (along.get2DDataValue() * 4 + 8) & 15));
            };
        }
        for (int[] p : fault.pots()) {
            if (inChunk(chunk, segment, p[0], p[1], p[2]) && put(chunk, segment, p[0], p[1], p[2], POT)) {
                chunk.setBlockEntityNbt(lootTag("minecraft:decorated_pot", new BlockPos(p[0], segment.toY(p[1]), p[2]), FAULT_CACHE_LOOT_TABLE));
                changed = true;
            }
        }
        // Relic niches: a pot walled in behind a block of gravel.
        for (int[] n : fault.niches()) {
            if (inChunk(chunk, segment, n[3], n[1], n[4])) {
                changed |= force(chunk, segment, n[3], n[1], n[4], Blocks.GRAVEL.defaultBlockState());
            }
            if (inChunk(chunk, segment, n[0], n[1], n[2])) {
                force(chunk, segment, n[0], n[1], n[2], POT);
                chunk.setBlockEntityNbt(lootTag("minecraft:decorated_pot", new BlockPos(n[0], segment.toY(n[1]), n[2]), FAULT_RELIC_LOOT_TABLE));
                changed = true;
            }
        }
        for (int[] n : fault.nestTops()) {
            if (!inChunk(chunk, segment, n[0], n[1], n[2])) {
                continue;
            }
            long h = AbyssNoise.mix(((long) n[0] * 0x9E3779B1L) ^ ((long) n[1] * 0x85EBCA77L) ^ n[2]);
            int roll = (int) ((h >>> 40) & 0xFF);
            if (roll < 10) {
                changed |= put(chunk, segment, n[0], n[1], n[2], EGG);
            } else if (roll < 30) {
                changed |= force(chunk, segment, n[0], n[1] + 1, n[2], BONE);
            } else if (roll < 70) {
                changed |= put(chunk, segment, n[0], n[1], n[2], DRY_GRASS);
            }
        }
        return changed;
    }

    /** Block entity data of a container with a loot table, seeded by its place. */
    private static CompoundTag lootTag(String id, BlockPos pos, String table) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        tag.putInt("x", pos.getX());
        tag.putInt("y", pos.getY());
        tag.putInt("z", pos.getZ());
        tag.putString("LootTable", table);
        tag.putLong("LootTableSeed", (pos.getX() * 0x632BE59BD9B4E019L) ^ (pos.getZ() * 0x85157AF5L) ^ ((long) pos.getY() << 40));
        return tag;
    }
}
