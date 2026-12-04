package com.gwsheridan.worldsunwritten.client;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Launch the author's local test kit with the selected immutable export and a fresh output folder. */
final class PackTestRunScreen extends Screen {
    private final Screen parent;
    private final Process process;
    private final Path output;
    private final Path log;
    private String latest = "Starting the test kit…";
    private int ticks;

    private PackTestRunScreen(Screen parent, Process process, Path output, Path log) {
        super(Component.literal("Modpack test run"));
        this.parent = parent;
        this.process = process;
        this.output = output;
        this.log = log;
    }

    static Screen setup(Screen parent, Path exported, boolean join) {
        return new StudioFormScreen(parent, "Run saved test plan", "Choose your local test kit, matching server runtime and provider folder. Enter true to accept the Minecraft EULA for this test.",
                List.of(new StudioFormScreen.Field("Worlds-Unwritten-test-kit.jar", ""),
                        new StudioFormScreen.Field("Installed server or Fabric launcher", ""),
                        new StudioFormScreen.Field("Provider JAR folder", ""),
                        new StudioFormScreen.Field("Accept EULA (true)", "false"),
                        new StudioFormScreen.Field("Join player name" + (join ? " (required by plan)" : " (optional)"), ""),
                        new StudioFormScreen.Field("Previous save folder (optional)", ""),
                        new StudioFormScreen.Field("Previous same-loader JAR (optional)", "")),
                values -> "true".equals(values.get(3)) && values.subList(0, 3).stream().noneMatch(String::isBlank)
                        && (values.get(4).isBlank() ? !join : values.get(4).matches("[a-zA-Z0-9_]{1,16}"))
                        && values.get(5).isBlank() == values.get(6).isBlank()
                        ? "" : "Set the runtime paths and EULA, and supply both upgrade paths or leave both empty.",
                values -> {
                    try {
                        Minecraft.getInstance().gui.setScreen(launch(parent, exported, values));
                    } catch (IOException error) {
                        throw new UncheckedIOException(error.getMessage(), error);
                    }
                });
    }

    private static PackTestRunScreen launch(Screen parent, Path export, List<String> fields) throws IOException {
        Path kit = Path.of(fields.get(0)).toAbsolutePath().normalize();
        Path runtime = Path.of(fields.get(1)).toAbsolutePath().normalize();
        Path providers = Path.of(fields.get(2)).toAbsolutePath().normalize();
        if (!"Worlds-Unwritten-test-kit.jar".equals(String.valueOf(kit.getFileName())) || !Files.isRegularFile(kit)
                || !Files.exists(runtime) || !Files.isDirectory(providers))
            throw new IOException("Use the extracted Worlds Unwritten test kit, an installed server and a provider folder.");
        Path executable = Path.of(System.getProperty("java.home"), "bin", "java");
        if (!Files.isExecutable(executable)) executable = executable.resolveSibling("java.exe");
        // Windows launchers open the loader's nested library paths relative to this run.
        Path runs = Path.of(System.getProperty("java.io.tmpdir"), "worldsunwritten-test-runs").toAbsolutePath();
        Files.createDirectories(runs);
        String id = "pack-" + UUID.randomUUID().toString().substring(0, 8);
        Path output = runs.resolve(id);
        Path log = runs.resolve(id + ".log");
        var command = new ArrayList<>(List.of(executable.toString(), "-jar", kit.toString(), "--server", runtime.toString(),
                "--export", export.toAbsolutePath().toString(), "--providers", providers.toString(), "--output", output.toString(), "--eula", "true"));
        if (!fields.get(4).isBlank()) command.addAll(List.of("--join", fields.get(4)));
        if (!fields.get(5).isBlank()) command.addAll(List.of("--previous-world", fields.get(5), "--previous-jar", fields.get(6)));
        Process process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        return new PackTestRunScreen(parent, process, output, log);
    }

    @Override
    protected void init() {
        int w = Math.min(width - 24, 340), x = (width - w) / 2;
        addRenderableWidget(Button.builder(Component.literal("Copy results folder"), ignored -> minecraft.keyboardHandler.setClipboard(output.toString()))
                .bounds(x, height - 52, w, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Back"), ignored -> onClose()).bounds(x, height - 26, w, 20).build());
    }

    @Override
    public void tick() {
        if (++ticks % 20 != 0 || !Files.isRegularFile(log)) return;
        try (var lines = Files.lines(log)) {
            var message = lines.filter(line -> !line.isBlank()).limit(256).toList();
            latest = message.isEmpty() ? latest : message.getLast();
        } catch (IOException | UncheckedIOException error) {
            latest = "Could not read " + log.getFileName();
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int x, int y, float tick) {
        super.extractRenderState(graphics, x, y, tick);
        graphics.centeredText(font, title, width / 2, 12, 0xfff1e7ce);
        graphics.centeredText(font, Component.literal(process.isAlive() ? "Running" : process.exitValue() == 0 ? "Passed" : "Failed"),
                width / 2, 32, 0xffffffff);
        int row = 54;
        for (var line : font.split(Component.literal(latest), width - 24)) {
            if (row + 10 >= height - 65) break;
            graphics.text(font, line, 12, row, 0xffcccccc);
            row += 10;
        }
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
