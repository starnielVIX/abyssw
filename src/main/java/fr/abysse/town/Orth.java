package fr.abysse.town;

import fr.abysse.Abysse;
import fr.abysse.config.AbysseConfig;
import fr.abysse.descent.AbyssZone;
import fr.abysse.elevator.AbyssElevator;
import fr.abysse.gear.RelicGrade;
import fr.abysse.worldgen.AbyssChunkGenerator;
import fr.abysse.worldgen.AbyssWorld;
import fr.abysse.worldgen.shape.OrthTown;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jspecify.annotations.Nullable;

/**
 * Orth on the server: its plan, its citizens (one per trade, kept in their places while the town is
 * loaded), the relics hung in its museum, the welcome of a first visit, and the option that brings
 * new players to the town square.
 */
public final class Orth {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Abysse.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Abysse.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<OrthCitizen>> CITIZEN = ENTITIES.register("orth_citizen",
            id -> EntityType.Builder.of(OrthCitizen::new, MobCategory.MISC).noLootTable()
                    .sized(0.6F, 1.9F).clientTrackingRange(10)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));

    static final Supplier<AttachmentType<OrthStanding>> STANDING = ATTACHMENTS.register("orth",
            () -> AttachmentType.builder(() -> new OrthStanding()).serialize(OrthStanding.CODEC).copyOnDeath().build());

    /** Set on the overworld once the relics of the museum are hung. */
    private static final Supplier<AttachmentType<Boolean>> FRAMES_HUNG = ATTACHMENTS.register("orth_frames",
            () -> AttachmentType.builder(() -> false).serialize(com.mojang.serialization.Codec.BOOL.fieldOf("hung")).build());

    private Orth() {
    }

    public static void register(IEventBus modEventBus) {
        ENTITIES.register(modEventBus);
        ATTACHMENTS.register(modEventBus);
        modEventBus.addListener(EntityAttributeCreationEvent.class, event -> event.put(CITIZEN.get(), OrthCitizen.attributes().build()));
        NeoForge.EVENT_BUS.addListener(LevelTickEvent.Post.class, Orth::onLevelTick);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, Orth::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, Orth::onLogin);
        NeoForge.EVENT_BUS.addListener(PlayerRespawnPositionEvent.class, Orth::onRespawnPosition);
    }

    /** The plan of the town of this world, or null in a world without the Abyss. */
    public static @Nullable OrthTown town(MinecraftServer server) {
        AbyssWorld world = AbyssZone.world(server);
        ServerLevel overworld = server.overworld();
        if (world == null || !(overworld.getChunkSource().getGenerator() instanceof AbyssChunkGenerator generator)) {
            return null;
        }
        return generator.orth(world, overworld);
    }

    static OrthStanding standing(Player player) {
        return player.getData(STANDING);
    }

    private static BlockPos pos(int[] xyz) {
        return new BlockPos(xyz[0], xyz[1], xyz[2]);
    }

    /** Feet on the town square, facing the platform over the Abyss. */
    public static @Nullable TeleportTransition square(MinecraftServer server, TeleportTransition.PostTeleportTransition after) {
        OrthTown town = town(server);
        if (town == null) {
            return null;
        }
        int[] plaza = town.plaza();
        int[] end = town.platformEnd();
        float yaw = (float) Math.toDegrees(Math.atan2(-(end[0] - plaza[0]), end[2] - plaza[2]));
        return new TeleportTransition(server.overworld(), new Vec3(plaza[0] + 0.5, plaza[1], plaza[2] + 0.5), Vec3.ZERO, yaw, 0.0F, after);
    }

    // ------------------------------------------------------------------------------- citizens

    /** Every five seconds: a citizen at each place of work that is loaded; the relics of the museum. */
    private static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 100 != 13
                || level != level.getServer().overworld()) {
            return;
        }
        OrthTown town = town(level.getServer());
        if (town == null) {
            return;
        }
        int[] b = town.bounds();
        AABB area = new AABB(b[0], town.yLo(), b[1], b[2] + 1, town.yHi() + 1, b[3] + 1);
        Set<OrthRole> present = EnumSet.noneOf(OrthRole.class);
        List<OrthCitizen> citizens = level.getEntitiesOfClass(OrthCitizen.class, area);
        for (OrthCitizen citizen : citizens) {
            if (!citizen.placed()) {
                present.add(citizen.role());
            }
        }
        for (OrthTown.Spot spot : town.spots()) {
            OrthRole role = OrthRole.byId(spot.role());
            BlockPos work = pos(spot.work());
            BlockPos home = pos(spot.home());
            if (present.contains(role) || !level.isPositionEntityTicking(work) || !level.isPositionEntityTicking(home)) {
                continue;
            }
            OrthCitizen citizen = CITIZEN.get().create(level, EntitySpawnReason.EVENT);
            if (citizen == null) {
                continue;
            }
            citizen.setup(role, home, work);
            BlockPos at = level.isDarkOutside() ? home : work;
            citizen.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360.0F, 0.0F);
            level.addFreshEntity(citizen);
            present.add(role);
        }
        hangRelics(level, town);
    }

    /** Hangs one relic in each frame of the museum, once per world, when the whole museum is loaded. */
    private static void hangRelics(ServerLevel level, OrthTown town) {
        if (level.getData(FRAMES_HUNG)) {
            return;
        }
        List<int[]> frames = town.frames();
        for (int[] frame : frames) {
            if (!level.isPositionEntityTicking(pos(frame))) {
                return;
            }
        }
        List<Item> relics = new ArrayList<>();
        for (Supplier<? extends Item> relic : RelicGrade.all().keySet()) {
            relics.add(relic.get());
        }
        for (int n = 0; n < frames.size() && !relics.isEmpty(); n++) {
            int[] frame = frames.get(n);
            Direction facing = switch (frame[3]) {
                case 0 -> Direction.NORTH;
                case 1 -> Direction.EAST;
                case 2 -> Direction.SOUTH;
                default -> Direction.WEST;
            };
            ItemFrame entity = new ItemFrame(level, pos(frame), facing);
            entity.setItem(new ItemStack(relics.get(n % relics.size())), false);
            fix(level, entity);
            level.addFreshEntity(entity);
        }
        level.setData(FRAMES_HUNG, true);
    }

    /** Makes a frame fixed (it holds on without a wall, cannot be emptied or broken but by a command). */
    private static void fix(ServerLevel level, ItemFrame frame) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        frame.saveWithoutId(output);
        CompoundTag tag = output.buildResult();
        tag.putBoolean("Fixed", true);
        frame.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
    }

    // ------------------------------------------------------------------------------- players

    /** The first time a player walks into Orth, its name. */
    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 3
                || player.level() != player.level().getServer().overworld()) {
            return;
        }
        OrthStanding standing = standing(player);
        if (standing.welcomed) {
            return;
        }
        AbyssWorld world = AbyssZone.world(player.level().getServer());
        OrthTown town = world == null ? null : world.orthIfPlanned();
        if (town != null && town.inTown(player.getBlockX(), player.getBlockY(), player.getBlockZ())) {
            standing.welcomed = true;
            player.sendSystemMessage(Component.translatable("abysse.orth.welcome").withStyle(ChatFormatting.GOLD));
        }
    }

    /** Option spawnAtOrth: a player's first arrival in the world is on the town square. */
    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !AbysseConfig.SPAWN_AT_ORTH.getAsBoolean()) {
            return;
        }
        OrthStanding standing = standing(player);
        if (standing.arrived) {
            return;
        }
        TeleportTransition square = square(player.level().getServer(), TeleportTransition.DO_NOTHING);
        if (square != null) {
            standing.arrived = true;
            player.teleport(square);
        }
    }

    /** Option spawnAtOrth: without a bed or anchor of their own, players come back on the town square. */
    private static void onRespawnPosition(PlayerRespawnPositionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !AbysseConfig.SPAWN_AT_ORTH.getAsBoolean()
                || AbyssElevator.of(player).marked()) {
            return;
        }
        TeleportTransition original = event.getTeleportTransition();
        if (player.getRespawnConfig() != null && !original.missingRespawnBlock()) {
            return;
        }
        TeleportTransition square = square(player.level().getServer(), original.postTeleportTransition());
        if (square != null) {
            event.setTeleportTransition(square);
            event.setCopyOriginalSpawnPosition(false);
        }
    }
}
