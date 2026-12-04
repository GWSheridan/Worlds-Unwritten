package com.gwsheridan.worldsunwritten.cells;

import com.gwsheridan.worldsunwritten.api.CellLayout.Cell;
import com.gwsheridan.worldsunwritten.spawn.SafeSpawns;
import com.gwsheridan.worldsunwritten.worldgen.CellGenerator.Key;
import java.io.IOException;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Travel uses the assigned territory's saved plan and checks both endpoints against live blocks. */
final class CellPortals {
    private CellPortals() {}

    static Optional<BlockPos> arrival(CellWorlds.State state, ServerPlayer player, int slot,
            CellCampaign.Portal portal) {
        if (player.isSpectator() || slot == 0 && state.generator.cells().growth().scope() != GrowthRules.Scope.SHARED)
            return Optional.empty();
        var from = marker(state, player, slot, portal.from(), portal.fromMarker());
        var to = marker(state, player, slot, portal.to(), portal.toMarker());
        if (from.isEmpty() || to.isEmpty()) return Optional.empty();
        var departure = from.orElseThrow();
        var destination = to.orElseThrow();
        boolean nearFrom = player.position().distanceToSqr(Vec3.atBottomCenterOf(departure)) <= 9;
        boolean nearTo = player.position().distanceToSqr(Vec3.atBottomCenterOf(destination)) <= 9;
        if ((!nearFrom && !nearTo) || !SafeSpawns.safe(player.level(), departure)
                || !SafeSpawns.safe(player.level(), destination)) return Optional.empty();
        return nearFrom ? to : from;
    }

    static void travel(ServerPlayer player, int expectedSlot, String id) throws IOException {
        var state = CellWorlds.state(player.level());
        if (state == null) throw new IllegalArgumentException("This dimension has no island routes.");
        int slot = CellWorlds.territory(state, player, false);
        if (slot != expectedSlot) throw new IllegalArgumentException("Your territory changed. Refresh the panel.");
        var portal = state.generator.cells().campaign().orElse(CellCampaign.EMPTY).portals().stream()
                .filter(candidate -> candidate.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown island portal."));
        var destination = arrival(state, player, slot, portal).orElseThrow(() -> new IllegalArgumentException(
                "Stand near a safe portal marker after both islands have opened."));
        player.teleportTo(player.level(), destination.getX() + .5, destination.getY(), destination.getZ() + .5,
                Set.of(), player.getYRot(), player.getXRot(), true);
    }

    private static Optional<BlockPos> marker(CellWorlds.State state, ServerPlayer player, int slot, Cell cell, String id) {
        var key = new Key(slot, cell);
        if (state.ledger.status(key) != CellLedger.Status.READY) return Optional.empty();
        var generator = state.generator;
        long seed = player.level().getSeed();
        var tile = generator.cells().tile(seed, slot, cell);
        return generator.build(tile, key, seed).map(build -> build.markers().get(id))
                .map(marker -> generator.origin(tile, key, seed).offset(marker));
    }
}
