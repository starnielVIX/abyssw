package fr.abysse.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import fr.abysse.Abysse;
import fr.abysse.depth.AbyssSegment;
import fr.abysse.worldgen.AbyssChunkGenerator;
import fr.abysse.worldgen.AbyssGenStats;
import fr.abysse.worldgen.AbyssWorld;
import fr.abysse.worldgen.shape.AbyssLocation;
import fr.abysse.worldgen.shape.AbyssShape;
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
import net.minecraft.world.level.storage.LevelResource;

/** {@code /abysse}: operator commands to find and inspect the Abyss. */
public final class AbysseCommands {
    private AbysseCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(Abysse.MOD_ID)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("locate").executes(AbysseCommands::locate))
                .then(Commands.literal("survey").executes(AbysseCommands::survey))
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
        // A standing spot on the island, on the side facing the world origin.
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
        return (int) chunks;
    }

    private record Check(String name, boolean ok, String detail) {
    }

    /**
     * Generates a few chunks around the Abyss and checks its shape: open hole down to the
     * bottom of the overworld, rock and shell around it, island ring, ocean beyond.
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
        int islandLand = 0;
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
            // Island ring.
            double ri = shape.voidRadius(0) + 150 * shape.scale();
            int ix = (int) Math.floor(location.centerX() + cos * ri);
            int iz = (int) Math.floor(location.centerZ() + sin * ri);
            int surface = level.getHeight(Heightmap.Types.OCEAN_FLOOR, ix, iz);
            islandLand += surface > level.getSeaLevel() ? 1 : 0;
            // Ocean beyond.
            for (double ro : new double[] {1700, 2100}) {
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
        checks.add(new Check("island above sea level", islandLand >= directions - 1, islandLand + "/" + directions));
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
        int half = (int) Math.ceil(3200 * world.shape().scale() / step);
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
}
