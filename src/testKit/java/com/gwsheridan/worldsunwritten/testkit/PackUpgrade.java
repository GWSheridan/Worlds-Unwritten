package com.gwsheridan.worldsunwritten.testkit;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

final class PackUpgrade {
    private PackUpgrade() {}

    static void compare(Path server, List<String> launch, Path output, Path previousWorld, Path previousJar,
            String installedPreset) throws Exception {
        var original = pins(previousWorld);
        var probes = probes(previousWorld);
        var target = server.resolve("world");
        var mod = server.resolve("mods/Worlds-Unwritten.jar");
        var candidate = output.resolve("candidate.jar");
        Files.copy(mod, candidate);
        Files.move(target, output.resolve("fresh-world"));
        try {
            PackTestKit.copyTree(previousWorld, target);
            Files.copy(previousJar, mod, StandardCopyOption.REPLACE_EXISTING);
            sample(server, launch, output.resolve("upgrade-baseline.log"), output.resolve("baseline-terrain.txt"), probes);
            if (!original.equals(pins(target))) throw new IOException("The baseline changed the copied world's saved generation.");
            Files.move(target, output.resolve("baseline-world"));
            PackTestKit.copyTree(previousWorld, target);
            Files.copy(candidate, mod, StandardCopyOption.REPLACE_EXISTING);
            sample(server, launch, output.resolve("upgrade-candidate.log"), output.resolve("candidate-terrain.txt"), probes);
            if (!original.equals(pins(target)) || !original.equals(pins(previousWorld)))
                throw new IOException("The upgrade changed pinned generation, its archived preset, or the original save during testing.");
            if (Files.mismatch(output.resolve("baseline-terrain.txt"), output.resolve("candidate-terrain.txt")) != -1)
                throw new IOException("Blocks or biomes differ in previously unexplored chunks. Compare the terrain reports.");
            var report = new ArrayList<String>();
            report.add("Installed defaults for new worlds · " + installedPreset);
            report.add("The copied save kept its original generation and archived preset fingerprints:");
            original.forEach((path, hash) -> report.add(path + " · " + hash));
            report.add("Matching Overworld samples (chunk X/Z) · " + String.join(", ", probes));
            Files.write(output.resolve("upgrade-report.txt"), report);
        } finally {
            Files.copy(candidate, mod, StandardCopyOption.REPLACE_EXISTING);
            Files.delete(candidate);
        }
    }

    private static void sample(Path server, List<String> launch, Path log, Path report, List<String> probes) throws Exception {
        Files.write(server.resolve("wa-upgrade-samples.txt"), probes);
        PackTestKit.run(server, launch, log, "wa_pack_upgrade", "WA_PACK_UPGRADE_PASS", null, 0);
        Files.move(server.resolve("wa-upgrade-terrain.txt"), report);
    }

    private static TreeMap<String, String> pins(Path world) throws Exception {
        var data = world.resolve("data");
        var pins = new TreeMap<String, String>();
        for (String name : List.of("worldsunwritten-generation-v1.dat", "minecraft/world_gen_settings.dat")) {
            var source = data.resolve(name);
            if (!Files.isRegularFile(source)) throw new IOException("Missing pinned generation file " + name);
            pins.put(name, PackTestKit.sha(source));
        }
        var archives = data.resolve("worldsunwritten/generation");
        if (Files.isDirectory(archives)) {
            try (var files = Files.list(archives)) {
                for (var file : files.filter(path -> path.getFileName().toString().endsWith(".zip")).toList())
                    pins.put("Archived preset " + file.getFileName(), PackTestKit.sha(file));
            }
        }
        return pins;
    }

    private static List<String> probes(Path world) throws IOException {
        var regions = world.resolve("dimensions/minecraft/overworld/region");
        var legacy = world.resolve("region");
        var selected = new ArrayList<String>();
        for (int offset = 128; selected.size() < 3 && offset <= 8192; offset *= 2) {
            int x = offset + 7, z = -offset - 19;
            if (unexplored(regions, x, z) && unexplored(legacy, x, z)) selected.add(x + " " + z);
        }
        if (selected.size() < 3) throw new IOException("Could not find three unexplored Overworld chunks for comparison.");
        return selected;
    }

    private static boolean unexplored(Path regions, int x, int z) throws IOException {
        var region = regions.resolve("r." + Math.floorDiv(x, 32) + "." + Math.floorDiv(z, 32) + ".mca");
        if (Files.notExists(region)) return true;
        if (!Files.isRegularFile(region, java.nio.file.LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid region " + region);
        var location = ByteBuffer.allocate(4);
        try (var file = Files.newByteChannel(region)) {
            file.position(4L * ((x & 31) + (z & 31) * 32));
            while (location.hasRemaining()) if (file.read(location) < 0) throw new IOException("Incomplete region header " + region);
        }
        return location.flip().getInt() == 0;
    }
}
