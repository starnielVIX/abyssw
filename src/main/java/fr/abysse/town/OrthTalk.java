package fr.abysse.town;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.abysse.descent.AbyssZone;
import fr.abysse.guild.Guild;
import fr.abysse.guild.WhistleRank;
import fr.abysse.worldgen.AbyssWorld;
import fr.abysse.worldgen.shape.AbyssRoutes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;

/**
 * Talking with the citizens of Orth. A right-click greets the player and offers clickable choices in
 * the chat; each choice runs {@code /orth <citizen> <choice>}, which anyone may use but only next to
 * that citizen. The guild master registers and promotes divers, gives back a lost whistle and shows
 * the way to the nearest trailhead; the innkeeper knows the rumours of the layers a diver's whistle
 * allows; four citizens have an errand.
 */
public final class OrthTalk {
    private static final double REACH = 6.0;
    private static final int CHAT_LINES = 3;
    private static final int RUMOURS_PER_LAYER = 2;
    /** Pages of the curator's guide: a foreword and one page per layer. */
    private static final int GUIDE_PAGES = 8;
    private static final String GUIDE_TITLE = "Guide des couches";

    private OrthTalk() {
    }

    static MutableComponent says(OrthCitizen citizen, Component line) {
        return Component.translatable("abysse.orth.says", citizen.getDisplayName().copy().withStyle(ChatFormatting.AQUA),
                line.copy().withStyle(ChatFormatting.WHITE));
    }

    static Component option(OrthCitizen citizen, String choice) {
        return ComponentUtils.wrapInSquareBrackets(Component.translatable("abysse.orth.option." + choice))
                .withStyle(style -> style.withColor(ChatFormatting.GREEN)
                        .withClickEvent(new ClickEvent.RunCommand("/orth " + citizen.getId() + " " + choice))
                        .withHoverEvent(new HoverEvent.ShowText(Component.translatable("abysse.orth.option." + choice + ".hint"))));
    }

    /** The choices a player has with a citizen. */
    private static List<String> choices(ServerPlayer player, OrthCitizen citizen) {
        List<String> choices = new ArrayList<>();
        WhistleRank rank = Guild.rank(player);
        if (citizen.role() == OrthRole.GUILD_MASTER) {
            if (rank == WhistleRank.NONE) {
                choices.add("register");
                choices.add("chat");
                return choices;
            }
            if (rank != WhistleRank.WHITE) {
                choices.add("promote");
            }
            choices.add("whistle");
            choices.add("way");
        }
        choices.add("trade");
        if (citizen.role() == OrthRole.INNKEEPER) {
            choices.add("rumour");
        }
        choices.add("chat");
        if (OrthQuests.of(citizen.role()) != null) {
            choices.add("quest");
        }
        return choices;
    }

    /** Right-click on a citizen. */
    static void greet(ServerPlayer player, OrthCitizen citizen) {
        citizen.gesture(player);
        player.sendSystemMessage(says(citizen, Component.translatable("abysse.orth." + citizen.role().id() + ".greet")));
        MutableComponent options = Component.literal("  ");
        for (String choice : choices(player, citizen)) {
            options.append(option(citizen, choice)).append(" ");
        }
        player.sendSystemMessage(options);
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var citizen = Commands.argument("citizen", IntegerArgumentType.integer(0));
        for (String choice : new String[] {"trade", "chat", "register", "promote", "whistle", "way", "rumour", "quest", "accept", "give"}) {
            citizen.then(Commands.literal(choice).executes(context -> answer(context, choice)));
        }
        dispatcher.register(Commands.literal("orth").requires(Commands.hasPermission(Commands.LEVEL_ALL)).then(citizen));
    }

    private static int answer(CommandContext<CommandSourceStack> context, String choice) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        Entity entity = player.level().getEntity(IntegerArgumentType.getInteger(context, "citizen"));
        if (!(entity instanceof OrthCitizen citizen) || !citizen.isAlive() || citizen.distanceTo(player) > REACH) {
            context.getSource().sendFailure(Component.translatable("abysse.orth.too_far"));
            return 0;
        }
        if (!choices(player, citizen).contains(choice) && !choice.equals("accept") && !choice.equals("give")) {
            return 0;
        }
        citizen.gesture(player);
        switch (choice) {
            case "trade" -> {
                if (citizen.getTradingPlayer() != null && citizen.getTradingPlayer() != player) {
                    player.sendSystemMessage(says(citizen, Component.translatable("abysse.orth.busy")));
                    return 0;
                }
                if (OrthTrades.offers(citizen.role(), player).isEmpty()) {
                    player.sendSystemMessage(says(citizen, Component.translatable("abysse.orth.no_trade")));
                    return 0;
                }
                citizen.trade(player);
            }
            case "chat" -> player.sendSystemMessage(says(citizen,
                    Component.translatable("abysse.orth." + citizen.role().id() + ".chat." + citizen.getRandom().nextInt(CHAT_LINES))));
            case "register", "promote" -> {
                Guild.Outcome outcome = Guild.promote(player);
                player.sendSystemMessage(says(citizen, outcome.answer()));
            }
            case "whistle" -> player.sendSystemMessage(says(citizen, Component.translatable(
                    Guild.reissue(player) ? "abysse.orth.whistle.given" : "abysse.orth.whistle.carried")));
            case "way" -> player.sendSystemMessage(says(citizen, way(player)));
            case "rumour" -> player.sendSystemMessage(says(citizen, rumour(player, citizen)));
            case "quest", "accept", "give" -> {
                OrthQuests.Quest quest = OrthQuests.of(citizen.role());
                if (quest == null) {
                    return 0;
                }
                switch (choice) {
                    case "accept" -> OrthQuests.accept(player, citizen, quest);
                    case "give" -> OrthQuests.give(player, citizen, quest);
                    default -> OrthQuests.talk(player, citizen, quest);
                }
            }
            default -> {
                return 0;
            }
        }
        return 1;
    }

    /** Deepest layer a whistle hears the rumours of. */
    static int rumourLayers(WhistleRank rank) {
        return switch (rank) {
            case NONE, RED -> 2;
            case BLUE -> 3;
            case MOON -> 5;
            case BLACK -> 6;
            case WHITE -> 7;
        };
    }

    private static Component rumour(ServerPlayer player, OrthCitizen citizen) {
        int layers = rumourLayers(Guild.rank(player));
        int layer = 1 + citizen.getRandom().nextInt(layers);
        return Component.translatable("abysse.orth.rumour." + layer + "." + citizen.getRandom().nextInt(RUMOURS_PER_LAYER));
    }

    /** The nearest trailhead of the Abyss, its coordinates and its direction from the player. */
    private static Component way(ServerPlayer player) {
        AbyssWorld world = AbyssZone.world(player.level().getServer());
        if (world == null) {
            return Component.translatable("abysse.orth.way.none");
        }
        AbyssRoutes routes = world.shape().routes();
        int[] best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int route = 0; route < 8; route++) {
            List<int[]> points = routes.points(route);
            if (points.isEmpty()) {
                continue;
            }
            int[] head = points.get(0);
            double distance = Math.hypot(head[0] - player.getX(), head[2] - player.getZ());
            if (distance < bestDistance) {
                bestDistance = distance;
                best = head;
            }
        }
        if (best == null) {
            return Component.translatable("abysse.orth.way.none");
        }
        double angle = Math.toDegrees(Math.atan2(best[0] - player.getX(), -(best[2] - player.getZ())));
        int sector = (int) Math.floorMod(Math.round(angle / 45.0), 8);
        String[] names = {"n", "ne", "e", "se", "s", "sw", "w", "nw"};
        return Component.translatable("abysse.orth.way.to", (int) Math.round(bestDistance),
                Component.translatable("abysse.orth.dir." + names[sector]), best[0], 64 - best[1], best[2]);
    }

    /** The curator's guide to the layers: a written book. */
    static ItemStack guide() {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        List<Filterable<Component>> pages = new ArrayList<>();
        for (int page = 0; page < GUIDE_PAGES; page++) {
            pages.add(Filterable.passThrough(Component.translatable("abysse.orth.guide.page." + page)));
        }
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(GUIDE_TITLE), "Orth", 0, pages, true));
        book.set(DataComponents.CUSTOM_NAME, Component.translatable("abysse.orth.guide.title"));
        return book;
    }
}
