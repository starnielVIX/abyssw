package fr.abysse.client;

import fr.abysse.Abysse;
import fr.abysse.config.AbysseClientConfig;
import fr.abysse.curse.AbyssCurse;
import fr.abysse.curse.CurseView;
import fr.abysse.depth.AbyssDepth;
import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

/**
 * What the player sees and hears of the curse, from the {@link CurseView} the server sends:
 * black cursed hearts, the warning heartbeat and darkening, and the symptoms of each layer
 * (ringing, camera sway, false sounds and monsters, red edges, blackouts and silence, inverted
 * controls, a warped view). Symptoms accumulate from the layers above. The accessibility option
 * softens the visual ones.
 */
public final class AbyssCurseClient {
    private static final Identifier CURSED_HEART = Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "hud/cursed_heart");
    /** Ids of the false monsters, far from any id the server hands out. */
    private static final int FAKE_ID_BASE = -1_000_000;

    private static int heartsTop;
    private static int ticks;
    private static int nextBeat;
    private static int nextSound;
    private static int nextVision;
    private static int blackout;
    private static int fakeVoid;
    private static int fakeId;
    private static final List<Fake> FAKES = new ArrayList<>();

    private record Fake(Entity entity, int until) {
    }

    /** Wraps the player's input to swap its directions. */
    private static final class InvertedInput extends ClientInput {
        private final ClientInput inner;

        InvertedInput(ClientInput inner) {
            this.inner = inner;
        }

        @Override
        public void tick() {
            inner.tick();
            Input keys = inner.keyPresses;
            keyPresses = new Input(keys.backward(), keys.forward(), keys.right(), keys.left(), keys.jump(), keys.shift(), keys.sprint());
            Vec2 move = inner.getMoveVector();
            moveVector = new Vec2(-move.x, -move.y);
        }
    }

    private AbyssCurseClient() {
    }

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(RegisterGuiLayersEvent.class, AbyssCurseClient::registerLayers);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, AbyssCurseClient::onCamera);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFov.class, AbyssCurseClient::onFov);
        NeoForge.EVENT_BUS.addListener(PlaySoundEvent.class, AbyssCurseClient::onSound);
    }

    private static CurseView view() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null ? CurseView.NONE : player.getData(AbyssCurse.VIEW);
    }

    private static boolean reduced() {
        return AbysseClientConfig.REDUCED_CURSE_VISUALS.getAsBoolean();
    }

    /** Symptom strength of a layer: 0 unless the curse of that layer or a deeper one applies. */
    private static float symptom(CurseView view, int layer) {
        return view.weakField() || view.layer() < layer ? 0.0F : view.severity();
    }

    /** Total silence and full blackout (layer 5 and below, strong ascent). */
    private static boolean silenced(CurseView view) {
        return symptom(view, 5) >= 0.75F || blackout > 0;
    }

    // ------------------------------------------------------------------ HUD

    private static void registerLayers(RegisterGuiLayersEvent event) {
        event.registerBelow(VanillaGuiLayers.PLAYER_HEALTH, Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "cursed_hearts_mark"),
                (graphics, delta) -> heartsTop = graphics.guiHeight() - Minecraft.getInstance().gui.hud.leftHeight);
        event.registerAbove(VanillaGuiLayers.PLAYER_HEALTH, Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "cursed_hearts"),
                (graphics, delta) -> cursedHearts(graphics));
        event.registerBelowAll(Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "curse_veil"), (graphics, delta) -> veil(graphics));
        event.registerAboveAll(Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "curse_blackout"), (graphics, delta) -> blackout(graphics));
    }

    /** Black hearts after the usable ones: the hearts the curse has taken. */
    private static void cursedHearts(GuiGraphicsExtractor graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        CurseView view = view();
        if (player == null || view.cursedHalves() < 2 || minecraft.gameMode == null || !minecraft.gameMode.canHurtPlayer()) {
            return;
        }
        float maxHealth = Math.max(player.getMaxHealth(), player.getHealth());
        int absorption = Mth.ceil(player.getAbsorptionAmount());
        int containers = Mth.ceil(maxHealth / 2.0F) + Mth.ceil(absorption / 2.0F);
        int rows = Mth.ceil((maxHealth + absorption) / 2.0F / 10.0F);
        int rowHeight = Math.max(10 - (rows - 2), 3);
        int left = graphics.guiWidth() / 2 - 91;
        for (int k = 0; k < view.cursedHalves() / 2; k++) {
            int index = containers + k;
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, CURSED_HEART, left + (index % 10) * 8, heartsTop - (index / 10) * rowHeight, 9, 9);
        }
    }

    /** Darkening of the warning, red edges of the bleeding, a false void opening below. */
    private static void veil(GuiGraphicsExtractor graphics) {
        CurseView view = view();
        if (view.layer() == 0 || view.weakField()) {
            return;
        }
        float soften = reduced() ? 0.5F : 1.0F;
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        float dark = Math.min(0.75F, 0.35F * view.warning() + 0.4F * view.severity()) * soften;
        if (dark > 0.01F) {
            edges(graphics, width, height, 0x000000, dark);
        }
        float red = symptom(view, 4);
        if (red > 0.0F) {
            edges(graphics, width, height, 0x8A0000, (0.25F + 0.45F * red) * soften);
        }
        if (fakeVoid > 0 && !reduced()) {
            float t = Math.min(1.0F, fakeVoid / 20.0F);
            int alpha = (int) (230 * t);
            graphics.fillGradient(0, height / 2, width, height, 0x00000000, alpha << 24);
        }
    }

    /** A frame darker towards the edges of the screen, in strips. */
    private static void edges(GuiGraphicsExtractor graphics, int width, int height, int rgb, float strength) {
        int band = Math.max(8, Math.min(width, height) / 5);
        int strips = 12;
        for (int i = 0; i < strips; i++) {
            float t = 1.0F - i / (float) strips;
            int alpha = Math.min(255, (int) (255 * strength * t * t));
            int color = (alpha << 24) | rgb;
            int a = band * i / strips;
            int b = band * (i + 1) / strips;
            graphics.fill(a, a, width - a, b, color);
            graphics.fill(a, height - b, width - a, height - a, color);
            graphics.fill(a, b, b, height - b, color);
            graphics.fill(width - b, b, width - a, height - b, color);
        }
    }

    /** Sight cut (layer 5): short blackouts, then black for as long as the ascent stays high. */
    private static void blackout(GuiGraphicsExtractor graphics) {
        CurseView view = view();
        float strong = symptom(view, 5);
        float alpha;
        if (strong >= 0.75F) {
            alpha = 0.97F;
        } else if (blackout > 0) {
            alpha = Math.min(1.0F, blackout / 6.0F) * 0.95F;
        } else {
            return;
        }
        if (reduced()) {
            alpha *= 0.85F;
        }
        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), ((int) (alpha * 255) << 24));
    }

    // ------------------------------------------------------------------ camera and sound

    private static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        CurseView view = view();
        // Layers 1–2: a light sway; layer 3 and below: the full one.
        float sway = Math.max(symptom(view, 3), 0.3F * symptom(view, 1));
        if (sway <= 0.0F) {
            return;
        }
        float scale = reduced() ? 0.2F : 1.0F;
        double time = ticks + event.getPartialTick();
        event.setRoll(event.getRoll() + (float) (6.0 * sway * scale * Math.sin(time * 0.045)));
        event.setYaw(event.getYaw() + (float) (2.5 * sway * scale * Math.sin(time * 0.031 + 1.3)));
        event.setPitch(event.getPitch() + (float) (1.5 * sway * scale * Math.sin(time * 0.057 + 0.4)));
    }

    private static void onFov(ViewportEvent.ComputeFov event) {
        float warp = symptom(view(), 6);
        if (warp > 0.0F) {
            float scale = reduced() ? 0.2F : 1.0F;
            double time = ticks + event.getPartialTick();
            event.setFOV(event.getFOV() + (float) (10.0 * warp * scale * Math.sin(time * 0.08)));
        }
    }

    private static void onSound(PlaySoundEvent event) {
        if (silenced(view())) {
            event.setSound(null);
        }
    }

    private static void play(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // ------------------------------------------------------------------ tick

    private static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null) {
            FAKES.clear();
            return;
        }
        ticks++;
        CurseView view = view();
        RandomSource random = player.getRandom();
        if (blackout > 0) {
            blackout--;
        }
        if (fakeVoid > 0) {
            fakeVoid--;
        }
        updateFakes(player, level);
        invertControls(player, symptom(view, 5) >= 0.75F);
        if (view.narehate()) {
            forceField(player, level, random);
        }
        if (view.layer() == 0 || view.weakField()) {
            return;
        }
        float severity = view.severity();
        // Heartbeat: from the warning on, faster and faster.
        float beat = Math.max(view.warning(), severity);
        if (beat > 0.0F && ticks >= nextBeat && !silenced(view)) {
            play(SoundEvents.WARDEN_HEARTBEAT, 1.0F, 0.35F + 0.65F * beat);
            nextBeat = ticks + Math.round(24.0F - 17.0F * beat);
        }
        if (severity <= 0.0F || silenced(view)) {
            return;
        }
        // Layer 2: ringing in the ears.
        if (symptom(view, 2) > 0.0F && ticks % 80 == 0 && random.nextFloat() < 0.3F + 0.5F * severity) {
            play(SoundEvents.NOTE_BLOCK_BELL.value(), 2.0F, 0.08F + 0.15F * severity);
        }
        // Layer 3: false sounds, then false monsters, false void and voices.
        float false3 = symptom(view, 3);
        if (false3 > 0.0F && ticks >= nextSound) {
            nextSound = ticks + 100 + random.nextInt(Math.max(20, Math.round(300 * (1.0F - false3)) + 20));
            SoundEvent[] sounds = false3 >= 0.75F
                    ? new SoundEvent[] {SoundEvents.VILLAGER_AMBIENT, SoundEvents.WITCH_AMBIENT, SoundEvents.ZOMBIE_AMBIENT, SoundEvents.CREEPER_PRIMED, SoundEvents.ENDERMAN_STARE}
                    : new SoundEvent[] {SoundEvents.SKELETON_STEP, SoundEvents.ZOMBIE_AMBIENT, SoundEvents.SPIDER_AMBIENT};
            SoundEvent sound = sounds[random.nextInt(sounds.length)];
            double angle = random.nextDouble() * Math.PI * 2.0;
            double distance = 3.0 + random.nextDouble() * 8.0;
            float pitch = sound == SoundEvents.VILLAGER_AMBIENT || sound == SoundEvents.WITCH_AMBIENT ? 0.5F : 0.8F + random.nextFloat() * 0.4F;
            level.playLocalSound(player.getX() + Math.cos(angle) * distance, player.getY(), player.getZ() + Math.sin(angle) * distance,
                    sound, SoundSource.HOSTILE, 0.7F, pitch, false);
        }
        if (false3 >= 0.75F && ticks >= nextVision) {
            nextVision = ticks + 160 + random.nextInt(240);
            if (random.nextBoolean()) {
                spawnFake(player, level, random);
            } else {
                fakeVoid = 30;
            }
        }
        // Layer 5: sight and sound cut at times.
        float cut = symptom(view, 5);
        if (cut > 0.0F && cut < 0.75F && ticks % 20 == 0 && random.nextFloat() < 0.04F + 0.1F * cut) {
            blackout = 20 + random.nextInt(30);
        }
    }

    private static void invertControls(LocalPlayer player, boolean inverted) {
        if (inverted && !(player.input instanceof InvertedInput)) {
            player.input = new InvertedInput(player.input);
        } else if (!inverted && player.input instanceof InvertedInput wrapper) {
            player.input = wrapper.inner;
        }
    }

    /** A Narehate sees the force field of the overlap zones as a faint glitter. */
    private static void forceField(LocalPlayer player, ClientLevel level, RandomSource random) {
        AbyssSegment segment = AbyssDimensions.segmentOf(level.dimension());
        if (segment == null || !AbyssDepth.isInOverlap(segment.toDepth(player.getBlockY())) || ticks % 2 != 0) {
            return;
        }
        for (int i = 0; i < 3; i++) {
            level.addParticle(ParticleTypes.END_ROD, player.getX() + (random.nextDouble() - 0.5) * 12.0, player.getY() + (random.nextDouble() - 0.3) * 6.0,
                    player.getZ() + (random.nextDouble() - 0.5) * 12.0, 0.0, 0.002, 0.0);
        }
    }

    /** A monster that is not there, standing still a dozen blocks away; it vanishes when approached. */
    private static void spawnFake(LocalPlayer player, ClientLevel level, RandomSource random) {
        EntityType<?> type = random.nextBoolean() ? EntityTypes.ZOMBIE : EntityTypes.ENDERMAN;
        Entity entity = type.create(level, EntitySpawnReason.LOAD);
        if (entity == null) {
            return;
        }
        double angle = random.nextDouble() * Math.PI * 2.0;
        double distance = 10.0 + random.nextDouble() * 8.0;
        double x = player.getX() + Math.cos(angle) * distance;
        double z = player.getZ() + Math.sin(angle) * distance;
        float yaw = (float) Math.toDegrees(Math.atan2(player.getZ() - z, player.getX() - x)) - 90.0F;
        entity.snapTo(x, player.getY(), z, yaw, 0.0F);
        entity.setYHeadRot(yaw);
        entity.setId(FAKE_ID_BASE - (fakeId++ & 0xFFFF));
        entity.noPhysics = true;
        level.addEntity(entity);
        FAKES.add(new Fake(entity, ticks + 60 + random.nextInt(80)));
    }

    private static void updateFakes(LocalPlayer player, ClientLevel level) {
        Iterator<Fake> iterator = FAKES.iterator();
        while (iterator.hasNext()) {
            Fake fake = iterator.next();
            if (ticks >= fake.until || fake.entity.level() != level || fake.entity.distanceToSqr(player) < 25.0) {
                if (fake.entity.level() == level) {
                    level.removeEntity(fake.entity.getId(), Entity.RemovalReason.DISCARDED);
                }
                iterator.remove();
            }
        }
    }
}
