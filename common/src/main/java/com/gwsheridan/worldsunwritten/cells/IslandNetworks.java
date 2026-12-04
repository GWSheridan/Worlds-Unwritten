package com.gwsheridan.worldsunwritten.cells;

import com.gwsheridan.worldsunwritten.api.CellLayout;
import com.gwsheridan.worldsunwritten.api.CellLayout.Cell;
import com.gwsheridan.worldsunwritten.config.ContentProfile;
import com.gwsheridan.worldsunwritten.config.IslandCatalog;
import com.gwsheridan.worldsunwritten.config.LayeredProfile;
import com.gwsheridan.worldsunwritten.config.TerrainShape;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;

/** Compile an authoring layout to the existing saved cell generator and progression journal. */
public final class IslandNetworks {
    private IslandNetworks() {}

    public record Island(String type, Cell cell, Identifier unlock) {}
    public record Route(String id, Cell from, String departure, Cell to, String arrival, boolean portal) {}

    public static CellWorldProfile create(IslandCatalog catalog, Holder<Biome> biome, String starter,
            GrowthRules.Scope scope, List<Island> islands, List<Route> routes) {
        if (scope == GrowthRules.Scope.STATIC || islands.isEmpty() || islands.size() > 15)
            throw new IllegalArgumentException("Add up to 15 resource islands and choose shared, player or team progression.");
        var byId = new TreeMap<String, IslandCatalog.Entry>();
        catalog.entries().forEach(entry -> byId.put(entry.id(), entry));
        var positions = new TreeMap<Cell, IslandCatalog.Entry>();
        positions.put(Cell.ORIGIN, entry(byId, starter));
        var assignments = new ArrayList<CellWorldProfile.Assignment>();
        var goals = new ArrayList<GrowthRules.Goal>();
        String previous = "";
        for (var island : islands) {
            var template = entry(byId, island.type());
            if (positions.putIfAbsent(island.cell(), template) != null)
                throw new IllegalArgumentException("Two islands use cell " + island.cell().key() + ".");
            assignments.add(new CellWorldProfile.Assignment(island.cell(), island.type()));
            String id = "island_" + (goals.size() + 1);
            goals.add(new GrowthRules.Goal(id, "Open " + template.title(), GrowthRules.Trigger.ADVANCEMENT,
                    island.unlock(), previous.isEmpty() ? List.of() : List.of(previous), false, List.of(island.cell()), 0));
            previous = id;
        }
        var terrain = new LayeredProfile(Blocks.STONE.defaultBlockState(),
                List.of(new LayeredProfile.Layer(Blocks.GRASS_BLOCK.defaultBlockState(), 1)),
                new TerrainShape(catalog.originY(), 0), List.of());
        var tiles = positions.values().stream().distinct().map(entry -> new CellWorldProfile.Tile(entry.id(),
                entry.title(), entry.id().equals(starter) ? 1 : 0, biome, CellWorldProfile.Kind.ISLAND,
                terrain, ContentProfile.EMPTY, Optional.of(entry.build()))).toList();
        int span = tiles.stream().map(CellWorldProfile.Tile::template).map(Optional::orElseThrow)
                .mapToInt(build -> Math.max(build.size().getX(), build.size().getZ())).max().orElseThrow();
        var layout = new CellLayout(CellLayout.Shape.SQUARE, Math.max(16, (span + 3) / 4 * 4), 0, 0);
        var bridges = new ArrayList<CellCampaign.Connection>();
        var portals = new ArrayList<CellCampaign.Portal>();
        var names = new HashSet<String>();
        for (var route : routes) {
            if (!names.add(route.id()) || !validEndpoint(positions, route.from(), route.departure())
                    || !validEndpoint(positions, route.to(), route.arrival())) {
                throw new IllegalArgumentException("Route " + route.id() + " needs distinct IDs and safe markers on assigned islands.");
            }
            if (route.portal()) portals.add(new CellCampaign.Portal(route.id(), route.from(), route.departure(), route.to(), route.arrival()));
            else bridges.add(new CellCampaign.Connection(route.id(), route.from(), route.to(), "bridge", catalog.originY(),
                    1, Blocks.OAK_PLANKS.defaultBlockState(), route.departure(), route.arrival()));
        }
        checkRoutes(goals, routes);
        var rules = new GrowthRules(scope, 15, Math.max(1, Math.min(64, catalog.personalSlots())), 4096, true, goals);
        return new CellWorldProfile(layout, 0, starter, tiles, assignments, Blocks.STONE.defaultBlockState(), false,
                rules, Optional.of(CellCampaign.EMPTY.withConnections(bridges).withPortals(portals))).validate().getOrThrow();
    }

    private static void checkRoutes(List<GrowthRules.Goal> goals, List<Route> routes) {
        var opened = new HashSet<Cell>();
        opened.add(Cell.ORIGIN);
        for (var goal : goals) {
            opened.addAll(goal.targets());
            var reached = new HashSet<Cell>();
            reached.add(Cell.ORIGIN);
            boolean changed;
            do {
                changed = false;
                for (var route : routes)
                    if (opened.contains(route.from()) && opened.contains(route.to())) {
                        if (reached.contains(route.from())) changed |= reached.add(route.to());
                        if (reached.contains(route.to())) changed |= reached.add(route.from());
                    }
            } while (changed);
            if (!reached.containsAll(opened)) throw new IllegalArgumentException("Add a route from the starter to " + goal.targets().getFirst().key() + " at its unlock stage.");
        }
    }

    private static IslandCatalog.Entry entry(Map<String, IslandCatalog.Entry> entries, String id) {
        IslandCatalog.Entry entry = entries.get(id);
        if (entry == null) throw new IllegalArgumentException("Unknown island type " + id);
        return entry;
    }

    private static boolean validEndpoint(Map<Cell, IslandCatalog.Entry> positions, Cell cell, String marker) {
        return positions.containsKey(cell) && com.gwsheridan.worldsunwritten.structure.IslandReview
                .hasSafeMarker(positions.get(cell).build(), marker);
    }
}
