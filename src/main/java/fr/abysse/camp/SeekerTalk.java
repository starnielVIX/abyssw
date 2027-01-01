package fr.abysse.camp;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.abysse.descent.AbyssZone;
import fr.abysse.worldgen.AbyssWorld;
import fr.abysse.worldgen.shape.AbyssRoutes;
import fr.abysse.worldgen.shape.SeekersCamp;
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
 * Talking with the Seekers. A right-click greets the player and offers clickable choices in the chat; each choice runs
 * {@code /seekers <seeker> <choice>}, which anyone may use but only next to that Seeker. Every Seeker chats (three lines
 * each); the lookouts tell what they saw from the observatory, the doctor tends wounds, the ferryman explains the lift;
 * six trade and seven have an errand.
 */
public final class SeekerTalk {
    private static final double REACH = 6.0;
    private static final int CHAT_LINES = 3;
    private static final String BOOK_TITLE = "Voies de la forêt";

    private SeekerTalk() {
    }

    static MutableComponent says(Seeker seeker, Component line) {
        return Component.translatable("abysse.orth.says", seeker.getDisplayName().copy().withStyle(ChatFormatting.DARK_GREEN),
                line.copy().withStyle(ChatFormatting.WHITE));
    }

    static Component option(Seeker seeker, String choice) {
        return ComponentUtils.wrapInSquareBrackets(Component.translatable("abysse.seekers.option." + choice))
                .withStyle(style -> style.withColor(ChatFormatting.GREEN)
                        .withClickEvent(new ClickEvent.RunCommand("/seekers " + seeker.getId() + " " + choice))
                        .withHoverEvent(new HoverEvent.ShowText(Component.translatable("abysse.seekers.option." + choice + ".hint"))));
    }

    private static List<String> choices(Seeker seeker) {
        List<String> choices = new ArrayList<>();
        if (SeekerTrades.trades(seeker.role())) {
            choices.add("trade");
        }
        if (seeker.role() == SeekerRole.DOCTOR) {
            choices.add("heal");
        }
        choices.add("chat");
        if (SeekerQuests.of(seeker.role()) != null) {
            choices.add("quest");
        }
        return choices;
    }

    /** Right-click on a Seeker. */
    static void greet(ServerPlayer player, Seeker seeker) {
        seeker.gesture(player);
        player.sendSystemMessage(says(seeker, Component.translatable("abysse.seekers." + seeker.role().id() + ".greet")));
        MutableComponent options = Component.literal("  ");
        for (String choice : choices(seeker)) {
            options.append(option(seeker, choice)).append(" ");
        }
        player.sendSystemMessage(options);
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var seeker = Commands.argument("seeker", IntegerArgumentType.integer(0));
        for (String choice : new String[] {"trade", "chat", "heal", "quest", "accept", "give"}) {
            seeker.then(Commands.literal(choice).executes(context -> answer(context, choice)));
        }
        dispatcher.register(Commands.literal("seekers").requires(Commands.hasPermission(Commands.LEVEL_ALL)).then(seeker));
    }

    private static int answer(CommandContext<CommandSourceStack> context, String choice) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        Entity entity = player.level().getEntity(IntegerArgumentType.getInteger(context, "seeker"));
        if (!(entity instanceof Seeker seeker) || !seeker.isAlive() || seeker.distanceTo(player) > REACH) {
            context.getSource().sendFailure(Component.translatable("abysse.orth.too_far"));
            return 0;
        }
        if (!choices(seeker).contains(choice) && !choice.equals("accept") && !choice.equals("give")) {
            return 0;
        }
        seeker.gesture(player);
        switch (choice) {
            case "trade" -> {
                if (seeker.getTradingPlayer() != null && seeker.getTradingPlayer() != player) {
                    player.sendSystemMessage(says(seeker, Component.translatable("abysse.orth.busy")));
                    return 0;
                }
                seeker.trade(player);
            }
            case "chat" -> player.sendSystemMessage(says(seeker,
                    Component.translatable("abysse.seekers." + seeker.role().id() + ".chat." + seeker.getRandom().nextInt(CHAT_LINES))));
            case "heal" -> {
                // The doctor dresses wounds: health back to full once a player is out of a fight (no hearts of the curse).
                if (player.getHealth() >= player.getMaxHealth()) {
                    player.sendSystemMessage(says(seeker, Component.translatable("abysse.seekers.doctor.healthy")));
                } else {
                    player.setHealth(player.getMaxHealth());
                    player.sendSystemMessage(says(seeker, Component.translatable("abysse.seekers.doctor.healed")));
                }
            }
            case "quest", "accept", "give" -> {
                SeekerQuests.Quest quest = SeekerQuests.of(seeker.role());
                if (quest == null) {
                    return 0;
                }
                switch (choice) {
                    case "accept" -> SeekerQuests.accept(player, seeker, quest);
                    case "give" -> SeekerQuests.give(player, seeker, quest);
                    default -> SeekerQuests.talk(player, seeker, quest);
                }
            }
            default -> {
                return 0;
            }
        }
        return 1;
    }

    /**
     * The cartographer's book: the camp and its four doors, then each way of the forest from the top of layer 2 down to
     * layer 3, one point about every 150 m of descent, with coordinates.
     */
    static ItemStack routeBook(ServerPlayer player) {
        List<Filterable<Component>> pages = new ArrayList<>();
        AbyssWorld world = AbyssZone.world(player.level().getServer());
        pages.add(Filterable.passThrough(Component.translatable("abysse.seekers.book.intro")));
        if (world != null) {
            AbyssRoutes routes = world.shape().routes();
            SeekersCamp camp = routes.funnelDecor().camp();
            MutableComponent doors = Component.translatable("abysse.seekers.book.camp", camp.centreX(), SeekersCamp.CENTRE, camp.centreZ());
            for (int[] landing : camp.landings()) {
                doors.append("\n").append(Component.translatable("abysse.seekers.book.point", landing[1], landing[0], landing[2]));
            }
            pages.add(Filterable.passThrough(doors));
            List<int[]> heads = new ArrayList<>();
            for (int route = 0; route < 8; route++) {
                MutableComponent page = null;
                int next = 1350;
                int lines = 0;
                for (int[] p : routes.points(route)) {
                    if (p[1] < next || p[1] > 2600) {
                        continue;
                    }
                    if (page == null) {
                        boolean seen = false;
                        for (int[] head : heads) {
                            seen |= Math.abs(head[0] - p[0]) < 8 && Math.abs(head[2] - p[2]) < 8 && Math.abs(head[1] - p[1]) < 8;
                        }
                        if (seen) {
                            break;
                        }
                        heads.add(p);
                        page = Component.translatable("abysse.seekers.book.way", heads.size());
                    }
                    page.append("\n").append(Component.translatable("abysse.seekers.book.point", p[1], p[0], p[2]));
                    next = p[1] + 150;
                    if (++lines == 9) {
                        break;
                    }
                }
                if (page != null) {
                    pages.add(Filterable.passThrough(page));
                }
            }
        }
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(BOOK_TITLE), "Camp des Chercheurs", 0, pages, true));
        book.set(DataComponents.CUSTOM_NAME, Component.translatable("abysse.seekers.book.title"));
        return book;
    }

    /**
     * The cartographer's map of the Great Fault, sold for 12 emeralds: the first 800 m of layer 3 (d 2,600–3,400) along
     * the four itineraries of the cave network, one junction about every 60 m with coordinates. It is incomplete, as
     * Ilvane warns: about one line in four was never surveyed, and each way stops at the last point she reached.
     */
    static ItemStack faultMap(ServerPlayer player) {
        List<Filterable<Component>> pages = new ArrayList<>();
        pages.add(Filterable.passThrough(Component.translatable("abysse.seekers.faultmap.intro")));
        AbyssWorld world = AbyssZone.world(player.level().getServer());
        if (world != null) {
            fr.abysse.worldgen.shape.FaultNetwork fault = world.shape().routes().fault();
            for (int k = 0; k < fault.itineraryCount(); k++) {
                MutableComponent page = Component.translatable("abysse.seekers.faultmap.way", k + 1);
                int next = Integer.MIN_VALUE;
                int lines = 0;
                // The last depth she reached on this way, between 3,100 and 3,400.
                long salt = fr.abysse.worldgen.shape.AbyssNoise.mix(world.shape().location().centerX() * 31L + k);
                int reach = 3100 + (int) Math.floorMod(salt, 301L);
                for (int[] p : fault.itineraryPoints(k)) {
                    if (p[1] > reach) {
                        break;
                    }
                    if (p[1] < next) {
                        continue;
                    }
                    next = p[1] + 60;
                    long h = fr.abysse.worldgen.shape.AbyssNoise.mix(salt + p[0] * 73L + p[1] * 19L + p[2]);
                    if (lines > 0 && Math.floorMod(h, 4L) == 0) {
                        page.append("\n").append(Component.translatable("abysse.seekers.faultmap.blank", p[1]));
                    } else {
                        page.append("\n").append(Component.translatable("abysse.seekers.book.point", p[1], p[0], p[2]));
                    }
                    if (++lines == 11) {
                        pages.add(Filterable.passThrough(page));
                        page = Component.translatable("abysse.seekers.faultmap.more", k + 1);
                        lines = 1;
                    }
                }
                page.append("\n").append(Component.translatable("abysse.seekers.faultmap.end"));
                pages.add(Filterable.passThrough(page));
            }
        }
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough("Carte de la Faille"), "Ilvane", 0, pages, true));
        book.set(DataComponents.CUSTOM_NAME, Component.translatable("abysse.seekers.faultmap.title"));
        return book;
    }
}
