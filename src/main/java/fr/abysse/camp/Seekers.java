package fr.abysse.camp;

import fr.abysse.Abysse;
import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.descent.AbyssZone;
import fr.abysse.worldgen.AbyssWorld;
import fr.abysse.worldgen.shape.SeekersCamp;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jspecify.annotations.Nullable;

/**
 * The Camp des Chercheurs on the server (d ≈ 2,450, so in segment 1 only): one Seeker per role while the camp is
 * loaded, the welcome title on the first walk into it. Its beds hold the spawn point and no creature spawns there:
 * both through {@code AbyssRoutes.inCamp}.
 */
public final class Seekers {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Abysse.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Abysse.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<Seeker>> SEEKER = ENTITIES.register("seeker",
            id -> EntityType.Builder.of(Seeker::new, MobCategory.MISC).noLootTable()
                    .sized(0.6F, 1.9F).clientTrackingRange(10)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));

    static final Supplier<AttachmentType<SeekerStanding>> STANDING = ATTACHMENTS.register("seekers",
            () -> AttachmentType.builder(() -> new SeekerStanding()).serialize(SeekerStanding.CODEC).copyOnDeath().build());

    /** The segment that holds the camp. */
    private static final AbyssSegment SEGMENT = AbyssSegment.SEGMENT_1;

    private Seekers() {
    }

    public static void register(IEventBus modEventBus) {
        ENTITIES.register(modEventBus);
        ATTACHMENTS.register(modEventBus);
        modEventBus.addListener(EntityAttributeCreationEvent.class, event -> event.put(SEEKER.get(), Seeker.attributes().build()));
        NeoForge.EVENT_BUS.addListener(LevelTickEvent.Post.class, Seekers::onLevelTick);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, Seekers::onPlayerTick);
    }

    static SeekerStanding standing(Player player) {
        return player.getData(STANDING);
    }

    /** The plan of the camp, or null outside an Abyss world. */
    public static @Nullable SeekersCamp camp(ServerLevel level) {
        AbyssWorld world = AbyssZone.world(level.getServer());
        return world == null ? null : world.shape().routes().funnelDecor().camp();
    }

    /** A block of the camp plan (world x, d, z) in segment 1. */
    public static BlockPos pos(int[] xdz) {
        return new BlockPos(xdz[0], SEGMENT.toY(xdz[1]), xdz[2]);
    }

    private static AABB box(SeekersCamp camp) {
        return new AABB(camp.minX(), SEGMENT.toY(camp.maxD()), camp.minZ(), camp.maxX() + 1, SEGMENT.toY(camp.minD()) + 1, camp.maxZ() + 1);
    }

    /** Every five seconds in segment 1: a Seeker for each role of the camp whose place and bed are loaded. */
    private static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 100 != 37
                || level.dimension() != AbyssDimensions.key(SEGMENT)) {
            return;
        }
        SeekersCamp camp = camp(level);
        if (camp == null) {
            return;
        }
        Set<SeekerRole> present = EnumSet.noneOf(SeekerRole.class);
        for (Seeker seeker : level.getEntitiesOfClass(Seeker.class, box(camp).inflate(16.0))) {
            if (!seeker.placed()) {
                present.add(seeker.role());
            }
        }
        for (SeekersCamp.Spot spot : camp.spots()) {
            SeekerRole role = SeekerRole.byId(spot.role());
            BlockPos work = pos(spot.work());
            BlockPos bed = pos(spot.bed());
            if (present.contains(role) || !level.isPositionEntityTicking(work) || !level.isPositionEntityTicking(bed)) {
                continue;
            }
            Seeker seeker = SEEKER.get().create(level, EntitySpawnReason.EVENT);
            if (seeker == null) {
                continue;
            }
            seeker.setup(role, bed, work);
            seeker.snapTo(work.getX() + 0.5, work.getY(), work.getZ() + 0.5, level.getRandom().nextFloat() * 360.0F, 0.0F);
            level.addFreshEntity(seeker);
            present.add(role);
        }
    }

    /** Once a second: the name of the camp as a title the first time a player walks into it. */
    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 7
                || player.level().dimension() != AbyssDimensions.key(SEGMENT)) {
            return;
        }
        SeekersCamp camp = camp(player.level());
        if (camp == null || !camp.contains(player.getBlockX(), SEGMENT.toDepth(player.getBlockY()), player.getBlockZ())) {
            return;
        }
        SeekerStanding standing = standing(player);
        if (standing.welcomed) {
            return;
        }
        standing.welcomed = true;
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("abysse.seekers.subtitle").withStyle(ChatFormatting.GRAY)));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("abysse.seekers.title").withStyle(ChatFormatting.GREEN)));
        player.sendSystemMessage(Component.translatable("abysse.seekers.welcome").withStyle(ChatFormatting.GREEN));
    }
}
