package com.gwsheridan.worldsunwritten.packtest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.state.BlockState;

/** Works with the previous gameplay JAR, so both disposable copies run the same probe. */
final class PackTerrainProbe {
    private PackTerrainProbe() {}

    static void sample(MinecraftServer server) throws Exception {
        var rows = Files.readAllLines(Path.of("wa-upgrade-samples.txt"));
        if (rows.size() != 3) throw new IOException("Expected three test chunk coordinates");
        var level = server.overworld();
        var report = new ArrayList<String>();
        var names = new HashMap<BlockState, byte[]>();
        var pos = new BlockPos.MutableBlockPos();
        for (String row : rows) {
            if (!row.matches("-?[0-9]{1,5} -?[0-9]{1,5}")) throw new IOException("Invalid sampled chunk coordinates");
            String[] fields = row.split(" ");
            int chunkX = Integer.parseInt(fields[0]), chunkZ = Integer.parseInt(fields[1]);
            var chunk = level.getChunk(chunkX, chunkZ);
            var digest = MessageDigest.getInstance("SHA-256");
            for (int y = level.getMinY(); y < level.getMinY() + level.getHeight(); y++) {
                for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                    pos.set(chunkX * 16 + x, y, chunkZ * 16 + z);
                    digest.update(names.computeIfAbsent(chunk.getBlockState(pos), state ->
                            (BlockStateParser.serialize(state) + "\n").getBytes(StandardCharsets.UTF_8)));
                    if ((x & 3) == 0 && (y & 3) == 0 && (z & 3) == 0)
                        digest.update((level.getBiome(pos).unwrapKey().orElseThrow().identifier() + "\n").getBytes(StandardCharsets.UTF_8));
                }
            }
            report.add(row + " " + HexFormat.of().formatHex(digest.digest()));
        }
        Files.write(Path.of("wa-upgrade-terrain.txt"), report);
    }
}
