package fr.abysse.elevator;

import com.mojang.math.Transformation;
import fr.abysse.Abysse;
import fr.abysse.config.AbysseConfig;
import fr.abysse.depth.AbyssDepth;
import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssLayer;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.descent.AbyssZone;
import fr.abysse.item.AbysseItems;
import fr.abysse.worldgen.AbyssWorld;
import fr.abysse.worldgen.FrontWriter;
import fr.abysse.worldgen.shape.IdoFront;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * The elevator of the Ido Front, the only way down to layer 6.
 *
 * <p>Riders stand in the glass cabin at the top of the shaft and one of them pulls the lever.
 * Each needs a white whistle and must have read the warning book on the lectern to its last
 * page (« Lis d'abord le livre. »). The cabin then goes down for three minutes through the sea
 * to the foot (no pressure, fall, curse or damage on the way), lets them out and goes back up
 * empty. Riders are marked for good: above d 13,000, by any means, they die; they come back at
 * their last camp of layers 6–7, else at the foot of the elevator (config
 * {@code derniere_plongee_definitive}). A rider who leaves during the ride finds themselves at
 * the foot when they come back.
 */
public final class AbyssElevator {
    /** Blocks per tick: the 660 m of the shaft in three minutes. */
    public static final double SPEED = (IdoFront.FOOT_FEET - IdoFront.DECK_FEET) / 3600.0;
    /** The empty cabin goes back up faster. */
    public static final double RETURN_FACTOR = 2.0;
    /** Above this depth a marked player dies. */
    public static final int NO_RETURN = AbyssLayer.CAPITAL_OF_THE_UNRETURNED.topDepth();

    public static final ResourceKey<DamageType> NO_RETURN_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "last_dive"));

    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Abysse.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Abysse.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<ElevatorCabin>> CABIN = ENTITIES.register("elevator_cabin",
            // Not noSave(): riding needs a serializable vehicle type (the cabin refuses saving itself).
            id -> EntityType.Builder.of(ElevatorCabin::new, MobCategory.MISC).noLootTable().noSummon()
                    .sized(0.5F, 0.5F).clientTrackingRange(10).updateInterval(1)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));

    public static final Supplier<AttachmentType<LastDive>> STATE = ATTACHMENTS.register("last_dive",
            () -> AttachmentType.builder(() -> new LastDive()).serialize(LastDive.CODEC).copyOnDeath().build());

    /** The cabin of each level that holds the Front (there is one: the segment of d 12,390). */
    private static final Map<ServerLevel, ElevatorCabin> CABINS = new WeakHashMap<>();

    private AbyssElevator() {
    }

    public static void register(IEventBus modEventBus) {
        ENTITIES.register(modEventBus);
        ATTACHMENTS.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(LevelTickEvent.Post.class, AbyssElevator::onLevelTick);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, AbyssElevator::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickBlock.class, AbyssElevator::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(EntityMountEvent.class, AbyssElevator::onMount);
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, AbyssElevator::onDamage);
        NeoForge.EVENT_BUS.addListener(LivingDeathEvent.class, AbyssElevator::onDeath);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, AbyssElevator::onLogout);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, AbyssElevator::onLogin);
        NeoForge.EVENT_BUS.addListener(PlayerRespawnPositionEvent.class, AbyssElevator::onRespawnPosition);
    }

    public static LastDive of(Player player) {
        return player.getData(STATE);
    }

    /** Segment that holds the Front, the shaft and its foot. */
    static AbyssSegment segment() {
        return AbyssDepth.canonicalSegment(IdoFront.DECK_FEET);
    }

    private static @Nullable ServerLevel frontLevel(net.minecraft.server.MinecraftServer server) {
        return server.getLevel(AbyssDimensions.key(segment()));
    }

    private static @Nullable IdoFront front(net.minecraft.server.MinecraftServer server) {
        AbyssWorld world = AbyssZone.world(server);
        return world == null ? null : world.shape().routes().front();
    }

    // ------------------------------------------------------------------------------- cabin

    private static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 20 != 0
                || !level.dimension().equals(AbyssDimensions.key(segment()))) {
            return;
        }
        IdoFront front = front(level.getServer());
        if (front == null) {
            return;
        }
        AbyssSegment segment = segment();
        int[] centre = front.centre();
        BlockPos top = new BlockPos(centre[0], segment.toY(IdoFront.DECK_FEET), centre[1]);
        if (!level.isPositionEntityTicking(top)) {
            return;
        }
        ElevatorCabin cabin = CABINS.get(level);
        if (cabin == null || cabin.isRemoved()) {
            CABINS.put(level, spawnCabin(level, front, segment));
        }
        BlockPos lecternPos = FrontWriter.lecternPos(front, segment);
        if (level.getBlockEntity(lecternPos) instanceof LecternBlockEntity lectern && !lectern.hasBook()) {
            // The book was taken: the Front always has one for the next diver.
            lectern.setBook(FrontWriter.warningBook());
            LecternBlock.resetBookState(null, level, lecternPos, level.getBlockState(lecternPos), true);
        }
    }

    private static ElevatorCabin spawnCabin(ServerLevel level, IdoFront front, AbyssSegment segment) {
        int[] centre = front.centre();
        ElevatorCabin cabin = new ElevatorCabin(CABIN.get(), level);
        cabin.topY = segment.toY(IdoFront.DECK_FEET);
        cabin.bottomY = segment.toY(IdoFront.FOOT_FEET);
        cabin.setPos(centre[0] + 0.5, cabin.topY, centre[1] + 0.5);
        level.addFreshEntity(cabin);
        int[] gate = front.gateAxis();
        BlockState floor = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState glass = Blocks.GLASS.defaultBlockState();
        // Floor, roof and the three closed sides (the side towards the gate is the door).
        display(level, cabin, floor, new Vector3f(-1.5F, -0.25F, -1.5F), new Vector3f(3.0F, 0.25F, 3.0F));
        display(level, cabin, glass, new Vector3f(-1.5F, 2.9F, -1.5F), new Vector3f(3.0F, 0.1F, 3.0F));
        for (int[] side : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            if (side[0] == gate[0] && side[1] == gate[1]) {
                continue;
            }
            float x = side[0] == 0 ? -1.5F : side[0] > 0 ? 1.4F : -1.5F;
            float z = side[1] == 0 ? -1.5F : side[1] > 0 ? 1.4F : -1.5F;
            float sx = side[0] == 0 ? 3.0F : 0.1F;
            float sz = side[1] == 0 ? 3.0F : 0.1F;
            display(level, cabin, glass, new Vector3f(x, 0.0F, z), new Vector3f(sx, 2.9F, sz));
        }
        return cabin;
    }

    /** A block display riding the cabin, drawn with the given offset and size. */
    private static void display(ServerLevel level, ElevatorCabin cabin, BlockState state, Vector3f translation, Vector3f scale) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:block_display");
        tag.put("block_state", BlockState.CODEC.encodeStart(NbtOps.INSTANCE, state).getOrThrow());
        tag.put("transformation", Transformation.EXTENDED_CODEC.encodeStart(NbtOps.INSTANCE,
                new Transformation(translation, null, scale, null)).getOrThrow());
        tag.putInt("teleport_duration", 2);
        tag.putFloat("view_range", 2.0F);
        Entity display = EntityType.loadEntityRecursive(tag, level, new EntitySpawnRequest(EntitySpawnReason.LOAD, false), entity -> {
            entity.snapTo(cabin.getX(), cabin.getY(), cabin.getZ(), 0.0F, 0.0F);
            return entity;
        });
        if (display != null) {
            level.addFreshEntity(display);
            display.startRiding(cabin, true, false);
        }
    }

    /** Where riders get out and where marked players come back by default: on the foot platform. */
    static Vec3 foot(IdoFront front, AbyssSegment segment) {
        int[] centre = front.centre();
        int[] axis = front.footAxis();
        return new Vec3(centre[0] + 3 * axis[0] + 0.5, segment.toY(IdoFront.FOOT_FEET), centre[1] + 3 * axis[1] + 0.5);
    }

    private static float footYaw(IdoFront front) {
        int[] axis = front.footAxis();
        return (float) Math.toDegrees(Math.atan2(-axis[0], axis[1]));
    }

    private static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level)
                || !level.dimension().equals(AbyssDimensions.key(segment()))) {
            return;
        }
        IdoFront front = front(level.getServer());
        if (front == null) {
            return;
        }
        int[] lever = front.lever();
        BlockPos pos = event.getPos();
        if (pos.getX() != lever[0] || pos.getZ() != lever[2] || segment().toDepth(pos.getY()) != lever[1]) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        pull(level, front, player);
    }

    /** The lever: every player in the cabin who may go down leaves now. */
    private static void pull(ServerLevel level, IdoFront front, ServerPlayer puller) {
        ElevatorCabin cabin = CABINS.get(level);
        if (cabin == null || cabin.isRemoved() || cabin.motion() != ElevatorCabin.Motion.IDLE) {
            puller.sendOverlayMessage(Component.translatable("abysse.elevator.away"));
            return;
        }
        level.playSound(null, puller.blockPosition(), SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.6F, 0.5F);
        AbyssSegment segment = segment();
        List<ServerPlayer> inside = level.players().stream()
                .filter(p -> !p.isSpectator() && !p.isPassenger()
                        && front.inCabin(p.getBlockX(), segment.toDepth(p.getBlockY()), p.getBlockZ()))
                .toList();
        if (inside.isEmpty()) {
            puller.sendOverlayMessage(Component.translatable("abysse.elevator.empty"));
            return;
        }
        int riders = 0;
        for (ServerPlayer player : inside) {
            LastDive state = of(player);
            if (!player.getInventory().contains(stack -> stack.is(AbysseItems.WHITE_WHISTLE.get()))) {
                player.sendSystemMessage(Component.translatable("abysse.elevator.whistle"));
                continue;
            }
            if (!state.read()) {
                player.sendSystemMessage(Component.translatable("abysse.elevator.read_first"));
                continue;
            }
            if (player.startRiding(cabin, true, true)) {
                state.setMarked(true);
                state.setRiding(true);
                player.sendSystemMessage(Component.translatable("abysse.elevator.departure"));
                riders++;
            }
        }
        if (riders > 0) {
            cabin.setMotion(ElevatorCabin.Motion.DOWN);
            level.playSound(null, cabin.getX(), cabin.getY(), cabin.getZ(), SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1.5F, 0.5F);
            level.playSound(null, cabin.getX(), cabin.getY(), cabin.getZ(), SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 1.0F, 0.5F);
        }
    }

    /** End of the ride down: everyone out at the foot, the cabin goes back up. */
    static void arrive(ElevatorCabin cabin) {
        ServerLevel level = (ServerLevel) cabin.level();
        cabin.releasing = true;
        for (Player rider : cabin.riders()) {
            Vec3 at = rider.position();
            rider.stopRiding();
            if (rider instanceof ServerPlayer player) {
                player.teleportTo(level, at.x, cabin.bottomY, at.z, Set.of(), player.getYRot(), player.getXRot(), false);
                of(player).setRiding(false);
                player.sendSystemMessage(Component.translatable("abysse.elevator.arrival"));
            }
        }
        cabin.releasing = false;
        level.playSound(null, cabin.getX(), cabin.getY(), cabin.getZ(), SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1.5F, 0.4F);
        cabin.setMotion(ElevatorCabin.Motion.UP);
    }

    private static void onMount(EntityMountEvent event) {
        // Server only: the client must follow the server's word (a client that refused the dismount at the
        // arrival kept its player in the cabin, and took them back up with it).
        if (event.getLevel().isClientSide()) {
            return;
        }
        if (event.isDismounting() && event.getEntityBeingMounted() instanceof ElevatorCabin cabin
                && cabin.motion() == ElevatorCabin.Motion.DOWN && !cabin.releasing
                && event.getEntityMounting().isAlive() && !event.getEntityMounting().isRemoved()) {
            event.setCanceled(true);
        }
    }

    private static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().getVehicle() instanceof ElevatorCabin) {
            event.setCanceled(true);
        }
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.getVehicle() instanceof ElevatorCabin cabin) {
            cabin.releasing = true;
            player.stopRiding();
            cabin.releasing = false;
            sendToFoot(player);
        }
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (player.getVehicle() instanceof ElevatorCabin stray) {
            // A cabin restored from the player's save after a crash: never the live one.
            stray.releasing = true;
            player.stopRiding();
            stray.discard();
            of(player).setRiding(true);
        }
        if (of(player).riding()) {
            sendToFoot(player);
        }
    }

    /** Ends an interrupted ride: the player is put at the foot of the elevator. */
    private static void sendToFoot(ServerPlayer player) {
        ServerLevel level = frontLevel(player.level().getServer());
        IdoFront front = front(player.level().getServer());
        of(player).setRiding(false);
        if (level == null || front == null) {
            return;
        }
        Vec3 foot = foot(front, segment());
        player.teleport(new TeleportTransition(level, foot, Vec3.ZERO, footYaw(front), 0.0F, TeleportTransition.DO_NOTHING));
    }

    // ------------------------------------------------------------------ book and no return

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 5 != 0) {
            return;
        }
        LastDive state = of(player);
        if (!state.read() && player.containerMenu instanceof LecternMenu menu && FrontWriter.isWarningBook(menu.getBook())
                && menu.getPage() >= FrontWriter.PAGES.size() - 1) {
            state.setRead(true);
            player.sendOverlayMessage(Component.translatable("abysse.elevator.book_read"));
        }
        if (!state.marked() || state.riding() || player.getVehicle() instanceof ElevatorCabin
                || player.isCreative() || player.isSpectator() || !player.isAlive()) {
            return;
        }
        AbyssSegment segment = AbyssDimensions.segmentOf(player.level().dimension());
        double depth = segment == null ? Double.NEGATIVE_INFINITY : segment.toDepth(player.getY());
        if (depth < NO_RETURN) {
            ServerLevel level = (ServerLevel) player.level();
            player.sendSystemMessage(Component.translatable("abysse.elevator.no_return"));
            player.hurtServer(level, level.damageSources().source(NO_RETURN_DAMAGE), Float.MAX_VALUE);
            if (player.isAlive()) {
                player.kill(level);
            }
        }
    }

    private static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !AbysseConfig.LAST_DIVE_PERMANENT.getAsBoolean()) {
            LastDive state = of(player);
            state.setMarked(false);
            state.setRiding(false);
        }
    }

    private static void onRespawnPosition(PlayerRespawnPositionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !of(player).marked()) {
            return;
        }
        TeleportTransition original = event.getTeleportTransition();
        ServerLevel target = original.newLevel();
        AbyssSegment segment = AbyssDimensions.segmentOf(target.dimension());
        if (!original.missingRespawnBlock() && segment != null && segment.toDepth(original.position().y) >= NO_RETURN
                && AbyssZone.inCamp(target, BlockPos.containing(original.position()))) {
            return;
        }
        ServerLevel level = frontLevel(player.level().getServer());
        IdoFront front = front(player.level().getServer());
        if (level == null || front == null) {
            return;
        }
        event.setTeleportTransition(new TeleportTransition(level, foot(front, segment()), Vec3.ZERO, footYaw(front), 0.0F,
                original.postTeleportTransition()));
        event.setCopyOriginalSpawnPosition(false);
    }

    /** {@code /abysse cure}: the mark of the last dive is lifted. */
    public static void cure(ServerPlayer player) {
        LastDive state = of(player);
        state.setMarked(false);
        state.setRiding(false);
    }
}
