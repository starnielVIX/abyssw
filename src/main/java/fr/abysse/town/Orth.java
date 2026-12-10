package fr.abysse.town;

import fr.abysse.Abysse;
import fr.abysse.config.AbysseConfig;
import fr.abysse.descent.AbyssZone;
import fr.abysse.elevator.AbyssElevator;
import fr.abysse.gear.RelicGrade;
import fr.abysse.worldgen.AbyssChunkGenerator;
import fr.abysse.worldgen.AbyssWorld;
import fr.abysse.worldgen.shape.RingCity;
import fr.abysse.worldgen.shape.RingTerrain.District;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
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
 * Orth on the server: its plan (the ring city), its citizens (one per trade in the centre, kept in their
 * places while the centre is loaded), the inhabitants strolling in the other quarters near players, the sails
 * of its windmills, the relics hung in its museum, the names shown on first entering a quarter or a building,
 * no monster spawning anywhere in it, and the option that brings new players to the town square.
 */
public final class Orth {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Abysse.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Abysse.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<OrthCitizen>> CITIZEN = ENTITIES.register("orth_citizen",
            id -> EntityType.Builder.of(OrthCitizen::new, MobCategory.MISC).noLootTable()
                    .sized(0.6F, 1.9F).clientTrackingRange(10)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));

    public static final DeferredHolder<EntityType<?>, EntityType<Townsfolk>> TOWNSFOLK = ENTITIES.register("townsfolk",
            id -> EntityType.Builder.of(Townsfolk::new, MobCategory.MISC).noLootTable()
                    .sized(0.6F, 1.9F).clientTrackingRange(8)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));

    public static final DeferredHolder<EntityType<?>, EntityType<MillSails>> SAILS = ENTITIES.register("mill_sails",
            id -> EntityType.Builder.of(MillSails::new, MobCategory.MISC).noLootTable().noSummon()
                    .sized(1.0F, 1.0F).clientTrackingRange(10).updateInterval(200)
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
        modEventBus.addListener(EntityAttributeCreationEvent.class, event -> {
            event.put(CITIZEN.get(), OrthCitizen.attributes().build());
            event.put(TOWNSFOLK.get(), Townsfolk.attributes().build());
        });
        NeoForge.EVENT_BUS.addListener(FinalizeSpawnEvent.class, Orth::onFinalizeSpawn);
        NeoForge.EVENT_BUS.addListener(LevelTickEvent.Post.class, Orth::onLevelTick);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, Orth::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, Orth::onLogin);
        NeoForge.EVENT_BUS.addListener(PlayerRespawnPositionEvent.class, Orth::onRespawnPosition);
    }

    /** The plan of the town of this world, or null in a world without the Abyss. */
    public static @Nullable RingCity town(MinecraftServer server) {
        AbyssWorld world = AbyssZone.world(server);
        ServerLevel overworld = server.overworld();
        if (world == null || !(overworld.getChunkSource().getGenerator() instanceof AbyssChunkGenerator)) {
            return null;
        }
        return world.city();
    }

    static OrthStanding standing(Player player) {
        return player.getData(STANDING);
    }

    private static BlockPos pos(int[] xyz) {
        return new BlockPos(xyz[0], xyz[1], xyz[2]);
    }

    /** Feet on the town square, facing the guild. */
    public static @Nullable TeleportTransition square(MinecraftServer server, TeleportTransition.PostTeleportTransition after) {
        RingCity town = town(server);
        if (town == null) {
            return null;
        }
        int[] feet = town.squareFeet();
        return new TeleportTransition(server.overworld(), new Vec3(feet[0] + 0.5, feet[1], feet[2] + 0.5), Vec3.ZERO,
                town.squareYaw(), 0.0F, after);
    }

    /** The box around every place of the centre, where its citizens are looked for. */
    private static AABB centre(RingCity town) {
        double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE;
        double x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
        for (RingCity.Place place : town.places()) {
            x0 = Math.min(x0, place.min()[0]);
            y0 = Math.min(y0, place.min()[1]);
            z0 = Math.min(z0, place.min()[2]);
            x1 = Math.max(x1, place.max()[0] + 1);
            y1 = Math.max(y1, place.max()[1] + 1);
            z1 = Math.max(z1, place.max()[2] + 1);
        }
        return new AABB(x0, y0, z0, x1, y1, z1).inflate(24.0);
    }

    // ------------------------------------------------------------------------------- citizens

    /**
     * Every five seconds: a citizen at each place of work of the centre that is loaded; inhabitants on the
     * doorsteps of the quarters near players; the relics of the museum.
     */
    private static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 100 != 13
                || level != level.getServer().overworld()) {
            return;
        }
        RingCity town = town(level.getServer());
        if (town == null) {
            return;
        }
        citizens(level, town);
        townsfolk(level, town);
        hangRelics(level, town);
    }

    private static void citizens(ServerLevel level, RingCity town) {
        Set<OrthRole> present = EnumSet.noneOf(OrthRole.class);
        List<OrthCitizen> citizens = level.getEntitiesOfClass(OrthCitizen.class, centre(town));
        for (OrthCitizen citizen : citizens) {
            if (!citizen.placed()) {
                present.add(citizen.role());
            }
        }
        for (RingCity.Spot spot : town.spots()) {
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
    }

    /** One inhabitant per doorstep within 64 blocks of a player, unless one already strolls there. */
    private static void townsfolk(ServerLevel level, RingCity town) {
        List<ServerPlayer> players = level.players();
        if (players.isEmpty()) {
            return;
        }
        for (RingCity.Resident resident : town.residents()) {
            BlockPos spot = pos(resident.spot());
            boolean near = false;
            for (ServerPlayer player : players) {
                if (!player.isSpectator() && player.distanceToSqr(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5) < 64.0 * 64.0) {
                    near = true;
                    break;
                }
            }
            if (!near || !level.isPositionEntityTicking(spot)
                    || !level.getEntitiesOfClass(Townsfolk.class, new AABB(spot).inflate(12.0)).isEmpty()) {
                continue;
            }
            Townsfolk folk = TOWNSFOLK.get().create(level, EntitySpawnReason.EVENT);
            if (folk == null) {
                continue;
            }
            folk.setup(resident.district(), resident.variant(), spot);
            folk.snapTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, level.getRandom().nextFloat() * 360.0F, 0.0F);
            level.addFreshEntity(folk);
        }
    }

    /** No monster appears in the town by itself, day or night (eggs, spawners placed by players and commands still work). */
    private static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        Mob mob = event.getEntity();
        if (!(mob instanceof Enemy) || !natural(event.getSpawnType())
                || event.getLevel().getLevel() != event.getLevel().getLevel().getServer().overworld()) {
            return;
        }
        AbyssWorld world = AbyssZone.world(event.getLevel().getLevel().getServer());
        if (world != null && world.city().inCity((int) Math.floor(event.getX()), (int) Math.floor(event.getY()), (int) Math.floor(event.getZ()))) {
            event.setSpawnCancelled(true);
        }
    }

    private static boolean natural(EntitySpawnReason reason) {
        return switch (reason) {
            case NATURAL, CHUNK_GENERATION, PATROL, REINFORCEMENT, JOCKEY, MOB_SUMMONED, STRUCTURE, EVENT, TRIAL_SPAWNER -> true;
            default -> false;
        };
    }

    /** Hangs one relic in each frame of the museum, once per world, when the whole museum is loaded. */
    private static void hangRelics(ServerLevel level, RingCity town) {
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
                case 3 -> Direction.WEST;
                default -> Direction.UP;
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

    /**
     * Once a second: the welcome of a first walk into Orth, and the name of each quarter and building of the
     * centre as a title the first time the player enters it.
     */
    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 3
                || player.level() != player.level().getServer().overworld()) {
            return;
        }
        RingCity town = town(player.level().getServer());
        int x = player.getBlockX();
        int y = player.getBlockY();
        int z = player.getBlockZ();
        if (town == null || !town.inCity(x, y, z)) {
            return;
        }
        OrthStanding standing = standing(player);
        if (!standing.welcomed) {
            standing.welcomed = true;
            player.sendSystemMessage(Component.translatable("abysse.orth.welcome").withStyle(ChatFormatting.GOLD));
        }
        for (RingCity.Place place : town.places()) {
            if (place.contains(x, y, z) && standing.firstSight("place:" + place.id())) {
                title(player, Component.translatable("abysse.place." + place.id()), Component.translatable("abysse.place.subtitle"));
                return;
            }
        }
        District district = town.district(x, y, z);
        if (district != null && standing.firstSight("district:" + district.id)) {
            title(player, Component.translatable("abysse.district." + district.id), Component.translatable("abysse.district.subtitle"));
        }
    }

    private static void title(ServerPlayer player, Component title, Component subtitle) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
        player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle.copy().withStyle(ChatFormatting.GRAY)));
        player.connection.send(new ClientboundSetTitleTextPacket(title.copy().withStyle(ChatFormatting.GOLD)));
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
