package fr.abysse.descent;

import com.mojang.serialization.Codec;
import fr.abysse.Abysse;
import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.worldgen.shape.FaultNetwork;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * The rock of the Great Fault (layer 3, d 2,600–7,000) is extremely hard: about 8 seconds a block with the best
 * pickaxe, whatever its enchantments (slower with a worse one), and explosions leave it whole. Blocks a player put
 * there break and blow up normally: each chunk keeps the positions players placed blocks at (attachment
 * {@code abysse:placed}, saved and synced to the clients that see the chunk, since the client predicts the mining
 * time too).
 */
public final class FaultRock {
    /** Seconds to break one block of the fault with a pickaxe of speed {@link #FULL_SPEED} or more. */
    static final float SECONDS = 8.0F;
    /** Tool speed (after enchantments and effects) that reaches {@link #SECONDS}; faster tools are held to it. */
    static final float FULL_SPEED = 8.0F;

    private static final Set<Block> HARD = Set.of(Blocks.DEEPSLATE, Blocks.COBBLED_DEEPSLATE, Blocks.TUFF, Blocks.SMOOTH_BASALT,
            Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.CHISELED_SANDSTONE, Blocks.CALCITE, Blocks.TERRACOTTA,
            Blocks.DYED_TERRACOTTA.pick(net.minecraft.world.item.DyeColor.WHITE),
            Blocks.DYED_TERRACOTTA.pick(net.minecraft.world.item.DyeColor.RED),
            Blocks.DYED_TERRACOTTA.pick(net.minecraft.world.item.DyeColor.BROWN));

    /** Block positions (packed) where players placed a block, per chunk. */
    public record Placed(LongOpenHashSet positions) {
        static final Placed NONE = new Placed(new LongOpenHashSet());
        static final com.mojang.serialization.MapCodec<Placed> CODEC = Codec.LONG.listOf().fieldOf("positions").xmap(list -> new Placed(new LongOpenHashSet(list)),
                placed -> new ArrayList<>(placed.positions));
        static final StreamCodec<io.netty.buffer.ByteBuf, Placed> STREAM_CODEC = ByteBufCodecs.VAR_LONG.apply(ByteBufCodecs.list())
                .map(list -> new Placed(new LongOpenHashSet(list)), placed -> new ArrayList<>(placed.positions));
    }

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Abysse.MOD_ID);
    public static final Supplier<AttachmentType<Placed>> PLACED = ATTACHMENTS.register("placed",
            () -> AttachmentType.builder(() -> Placed.NONE).serialize(Placed.CODEC).sync(Placed.STREAM_CODEC).build());

    private FaultRock() {
    }

    public static void register(IEventBus modEventBus) {
        ATTACHMENTS.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.BreakSpeed.class, FaultRock::onBreakSpeed);
        NeoForge.EVENT_BUS.addListener(BlockEvent.EntityPlaceEvent.class, FaultRock::onPlace);
        NeoForge.EVENT_BUS.addListener(BreakBlockEvent.class, FaultRock::onBreak);
        NeoForge.EVENT_BUS.addListener(ExplosionEvent.Detonate.class, FaultRock::onExplosion);
    }

    /** Whether the block at pos is rock of the fault (natural, in layer 3). Works on both sides. */
    public static boolean hard(Level level, BlockPos pos, BlockState state) {
        if (!HARD.contains(state.getBlock())) {
            return false;
        }
        AbyssSegment segment = AbyssDimensions.segmentOf(level.dimension());
        if (segment == null) {
            return false;
        }
        int d = segment.toDepth(pos.getY());
        if (d < FaultNetwork.TOP || d > FaultNetwork.BOTTOM) {
            return false;
        }
        Placed placed = level.getChunk(pos).getExistingDataOrNull(PLACED.get());
        return placed == null || !placed.positions.contains(pos.asLong());
    }

    private static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        BlockState state = event.getState();
        event.getPosition().filter(pos -> hard(player.level(), pos, state)).ifPresent(pos -> {
            float hardness = state.getDestroySpeed(player.level(), pos);
            if (hardness <= 0) {
                return;
            }
            // Vanilla: progress per tick = speed / hardness / 30 with the right tool, so speed = hardness·30 / ticks.
            float share = Math.min(1.0F, event.getNewSpeed() / FULL_SPEED);
            event.setNewSpeed(hardness * 30.0F / (SECONDS * 20.0F) * share);
        });
    }

    private static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof Player) || !(event.getLevel() instanceof Level level) || level.isClientSide()) {
            return;
        }
        if (AbyssDimensions.segmentOf(level.dimension()) == null) {
            return;
        }
        change(level.getChunk(event.getPos()), event.getPos(), true);
    }

    private static void onBreak(BreakBlockEvent event) {
        Level level = event.getLevel() instanceof Level l ? l : null;
        if (level == null || level.isClientSide()) {
            return;
        }
        ChunkAccess chunk = level.getChunk(event.getPos());
        Placed placed = chunk.getExistingDataOrNull(PLACED.get());
        if (placed != null && placed.positions.contains(event.getPos().asLong())) {
            change(chunk, event.getPos(), false);
        }
    }

    private static void onExplosion(ExplosionEvent.Detonate event) {
        Level level = event.getLevel();
        event.getAffectedBlocks().removeIf(pos -> hard(level, pos, level.getBlockState(pos)));
    }

    private static void change(ChunkAccess chunk, BlockPos pos, boolean add) {
        Placed old = chunk.getExistingDataOrNull(PLACED.get());
        LongOpenHashSet set = old == null ? new LongOpenHashSet() : new LongOpenHashSet(old.positions);
        boolean changed = add ? set.add(pos.asLong()) : set.remove(pos.asLong());
        if (!changed) {
            return;
        }
        if (set.isEmpty()) {
            chunk.removeData(PLACED.get());
        } else {
            chunk.setData(PLACED.get(), new Placed(set));
        }
        if (chunk instanceof LevelChunk level) {
            level.syncData(PLACED.get());
        }
    }
}
