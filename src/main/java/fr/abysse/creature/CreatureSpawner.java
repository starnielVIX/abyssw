package fr.abysse.creature;

import fr.abysse.depth.AbyssLayer;
import fr.abysse.descent.AbyssZone;
import fr.abysse.village.NarehateCity;
import fr.abysse.worldgen.AbyssWorld;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jspecify.annotations.Nullable;

/**
 * Brings the creatures of each layer around the players: no vanilla monster spawns in the Abyss,
 * so this is the only source of its fauna. Every four seconds, for each player in the Abyss, a
 * creature of the player's depth may come 16–40 blocks away, in a place that suits it (ground,
 * wall, open void or water), never in a camp or in the living city, while fewer than a few
 * creatures are already near.
 */
public final class CreatureSpawner {
    /** Where a creature can appear. */
    public enum Placement { GROUND, WALL, AIR, WATER, CEILING }

    /**
     * One kind of creature of the tables: depths, weight, place, size of the group, how far from the player it appears
     * (blocks, horizontally) and, if above 0, the radius within which there is never a second one of its kind.
     */
    public record Spawn(Supplier<? extends EntityType<? extends AbyssCreature>> type, int dMin, int dMax, int weight,
                        Placement placement, int width, int height, int groupMin, int groupMax, int near, int far, int alone) {
        public Spawn(Supplier<? extends EntityType<? extends AbyssCreature>> type, int dMin, int dMax, int weight,
                     Placement placement, int width, int height, int groupMin, int groupMax) {
            this(type, dMin, dMax, weight, placement, width, height, groupMin, groupMax, 16, 40, 0);
        }
    }

    private static final List<Spawn> SPAWNS = new ArrayList<>();

    private CreatureSpawner() {
    }

    static void add(Spawn spawn) {
        SPAWNS.add(spawn);
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, CreatureSpawner::onPlayerTick);
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 80 != 19 || player.isSpectator()
                || !AbyssZone.contains(player.level(), player.getX(), player.getY(), player.getZ())) {
            return;
        }
        ServerLevel level = player.level();
        RandomSource random = player.getRandom();
        if (random.nextBoolean()) {
            return;
        }
        double d = AbyssZone.depth(level, player.getY());
        int layer = AbyssLayer.at(d).number();
        if (layer == 1 && level.dimension() == Level.OVERWORLD) {
            // Layer 1: hammerbeaks come back to their nests, sheep and rabbits graze the meadows.
            if (nestSpawn(level, player, random) || (d < MEADOWS_END && random.nextInt(3) == 0 && meadowSpawn(level, player, random))) {
                return;
            }
        }
        if (layer == 2 && level.dimension() == Level.OVERWORLD && d < PLATEAUS_END) {
            // Layer 2, the plateaus: each inbyo keeps its den, parrots and ocelots live in the jungle.
            if (denSpawn(level, player, random) || (random.nextInt(3) == 0 && jungleSpawn(level, player, random))) {
                return;
            }
        }
        if (layer == 3 && faultNestSpawn(level, player, random)) {
            // Layer 3: the madokajacks live at their nests on the face of the fault.
            return;
        }
        int cap = 2 + (layer + 1) / 2;
        if (level.getEntitiesOfClass(AbyssCreature.class, new AABB(player.blockPosition()).inflate(48.0), c -> !(c instanceof AbyssBoss)).size() >= cap) {
            return;
        }
        boolean peaceful = level.getDifficulty() == Difficulty.PEACEFUL;
        List<Spawn> here = new ArrayList<>();
        int total = 0;
        for (Spawn spawn : SPAWNS) {
            if (d >= spawn.dMin() && d < spawn.dMax()) {
                here.add(spawn);
                total += spawn.weight();
            }
        }
        if (total == 0) {
            return;
        }
        int pick = random.nextInt(total);
        Spawn chosen = here.getLast();
        for (Spawn spawn : here) {
            pick -= spawn.weight();
            if (pick < 0) {
                chosen = spawn;
                break;
            }
        }
        if (chosen.alone() > 0 && !level.getEntities(chosen.type().get(), new AABB(player.blockPosition()).inflate(chosen.alone()), e -> true).isEmpty()) {
            return;
        }
        // The sea lies up to 10 m under the walkway and the ledges: look further down for water.
        BlockPos at = find(level, player.blockPosition(), chosen.near(), chosen.far(), chosen.placement(), chosen.width(), chosen.height(),
                random, 24, chosen.placement() == Placement.WATER ? 16 : 8);
        if (at == null) {
            return;
        }
        int count = chosen.groupMin() + random.nextInt(chosen.groupMax() - chosen.groupMin() + 1);
        for (int i = 0; i < count; i++) {
            AbyssCreature creature = chosen.type().get().create(level, EntitySpawnReason.NATURAL);
            if (creature == null || (peaceful && creature instanceof Enemy)) {
                return;
            }
            creature.snapTo(at.getX() + 0.5 + (i == 0 ? 0 : random.nextInt(3) - 1), at.getY(), at.getZ() + 0.5 + (i == 0 ? 0 : random.nextInt(3) - 1),
                    random.nextFloat() * 360.0F, 0.0F);
            creature.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.NATURAL, null);
            level.addFreshEntity(creature);
        }
    }

    /** Meadows of layer 1, where the grazing animals live. */
    static final int MEADOWS_END = 450;
    /** Grazing animals within 48 blocks of a player at most. */
    private static final int MEADOW_CAP = 6;
    /** Hammerbeaks around one nest at most. */
    private static final int PER_NEST = 2;

    /**
     * The nearest Hammerbeak nest 16–64 blocks from the player (within 40 rows) gets a bird back if fewer than
     * {@link #PER_NEST} fly around it. Returns whether a bird came.
     */
    private static boolean nestSpawn(ServerLevel level, ServerPlayer player, RandomSource random) {
        AbyssWorld world = AbyssZone.world(level.getServer());
        if (world == null || level.getDifficulty() == Difficulty.PEACEFUL) {
            return false;
        }
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int[] nest : world.shape().routes().edgeDecor().nests()) {
            double dx = nest[0] + 0.5 - player.getX();
            double dz = nest[2] + 0.5 - player.getZ();
            double horizontal = Math.sqrt(dx * dx + dz * dz);
            int y = 64 - nest[1];
            if (horizontal < 16 || horizontal > 64 || Math.abs(y - player.getY()) > 40 || horizontal >= bestDistance) {
                continue;
            }
            best = new BlockPos(nest[0], y + 1, nest[2]);
            bestDistance = horizontal;
        }
        if (best == null || !level.hasChunkAt(best)
                || level.getEntities(AbyssCreatures.HAMMERBEAK.get(), new AABB(best).inflate(12.0), e -> true).size() >= PER_NEST) {
            return false;
        }
        Hammerbeak bird = AbyssCreatures.HAMMERBEAK.get().create(level, EntitySpawnReason.NATURAL);
        if (bird == null) {
            return false;
        }
        bird.snapTo(best.getX() + 0.5, best.getY(), best.getZ() + 0.5, random.nextFloat() * 360.0F, 0.0F);
        bird.finalizeSpawn(level, level.getCurrentDifficultyAt(best), EntitySpawnReason.NATURAL, null);
        level.addFreshEntity(bird);
        return true;
    }

    /** Madokajacks around one nest of the fault at most. */
    private static final int PER_FAULT_NEST = 2;

    /**
     * The nearest madokajack nest of the Great Fault 24–128 blocks from the player (within 60 rows) gets a madokajack back
     * above it if fewer than {@link #PER_FAULT_NEST} fly within 32 blocks of it. Returns whether one came.
     */
    private static boolean faultNestSpawn(ServerLevel level, ServerPlayer player, RandomSource random) {
        AbyssWorld world = AbyssZone.world(level.getServer());
        fr.abysse.depth.AbyssSegment segment = fr.abysse.depth.AbyssDimensions.segmentOf(level.dimension());
        if (world == null || segment == null || level.getDifficulty() == Difficulty.PEACEFUL) {
            return false;
        }
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int[] nest : world.shape().routes().fault().nestTops()) {
            double horizontal = Math.hypot(nest[0] + 0.5 - player.getX(), nest[2] + 0.5 - player.getZ());
            int y = segment.toY(nest[1]);
            if (horizontal < 24 || horizontal > 128 || Math.abs(y - player.getY()) > 60 || horizontal >= bestDistance) {
                continue;
            }
            best = new BlockPos(nest[0], y + 3, nest[2]);
            bestDistance = horizontal;
        }
        if (best == null || !level.hasChunkAt(best)
                || level.getEntities(AbyssCreatures.MADOKAJACK.get(), new AABB(best).inflate(32.0), e -> true).size() >= PER_FAULT_NEST) {
            return false;
        }
        Madokajack bird = AbyssCreatures.MADOKAJACK.get().create(level, EntitySpawnReason.NATURAL);
        if (bird == null) {
            return false;
        }
        bird.snapTo(best.getX() + 0.5, best.getY(), best.getZ() + 0.5, random.nextFloat() * 360.0F, 0.0F);
        bird.finalizeSpawn(level, level.getCurrentDifficultyAt(best), EntitySpawnReason.NATURAL, null);
        level.addFreshEntity(bird);
        return true;
    }

    /** Plateaus of layer 2, above the neck. */
    static final int PLATEAUS_END = 2000;

    /**
     * The nearest Inbyo den 16–64 blocks from the player (within 40 rows) gets its inbyo back if none is within 20
     * blocks of it; the inbyo takes the den as its home. Returns whether one came.
     */
    private static boolean denSpawn(ServerLevel level, ServerPlayer player, RandomSource random) {
        AbyssWorld world = AbyssZone.world(level.getServer());
        if (world == null || level.getDifficulty() == Difficulty.PEACEFUL) {
            return false;
        }
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int[] den : world.shape().routes().funnelDecor().dens()) {
            double horizontal = Math.hypot(den[0] + 0.5 - player.getX(), den[2] + 0.5 - player.getZ());
            int y = 64 - den[1];
            if (horizontal < 16 || horizontal > 64 || Math.abs(y - player.getY()) > 40 || horizontal >= bestDistance) {
                continue;
            }
            best = new BlockPos(den[0], y, den[2]);
            bestDistance = horizontal;
        }
        if (best == null || !level.hasChunkAt(best)
                || !level.getEntities(AbyssCreatures.INBYO.get(), new AABB(best).inflate(20.0), e -> true).isEmpty()) {
            return false;
        }
        Inbyo inbyo = AbyssCreatures.INBYO.get().create(level, EntitySpawnReason.NATURAL);
        if (inbyo == null) {
            return false;
        }
        inbyo.snapTo(best.getX() + 0.5, best.getY(), best.getZ() + 0.5, random.nextFloat() * 360.0F, 0.0F);
        inbyo.finalizeSpawn(level, level.getCurrentDifficultyAt(best), EntitySpawnReason.NATURAL, null);
        level.addFreshEntity(inbyo);
        return true;
    }

    /** Parrots (2–3) or an ocelot on the plateaus of layer 2, while few live near the player. */
    private static boolean jungleSpawn(ServerLevel level, ServerPlayer player, RandomSource random) {
        if (level.getEntitiesOfClass(Animal.class, new AABB(player.blockPosition()).inflate(48.0), a -> true).size() >= MEADOW_CAP) {
            return false;
        }
        BlockPos at = find(level, player.blockPosition(), 20, 40, Placement.GROUND, 1, 2, random, 16, 8);
        if (at == null) {
            return false;
        }
        boolean parrots = random.nextInt(3) != 0;
        EntityType<? extends Animal> type = parrots ? EntityTypes.PARROT : EntityTypes.OCELOT;
        int count = parrots ? 2 + random.nextInt(2) : 1;
        for (int i = 0; i < count; i++) {
            Animal animal = type.create(level, EntitySpawnReason.NATURAL);
            if (animal == null) {
                return false;
            }
            animal.snapTo(at.getX() + 0.5 + (i == 0 ? 0 : random.nextInt(3) - 1), at.getY(), at.getZ() + 0.5 + (i == 0 ? 0 : random.nextInt(3) - 1),
                    random.nextFloat() * 360.0F, 0.0F);
            animal.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.NATURAL, null);
            level.addFreshEntity(animal);
        }
        return true;
    }

    /** Sheep (2–3) or rabbits (1–2) on the grass of the meadows, while few graze near the player. */
    private static boolean meadowSpawn(ServerLevel level, ServerPlayer player, RandomSource random) {
        if (level.getEntitiesOfClass(Animal.class, new AABB(player.blockPosition()).inflate(48.0), a -> true).size() >= MEADOW_CAP) {
            return false;
        }
        BlockPos at = find(level, player.blockPosition(), 20, 40, Placement.GROUND, 1, 2, random, 16, 8);
        if (at == null || !level.getBlockState(at.below()).is(Blocks.GRASS_BLOCK)) {
            return false;
        }
        boolean sheep = random.nextInt(3) != 0;
        EntityType<? extends Animal> type = sheep ? EntityTypes.SHEEP : EntityTypes.RABBIT;
        int count = sheep ? 2 + random.nextInt(2) : 1 + random.nextInt(2);
        for (int i = 0; i < count; i++) {
            Animal animal = type.create(level, EntitySpawnReason.NATURAL);
            if (animal == null) {
                return false;
            }
            animal.snapTo(at.getX() + 0.5 + (i == 0 ? 0 : random.nextInt(3) - 1), at.getY(), at.getZ() + 0.5 + (i == 0 ? 0 : random.nextInt(3) - 1),
                    random.nextFloat() * 360.0F, 0.0F);
            animal.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.NATURAL, null);
            level.addFreshEntity(animal);
        }
        return true;
    }

    /**
     * A place for a creature of the given size, {@code min}–{@code max} blocks (horizontally) from
     * {@code origin} and within {@code rise} blocks above or below it, or null after {@code tries} tries. GROUND: standing on a solid top; WALL: in the air
     * against rock; AIR: in open air far from any wall; WATER: in water; CEILING: hanging under a solid
     * ceiling with room below.
     */
    static @Nullable BlockPos find(ServerLevel level, BlockPos origin, int min, int max, Placement placement, int width, int height,
            RandomSource random, int tries, int rise) {
        for (int attempt = 0; attempt < tries; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double distance = min + random.nextDouble() * (max - min);
            int x = origin.getX() + (int) Math.round(Math.cos(angle) * distance);
            int z = origin.getZ() + (int) Math.round(Math.sin(angle) * distance);
            int y = origin.getY() + random.nextInt(2 * rise + 1) - rise;
            BlockPos start = new BlockPos(x, y, z);
            if (!level.hasChunkAt(start)) {
                continue;
            }
            BlockPos found = switch (placement) {
                case GROUND -> ground(level, start, width, height);
                case WALL -> wall(level, start, width, height);
                case AIR -> open(level, start, width + 4, height + 4) ? start : null;
                case WATER -> level.getFluidState(start).is(FluidTags.WATER) && level.getFluidState(start.above()).is(FluidTags.WATER) ? start : null;
                case CEILING -> ceiling(level, start, width, height);
            };
            if (found != null && allowed(level, found) && level.getNearestPlayer(found.getX(), found.getY(), found.getZ(), min - 2, false) == null) {
                return found;
            }
        }
        return null;
    }

    private static boolean allowed(ServerLevel level, BlockPos pos) {
        return AbyssZone.contains(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) && !AbyssZone.inCamp(level, pos)
                && !NarehateCity.inCity(level, pos);
    }

    private static boolean free(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
    }

    /** Whether a box of air of the size is centred on pos (feet level). */
    private static boolean open(ServerLevel level, BlockPos pos, int width, int height) {
        int half = width / 2;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-half, 0, -half), pos.offset(half, height - 1, half))) {
            if (!free(level, p)) {
                return false;
            }
        }
        return true;
    }

    private static @Nullable BlockPos ground(ServerLevel level, BlockPos start, int width, int height) {
        BlockPos.MutableBlockPos pos = start.mutable();
        // Inside the rock: climb out first, then look for the floor below.
        for (int i = 0; i < 16 && !free(level, pos); i++) {
            pos.move(Direction.UP);
        }
        for (int i = 0; i < 16; i++) {
            BlockPos below = pos.below();
            if (level.getBlockState(below).isFaceSturdy(level, below, Direction.UP) && open(level, pos, width, height)) {
                return pos.immutable();
            }
            pos.move(Direction.DOWN);
        }
        return null;
    }

    private static @Nullable BlockPos wall(ServerLevel level, BlockPos start, int width, int height) {
        if (!open(level, start, width, height)) {
            return null;
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos side = start.relative(direction, width / 2 + 1);
            if (level.getBlockState(side).isFaceSturdy(level, side, direction.getOpposite())) {
                return start;
            }
        }
        return null;
    }

    /** Under a solid ceiling: the body fits just below it, with 3 more blocks of air under its feet. */
    private static @Nullable BlockPos ceiling(ServerLevel level, BlockPos start, int width, int height) {
        BlockPos.MutableBlockPos pos = start.mutable();
        // Inside the rock: go down out of it first, then look for the ceiling above.
        for (int i = 0; i < 16 && !free(level, pos); i++) {
            pos.move(Direction.DOWN);
        }
        for (int i = 0; i < 16; i++) {
            BlockPos above = pos.above(height);
            if (level.getBlockState(above).isFaceSturdy(level, above, Direction.DOWN) && open(level, pos, width, height)
                    && open(level, pos.below(3), 1, 3)) {
                return pos.immutable();
            }
            pos.move(Direction.UP);
        }
        return null;
    }
}
