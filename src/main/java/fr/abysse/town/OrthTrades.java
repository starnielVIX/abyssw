package fr.abysse.town;

import fr.abysse.gear.RelicGrade;
import fr.abysse.guild.Guild;
import fr.abysse.guild.WhistleRank;
import fr.abysse.item.AbysseItems;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.ItemLike;

/**
 * What the citizens of Orth sell and buy, in emeralds. The offers are drawn up for each player when
 * the trade opens, after the whistle they carry: the guild master equips divers for the layers their
 * rank allows, and the relic market sells relics only to blue whistles and above. The relic market
 * buys every relic at the price of its grade (in emerald blocks from 64 emeralds up).
 */
final class OrthTrades {
    /** Uses of an offer: the offers are drawn up again at each trade, so they never run out. */
    private static final int USES = 999;

    private OrthTrades() {
    }

    private static MerchantOffer sell(int emeralds, ItemStack result) {
        return new MerchantOffer(new ItemCost(Items.EMERALD, emeralds), result, USES, 0, 0.0F);
    }

    private static MerchantOffer sell(int emeralds, ItemLike item, int count) {
        return sell(emeralds, new ItemStack(item, count));
    }

    private static MerchantOffer buy(ItemLike item, int count, int emeralds) {
        return new MerchantOffer(new ItemCost(item, count), payment(emeralds), USES, 0, 0.0F);
    }

    /** A price in emeralds, paid in emerald blocks when it would not fit in one stack. */
    static ItemStack payment(int emeralds) {
        return emeralds < 64 ? new ItemStack(Items.EMERALD, emeralds) : new ItemStack(Items.EMERALD_BLOCK, Math.round(emeralds / 9.0F));
    }

    static MerchantOffers offers(OrthRole role, Player player) {
        WhistleRank rank = Guild.rank(player);
        MerchantOffers offers = new MerchantOffers();
        switch (role) {
            case GUILD_MASTER -> {
                if (rank.atLeast(WhistleRank.RED)) {
                    offers.add(sell(4, AbysseItems.EXPLORER_NOTEBOOK.get(), 1));
                    offers.add(sell(6, AbysseItems.DEPTH_METER.get(), 1));
                    offers.add(sell(1, Items.TORCH, 16));
                    offers.add(sell(3, AbysseItems.RAPPEL_ROPE.get(), 1));
                }
                if (rank.atLeast(WhistleRank.BLUE)) {
                    offers.add(sell(10, AbysseItems.HEADLAMP.get(), 1));
                    offers.add(sell(12, AbysseItems.ICE_PICK.get(), 1));
                }
                if (rank.atLeast(WhistleRank.MOON)) {
                    offers.add(sell(24, AbysseItems.GRAPPLING_HOOK.get(), 1));
                }
                if (rank.atLeast(WhistleRank.BLACK)) {
                    offers.add(sell(40, AbysseItems.CURSE_WARDING_BOX.get(), 1));
                }
            }
            case APPRAISER -> {
                for (Map.Entry<Supplier<? extends Item>, RelicGrade> relic : RelicGrade.all().entrySet()) {
                    offers.add(buy(relic.getKey().get(), 1, relic.getValue().price()));
                }
                if (rank.atLeast(WhistleRank.BLUE)) {
                    for (Map.Entry<Supplier<? extends Item>, RelicGrade> relic : RelicGrade.all().entrySet()) {
                        if (relic.getValue() == RelicGrade.FOURTH) {
                            offers.add(sell(3 * relic.getValue().price(), relic.getKey().get(), 1));
                        }
                    }
                }
            }
            case CURATOR -> {
                offers.add(sell(3, OrthTalk.guide()));
                offers.add(sell(2, Items.MAP, 1));
                offers.add(sell(4, Items.COMPASS, 1));
                offers.add(sell(8, Items.SPYGLASS, 1));
                offers.add(buy(Items.BONE, 10, 1));
            }
            case SMITH -> {
                offers.add(sell(1, Items.LADDER, 8));
                offers.add(sell(2, Items.LANTERN, 2));
                offers.add(sell(8, Items.IRON_PICKAXE, 1));
                offers.add(sell(8, Items.IRON_SWORD, 1));
                offers.add(sell(3, Items.SHIELD, 1));
                offers.add(sell(6, AbysseItems.RELIC_PROBE.get(), 1));
                offers.add(buy(Items.COAL, 15, 1));
            }
            case INNKEEPER -> {
                offers.add(sell(1, Items.COOKED_MUTTON, 4));
                offers.add(sell(1, Items.MUSHROOM_STEW, 2));
                offers.add(sell(2, Items.HONEY_BOTTLE, 2));
                offers.add(sell(1, Items.BAKED_POTATO, 6));
            }
            case MATRON -> {
                offers.add(sell(1, Items.COOKIE, 8));
                offers.add(sell(3, Items.CAKE, 1));
                offers.add(buy(Items.APPLE, 4, 1));
                offers.add(buy(Items.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE), 6, 1));
            }
            case MILLER -> {
                offers.add(sell(1, Items.BREAD, 6));
                offers.add(sell(2, Items.HAY_BLOCK, 1));
                offers.add(buy(Items.WHEAT, 20, 1));
            }
            case HARBOUR_MASTER -> {
                offers.add(sell(1, Items.COOKED_COD, 5));
                offers.add(sell(1, Items.COOKED_SALMON, 4));
                offers.add(sell(3, Items.FISHING_ROD, 1));
                offers.add(sell(2, Items.OAK_BOAT, 1));
                offers.add(buy(Items.COD, 12, 1));
            }
        }
        return offers;
    }
}
