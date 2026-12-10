package fr.abysse.client;

import fr.abysse.Abysse;
import fr.abysse.curse.AbyssCurse;
import fr.abysse.curse.CurseView;
import fr.abysse.depth.AbyssDepth;
import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssLayer;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.gear.ExplorerGear;
import fr.abysse.gear.RelicGrade;
import fr.abysse.guild.Guild;
import fr.abysse.guild.WhistleRank;
import fr.abysse.item.AbysseItems;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Client side of the explorer's gear: the depth meter's reading in the corner of the screen, the climb
 * of the ice pick (a player's movement is worked out on its own client), the hook's renderer and the
 * grade and use of a relic and the official limit of a whistle in their tooltips.
 */
public final class GearClient {
    private static final int GREY = 0xFFA8A8A8;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int RED = 0xFFFF4A3A;

    private GearClient() {
    }

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(RegisterGuiLayersEvent.class, event -> event.registerAboveAll(
                Identifier.fromNamespaceAndPath(Abysse.MOD_ID, "depth_meter"), (graphics, delta) -> depthMeter(graphics)));
        modEventBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
                event -> event.registerEntityRenderer(ExplorerGear.HOOK.get(), GrappleRenderer::new));
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Pre.class, event -> {
            if (event.getEntity() instanceof LocalPlayer player) {
                climb(player);
            }
        });
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, event -> {
            RelicGrade grade = RelicGrade.gradeOf(event.getItemStack().getItem());
            if (grade != null) {
                Identifier id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
                event.getToolTip().add(1, Component.translatable("abysse.journal.kind.relic." + grade.id()).withStyle(ChatFormatting.GOLD));
                event.getToolTip().add(2, Component.translatable("abysse.relic.tip." + id.getPath()).withStyle(ChatFormatting.GRAY));
            }
            for (WhistleRank rank : WhistleRank.values()) {
                if (rank != WhistleRank.NONE && event.getItemStack().is(Guild.whistle(rank))) {
                    event.getToolTip().add(1, (rank.limit() == Integer.MAX_VALUE
                            ? Component.translatable("abysse.whistle.no_limit")
                            : Component.translatable("abysse.whistle.limit", rank.limit())).withStyle(ChatFormatting.GRAY));
                }
            }
        });
    }

    /** Ice pick in the wall: jump climbs, crouch holds, otherwise a slow slide down. */
    private static void climb(LocalPlayer player) {
        if (!ExplorerGear.gripping(player)) {
            return;
        }
        Vec3 motion = player.getDeltaMovement();
        double up = player.input.keyPresses.jump() ? 0.2 : player.isShiftKeyDown() ? 0.0 : Math.max(motion.y, -0.07);
        player.setDeltaMovement(motion.x * 0.6, up, motion.z * 0.6);
        player.resetFallDistance();
    }

    /** The depth meter, carried anywhere in the inventory: depth, layer and ascent (red once the curse is near). */
    private static void depthMeter(GuiGraphicsExtractor graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.getDebugOverlay().showDebugScreen()
                || !player.getInventory().contains(stack -> stack.is(AbysseItems.DEPTH_METER.get()))) {
            return;
        }
        AbyssSegment segment = AbyssDimensions.segmentOf(player.level().dimension());
        if (segment == null) {
            return;
        }
        Font font = minecraft.font;
        double d = AbyssDepth.toDepth(segment, player.getY());
        Component depth = d < 0.0
                ? Component.translatable("abysse.depth_meter.surface", format(-d))
                : Component.translatable("abysse.depth_meter.depth", format(d), Component.translatable(AbyssLayer.at(d).translationKey()));
        graphics.text(font, depth, 4, 4, WHITE, true);
        CurseView view = player.getData(AbyssCurse.VIEW);
        if (d >= 0.0) {
            int colour = view.warning() > 0.0F || view.severity() > 0.0F ? RED : view.ascent() < 1.0F ? GREY : WHITE;
            graphics.text(font, Component.translatable("abysse.depth_meter.ascent", format(view.ascent())), 4, 15, colour, true);
        }
    }

    private static String format(double metres) {
        return metres < 100.0 ? String.format(Locale.ROOT, "%.1f", metres) : String.format(Locale.ROOT, "%,d", Math.round(metres)).replace(',', ' ');
    }
}
