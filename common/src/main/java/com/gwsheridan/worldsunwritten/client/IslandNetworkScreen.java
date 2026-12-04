package com.gwsheridan.worldsunwritten.client;

import com.gwsheridan.worldsunwritten.api.CellLayout.Cell;
import com.gwsheridan.worldsunwritten.cells.CellWorldProfile;
import com.gwsheridan.worldsunwritten.cells.GrowthRules;
import com.gwsheridan.worldsunwritten.cells.IslandNetworks;
import com.gwsheridan.worldsunwritten.config.IslandCatalog;
import com.gwsheridan.worldsunwritten.worldgen.SkyblockGenerator;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;

final class IslandNetworkScreen {
    private IslandNetworkScreen() {}

    static Screen edit(Screen parent, SkyblockGenerator source, IslandCatalog.Entry starter,
            IslandCatalog.Entry resource, long seed, Consumer<CellWorldProfile> apply) {
        var catalog = source.catalog();
        var fields = List.of(new StudioFormScreen.Field("Starter island ID", starter.id()),
                new StudioFormScreen.Field("Ownership (shared, player, team)", catalog.teams() ? "team" : "player"),
                new StudioFormScreen.Field("Islands (type@cell@advancement)", resource.id() + "@1,0@minecraft:story/root"),
                new StudioFormScreen.Field("Routes (id@cell@marker@cell@marker@kind)",
                        "resource@0,0@" + starter.build().spawnMarker() + "@1,0@" + resource.build().spawnMarker() + "@portal"));
        return new StudioFormScreen(parent, "Plan linked islands",
                "Use catalog IDs and q,r coordinates. Separate entries with spaces. Routes use bridge or portal. Islands unlock in the listed order.",
                fields, values -> {
                    build(source, values);
                    return "";
                }, values -> {
                    var profile = build(source, values);
                    var client = net.minecraft.client.Minecraft.getInstance();
                    client.gui.setScreen(new StudioChoiceScreen(parent, "Review island network",
                            List.of("Preview the layout", "Inspect routes and unlocks", "Apply network to this draft"), choice -> {
                                if (choice.equals("Preview the layout")) {
                                    client.gui.setScreen(new CellCanvasScreen(parent, profile, seed, ignored -> {}));
                                } else if (choice.equals("Inspect routes and unlocks")) {
                                    var rows = new java.util.ArrayList<String>();
                                    rows.add("Starter " + profile.start() + " at 0,0");
                                    profile.growth().goals().forEach(goal -> rows.add(goal.title() + " · " + goal.targets().getFirst().key() + " · " + goal.source()));
                                    var campaign = profile.campaign().orElseThrow();
                                    campaign.portals().forEach(link -> rows.add(link.id() + " · portal · " + link.from().key() + " to " + link.to().key()));
                                    campaign.connections().forEach(link -> rows.add(link.id() + " · bridge · " + link.from().key() + " to " + link.to().key()));
                                    client.gui.setScreen(new StudioReportScreen(parent, "Island network layout", rows));
                                } else apply.accept(profile);
                            }));
                });
    }

    private static CellWorldProfile build(SkyblockGenerator source, List<String> values) {
        var scope = GrowthRules.Scope.valueOf(values.get(1).strip().toUpperCase(Locale.ROOT));
        var islands = tokens(values.get(2)).stream().map(value -> {
            var parts = value.split("@", -1);
            if (parts.length != 3) throw new IllegalArgumentException("Use type@q,r@advancement for each resource island.");
            return new IslandNetworks.Island(parts[0], Cell.parse(parts[1]), Identifier.parse(parts[2]));
        }).toList();
        var routes = tokens(values.get(3)).stream().map(value -> {
            var parts = value.split("@", -1);
            if (parts.length != 6 || !List.of("bridge", "portal").contains(parts[5]))
                throw new IllegalArgumentException("Use id@q,r@departure@q,r@arrival@bridge or @portal.");
            return new IslandNetworks.Route(parts[0], Cell.parse(parts[1]), parts[2], Cell.parse(parts[3]), parts[4], parts[5].equals("portal"));
        }).toList();
        return IslandNetworks.create(source.catalog(), source.biome(), values.getFirst().strip(), scope, islands, routes);
    }

    private static List<String> tokens(String value) {
        return Arrays.stream(value.strip().split("\\s+")).filter(part -> !part.isBlank()).toList();
    }
}
