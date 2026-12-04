package com.gwsheridan.worldsunwritten.cells;

import com.gwsheridan.worldsunwritten.api.CellLayout.Cell;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Advisory planning for authored choices and declared resources. Live progress uses CellLedger. */
public final class CampaignRoutes {
    private static final int MAX_ROUTES = 128;

    private CampaignRoutes() {}

    public static List<String> review(CellWorldProfile profile, long seed, int territory, Set<Cell> reserved) {
        var rules = profile.growth();
        var campaign = profile.campaign().orElse(CellCampaign.EMPTY);
        var groups = new TreeMap<String, List<String>>();
        var observed = new TreeSet<String>();
        for (var goal : rules.goals()) {
            if (goal.trigger() == GrowthRules.Trigger.BRANCH_CHOICE)
                groups.computeIfAbsent(goal.branchGroup(), ignored -> new ArrayList<>()).add(goal.id());
            else observed.add(goal.id());
        }
        if (groups.isEmpty() && campaign.supplies().isEmpty()) return List.of();
        var routes = new ArrayList<List<String>>();
        enumerate(new ArrayList<>(groups.values()), 0, new ArrayList<>(), routes);
        var report = new ArrayList<String>();
        report.add("Route review · " + routes.size() + " choice combinations" + (routes.size() == MAX_ROUTES ? " · preview limit reached" : ""));
        groups.forEach((name, options) -> {
            if (options.size() < 2) report.add("Add another option to " + name + " if players should have a choice.");
        });
        var attainable = new TreeSet<String>();
        var reservedRewards = rules.reservedRewards();
        for (var route : routes) {
            var events = new TreeSet<>(observed);
            events.addAll(route);
            var done = new HashSet<String>();
            var cells = new HashSet<>(reserved);
            cells.add(Cell.ORIGIN);
            var blocked = new TreeSet<String>();
            int credits = 0;
            boolean changed;
            do {
                changed = false;
                blocked.clear();
                for (var goal : rules.goals()) {
                    if (done.contains(goal.id()) || !events.contains(goal.id()) || !goal.prerequisites(done)) continue;
                    if (!supplyAvailable(campaign, goal, cells)) {
                        blocked.add(goal.id());
                        continue;
                    }
                    done.add(goal.id());
                    cells.addAll(goal.targets());
                    credits += goal.credits();
                    changed = true;
                }
            } while (changed);
            attainable.addAll(done);
            String label = route.isEmpty() ? "Main route" : String.join(" / ", route);
            if (!blocked.isEmpty()) report.add(label + " · declared supplies stay locked before " + String.join(", ", blocked));
            var blockedChoices = route.stream().filter(id -> !done.contains(id)).toList();
            if (!blockedChoices.isEmpty()) report.add(label + " · unavailable choices " + String.join(", ", blockedChoices));
            int minimum = cells.stream().flatMap(cell -> profile.layout().neighbours(cell).stream())
                    .filter(cell -> !cells.contains(cell) && !reservedRewards.contains(cell) && profile.layout().distance(cell) <= rules.radius())
                    .mapToInt(cell -> campaign.cost(profile, seed, territory, cell)).min().orElse(0);
            if (minimum > credits) report.add(label + " · " + credits + " credits earned, cheapest further cell costs " + minimum);
        }
        rules.goals().stream().map(GrowthRules.Goal::id).filter(id -> !attainable.contains(id))
                .forEach(id -> report.add("Unreachable in the evaluated routes · " + id));
        report.add("Supply checks use declared cells and fixed rewards. Trades, external sources and optional frontier purchases need a playtest.");
        return List.copyOf(report);
    }

    private static boolean supplyAvailable(CellCampaign campaign, GrowthRules.Goal goal, Set<Cell> cells) {
        for (var delivery : campaign.deliveries()) {
            if (!delivery.goal().equals(goal.id())) continue;
            var sources = campaign.supplies().stream().filter(source -> source.item().equals(delivery.item())).toList();
            return sources.isEmpty() || sources.stream().anyMatch(source -> cells.contains(source.cell()));
        }
        return true;
    }

    private static void enumerate(List<List<String>> groups, int index, List<String> current, List<List<String>> routes) {
        if (routes.size() >= MAX_ROUTES) return;
        if (index == groups.size()) {
            routes.add(List.copyOf(current));
            return;
        }
        for (String choice : groups.get(index)) {
            current.add(choice);
            enumerate(groups, index + 1, current, routes);
            current.removeLast();
        }
    }
}
