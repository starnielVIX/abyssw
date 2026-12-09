package fr.abysse.village;

import fr.abysse.block.AbysseBlocks;
import fr.abysse.item.AbysseItems;
import fr.abysse.worldgen.shape.NarehateRole;
import java.util.Optional;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.ItemLike;

/**
 * What the dwellers barter, at their own values: gold is worth nothing down here, amethyst shards
 * are small change, echo shards are dear, and the bones of the explorers who died in the ruins
 * are owed a burial. Each offer can be used eight times a day.
 */
final class NarehateTrades {
    private static final int USES = 8;

    private NarehateTrades() {
    }

    private static MerchantOffer offer(ItemLike cost, int count, ItemStack result) {
        return new MerchantOffer(new ItemCost(cost, count), result, USES, 0, 0.0F);
    }

    private static MerchantOffer offer(ItemLike cost, int count, ItemLike cost2, int count2, ItemStack result) {
        return new MerchantOffer(new ItemCost(cost, count), Optional.of(new ItemCost(cost2, count2)), result, USES, 0, 0.0F);
    }

    private static ItemStack stack(ItemLike item, int count) {
        return new ItemStack(item, count);
    }

    static MerchantOffers offers(NarehateRole role) {
        MerchantOffers offers = new MerchantOffers();
        Item shard = Items.AMETHYST_SHARD;
        switch (role) {
            case PELL -> {
                offers.add(offer(shard, 4, stack(Items.BREAD, 6)));
                offers.add(offer(shard, 2, stack(Items.BAKED_POTATO, 4)));
                offers.add(offer(Items.BONE, 6, stack(Items.PUMPKIN_PIE, 2)));
            }
            case ORRIN -> {
                offers.add(offer(shard, 3, Items.PAPER, 1, stack(Items.MAP, 1)));
                offers.add(offer(shard, 8, stack(Items.COMPASS, 1)));
                offers.add(offer(Items.ECHO_SHARD, 1, stack(Items.RECOVERY_COMPASS, 1)));
            }
            case DAGU -> {
                offers.add(offer(shard, 3, stack(Items.LADDER, 16)));
                offers.add(offer(shard, 10, stack(Items.IRON_PICKAXE, 1)));
                offers.add(offer(Items.ECHO_SHARD, 1, shard, 8, stack(Items.IRON_CHESTPLATE, 1)));
                offers.add(offer(shard, 2, stack(Items.LANTERN, 2)));
            }
            case SESK -> {
                offers.add(offer(shard, 3, stack(Items.MUSHROOM_STEW, 2)));
                offers.add(offer(Items.BONE, 5, stack(Items.COOKED_MUTTON, 3)));
                offers.add(offer(Items.ECHO_SHARD, 2, stack(Items.GOLDEN_APPLE, 1)));
            }
            case MAUVE -> {
                offers.add(offer(shard, 2, stack(Items.GLOW_BERRIES, 6)));
                offers.add(offer(Items.BONE, 3, stack(AbysseBlocks.ETERNAL_FLOWER.get(), 1)));
                offers.add(offer(shard, 1, stack(Items.BONE_MEAL, 8)));
            }
            case TILDE -> {
                offers.add(offer(Items.STRING, 2, stack(shard, 1)));
                offers.add(offer(Items.CANDLE, 1, stack(Items.GLOW_INK_SAC, 1)));
            }
            case BRANN -> {
                offers.add(offer(shard, 12, Items.ECHO_SHARD, 2, stack(AbysseItems.CURSE_WARDING_BOX.get(), 1)));
                offers.add(offer(shard, 4, stack(Items.CANDLE, 2)));
            }
            case QUILLO -> {
                offers.add(offer(shard, 4, stack(Items.NOTE_BLOCK, 1)));
                offers.add(offer(Items.ECHO_SHARD, 2, stack(Items.JUKEBOX, 1)));
            }
            case NUSA -> {
                offers.add(offer(shard, 2, stack(Items.STRING, 4)));
                offers.add(offer(shard, 8, PotionContents.createItemStack(Items.POTION, Potions.HEALING)));
                offers.add(offer(Items.ECHO_SHARD, 1, PotionContents.createItemStack(Items.POTION, Potions.REGENERATION)));
            }
            case FERROW -> {
                // The gatekeeper sells nothing.
            }
        }
        return offers;
    }
}
