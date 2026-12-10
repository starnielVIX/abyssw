package fr.abysse.town;

import fr.abysse.block.AbysseBlocks;
import fr.abysse.gear.RelicGrade;
import fr.abysse.guild.Guild;
import fr.abysse.guild.WhistleRank;
import fr.abysse.item.AbysseItems;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * The errands of Orth: each citizen who has one asks for it once, and only of a diver whose whistle
 * lets them go where the thing is found. State per player in {@link OrthStanding}.
 */
final class OrthQuests {
    static final int ACCEPTED = 1;
    static final int DONE = 2;

    /** An errand: what is wanted (and how it is named), how many, the whistle it needs, the reward. */
    record Quest(String id, OrthRole role, Predicate<ItemStack> wanted, Component wantedName, int count, WhistleRank rank,
                 List<ItemStack> reward) {
    }

    private static List<Quest> quests() {
        return List.of(
                new Quest("iron", OrthRole.SMITH, stack -> stack.is(Items.IRON_INGOT), Items.IRON_INGOT.getDefaultInstance().getHoverName(), 6, WhistleRank.RED,
                        List.of(new ItemStack(AbysseItems.ICE_PICK.get()))),
                new Quest("cod", OrthRole.HARBOUR_MASTER, stack -> stack.is(Items.COD), Items.COD.getDefaultInstance().getHoverName(), 8, WhistleRank.NONE,
                        List.of(new ItemStack(Items.EMERALD, 6), new ItemStack(Items.FISHING_ROD))),
                new Quest("lesson", OrthRole.MATRON, stack -> RelicGrade.gradeOf(stack.getItem()) == RelicGrade.FOURTH,
                        Component.translatable("abysse.orth.quest.lesson.wanted"), 1, WhistleRank.RED,
                        List.of(new ItemStack(AbysseItems.EXPLORER_NOTEBOOK.get()), new ItemStack(Items.EMERALD, 8))),
                new Quest("flower", OrthRole.CURATOR, stack -> stack.is(AbysseBlocks.ETERNAL_FLOWER_ITEM.get()),
                        AbysseBlocks.ETERNAL_FLOWER_ITEM.get().getDefaultInstance().getHoverName(), 1, WhistleRank.MOON,
                        List.of(new ItemStack(Items.EMERALD, 30), new ItemStack(AbysseItems.CURSE_WARDING_BOX.get()))));
    }

    private OrthQuests() {
    }

    static @Nullable Quest of(OrthRole role) {
        for (Quest quest : quests()) {
            if (quest.role() == role) {
                return quest;
            }
        }
        return null;
    }

    private static Component wanted(Quest quest) {
        return Component.translatable("abysse.quest.wanted", quest.count(), quest.wantedName());
    }

    /** The citizen speaks of its errand, according to where the player stands in it. */
    static void talk(ServerPlayer player, OrthCitizen citizen, Quest quest) {
        String key = "abysse.orth.quest." + quest.id();
        if (!Guild.rank(player).atLeast(quest.rank())) {
            player.sendSystemMessage(OrthTalk.says(citizen, Component.translatable("abysse.orth.quest.rank",
                    Component.translatable("abysse.guild.rank." + quest.rank().id()))));
            return;
        }
        switch (Orth.standing(player).quest(quest.id())) {
            case 0 -> {
                player.sendSystemMessage(OrthTalk.says(citizen, Component.translatable(key + ".offer")));
                player.sendSystemMessage(Component.literal("  ").append(wanted(quest)).withStyle(ChatFormatting.GRAY)
                        .append(" ").append(OrthTalk.option(citizen, "accept")));
            }
            case ACCEPTED -> {
                player.sendSystemMessage(OrthTalk.says(citizen, Component.translatable(key + ".remind")));
                player.sendSystemMessage(Component.literal("  ").append(wanted(quest)).withStyle(ChatFormatting.GRAY)
                        .append(" ").append(OrthTalk.option(citizen, "give")));
            }
            default -> player.sendSystemMessage(OrthTalk.says(citizen, Component.translatable(key + ".done")));
        }
    }

    static void accept(ServerPlayer player, OrthCitizen citizen, Quest quest) {
        OrthStanding standing = Orth.standing(player);
        if (standing.quest(quest.id()) != 0 || !Guild.rank(player).atLeast(quest.rank())) {
            talk(player, citizen, quest);
            return;
        }
        standing.setQuest(quest.id(), ACCEPTED);
        player.sendSystemMessage(Component.translatable("abysse.quest.accepted", Component.translatable("abysse.orth.quest." + quest.id() + ".title"))
                .withStyle(ChatFormatting.YELLOW));
        player.sendSystemMessage(Component.literal("  ").append(wanted(quest)).withStyle(ChatFormatting.GRAY));
    }

    static void give(ServerPlayer player, OrthCitizen citizen, Quest quest) {
        OrthStanding standing = Orth.standing(player);
        if (standing.quest(quest.id()) != ACCEPTED) {
            talk(player, citizen, quest);
            return;
        }
        var inventory = player.getInventory();
        var craft = player.inventoryMenu.getCraftSlots();
        int held = inventory.clearOrCountMatchingItems(quest.wanted(), true, quest.count(), craft);
        if (held < quest.count()) {
            player.sendSystemMessage(OrthTalk.says(citizen, Component.translatable("abysse.quest.missing", wanted(quest))));
            return;
        }
        inventory.clearOrCountMatchingItems(quest.wanted(), false, quest.count(), craft);
        for (ItemStack reward : quest.reward()) {
            inventory.placeItemBackInInventory(reward.copy(), Prediction.SERVER_ONLY);
        }
        player.containerMenu.broadcastChanges();
        standing.setQuest(quest.id(), DONE);
        citizen.gesture(player);
        player.sendSystemMessage(OrthTalk.says(citizen, Component.translatable("abysse.orth.quest." + quest.id() + ".thanks")));
        player.sendSystemMessage(Component.translatable("abysse.quest.completed", Component.translatable("abysse.orth.quest." + quest.id() + ".title"))
                .withStyle(ChatFormatting.GOLD));
        player.level().playSound(null, citizen.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.0F);
    }
}
