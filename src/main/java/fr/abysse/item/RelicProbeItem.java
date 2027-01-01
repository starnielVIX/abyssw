package fr.abysse.item;

import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.descent.AbyssZone;
import fr.abysse.worldgen.AbyssWorld;
import fr.abysse.worldgen.shape.EdgeDecor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Relic probe sold by the smith of Orth: used, it listens for the nearest relic cache of the first layer still
 * holding its pot, within {@value #REACH} blocks. The closer, the higher and stronger the ping and the shake of the
 * view (both can be turned off in the client options); the action bar says how near. Each use wears it by one;
 * mended with iron ingots on an anvil (the forge of Orth has some).
 */
public class RelicProbeItem extends Item {
    public static final int REACH = 48;
    private static final int COOLDOWN = 30;

    public RelicProbeItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }
        player.getCooldowns().addCooldown(stack, COOLDOWN);
        double nearest = nearest(server, player);
        float strength = Double.isNaN(nearest) ? 0.0F : (float) Math.max(0.05, 1.0 - nearest / REACH);
        PacketDistributor.sendToPlayer(serverPlayer, new ProbePing(strength));
        String key = Double.isNaN(nearest) ? "silent" : nearest < 6 ? "here" : nearest < 16 ? "near" : nearest < 32 ? "close" : "far";
        player.sendOverlayMessage(Component.translatable("item.abysse.relic_probe." + key));
        stack.hurtAndBreak(1, player, hand);
        return InteractionResult.SUCCESS;
    }

    /** Distance to the nearest pot of relics (cache, hut, camp, ruin, tower, dig) still there, or NaN if none is within reach. */
    private static double nearest(ServerLevel level, Player player) {
        AbyssSegment segment = AbyssDimensions.segmentOf(level.dimension());
        AbyssWorld world = AbyssZone.world(level.getServer());
        if (segment == null || world == null) {
            return Double.NaN;
        }
        // Layer 1, the plateaus and the hidden caches of the inverted forest (its trees are features of the funnel decor).
        java.util.List<EdgeDecor.Feature> features = new java.util.ArrayList<>(world.shape().routes().edgeDecor().features());
        features.addAll(world.shape().routes().funnelDecor().features());
        double best = Double.NaN;
        for (EdgeDecor.Feature feature : features) {
            int[] spot = feature.relic();
            if (spot == null) {
                continue;
            }
            BlockPos pos = new BlockPos(spot[0], segment.toY(spot[1]), spot[2]);
            if (!level.isInsideBuildHeight(pos.getY())) {
                continue;
            }
            double distance = Math.sqrt(pos.distToCenterSqr(player.position()));
            if (distance > REACH || !Double.isNaN(best) && distance >= best) {
                continue;
            }
            if (level.isLoaded(pos) && !level.getBlockState(pos).is(Blocks.DECORATED_POT)) {
                continue; // already emptied
            }
            best = distance;
        }
        // The walled niches of the Great Fault.
        for (int[] niche : world.shape().routes().fault().niches()) {
            BlockPos pos = new BlockPos(niche[0], segment.toY(niche[1]), niche[2]);
            if (!level.isInsideBuildHeight(pos.getY())) {
                continue;
            }
            double distance = Math.sqrt(pos.distToCenterSqr(player.position()));
            if (distance > REACH || !Double.isNaN(best) && distance >= best) {
                continue;
            }
            if (level.isLoaded(pos) && !level.getBlockState(pos).is(Blocks.DECORATED_POT)) {
                continue;
            }
            best = distance;
        }
        return best;
    }
}
