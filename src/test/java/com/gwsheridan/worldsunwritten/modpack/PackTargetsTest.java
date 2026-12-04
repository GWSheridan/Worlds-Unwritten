package com.gwsheridan.worldsunwritten.modpack;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PackTargetsTest {
    @Test
    void legacyProjectKeepsItsSelectedLoaderAndGetsDefaultChecks() {
        var project = PackTargets.CODEC.parse(JsonOps.INSTANCE,
                JsonParser.parseString("""
                        {"forge":{"version":"66.1.9","required":["sample_provider"]}}
                        """)).getOrThrow();
        assertEquals(Map.of("forge", new PackTargets.Target("66.1.9", List.of("sample_provider"), List.of())),
                project.targets());
        assertEquals(PackTargets.DEFAULT_CHECKS, project.targets().get("forge").checks());
    }

    @Test
    void sidedRequirementsAndSelectedChecksRoundTrip() {
        var target = new PackTargets.Target("0.20.1", List.of("sample_provider"), List.of("nice_to_have"),
                List.of("client_helper"), List.of("server_helper"), List.of("join", "restart"));
        var project = new PackTargets(Map.of("fabric", target));
        var encoded = PackTargets.CODEC.encodeStart(JsonOps.INSTANCE, project).getOrThrow();
        assertEquals(project, PackTargets.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow());
    }

    @Test
    void oneLoaderRoundTripsWithoutAddingOtherTargets() {
        var target = new PackTargets.Target("66.1.9", List.of("sample_provider"), List.of());
        var project = new PackTargets(Map.of("forge", target));
        var encoded = PackTargets.CODEC.encodeStart(JsonOps.INSTANCE, project).getOrThrow();
        var restored = PackTargets.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        assertEquals(Map.of("forge", target), restored.targets());
        assertThrows(IllegalArgumentException.class, () -> restored.with("forge", null));
        assertThrows(IllegalArgumentException.class, () -> new PackTargets.Target("66.1.9",
                List.of("sample_provider"), List.of("sample_provider")));
    }
}
