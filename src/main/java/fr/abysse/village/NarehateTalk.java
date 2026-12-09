package fr.abysse.village;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * Talking with the dwellers. A right-click greets the player and offers clickable choices (barter,
 * chat, errand) in the chat; each choice runs {@code /narehate <dweller> <choice>}, which anyone
 * may use but only next to that dweller.
 */
public final class NarehateTalk {
    /** Lines of small talk per dweller. */
    private static final int CHAT_LINES = 3;
    /** How close the player must stand to answer. */
    private static final double REACH = 6.0;

    private NarehateTalk() {
    }

    /** A line said by a dweller, as shown in the chat. */
    static MutableComponent says(NarehateDweller dweller, Component line) {
        return Component.translatable("abysse.narehate.says", dweller.getDisplayName().copy().withStyle(ChatFormatting.LIGHT_PURPLE),
                line.copy().withStyle(ChatFormatting.WHITE));
    }

    /** A clickable choice of the dialogue. */
    static Component option(NarehateDweller dweller, String choice) {
        return ComponentUtils.wrapInSquareBrackets(Component.translatable("abysse.narehate.option." + choice))
                .withStyle(style -> style.withColor(ChatFormatting.GREEN)
                        .withClickEvent(new ClickEvent.RunCommand("/narehate " + dweller.getId() + " " + choice))
                        .withHoverEvent(new HoverEvent.ShowText(Component.translatable("abysse.narehate.option." + choice + ".hint"))));
    }

    /** Right-click on a dweller. */
    static void greet(ServerPlayer player, NarehateDweller dweller) {
        if (dweller.sleeping()) {
            player.sendOverlayMessage(Component.translatable("abysse.narehate.asleep", dweller.getDisplayName()));
            return;
        }
        String id = dweller.role().id();
        dweller.gesture();
        if (NarehateLaw.outcast(player)) {
            player.sendSystemMessage(says(dweller, Component.translatable("abysse.narehate.refuse." + dweller.getRandom().nextInt(3))));
            return;
        }
        player.sendSystemMessage(says(dweller, Component.translatable("abysse.narehate." + id + ".greet")));
        MutableComponent options = Component.literal("  ");
        if (!dweller.getOffers().isEmpty()) {
            options.append(option(dweller, "trade")).append(" ");
        }
        options.append(option(dweller, "chat"));
        if (NarehateQuests.of(dweller.role()) != null) {
            options.append(" ").append(option(dweller, "quest"));
        }
        player.sendSystemMessage(options);
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var dweller = Commands.argument("dweller", IntegerArgumentType.integer(0));
        for (String choice : new String[] {"trade", "chat", "quest", "accept", "give"}) {
            dweller.then(Commands.literal(choice).executes(context -> answer(context, choice)));
        }
        dispatcher.register(Commands.literal("narehate").requires(Commands.hasPermission(Commands.LEVEL_ALL)).then(dweller));
    }

    private static int answer(CommandContext<CommandSourceStack> context, String choice) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        Entity entity = player.level().getEntity(IntegerArgumentType.getInteger(context, "dweller"));
        if (!(entity instanceof NarehateDweller dweller) || !dweller.isAlive() || dweller.distanceTo(player) > REACH) {
            context.getSource().sendFailure(Component.translatable("abysse.narehate.too_far"));
            return 0;
        }
        if (dweller.sleeping()) {
            player.sendOverlayMessage(Component.translatable("abysse.narehate.asleep", dweller.getDisplayName()));
            return 0;
        }
        if (NarehateLaw.outcast(player)) {
            player.sendSystemMessage(says(dweller, Component.translatable("abysse.narehate.refuse." + dweller.getRandom().nextInt(3))));
            return 0;
        }
        dweller.getLookControl().setLookAt(player);
        NarehateQuests.Quest quest = NarehateQuests.of(dweller.role());
        switch (choice) {
            case "trade" -> {
                if (dweller.getTradingPlayer() != null && dweller.getTradingPlayer() != player) {
                    player.sendSystemMessage(says(dweller, Component.translatable("abysse.narehate.busy")));
                    return 0;
                }
                if (dweller.getOffers().isEmpty()) {
                    player.sendSystemMessage(says(dweller, Component.translatable("abysse.narehate.no_trade")));
                    return 0;
                }
                dweller.setTradingPlayer(player);
                dweller.gesture();
                dweller.openTradingScreen(player, dweller.getDisplayName(), 0);
            }
            case "chat" -> {
                dweller.gesture();
                String line = "abysse.narehate." + dweller.role().id() + ".chat." + dweller.getRandom().nextInt(CHAT_LINES);
                player.sendSystemMessage(says(dweller, Component.translatable(line)));
            }
            case "quest", "accept", "give" -> {
                if (quest == null) {
                    player.sendSystemMessage(says(dweller, Component.translatable("abysse.narehate.no_quest")));
                    return 0;
                }
                dweller.gesture();
                switch (choice) {
                    case "accept" -> NarehateQuests.accept(player, dweller, quest);
                    case "give" -> NarehateQuests.give(player, dweller, quest);
                    default -> NarehateQuests.talk(player, dweller, quest);
                }
            }
            default -> {
                return 0;
            }
        }
        return 1;
    }
}
