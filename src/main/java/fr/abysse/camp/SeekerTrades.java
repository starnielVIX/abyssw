package fr.abysse.camp;

import fr.abysse.item.AbysseItems;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.ItemLike;

/**
 * What the Seekers sell and buy, in emeralds: supplies for the descent, dearer than in Orth (everything came down the
 * forest on someone's back). The offers never run out.
 */
final class SeekerTrades {
    private static final int USES = 999;

    private SeekerTrades() {
    }

    private static MerchantOffer sell(int emeralds, ItemLike item, int count) {
        return new MerchantOffer(new ItemCost(Items.EMERALD, emeralds), new ItemStack(item, count), USES, 0, 0.0F);
    }

    private static MerchantOffer buy(ItemLike item, int count, int emeralds) {
        return new MerchantOffer(new ItemCost(item, count), new ItemStack(Items.EMERALD, emeralds), USES, 0, 0.0F);
    }

    /** True when the role trades at all. */
    static boolean trades(SeekerRole role) {
        return !offers(role, null).isEmpty();
    }

    /** The offers of a role; {@code faultMap} (the cartographer's map of the fault) is left out when null. */
    static MerchantOffers offers(SeekerRole role, @org.jspecify.annotations.Nullable ItemStack faultMap) {
        MerchantOffers offers = new MerchantOffers();
        switch (role) {
            case DOCTOR -> {
                offers.add(sell(4, Items.GOLDEN_CARROT, 3));
                offers.add(sell(2, Items.HONEY_BOTTLE, 2));
                offers.add(sell(3, Items.MILK_BUCKET, 1));
                offers.add(buy(Items.GLOW_BERRIES, 12, 1));
            }
            case QUARTERMASTER -> {
                offers.add(sell(2, Items.TORCH, 16));
                offers.add(sell(3, Items.LANTERN, 2));
                offers.add(sell(2, Items.LADDER, 8));
                offers.add(sell(4, AbysseItems.RAPPEL_ROPE.get(), 1));
                offers.add(sell(2, Items.ARROW, 16));
                offers.add(buy(Items.LEATHER, 6, 1));
            }
            case ARTISAN -> {
                offers.add(sell(10, Items.IRON_PICKAXE, 1));
                offers.add(sell(4, Items.SHIELD, 1));
                offers.add(sell(3, Items.IRON_CHAIN, 4));
                offers.add(sell(8, AbysseItems.RELIC_PROBE.get(), 1));
                offers.add(buy(Items.COPPER_INGOT, 10, 1));
            }
            case CARTOGRAPHER -> {
                offers.add(sell(3, Items.MAP, 1));
                offers.add(sell(5, Items.COMPASS, 1));
                offers.add(sell(10, Items.SPYGLASS, 1));
                offers.add(sell(5, AbysseItems.DEPTH_METER.get(), 1));
                if (faultMap != null) {
                    offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, 12), faultMap, USES, 0, 0.0F));
                }
                offers.add(buy(Items.PAPER, 16, 1));
            }
            case COOK -> {
                offers.add(sell(1, Items.MUSHROOM_STEW, 2));
                offers.add(sell(2, Items.COOKED_MUTTON, 4));
                offers.add(sell(2, Items.BAKED_POTATO, 6));
                offers.add(buy(Items.BROWN_MUSHROOM, 12, 1));
            }
            default -> {
                // The chief, the lookouts, the ferryman and the apprentice do not trade.
            }
        }
        return offers;
    }
}
