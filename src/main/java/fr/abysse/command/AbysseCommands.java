package fr.abysse.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.context.CommandContext;
import fr.abysse.Abysse;
import fr.abysse.depth.AbyssDepth;
import fr.abysse.depth.AbyssDimensions;
import fr.abysse.depth.AbyssLayer;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.transition.AbyssForceField;
import fr.abysse.worldgen.AbyssChunkGenerator;
import fr.abysse.worldgen.AbyssGenStats;
import fr.abysse.worldgen.AbyssWorld;
import fr.abysse.descent.AbyssZone;
import fr.abysse.guild.Guild;
import fr.abysse.town.Orth;
import fr.abysse.worldgen.shape.RingCity;
import fr.abysse.worldgen.shape.RingTerrain;
import fr.abysse.guild.WhistleRank;
import fr.abysse.worldgen.shape.AbyssCity;
import fr.abysse.worldgen.shape.CityVillage;
import fr.abysse.worldgen.shape.AbyssRoutes;
import fr.abysse.worldgen.shape.EdgeDecor;
import fr.abysse.worldgen.shape.FunnelDecor;
import fr.abysse.worldgen.shape.FunnelTerrain;
import fr.abysse.worldgen.shape.InvertedForest;
import fr.abysse.worldgen.shape.SeekersCamp;
import fr.abysse.config.AbysseConfig;
import fr.abysse.creature.BossEncounters;
import fr.abysse.curse.AbyssCurse;
import fr.abysse.curse.CurseState;
import fr.abysse.curse.CurseView;
import fr.abysse.elevator.AbyssElevator;
import fr.abysse.item.AbysseItems;
import fr.abysse.village.NarehateCity;
import fr.abysse.worldgen.shape.IdoFront;
import net.minecraft.world.item.ItemStack;
import net.minecraft.util.Prediction;
import java.util.Collection;
import java.util.Comparator;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.level.ServerPlayer;
import fr.abysse.worldgen.shape.AbyssLocation;
import fr.abysse.worldgen.shape.AbyssShape;
import fr.abysse.worldgen.shape.RingTerrain;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

/** {@code /abysse}: operator commands to find and inspect the Abyss. */
public final class AbysseCommands {
    private AbysseCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(Abysse.MOD_ID)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("locate").executes(AbysseCommands::locate))
                .then(Commands.literal("survey").executes(AbysseCommands::survey))
                .then(Commands.literal("tp")
                        .then(Commands.argument("depth", DoubleArgumentType.doubleArg(-200, AbyssDepth.MAX_DEPTH))
                                .executes(c -> teleportToDepth(c, DoubleArgumentType.getDouble(c, "depth")))))
                .then(Commands.literal("info").executes(AbysseCommands::info))
                .then(Commands.literal("trail")
                        .then(Commands.argument("route", IntegerArgumentType.integer(1, AbyssRoutes.COUNT))
                                .executes(c -> trail(c, IntegerArgumentType.getInteger(c, "route") - 1, AbyssRoutes.START_DEPTH))
                                .then(Commands.argument("depth", IntegerArgumentType.integer(AbyssRoutes.START_DEPTH, AbyssRoutes.END_DEPTH))
                                        .executes(c -> trail(c, IntegerArgumentType.getInteger(c, "route") - 1,
                                                IntegerArgumentType.getInteger(c, "depth"))))))
                .then(Commands.literal("seams")
                        .executes(c -> seams(c, 2))
                        .then(Commands.argument("step", IntegerArgumentType.integer(1, 8))
                                .executes(c -> seams(c, IntegerArgumentType.getInteger(c, "step")))))
                .then(Commands.literal("curse")
                        .then(Commands.literal("on").executes(c -> curse(c, true)))
                        .then(Commands.literal("off").executes(c -> curse(c, false))))
                .then(Commands.literal("cure")
                        .executes(c -> cure(c, List.of(c.getSource().getPlayerOrException())))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(c -> cure(c, EntityArgument.getPlayers(c, "targets")))))
                .then(Commands.literal("whistle")
                        .executes(c -> whistle(c, List.of(c.getSource().getPlayerOrException())))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(c -> whistle(c, EntityArgument.getPlayers(c, "targets")))))
                .then(Commands.literal("front").executes(AbysseCommands::front))
                .then(Commands.literal("city")
                        .executes(AbysseCommands::cityInfo)
                        .then(Commands.argument("turn", IntegerArgumentType.integer(0))
                                .executes(c -> city(c, IntegerArgumentType.getInteger(c, "turn")))))
                .then(Commands.literal("village").executes(AbysseCommands::village))
                .then(Commands.literal("cache").executes(AbysseCommands::cache))
                .then(Commands.literal("see")
                        .then(Commands.argument("sight", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(SIGHTS, b))
                                .executes(c -> see(c, StringArgumentType.getString(c, "sight")))))
                .then(Commands.literal("orth").executes(c -> orth(c, "square"))
                        .then(Commands.argument("place", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(orthPlaces(c.getSource()), b))
                                .executes(c -> orth(c, StringArgumentType.getString(c, "place")))))
                .then(Commands.literal("ring").executes(AbysseCommands::ringInfo)
                        .then(Commands.argument("district", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        java.util.Arrays.stream(RingTerrain.District.values()).map(d -> d.id), b))
                                .executes(c -> ring(c, StringArgumentType.getString(c, "district")))))
                .then(Commands.literal("rank")
                        .executes(c -> rankInfo(c, List.of(c.getSource().getPlayerOrException())))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(c -> rankInfo(c, EntityArgument.getPlayers(c, "targets")))
                                .then(Commands.argument("rank", StringArgumentType.word())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                                java.util.Arrays.stream(WhistleRank.values()).map(WhistleRank::id), b))
                                        .executes(c -> setRank(c, EntityArgument.getPlayers(c, "targets"), StringArgumentType.getString(c, "rank"))))))
                .then(Commands.literal("boss")
                        .then(Commands.literal("reset").executes(c -> {
                            ServerPlayer player = c.getSource().getPlayerOrException();
                            BossEncounters.reset(player);
                            c.getSource().sendSuccess(() -> Component.translatable("commands.abysse.boss.reset", player.getDisplayName()), true);
                            return 1;
                        }))
                        .then(Commands.argument("layer", IntegerArgumentType.integer(1, 7)).executes(c -> {
                            int layer = IntegerArgumentType.getInteger(c, "layer");
                            if (!BossEncounters.summon(c.getSource().getPlayerOrException(), layer)) {
                                c.getSource().sendFailure(Component.translatable("commands.abysse.boss.failed", layer));
                                return 0;
                            }
                            return 1;
                        })))
                .then(Commands.literal("map").executes(AbysseCommands::map))
                .then(Commands.literal("bench").executes(AbysseCommands::bench))
                .then(Commands.literal("genstats")
                        .executes(AbysseCommands::genstats)
                        .then(Commands.literal("reset").executes(c -> {
                            AbyssGenStats.reset();
                            c.getSource().sendSuccess(() -> Component.translatable("commands.abysse.genstats.reset"), true);
                            return 1;
                        }))));
    }

    /** The Abyss of the overworld, or {@code null} (with an error message) if it has none. */
    private static AbyssWorld abyss(CommandSourceStack source) {
        ServerLevel overworld = source.getServer().overworld();
        ChunkGenerator generator = overworld.getChunkSource().getGenerator();
        if (generator instanceof AbyssChunkGenerator abyssGenerator) {
            return abyssGenerator.abyss(overworld.getChunkSource().randomState());
        }
        source.sendFailure(Component.translatable("commands.abysse.no_abyss"));
        return null;
    }

    private static Component teleportLink(int x, int y, int z) {
        return ComponentUtils.wrapInSquareBrackets(Component.translatable("chat.coordinates", x, y, z))
                .withStyle(s -> s.withColor(ChatFormatting.GREEN)
                        .withClickEvent(new ClickEvent.SuggestCommand("/execute in minecraft:overworld run tp @s " + x + " " + y + " " + z))
                        .withHoverEvent(new HoverEvent.ShowText(Component.translatable("chat.coordinates.tooltip"))));
    }

    private static int locate(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        AbyssWorld world = abyss(source);
        if (world == null) {
            return 0;
        }
        AbyssLocation location = world.location();
        ServerLevel overworld = source.getServer().overworld();
        // A standing spot on the plateau, on the side facing the world origin.
        double toOrigin = Math.atan2(-location.centerZ(), -location.centerX());
        double rimRadius = world.shape().voidRadius(0) + 120 * world.shape().scale();
        int rimX = (int) Math.floor(location.centerX() + Math.cos(toOrigin) * rimRadius);
        int rimZ = (int) Math.floor(location.centerZ() + Math.sin(toOrigin) * rimRadius);
        // getHeight reads loaded chunks only: generate the chunk first.
        int rimY = overworld.getChunk(rimX >> 4, rimZ >> 4).getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, rimX & 15, rimZ & 15) + 2;
        int distance = (int) Math.round(Math.hypot(source.getPosition().x - location.centerX(), source.getPosition().z - location.centerZ()));
        source.sendSuccess(() -> Component.translatable(
                "commands.abysse.locate.success",
                teleportLink(location.centerX(), 200, location.centerZ()),
                distance,
                teleportLink(rimX, rimY, rimZ)), false);
        return distance;
    }

    private static int genstats(CommandContext<CommandSourceStack> context) {
        long chunks = AbyssGenStats.chunks();
        String average = String.format(Locale.ROOT, "%.1f", AbyssGenStats.averageMillis());
        String max = String.format(Locale.ROOT, "%.1f", AbyssGenStats.maxMillis());
        context.getSource().sendSuccess(() -> Component.translatable("commands.abysse.genstats", chunks, average, max), false);
        long cityChunks = AbyssGenStats.cityChunks();
        if (cityChunks > 0) {
            String cityAverage = String.format(Locale.ROOT, "%.2f", AbyssGenStats.cityAverageMillis());
            String cityMax = String.format(Locale.ROOT, "%.1f", AbyssGenStats.cityMaxMillis());
            context.getSource().sendSuccess(() -> Component.translatable("commands.abysse.genstats.city", cityChunks, cityAverage, cityMax), false);
        }
        return (int) chunks;
    }

    private record Check(String name, boolean ok, String detail) {
    }

    /**
     * Generates a few chunks around the Abyss and checks its shape: open hole down to the
     * bottom of the overworld, rock and shell around it, plateau and ring mountain, open sea beyond.
     */
    private static int survey(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        AbyssWorld world = abyss(source);
        if (world == null) {
            return 0;
        }
        ServerLevel level = source.getServer().overworld();
        AbyssShape shape = world.shape();
        AbyssLocation location = world.location();
        List<Check> checks = new ArrayList<>();
        int minY = level.getMinY();
        int maxY = level.getMaxY();

        int openColumns = 0;
        int columns = 0;
        int rockSamples = 0;
        int rockSolid = 0;
        int shellSamples = 0;
        int shellOk = 0;
        int plateauLand = 0;
        int ridgeHigh = 0;
        int oceanWater = 0;
        int oceanBiome = 0;
        int directions = 8;
        for (int i = 0; i < directions; i++) {
            double angle = Math.PI * 2 * i / directions + 0.3;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            // The void, from the sky to the bottom of the overworld.
            for (double fraction : new double[] {0.0, 0.5, 0.85}) {
                double r = (shape.voidRadius(0) - AbyssShape.WALL_AMPLITUDE) * fraction;
                int x = (int) Math.floor(location.centerX() + cos * r);
                int z = (int) Math.floor(location.centerZ() + sin * r);
                boolean open = true;
                for (int y = maxY; y >= minY; y -= 4) {
                    if (!level.getBlockState(new BlockPos(x, y, z)).isAir()) {
                        open = false;
                        break;
                    }
                }
                columns++;
                openColumns += open ? 1 : 0;
            }
            // Rock around the void, below vanilla terrain.
            for (int y = -100; y >= minY; y -= 96) {
                int d = AbyssSegment.OVERWORLD.toDepth(y);
                double r = shape.voidRadius(d) + AbyssShape.WALL_AMPLITUDE + 150;
                BlockState state = level.getBlockState(new BlockPos((int) Math.floor(location.centerX() + cos * r), y, (int) Math.floor(location.centerZ() + sin * r)));
                rockSamples++;
                rockSolid += state.isAir() ? 0 : 1;
                double rs = shape.shellRadius(d) + 1;
                BlockState shell = level.getBlockState(new BlockPos((int) Math.floor(location.centerX() + cos * rs), y, (int) Math.floor(location.centerZ() + sin * rs)));
                shellSamples++;
                shellOk += shell.is(Blocks.BEDROCK) ? 1 : 0;
            }
            // Plateau of the town and ridge of the ring mountain.
            double ri = shape.voidRadius(0) + 100 * shape.scale();
            int ix = (int) Math.floor(location.centerX() + cos * ri);
            int iz = (int) Math.floor(location.centerZ() + sin * ri);
            // getHeight reads loaded chunks only: generate the chunk first.
            int surface = level.getChunk(ix >> 4, iz >> 4).getHeight(Heightmap.Types.OCEAN_FLOOR, ix & 15, iz & 15) + 1;
            plateauLand += surface > RingTerrain.RIM_TOP ? 1 : 0;
            double rr = shape.ring().plateauOuter() + 0.5 * (shape.ring().ridgeOuter(angle) - shape.ring().plateauOuter());
            int rx = (int) Math.floor(location.centerX() + cos * rr);
            int rz = (int) Math.floor(location.centerZ() + sin * rr);
            ridgeHigh += level.getChunk(rx >> 4, rz >> 4).getHeight(Heightmap.Types.OCEAN_FLOOR, rx & 15, rz & 15) + 1 >= RingTerrain.PASS_FLOOR ? 1 : 0;
            // Open sea beyond the outer cliff.
            for (double ro : new double[] {1200, 2500}) {
                int ox = (int) Math.floor(location.centerX() + cos * ro * shape.scale());
                int oz = (int) Math.floor(location.centerZ() + sin * ro * shape.scale());
                BlockState sea = level.getBlockState(new BlockPos(ox, level.getSeaLevel() - 1, oz));
                oceanWater += sea.is(Blocks.WATER) ? 1 : 0;
                Holder<Biome> biome = level.getBiome(new BlockPos(ox, level.getSeaLevel(), oz));
                oceanBiome += biome.is(BiomeTags.IS_OCEAN) ? 1 : 0;
            }
        }
        checks.add(new Check("void open " + maxY + " -> " + minY, openColumns == columns, openColumns + "/" + columns));
        checks.add(new Check("rock around the void", rockSolid >= rockSamples * 0.7, rockSolid + "/" + rockSamples));
        checks.add(new Check("bedrock shell", shellOk == shellSamples, shellOk + "/" + shellSamples));
        checks.add(new Check("plateau above the rim", plateauLand == directions, plateauLand + "/" + directions));
        checks.add(new Check("ridge above the passes", ridgeHigh >= directions - 1, ridgeHigh + "/" + directions));
        checks.add(new Check("ocean water", oceanWater == directions * 2, oceanWater + "/" + directions * 2));
        checks.add(new Check("ocean biomes", oceanBiome == directions * 2, oceanBiome + "/" + directions * 2));

        int passed = 0;
        for (Check check : checks) {
            passed += check.ok() ? 1 : 0;
            Component line = Component.literal((check.ok() ? "[OK] " : "[FAIL] ") + check.name() + ": " + check.detail())
                    .withStyle(check.ok() ? ChatFormatting.GREEN : ChatFormatting.RED);
            source.sendSuccess(() -> line, false);
            Abysse.LOGGER.info("Abyss survey (seed {}): {} {} {}", level.getSeed(), check.ok() ? "OK" : "FAIL", check.name(), check.detail());
        }
        int total = checks.size();
        int ok = passed;
        source.sendSuccess(() -> Component.translatable("commands.abysse.survey.result", ok, total), false);
        return passed == total ? 1 : 0;
    }

    /**
     * Generates fresh 8×8-chunk areas (full status, light included) in the hole, on the wall, in
     * the rock ring and far away in vanilla terrain, and reports the wall-clock time per chunk.
     */
    private static int bench(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        AbyssWorld world = abyss(source);
        if (world == null) {
            return 0;
        }
        ServerLevel level = source.getServer().overworld();
        AbyssShape shape = world.shape();
        AbyssLocation location = world.location();
        double angle = (System.nanoTime() % 3600) / 3600.0 * Math.PI * 2;
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        String[] names = {"hole", "wall", "rock", "vanilla"};
        double[] radii = {shape.voidRadius(0) * 0.5, shape.voidRadius(0), shape.voidRadius(0) + 200 * shape.scale(), 0};
        int size = 8;
        for (int i = 0; i < names.length; i++) {
            int cx;
            int cz;
            if (i == 3) {
                // Opposite side of the world origin, far from the Abyss.
                cx = (int) Math.floor(-location.centerX() + cos * 8000) >> 4;
                cz = (int) Math.floor(-location.centerZ() + sin * 8000) >> 4;
            } else {
                cx = (int) Math.floor(location.centerX() + cos * radii[i]) >> 4;
                cz = (int) Math.floor(location.centerZ() + sin * radii[i]) >> 4;
            }
            long start = System.nanoTime();
            for (int dx = 0; dx < size; dx++) {
                for (int dz = 0; dz < size; dz++) {
                    level.getChunk(cx - size / 2 + dx, cz - size / 2 + dz);
                }
            }
            double perChunk = (System.nanoTime() - start) / 1e6 / (size * size);
            String name = names[i];
            String value = String.format(Locale.ROOT, "%.1f", perChunk);
            source.sendSuccess(() -> Component.translatable("commands.abysse.bench", name, size * size, value), false);
            Abysse.LOGGER.info("Abyss bench (seed {}): {} {} ms/chunk", level.getSeed(), name, value);
        }
        return 1;
    }

    /** Writes a biome map of the surroundings of the Abyss (1 pixel = 16 blocks) to the world folder. */
    private static int map(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        AbyssWorld world = abyss(source);
        if (world == null) {
            return 0;
        }
        ServerLevel level = source.getServer().overworld();
        AbyssLocation location = world.location();
        double voidRadius = world.shape().voidRadius(0);
        int step = 16;
        int half = (int) Math.ceil(2400 * world.shape().scale() / step);
        int size = half * 2 + 1;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        int quartY = (level.getSeaLevel() + 1) >> 2;
        for (int py = 0; py < size; py++) {
            for (int px = 0; px < size; px++) {
                int x = location.centerX() + (px - half) * step;
                int z = location.centerZ() + (py - half) * step;
                int color;
                if (location.distance(x, z) < voidRadius) {
                    color = 0x000000;
                } else {
                    Holder<Biome> biome = level.getUncachedNoiseBiome(x >> 2, quartY, z >> 2);
                    if (biome.is(BiomeTags.IS_DEEP_OCEAN)) {
                        color = 0x0B2A6F;
                    } else if (biome.is(BiomeTags.IS_OCEAN)) {
                        color = 0x2F5FC4;
                    } else if (biome.is(BiomeTags.IS_RIVER)) {
                        color = 0x6FA8FF;
                    } else if (biome.is(BiomeTags.IS_BEACH)) {
                        color = 0xE8D79A;
                    } else {
                        color = 0x3E9B3A;
                    }
                }
                image.setRGB(px, py, color);
            }
        }
        Path file = source.getServer().getWorldPath(LevelResource.ROOT).resolve("abysse-map.png").normalize();
        try {
            Files.createDirectories(file.getParent());
            ImageIO.write(image, "png", file.toFile());
        } catch (IOException e) {
            source.sendFailure(Component.literal(e.getMessage()));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.abysse.map.written", file.toString()), false);
        return 1;
    }

    // -------------------------------------------------------------------- segments (phase 2)

    /**
     * Teleports the executing entity to global depth {@code depth} at the same X and Z, in the
     * canonical segment (the one an entity going down would be in).
     */
    private static int teleportToDepth(CommandContext<CommandSourceStack> context, double depth) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        Entity entity = source.getEntityOrException();
        AbyssSegment segment = AbyssDepth.canonicalSegment(depth);
        ServerLevel level = source.getServer().getLevel(AbyssDimensions.key(segment));
        if (level == null) {
            source.sendFailure(Component.translatable("commands.abysse.no_abyss"));
            return 0;
        }
        Vec3 position = new Vec3(entity.getX(), segment.toY(depth), entity.getZ());
        AbyssCurse.settleLater(entity);
        entity.teleport(new TeleportTransition(level, position, Vec3.ZERO, entity.getYRot(), entity.getXRot(), TeleportTransition.DO_NOTHING));
        String shown = String.format(Locale.ROOT, "%.0f", depth);
        source.sendSuccess(() -> Component.translatable("commands.abysse.tp.success", shown, segment.path()), true);
        return 1;
    }

    /**
     * Puts the executing entity on route {@code route} (0-based trailhead) at the recorded point of
     * the route closest to {@code depth} (the trailhead for {@link AbyssRoutes#START_DEPTH}), facing
     * down the path. Routes merge going down, so several routes share their lower part.
     */
    private static int trail(CommandContext<CommandSourceStack> context, int route, int depth) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        Entity entity = source.getEntityOrException();
        AbyssWorld world = abyss(source);
        if (world == null) {
            return 0;
        }
        int[] point = world.shape().routes().pointNear(route, depth);
        AbyssSegment segment = AbyssDepth.canonicalSegment(point[1]);
        ServerLevel level = source.getServer().getLevel(AbyssDimensions.key(segment));
        if (level == null) {
            source.sendFailure(Component.translatable("commands.abysse.no_abyss"));
            return 0;
        }
        Vec3 position = new Vec3(point[0] + 0.5, segment.toY(point[1]), point[2] + 0.5);
        AbyssCurse.settleLater(entity);
        entity.teleport(new TeleportTransition(level, position, Vec3.ZERO, point[3], 20.0F, TeleportTransition.DO_NOTHING));
        int shown = point[1];
        String where = point[0] + " " + (int) Math.floor(position.y) + " " + point[2];
        source.sendSuccess(() -> Component.translatable("commands.abysse.trail.success", route + 1, shown, where, segment.path()), true);
        return 1;
    }

    /** Depth, layer and segment of the command source. */
    private static int info(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        AbyssSegment segment = AbyssDimensions.segmentOf(source.getLevel().dimension());
        if (segment == null) {
            source.sendFailure(Component.translatable("commands.abysse.info.outside"));
            return 0;
        }
        double depth = segment.toDepth(source.getPosition().y);
        AbyssLayer layer = AbyssLayer.at(depth);
        String shown = String.format(Locale.ROOT, "%.1f", depth);
        Component field = Component.translatable(AbyssForceField.isProtected(source.getLevel(), BlockPos.containing(source.getPosition()))
                ? "commands.abysse.info.field.dense" : "commands.abysse.info.field.normal");
        source.sendSuccess(() -> Component.translatable("commands.abysse.info",
                shown, layer.number(), Component.translatable(layer.translationKey()), segment.path(), field), false);
        AbyssWorld world = abyss(source);
        if (world != null) {
            int d = (int) Math.floor(depth);
            String radius = String.format(Locale.ROOT, "%.0f", world.shape().voidRadius(d));
            String width = String.format(Locale.ROOT, "%.0f", 2 * world.shape().voidRadius(d));
            source.sendSuccess(() -> Component.translatable("commands.abysse.info.radius", radius, width), false);
        }
        if (source.getEntity() instanceof ServerPlayer player) {
            Component rules = Component.translatable(AbyssZone.appliesTo(player) ? "commands.abysse.info.rules.on" : "commands.abysse.info.rules.off");
            source.sendSuccess(() -> Component.translatable("commands.abysse.info.rules", rules), false);
            if (!AbyssCurse.enabled(source.getServer())) {
                source.sendSuccess(() -> Component.translatable("commands.abysse.info.curse.off"), false);
            } else {
                CurseState curse = AbyssCurse.of(player);
                CurseView view = player.getData(AbyssCurse.VIEW);
                String ascent = String.format(Locale.ROOT, "%.1f", curse.ascent());
                String reference = Double.isNaN(curse.reference()) ? "-" : String.format(Locale.ROOT, "%.0f", curse.reference());
                String hearts = String.format(Locale.ROOT, "%.1f", curse.cursedHalves() / 2.0);
                Component extra = Component.empty()
                        .append(curse.narehate() ? Component.translatable("commands.abysse.info.curse.narehate") : Component.empty())
                        .append(view.weakField() ? Component.translatable("commands.abysse.info.curse.weak") : Component.empty());
                source.sendSuccess(() -> Component.translatable("commands.abysse.info.curse", ascent, reference, hearts, extra), false);
            }
        }
        return (int) Math.round(depth);
    }

    /** Server-wide switch of the curse. */
    private static int curse(CommandContext<CommandSourceStack> context, boolean on) {
        AbyssCurse.setEnabled(context.getSource().getServer(), on);
        context.getSource().sendSuccess(() -> Component.translatable(on ? "commands.abysse.curse.on" : "commands.abysse.curse.off"), true);
        return 1;
    }

    /** Clears the curse, the cursed hearts and the Narehate state of players. */
    private static int cure(CommandContext<CommandSourceStack> context, Collection<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            AbyssCurse.cure(player);
            AbyssElevator.cure(player);
            NarehateCity.pardon(player);
            context.getSource().sendSuccess(() -> Component.translatable("commands.abysse.cure.success", player.getDisplayName()), true);
        }
        return players.size();
    }

    /** Gives a white whistle (until the guardian of layer 5 drops it, phase 7). */
    private static int whistle(CommandContext<CommandSourceStack> context, Collection<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            ItemStack whistle = new ItemStack(AbysseItems.WHITE_WHISTLE.get());
            if (!player.getInventory().add(whistle)) {
                player.drop(whistle, false, Prediction.SERVER_ONLY);
            }
            context.getSource().sendSuccess(() -> Component.translatable("commands.abysse.whistle.success", player.getDisplayName()), true);
        }
        return players.size();
    }

    /** Teleports to the square of the Ido Front, facing the elevator house. */
    private static int front(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Entity entity = context.getSource().getEntityOrException();
        AbyssWorld world = abyss(context.getSource());
        AbyssSegment segment = AbyssDepth.canonicalSegment(IdoFront.DECK_FEET);
        ServerLevel level = context.getSource().getServer().getLevel(AbyssDimensions.key(segment));
        if (world == null || level == null) {
            return 0;
        }
        IdoFront front = world.shape().routes().front();
        int[] centre = front.centre();
        int[] gate = front.gateAxis();
        Vec3 position = new Vec3(centre[0] + 12 * gate[0] + 0.5, segment.toY(IdoFront.DECK_FEET), centre[1] + 12 * gate[1] + 0.5);
        float yaw = (float) Math.toDegrees(Math.atan2(gate[0], -gate[1]));
        entity.teleport(new TeleportTransition(level, position, Vec3.ZERO, yaw, 0.0F, TeleportTransition.DO_NOTHING));
        int[] lectern = front.lectern();
        int[] lever = front.lever();
        context.getSource().sendSuccess(() -> Component.translatable("commands.abysse.front.success",
                centre[0], IdoFront.DECK_FEET, centre[1],
                lectern[0] + " " + segment.toY(lectern[1]) + " " + lectern[2],
                lever[0] + " " + segment.toY(lever[1]) + " " + lever[2]), true);
        return 1;
    }

    /** Click-to-suggest teleport to a depth of the Abyss, in the dimension that holds it. */
    private static Component depthLink(int x, int d, int z) {
        AbyssSegment segment = AbyssDepth.canonicalSegment(d);
        int y = segment.toY(d);
        return ComponentUtils.wrapInSquareBrackets(Component.translatable("chat.coordinates", x, d, z))
                .withStyle(s -> s.withColor(ChatFormatting.GREEN)
                        .withClickEvent(new ClickEvent.SuggestCommand("/execute in " + AbyssDimensions.key(segment).identifier()
                                + " run tp @s " + x + " " + y + " " + z))
                        .withHoverEvent(new HoverEvent.ShowText(Component.translatable("chat.coordinates.tooltip"))));
    }

    /** Lists the turns of the spiral city of layer 6. */
    private static int cityInfo(CommandContext<CommandSourceStack> context) {
        AbyssWorld world = abyss(context.getSource());
        if (world == null) {
            return 0;
        }
        AbyssCity city = world.shape().routes().city();
        int[] start = city.routeStart();
        context.getSource().sendSuccess(() -> Component.translatable("commands.abysse.city.info",
                city.levels(), AbyssCity.TOP, city.bottom(), city.levels() - 1,
                depthLink(start[0], start[1], start[2])), false);
        return city.levels();
    }

    /** Teleports to the first way down of a turn and lists its ways and its camp. */
    private static int city(CommandContext<CommandSourceStack> context, int turn) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        Entity entity = source.getEntityOrException();
        AbyssWorld world = abyss(source);
        if (world == null) {
            return 0;
        }
        AbyssCity city = world.shape().routes().city();
        if (turn >= city.levels()) {
            source.sendFailure(Component.translatable("commands.abysse.city.range", city.levels() - 1));
            return 0;
        }
        List<int[]> ways = city.ways(turn);
        int[] camp = city.camp(turn);
        int[] target = ways.isEmpty() ? city.routeStart() : new int[] {ways.get(0)[1], ways.get(0)[2], ways.get(0)[3]};
        AbyssSegment segment = AbyssDepth.canonicalSegment(target[1]);
        ServerLevel level = source.getServer().getLevel(AbyssDimensions.key(segment));
        if (level == null) {
            return 0;
        }
        entity.teleport(new TeleportTransition(level, new Vec3(target[0] + 0.5, segment.toY(target[1]), target[2] + 0.5),
                Vec3.ZERO, entity.getYRot(), 0.0F, TeleportTransition.DO_NOTHING));
        source.sendSuccess(() -> Component.translatable("commands.abysse.city.success", turn, city.feetBase(turn)), true);
        for (int[] way : ways) {
            source.sendSuccess(() -> Component.translatable("commands.abysse.city.way",
                    Component.translatable("abysse.city.way." + AbyssCity.wayName(way[0])),
                    depthLink(way[1], way[2], way[3]), depthLink(way[4], way[5], way[6])), false);
        }
        if (camp != null) {
            source.sendSuccess(() -> Component.translatable("commands.abysse.city.camp", depthLink(camp[0], camp[1], camp[2])), false);
        }
        long[] nearest = null;
        long bestDistance = Long.MAX_VALUE;
        for (long[] chest : city.chests(target[0] - 96, target[2] - 96, target[0] + 96, target[2] + 96,
                target[1] - 60, target[1] + 40)) {
            long distance = (chest[0] - target[0]) * (chest[0] - target[0]) + (chest[2] - target[2]) * (chest[2] - target[2]);
            if (distance < bestDistance) {
                bestDistance = distance;
                nearest = chest;
            }
        }
        if (nearest != null) {
            long[] chest = nearest;
            source.sendSuccess(() -> Component.translatable("commands.abysse.city.chest",
                    depthLink((int) chest[0], (int) chest[1], (int) chest[2])), false);
        }
        return 1;
    }

    /** Takes the player to the square of the living city and lists where each dweller sleeps. */
    /** Tells the whistle rank of players. */
    private static int rankInfo(CommandContext<CommandSourceStack> context, Collection<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            WhistleRank rank = Guild.rank(player);
            context.getSource().sendSuccess(() -> Component.translatable("commands.abysse.rank.info", player.getDisplayName(),
                    Component.translatable("abysse.guild.rank." + rank.id())), false);
        }
        return players.size();
    }

    /** Sets the whistle rank of players (and hands them its whistle). */
    private static int setRank(CommandContext<CommandSourceStack> context, Collection<ServerPlayer> players, String id) {
        WhistleRank rank = null;
        for (WhistleRank candidate : WhistleRank.values()) {
            if (candidate.id().equals(id)) {
                rank = candidate;
            }
        }
        if (rank == null) {
            context.getSource().sendFailure(Component.translatable("commands.abysse.rank.unknown", id));
            return 0;
        }
        WhistleRank chosen = rank;
        for (ServerPlayer player : players) {
            Guild.setRank(player, chosen);
            context.getSource().sendSuccess(() -> Component.translatable("commands.abysse.rank.info", player.getDisplayName(),
                    Component.translatable("abysse.guild.rank." + chosen.id())), true);
        }
        return players.size();
    }

    /** Lists the three explorers' caches (chests in the small caves of the routes) nearest to the caller. */
    private static int cache(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        AbyssWorld world = abyss(source);
        if (world == null) {
            return 0;
        }
        Vec3 at = source.getPosition();
        double depth = AbyssZone.depth(source.getLevel(), at.y);
        List<int[]> caches = new ArrayList<>(world.shape().routes().caches());
        caches.sort(Comparator.comparingDouble(c -> Math.pow(c[0] + 0.5 - at.x, 2) + Math.pow(c[1] - depth, 2) + Math.pow(c[2] + 0.5 - at.z, 2)));
        source.sendSuccess(() -> Component.translatable("commands.abysse.cache.count", caches.size()), false);
        for (int[] c : caches.subList(0, Math.min(3, caches.size()))) {
            source.sendSuccess(() -> Component.translatable("commands.abysse.cache.entry", c[1], depthLink(c[0], c[1], c[2])), false);
        }
        return caches.size();
    }

    /** Sights of layer 1 for {@code /abysse see}. */
    private static final List<String> SIGHTS = List.of("waterfall", "stump", "trunk", "rope", "sign", "cache", "camp", "nest", "tree",
            "hut", "arch", "lake", "bivouac", "tower", "dig", "relic", "leaf", "rim", "underside", "walkway", "seekers", "den",
            "greatnest", "hollow", "clumpcache", "refuge", "hall", "cavity", "crevasse", "window", "faultnest", "faultpot", "mark",
            "faultway", "faultrelic", "ship");

    /**
     * Goes to the nearest sight of layer 1 of a kind: a big waterfall (its foot), a hollow stump, a giant trunk,
     * the top of a fixed rope, the red whistle limit sign (550 m), the cobblestone of a relic cache, a camp, a
     * Hammerbeak nest, a small tree, a hut, a stone arch, a lake (by its pool), a bivouac (by its fire), a watchtower, a dig or any pot of relics.
     */
    private static int see(CommandContext<CommandSourceStack> context, String sight) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        Entity entity = source.getEntityOrException();
        AbyssWorld world = abyss(source);
        if (world == null) {
            return 0;
        }
        AbyssRoutes routes = world.shape().routes();
        List<int[]> spots = new ArrayList<>();
        switch (sight) {
            case "waterfall", "stump", "trunk", "cache", "tree", "hut", "arch", "lake", "bivouac", "tower", "dig" -> {
                for (EdgeDecor.Feature f : routes.edgeDecor().features()) {
                    boolean wanted = switch (sight) {
                        case "waterfall" -> f instanceof EdgeDecor.Waterfall w && w.big();
                        case "stump" -> f.kind == EdgeDecor.Kind.STUMP;
                        case "trunk" -> f.kind == EdgeDecor.Kind.TRUNK;
                        case "tree" -> f.kind == EdgeDecor.Kind.TREE;
                        case "hut" -> f.kind == EdgeDecor.Kind.HUT;
                        case "arch" -> f.kind == EdgeDecor.Kind.ARCH;
                        case "lake" -> f.kind == EdgeDecor.Kind.LAKE;
                        case "bivouac" -> f.kind == EdgeDecor.Kind.BIVOUAC;
                        case "tower" -> f.kind == EdgeDecor.Kind.TOWER;
                        case "dig" -> f.kind == EdgeDecor.Kind.DIG;
                        default -> f.kind == EdgeDecor.Kind.CACHE;
                    };
                    if (!wanted) {
                        continue;
                    }
                    if (f instanceof EdgeDecor.Cache cache) {
                        // In front of the cobblestone, on the floor.
                        int[] spot = cache.spot();
                        int[] face = cache.face();
                        spots.add(new int[] {2 * face[0] - spot[0], spot[1],
                                2 * face[1] - spot[2]});
                    } else {
                        spots.add(f.spot());
                    }
                }
            }
            case "rope" -> {
                for (int[] descent : routes.layer1Descents()) {
                    if (descent[4] == 2) {
                        spots.add(new int[] {descent[0], descent[1], descent[2]});
                    }
                }
            }
            case "sign" -> spots.addAll(routes.layer1Limits());
            case "nest" -> spots.addAll(routes.edgeDecor().nests());
            case "relic" -> spots.addAll(routes.edgeDecor().relics());
            case "camp" -> spots.addAll(routes.layer1Camps());
            // Layer 2: the top of a giant leaf, the rim of the neck, a clump under the bowl, a walkway of the inverted
            // forest, a landing of the Seekers' Camp, an inbyo den, the nest of the Weeper Mother, a hollow trunk of
            // the plateaus with its pot, a pot hidden in a clump.
            case "leaf", "hollow", "clumpcache" -> {
                for (EdgeDecor.Feature f : routes.funnelDecor().features()) {
                    if (sight.equals("leaf") && f instanceof FunnelDecor.GiantLeaf leaf && leaf.leafTop() != null) {
                        int[] top = leaf.leafTop();
                        spots.add(new int[] {top[0], top[1] - 1, top[2]});
                    } else if (sight.equals("hollow") && f instanceof FunnelDecor.HollowTrunk) {
                        spots.add(f.spot());
                    } else if (sight.equals("clumpcache") && f instanceof InvertedForest.HangingTree && f.relic() != null) {
                        int[] pot = f.relic();
                        spots.add(new int[] {pot[0] + 1, pot[1], pot[2]});
                    }
                }
            }
            case "rim" -> {
                FunnelTerrain funnel = routes.funnel();
                SeekersCamp camp = routes.funnelDecor().camp();
                for (int i = 0; i < 32; i++) {
                    double a = i * Math.PI / 16;
                    int x = camp.centreX() + (int) Math.round(Math.cos(a) * (FunnelTerrain.HOLE + 10));
                    int z = camp.centreZ() + (int) Math.round(Math.sin(a) * (FunnelTerrain.HOLE + 10));
                    spots.add(new int[] {x, funnel.rimTop(x, z) - 1, z});
                }
            }
            case "underside", "walkway" -> {
                for (List<InvertedForest.Node> chain : routes.funnelDecor().inverted().chains()) {
                    for (int i = 0; i < chain.size(); i++) {
                        InvertedForest.Node node = chain.get(i);
                        if (sight.equals("underside") ? i == 0 : node.from() == InvertedForest.Means.WALKWAY) {
                            spots.add(new int[] {node.x(), node.d(), node.z()});
                        }
                    }
                }
            }
            case "seekers" -> spots.addAll(routes.funnelDecor().camp().landings());
            case "den" -> spots.addAll(routes.funnelDecor().dens());
            case "greatnest" -> {
                int[] nest = routes.funnelDecor().inverted().bossNest();
                if (nest != null) {
                    spots.add(nest);
                }
            }
            // Layer 3, the cave network of the Great Fault.
            case "refuge" -> spots.addAll(routes.fault().rooms(fr.abysse.worldgen.shape.FaultNetwork.Kind.REFUGE));
            case "hall" -> spots.addAll(routes.fault().rooms(fr.abysse.worldgen.shape.FaultNetwork.Kind.HALL));
            case "cavity" -> spots.addAll(routes.fault().rooms(fr.abysse.worldgen.shape.FaultNetwork.Kind.CAVITY));
            case "crevasse" -> spots.addAll(routes.fault().crevasseTops());
            case "window" -> spots.addAll(routes.fault().windows());
            case "faultnest" -> spots.addAll(routes.fault().nestTops());
            case "faultpot" -> spots.addAll(routes.fault().pots());
            case "mark" -> spots.addAll(routes.fault().marks());
            case "faultway" -> spots.addAll(routes.fault().entries());
            case "faultrelic" -> routes.fault().niches().forEach(n -> spots.add(new int[] {2 * n[3] - n[0], n[1], 2 * n[4] - n[2]}));
            case "ship" -> {
                double[] p = routes.fault().ship.centre();
                spots.add(new int[] {(int) Math.floor(p[0]), routes.fault().ship.deckRow - 1, (int) Math.floor(p[1])});
            }
            default -> {
                source.sendFailure(Component.translatable("commands.abysse.see.unknown", String.join(", ", SIGHTS)));
                return 0;
            }
        }
        if (spots.isEmpty()) {
            source.sendFailure(Component.translatable("commands.abysse.see.none", sight));
            return 0;
        }
        Vec3 at = source.getPosition();
        AbyssSegment here = AbyssDimensions.segmentOf(source.getLevel().dimension());
        double depth = here == null ? 64 - at.y : here.toDepth(at.y);
        int[] best = spots.stream().min(Comparator.comparingDouble(c -> Math.pow(c[0] + 0.5 - at.x, 2)
                + Math.pow(c[1] - depth, 2) + Math.pow(c[2] + 0.5 - at.z, 2))).orElseThrow();
        AbyssSegment segment = AbyssDepth.canonicalSegment(best[1]);
        ServerLevel level = source.getServer().getLevel(AbyssDimensions.key(segment));
        if (level == null) {
            return 0;
        }
        BlockPos stand = standNear(level, new BlockPos(best[0], segment.toY(best[1]), best[2]));
        AbyssCurse.settleLater(entity);
        entity.teleport(new TeleportTransition(level, Vec3.atBottomCenterOf(stand), Vec3.ZERO, entity.getYRot(), 10.0F,
                TeleportTransition.DO_NOTHING));
        String where = stand.getX() + " " + stand.getY() + " " + stand.getZ();
        source.sendSuccess(() -> Component.translatable("commands.abysse.see.success", sight, best[1], where), true);
        return 1;
    }

    /** The nearest place to stand (two free blocks over a solid one) within 24 blocks up or down of a block. */
    private static BlockPos standNear(ServerLevel level, BlockPos pos) {
        for (int i = 0; i <= 48; i++) {
            int dy = (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2);
            BlockPos p = pos.above(dy);
            if (!level.getBlockState(p).isSolid() && !level.getBlockState(p.above()).isSolid()
                    && level.getBlockState(p.below()).isSolid()) {
                return p;
            }
        }
        return pos;
    }

    private static List<String> orthPlaces(CommandSourceStack source) {
        List<String> places = new ArrayList<>(List.of("square", "platform", "tunnel", "port", "sea", "wall", "south", "rim"));
        RingCity town = Orth.town(source.getServer());
        if (town != null) {
            for (RingCity.Place place : town.places()) {
                if (!places.contains(place.id())) {
                    places.add(place.id());
                }
            }
            for (RingCity.Spot spot : town.spots()) {
                places.add(spot.role());
            }
        }
        return places;
    }

    /**
     * Goes to the square of Orth, the end of its descent platform, the top (tunnel) or the quay end (port) of the
     * tunnel to the port, the door of a building of the centre, or the place of work of one of its citizens.
     */
    private static int orth(CommandContext<CommandSourceStack> context, String place) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        Entity entity = source.getEntityOrException();
        RingCity town = Orth.town(source.getServer());
        if (town == null) {
            source.sendFailure(Component.translatable("commands.abysse.no_abyss"));
            return 0;
        }
        float yaw = entity.getYRot();
        int[] at;
        Component name;
        switch (place) {
            case "square" -> {
                at = town.squareFeet();
                yaw = town.squareYaw();
                name = Component.translatable("abysse.place.square");
            }
            case "platform" -> {
                at = town.platformEnd();
                name = Component.translatable("abysse.place.platform");
            }
            case "tunnel" -> {
                at = town.tunnelInner();
                name = Component.translatable("abysse.place.tunnel");
            }
            case "port" -> {
                at = town.tunnelOuter();
                name = Component.translatable("abysse.district.port");
            }
            case "sea", "wall", "south", "rim" -> {
                int[] view = town.viewpoints().get(place);
                at = view;
                yaw = view[3];
                name = Component.translatable("abysse.view." + place);
            }
            case "mill" -> {
                // A viewpoint beside the mill shows it with its sails (its door faces the open sky).
                int[] view = town.viewpoints().get(place);
                at = view;
                yaw = view[3];
                name = Component.translatable("abysse.place.mill");
            }
            default -> {
                RingCity.Place building = town.places().stream().filter(p -> p.id().equals(place)).findFirst().orElse(null);
                RingCity.Spot spot = town.spots().stream().filter(s -> s.role().equals(place)).findFirst().orElse(null);
                if (building != null) {
                    at = building.entry();
                    name = Component.translatable("abysse.place." + place);
                } else if (spot != null) {
                    at = spot.work();
                    name = Component.translatable("entity.abysse.orth." + place);
                } else {
                    source.sendFailure(Component.translatable("commands.abysse.orth.unknown", place));
                    return 0;
                }
            }
        }
        int[] feet = at;
        entity.teleport(new TeleportTransition(source.getServer().overworld(), new Vec3(feet[0] + 0.5, feet[1], feet[2] + 0.5),
                Vec3.ZERO, yaw, 0.0F, TeleportTransition.DO_NOTHING));
        source.sendSuccess(() -> Component.translatable("commands.abysse.orth.success", name, feet[0], feet[1], feet[2]), true);
        return 1;
    }

    /** Lists the four quarters of the ring city with their width and clickable positions on the rim road. */
    private static int ringInfo(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        RingCity town = Orth.town(source.getServer());
        if (town == null) {
            source.sendFailure(Component.translatable("commands.abysse.no_abyss"));
            return 0;
        }
        for (RingTerrain.District district : RingTerrain.District.values()) {
            int[] at = town.districtFeet(district);
            source.sendSuccess(() -> Component.translatable("commands.abysse.ring.entry",
                    Component.translatable("abysse.district." + district.id), Math.round(Math.toDegrees(district.width)),
                    at[0], at[1], at[2], district.id), false);
        }
        return RingTerrain.District.values().length;
    }

    /** Goes to the rim road in the middle of a quarter of the ring city. */
    private static int ring(CommandContext<CommandSourceStack> context, String id) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        Entity entity = source.getEntityOrException();
        RingCity town = Orth.town(source.getServer());
        if (town == null) {
            source.sendFailure(Component.translatable("commands.abysse.no_abyss"));
            return 0;
        }
        RingTerrain.District district = java.util.Arrays.stream(RingTerrain.District.values())
                .filter(d -> d.id.equals(id)).findFirst().orElse(null);
        if (district == null) {
            source.sendFailure(Component.translatable("commands.abysse.ring.unknown", id));
            return 0;
        }
        int[] at = town.districtFeet(district);
        entity.teleport(new TeleportTransition(source.getServer().overworld(), new Vec3(at[0] + 0.5, at[1], at[2] + 0.5),
                Vec3.ZERO, entity.getYRot(), 0.0F, TeleportTransition.DO_NOTHING));
        source.sendSuccess(() -> Component.translatable("commands.abysse.orth.success",
                Component.translatable("abysse.district." + district.id), at[0], at[1], at[2]), true);
        return 1;
    }

    private static int village(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        Entity entity = source.getEntityOrException();
        AbyssWorld world = abyss(source);
        if (world == null) {
            return 0;
        }
        AbyssCity city = world.shape().routes().city();
        int[] square = city.villageSquare();
        AbyssSegment segment = AbyssDepth.canonicalSegment(square[1]);
        ServerLevel level = source.getServer().getLevel(AbyssDimensions.key(segment));
        if (level == null) {
            return 0;
        }
        entity.teleport(new TeleportTransition(level, new Vec3(square[0] + 0.5, segment.toY(square[1]), square[2] + 0.5),
                Vec3.ZERO, entity.getYRot(), 0.0F, TeleportTransition.DO_NOTHING));
        source.sendSuccess(() -> Component.translatable("commands.abysse.village.success", city.villageLevel(), square[1]), true);
        for (CityVillage.Dweller dweller : city.dwellers()) {
            int[] bed = dweller.bed();
            source.sendSuccess(() -> Component.translatable("commands.abysse.village.dweller",
                    Component.translatable("entity.abysse.narehate." + dweller.role().id()), depthLink(bed[0], bed[1], bed[2])), false);
        }
        return 1;
    }

    /**
     * Compares, block by block, the two copies of every overlap zone (and their biomes), on chunk
     * columns lined up from the void to beyond the shell. {@code step} is the spacing of the
     * columns in chunks.
     */
    private static int seams(CommandContext<CommandSourceStack> context, int step) {
        CommandSourceStack source = context.getSource();
        AbyssWorld world = abyss(source);
        if (world == null) {
            return 0;
        }
        AbyssShape shape = world.shape();
        AbyssLocation location = world.location();
        int totalDifferences = 0;
        for (AbyssSegment upper = AbyssSegment.OVERWORLD; upper.below() != null; upper = upper.below()) {
            AbyssSegment lower = upper.below();
            ServerLevel upperLevel = source.getServer().getLevel(AbyssDimensions.key(upper));
            ServerLevel lowerLevel = source.getServer().getLevel(AbyssDimensions.key(lower));
            if (upperLevel == null || lowerLevel == null) {
                source.sendFailure(Component.translatable("commands.abysse.no_abyss"));
                return 0;
            }
            int dTop = lower.minDepth();
            int dBottom = upper.maxDepth();
            int voidRadius = (int) shape.voidRadius(dTop);
            double outer = shape.outerRadius(dTop, dBottom);
            double angle = 0.9 + upper.ordinal();
            int compared = 0;
            int differences = 0;
            String firstDifference = null;
            for (double r = Math.max(0, voidRadius - 64); r <= outer + 32; r += 16.0 * step) {
                int x = (int) Math.floor(location.centerX() + Math.cos(angle) * r);
                int z = (int) Math.floor(location.centerZ() + Math.sin(angle) * r);
                ChunkAccess upperChunk = upperLevel.getChunk(x >> 4, z >> 4);
                ChunkAccess lowerChunk = lowerLevel.getChunk(x >> 4, z >> 4);
                BlockPos.MutableBlockPos upperPos = new BlockPos.MutableBlockPos();
                BlockPos.MutableBlockPos lowerPos = new BlockPos.MutableBlockPos();
                for (int d = dTop; d <= dBottom; d++) {
                    for (int lz = 0; lz < 16; lz++) {
                        for (int lx = 0; lx < 16; lx++) {
                            int bx = (x & ~15) + lx;
                            int bz = (z & ~15) + lz;
                            upperPos.set(bx, upper.toY(d), bz);
                            lowerPos.set(bx, lower.toY(d), bz);
                            BlockState a = upperChunk.getBlockState(upperPos);
                            BlockState b = lowerChunk.getBlockState(lowerPos);
                            compared++;
                            if (a != b) {
                                differences++;
                                if (firstDifference == null) {
                                    firstDifference = bx + " d" + d + " " + bz + ": " + a + " / " + b;
                                }
                            }
                        }
                    }
                    if ((d & 3) == 0) {
                        // Biomes are stored per 4x4x4 cell.
                        for (int qz = 0; qz < 16; qz += 4) {
                            for (int qx = 0; qx < 16; qx += 4) {
                                Holder<Biome> a = upperChunk.getNoiseBiome((x & ~15) + qx >> 2, upper.toY(d) >> 2, (z & ~15) + qz >> 2);
                                Holder<Biome> b = lowerChunk.getNoiseBiome((x & ~15) + qx >> 2, lower.toY(d) >> 2, (z & ~15) + qz >> 2);
                                if (!a.equals(b)) {
                                    differences++;
                                    if (firstDifference == null) {
                                        firstDifference = "biome " + ((x & ~15) + qx) + " d" + d + ": " + a.getRegisteredName() + " / " + b.getRegisteredName();
                                    }
                                }
                            }
                        }
                    }
                }
            }
            int columnsCompared = compared;
            int found = differences;
            String upperName = upper.path();
            String lowerName = lower.path();
            source.sendSuccess(() -> Component.translatable("commands.abysse.seams.result", upperName, lowerName, found, columnsCompared), false);
            if (firstDifference != null) {
                Abysse.LOGGER.warn("Abyss seam {} / {}: first difference at {}", upperName, lowerName, firstDifference);
            }
            Abysse.LOGGER.info("Abyss seams: {} / {}: {} differences out of {} blocks", upperName, lowerName, found, columnsCompared);
            totalDifferences += differences;
        }
        int total = totalDifferences;
        source.sendSuccess(() -> Component.translatable(total == 0 ? "commands.abysse.seams.ok" : "commands.abysse.seams.failed", total), false);
        return total == 0 ? 1 : 0;
    }
}
