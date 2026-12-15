package fr.abysse.village;

import com.mojang.serialization.Codec;
import fr.abysse.Abysse;
import fr.abysse.depth.AbyssDepth;
import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.descent.AbyssZone;
import fr.abysse.worldgen.AbyssWorld;
import fr.abysse.worldgen.shape.AbyssCity;
import fr.abysse.worldgen.shape.CityPart;
import fr.abysse.worldgen.shape.CityVillage;
import fr.abysse.worldgen.shape.NarehateRole;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jspecify.annotations.Nullable;

/**
 * The living city of the Narehates (« le Fanal ») at the heart of the ruins of layer 6: its
 * dwellers, kept alive and in place by this class, and the memory of the city. A dweller who dies
 * is replaced three days later by a newcomer of the same trade.
 */
public final class NarehateCity {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Abysse.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Abysse.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<NarehateDweller>> DWELLER = ENTITIES.register("narehate_dweller",
            id -> EntityType.Builder.of(NarehateDweller::new, MobCategory.MISC).noLootTable()
                    .sized(0.8F, 1.6F).clientTrackingRange(10)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));

    static final Supplier<AttachmentType<NarehateStanding>> STANDING = ATTACHMENTS.register("narehate_standing",
            () -> AttachmentType.builder(() -> new NarehateStanding()).serialize(NarehateStanding.CODEC).copyOnDeath().build());

    /** Game time of the death of each role's dweller (absent: alive or never met), on the overworld. */
    private static final Supplier<AttachmentType<Map<String, Long>>> DEATHS = ATTACHMENTS.register("narehate_deaths",
            () -> AttachmentType.<Map<String, Long>>builder(() -> new HashMap<>())
                    .serialize(Codec.unboundedMap(Codec.STRING, Codec.LONG).<Map<String, Long>>xmap(HashMap::new, m -> m).fieldOf("deaths")).build());

    /** Days before a newcomer takes the place of a dead dweller. */
    private static final long REPLACEMENT = 3 * NarehateLaw.DAY;

    private NarehateCity() {
    }

    public static void register(IEventBus modEventBus) {
        ENTITIES.register(modEventBus);
        ATTACHMENTS.register(modEventBus);
        modEventBus.addListener(EntityAttributeCreationEvent.class, event -> event.put(DWELLER.get(), NarehateDweller.attributes().build()));
        NeoForge.EVENT_BUS.addListener(LevelTickEvent.Post.class, NarehateCity::onLevelTick);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, NarehateCity::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, NarehateLaw::onDamage);
        NeoForge.EVENT_BUS.addListener(LivingDeathEvent.class, NarehateLaw::onDeath);
        NeoForge.EVENT_BUS.addListener(BreakBlockEvent.class, NarehateLaw::onBreak);
        NeoForge.EVENT_BUS.addListener(PlayerContainerEvent.Open.class, NarehateLaw::onOpen);
        NeoForge.EVENT_BUS.addListener(PlayerContainerEvent.Close.class, NarehateLaw::onClose);
    }

    static @Nullable AbyssCity city(MinecraftServer server) {
        AbyssWorld world = AbyssZone.world(server);
        return world == null ? null : world.shape().routes().city();
    }

    /** Segment that holds the living city. */
    public static @Nullable AbyssSegment segment(MinecraftServer server) {
        AbyssCity city = city(server);
        return city == null ? null : AbyssDepth.canonicalSegment(city.villageSquare()[1]);
    }

    /** Whether a block lies in the living city. */
    public static boolean inCity(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        AbyssSegment segment = AbyssDimensions.segmentOf(level.dimension());
        AbyssCity city = city(serverLevel.getServer());
        return segment != null && city != null && city.inVillage(pos.getX(), segment.toDepth(pos.getY()), pos.getZ());
    }

    /** Whether a block was built by the city (not air of the city, so not a block a player placed). */
    static boolean built(Level level, BlockPos pos) {
        if (!inCity(level, pos)) {
            return false;
        }
        AbyssSegment segment = AbyssDimensions.segmentOf(level.dimension());
        CityPart part = city(((ServerLevel) level).getServer()).at(pos.getX(), segment.toDepth(pos.getY()), pos.getZ());
        return part != null && part != CityPart.AIR;
    }

    /** Whether a block is the chest of a dweller (generated with the city). */
    static boolean dwellerChest(Level level, BlockPos pos) {
        if (!inCity(level, pos)) {
            return false;
        }
        AbyssSegment segment = AbyssDimensions.segmentOf(level.dimension());
        int d = segment.toDepth(pos.getY());
        for (long[] chest : city(((ServerLevel) level).getServer()).chests(pos.getX(), pos.getZ(), pos.getX(), pos.getZ(), d, d)) {
            if (chest[0] == pos.getX() && chest[1] == d && chest[2] == pos.getZ() && chest[4] == 1) {
                return true;
            }
        }
        return false;
    }

    static BlockPos pos(AbyssSegment segment, int[] xdz) {
        return new BlockPos(xdz[0], segment.toY(xdz[1]), xdz[2]);
    }

    static void died(ServerLevel level, NarehateDweller dweller) {
        if (dweller.work().equals(BlockPos.ZERO)) {
            return;
        }
        level.getServer().overworld().getData(DEATHS).put(dweller.role().id(), level.getGameTime());
        level.getServer().overworld().setData(DEATHS, level.getServer().overworld().getData(DEATHS));
    }

    /** Once every five seconds, while the whole city is loaded: every role has its dweller. */
    private static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 100 != 7) {
            return;
        }
        AbyssSegment segment = segment(level.getServer());
        AbyssCity city = city(level.getServer());
        if (segment == null || city == null || !level.dimension().equals(AbyssDimensions.key(segment))) {
            return;
        }
        BlockPos square = pos(segment, city.villageSquare());
        int reach = CityVillage.REACH;
        for (int[] corner : new int[][] {{-1, -1}, {-1, 1}, {1, -1}, {1, 1}}) {
            if (!level.isPositionEntityTicking(square.offset(corner[0] * reach, 0, corner[1] * reach))) {
                return;
            }
        }
        Set<NarehateRole> present = EnumSet.noneOf(NarehateRole.class);
        for (NarehateDweller dweller : level.getEntitiesOfClass(NarehateDweller.class, new AABB(square).inflate(reach + 16, CityVillage.HEIGHT, reach + 16))) {
            if (!dweller.work().equals(BlockPos.ZERO)) {
                // A dweller placed with a spawn egg has no place in the city and does not stand for its role.
                present.add(dweller.role());
            }
        }
        Map<String, Long> deaths = level.getServer().overworld().getData(DEATHS);
        boolean changed = false;
        for (CityVillage.Dweller spot : city.dwellers()) {
            NarehateRole role = spot.role();
            if (present.contains(role)) {
                continue;
            }
            Long died = deaths.get(role.id());
            if (died != null && level.getGameTime() < died + REPLACEMENT) {
                continue;
            }
            NarehateDweller dweller = DWELLER.get().create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
            if (dweller == null) {
                continue;
            }
            BlockPos bed = pos(segment, spot.bed());
            BlockPos work = pos(segment, spot.work());
            dweller.setup(role, bed, work);
            BlockPos at = level.isDarkOutside() ? bed.west() : work;
            dweller.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360.0F, 0.0F);
            level.addFreshEntity(dweller);
            changed |= deaths.remove(role.id()) != null;
        }
        if (changed) {
            level.getServer().overworld().setData(DEATHS, deaths);
        }
    }

    /** The first time a player walks into the city, its name. */
    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 0) {
            return;
        }
        NarehateStanding standing = NarehateLaw.standing(player);
        if (!standing.welcomed && inCity(player.level(), player.blockPosition())) {
            standing.welcomed = true;
            player.sendSystemMessage(Component.translatable("abysse.city.welcome").withStyle(ChatFormatting.GOLD));
        }
    }

    /** Forgets the offences of a player (for /abysse cure). */
    public static void pardon(ServerPlayer player) {
        NarehateLaw.standing(player).clear();
    }
}
