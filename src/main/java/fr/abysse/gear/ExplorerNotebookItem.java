package fr.abysse.gear;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.Level;

/**
 * The explorer's notebook: opens as a book written from the player's {@link Journal}, a first page
 * with the count, then one page per creature met and per relic found, in the order they were met.
 */
public class ExplorerNotebookItem extends Item {
    public ExplorerNotebookItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            ItemStack stack = player.getItemInHand(hand);
            stack.set(DataComponents.WRITTEN_BOOK_CONTENT, write(serverPlayer));
            serverPlayer.openItemGui(stack, hand);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 1.0F);
        }
        return InteractionResult.SUCCESS;
    }

    private static WrittenBookContent write(ServerPlayer player) {
        Journal journal = player.getData(ExplorerGear.JOURNAL);
        List<Filterable<Component>> pages = new ArrayList<>();
        pages.add(Filterable.passThrough(Component.translatable("abysse.journal.title").withStyle(ChatFormatting.BOLD)
                .append("\n\n")
                .append(Component.translatable("abysse.journal.count", journal.creatures().size(), ExplorerGear.creatureCount(),
                        journal.relics().size(), ExplorerGear.relicCount()).withStyle(ChatFormatting.RESET))
                .append(journal.creatures().isEmpty() && journal.relics().isEmpty()
                        ? Component.literal("\n\n").append(Component.translatable("abysse.journal.empty").withStyle(ChatFormatting.ITALIC))
                        : Component.empty())));
        for (String creature : journal.creatures()) {
            pages.add(Filterable.passThrough(entry(Component.translatable("entity.abysse." + creature),
                    Component.translatable("abysse.journal.kind.creature"), Component.translatable("abysse.journal.creature." + creature))));
        }
        for (String relic : journal.relics()) {
            Identifier id = Identifier.tryParse(relic);
            Item item = id == null ? null : BuiltInRegistries.ITEM.getValue(id);
            Component name = item == null ? Component.literal(relic) : item.getName(new ItemStack(item));
            String path = id == null ? relic : id.getPath();
            pages.add(Filterable.passThrough(entry(name, Component.translatable("abysse.journal.kind.relic." + RelicGrade.of(item).id()),
                    Component.translatable("abysse.journal.relic." + path))));
        }
        return new WrittenBookContent(Filterable.passThrough("journal"), player.getGameProfile().name(), 0, pages, true);
    }

    private static Component entry(Component name, Component kind, Component text) {
        MutableComponent page = Component.empty();
        page.append(name.copy().withStyle(ChatFormatting.BOLD));
        page.append("\n");
        page.append(kind.copy().withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        page.append("\n\n");
        page.append(text);
        return page;
    }
}
