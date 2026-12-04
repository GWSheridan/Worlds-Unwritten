package com.gwsheridan.worldsunwritten.cells;

import java.util.*;

/** Read-only graph evaluation for authoring and player explanations. */
public final class ProgressionGraph {
    private ProgressionGraph() {}

    public static List<List<GrowthRules.Goal>> layers(GrowthRules rules) {
        rules.validate().getOrThrow();
        var done = new HashSet<String>();
        var result = new ArrayList<List<GrowthRules.Goal>>();
        while (done.size() < rules.goals().size()) {
            var row =
                    rules.goals().stream()
                            .filter(g -> !done.contains(g.id()) && done.containsAll(g.requires()))
                            .toList();
            if (row.isEmpty()) throw new IllegalArgumentException("Unreachable objective graph.");
            result.add(row);
            row.forEach(g -> done.add(g.id()));
        }
        return List.copyOf(result);
    }

    public static Set<String> simulate(GrowthRules rules, Set<String> observed) {
        requireOneChoice(rules, observed);
        var done = new TreeSet<String>();
        boolean changed;
        do {
            changed = false;
            for (var g : rules.goals())
                if (observed.contains(g.id()) && !done.contains(g.id()) && g.prerequisites(done)) {
                    done.add(g.id());
                    changed = true;
                }
        } while (changed);
        return Collections.unmodifiableSet(done);
    }

    public static void requireOneChoice(GrowthRules rules, Collection<String> selected) {
        var groups = new HashSet<String>();
        for (var goal : rules.goals()) {
            if (goal.trigger() == GrowthRules.Trigger.BRANCH_CHOICE && selected.contains(goal.id())
                    && !groups.add(goal.branchGroup())) {
                throw new IllegalArgumentException("Choose only one route in " + goal.branchGroup() + ".");
            }
        }
    }

    public static boolean branchAvailable(GrowthRules rules, GrowthRules.Goal option, Set<String> completed) {
        return option.trigger() == GrowthRules.Trigger.BRANCH_CHOICE && option.prerequisites(completed)
                && rules.goals().stream().noneMatch(goal -> completed.contains(goal.id())
                        && goal.branchGroup().equals(option.branchGroup()));
    }

    public static String reason(GrowthRules.Goal goal, Set<String> done) {
        if (done.contains(goal.id())) return "Completed";
        if (!goal.prerequisites(done))
            return "Requires "
                    + (goal.any() ? "any of: " : "all of: ")
                    + String.join(", ", goal.requires());
        return "Ready: " + goal.trigger().getSerializedName() + " " + goal.source();
    }
}
