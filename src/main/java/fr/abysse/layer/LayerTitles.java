package fr.abysse.layer;

import com.mojang.serialization.Codec;
import fr.abysse.Abysse;
import fr.abysse.depth.AbyssLayer;
import fr.abysse.descent.AbyssZone;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * The name of a layer on screen: a title with a low bell the first time a player enters it,
 * the name in the action bar when they come back to it. A layer counts as entered 5 m past its
 * edge, so walking along a boundary does not repeat the message.
 */
public final class LayerTitles {
    /** Metres past a boundary before the new layer is announced. */
    static final double MARGIN = 5.0;

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Abysse.MOD_ID);

    /** Bit n-1 set = layer n already announced with a title. Kept after death. */
    private static final Supplier<AttachmentType<Integer>> SEEN = ATTACHMENTS.register("layers_seen",
            () -> AttachmentType.builder(() -> 0).serialize(Codec.INT.fieldOf("layers")).copyOnDeath().build());

    /** Layer each online player is in, as last announced. */
    private static final Map<UUID, AbyssLayer> CURRENT = new WeakHashMap<>();

    private LayerTitles() {
    }

    public static void register(IEventBus modEventBus) {
        ATTACHMENTS.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, LayerTitles::onPlayerTick);
    }

    /** Layer a player at depth d is considered to be in, given where they were. */
    static AbyssLayer settle(AbyssLayer current, double d) {
        AbyssLayer raw = AbyssLayer.at(d);
        if (current == null || raw == current) {
            return raw;
        }
        boolean beyond = raw.number() > current.number()
                ? d >= raw.topDepth() + MARGIN
                : d < raw.bottomDepth() - MARGIN;
        return beyond ? raw : current;
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 10 != 0 || player.isSpectator()) {
            return;
        }
        ServerLevel level = player.level();
        if (!AbyssZone.contains(level, player.getX(), player.getY(), player.getZ())) {
            CURRENT.remove(player.getUUID());
            return;
        }
        double d = AbyssZone.depth(level, player.getY());
        AbyssLayer before = CURRENT.get(player.getUUID());
        AbyssLayer layer = settle(before, d);
        if (layer == before) {
            return;
        }
        CURRENT.put(player.getUUID(), layer);
        int bit = 1 << (layer.number() - 1);
        int seen = player.getData(SEEN);
        Component name = Component.translatable(layer.translationKey());
        if ((seen & bit) == 0) {
            player.setData(SEEN, seen | bit);
            player.connection.send(new ClientboundSetTitlesAnimationPacket(20, 80, 30));
            player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("abysse.layer.subtitle",
                    layer.number(), layer.topDepth(), layer.bottomDepth())));
            player.connection.send(new ClientboundSetTitleTextPacket(name));
            player.connection.send(new ClientboundSoundPacket(LayerSounds.LAYER_ENTER, SoundSource.AMBIENT,
                    player.getX(), player.getY(), player.getZ(), 0.8F, 1.0F, player.getRandom().nextLong()));
        } else if (before != null) {
            player.sendSystemMessage(name, true);
        }
    }
}
