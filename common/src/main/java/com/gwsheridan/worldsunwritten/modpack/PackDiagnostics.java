package com.gwsheridan.worldsunwritten.modpack;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.gwsheridan.worldsunwritten.platform.Platform;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;

/** Advisory resource references, separate from the required mod IDs enforced by the test kit. */
public final class PackDiagnostics {
    private static final Pattern RESOURCE = Pattern.compile("#?([a-z0-9_.-]+):[a-z0-9_./-]+(?:\\[.*])?");
    private static final Set<String> INTERNAL = Set.of("minecraft", "worldsunwritten", "worldarchitect");

    private PackDiagnostics() {}

    public record Reference(String namespace, String location, String resource) {
        @Override
        public String toString() {
            return resource + " · " + location;
        }
    }

    public static List<Reference> references(PresetStudio.Draft draft) {
        var references = new TreeMap<String, List<Reference>>();
        scan(draft.preset(), "", references);
        for (var entry : draft.templates().entrySet()) {
            if (entry.getKey().endsWith(".json")) {
                var json = com.google.gson.JsonParser.parseString(new String(entry.getValue(), StandardCharsets.UTF_8));
                scan(json, entry.getKey(), references);
            } else if (BundleFiles.templatePath(entry.getKey())) {
                scanPalette(entry.getKey(), entry.getValue(), references);
            }
        }
        return references.values().stream().flatMap(List::stream).limit(256).toList();
    }

    private static void scanPalette(String path, byte[] bytes, Map<String, List<Reference>> result) {
        try {
            var root = NbtIo.readCompressed(new ByteArrayInputStream(bytes), NbtAccounter.create(16L * 1024 * 1024));
            var palette = root.getListOrEmpty("palette");
            for (int index = 0; index < palette.size(); index++) {
                if (!(palette.get(index) instanceof CompoundTag state)) continue;
                String id = state.getStringOr("Name", state.getStringOr("id", ""));
                reference(id, path + "/palette/" + index, result);
            }
        } catch (IOException ignored) {
            // Preset validation reports unreadable templates before export.
        }
    }

    private static void scan(JsonElement value, String location, Map<String, List<Reference>> result) {
        if (value.isJsonObject()) {
            value.getAsJsonObject().entrySet().forEach(entry -> {
                String child = location + "/" + entry.getKey();
                reference(entry.getKey(), child, result);
                scan(entry.getValue(), child, result);
            });
        } else if (value.isJsonArray()) {
            var array = value.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) scan(array.get(i), location + "/" + i, result);
        } else if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
            reference(value.getAsString(), location, result);
        }
    }

    private static void reference(String id, String location, Map<String, List<Reference>> result) {
        var match = RESOURCE.matcher(id);
        if (!match.matches() || INTERNAL.contains(match.group(1))) return;
        String namespace = match.group(1);
        if (!result.containsKey(namespace) && result.size() >= 128) return;
        var entries = result.computeIfAbsent(namespace, ignored -> new ArrayList<>());
        if (entries.size() < 12 && entries.stream().noneMatch(entry -> entry.resource().equals(id)))
            entries.add(new Reference(namespace, location, id));
    }

    public static JsonObject report(PresetStudio.Draft draft, String loader, PackTargets.Target target,
            List<String> review) {
        var result = new JsonObject();
        result.addProperty("format", 1);
        result.addProperty("preset", draft.manifest().preset().toString());
        result.addProperty("release", draft.manifest().release());
        result.addProperty("loader", loader);
        result.addProperty("loader_version", target.version());
        result.add("client_required_mods", strings(target.requiredMods(loader, draft.manifest(), true)));
        result.add("server_required_mods", strings(target.requiredMods(loader, draft.manifest(), false)));
        result.add("optional_mods", strings(target.optionalMods(loader, draft.manifest())));
        result.add("checks", strings(target.checks()));
        var refs = new JsonArray();
        for (var reference : references(draft)) {
            var row = new JsonObject();
            row.addProperty("namespace", reference.namespace());
            row.addProperty("resource", reference.resource());
            row.addProperty("setting", reference.location());
            refs.add(row);
        }
        result.add("resource_references", refs);
        result.addProperty("authoring_loader", Platform.get().loaderId());
        if (loader.equals(Platform.get().loaderId())) {
            var missing = new TreeSet<>(target.requiredMods(loader, draft.manifest(), true));
            missing.removeAll(Platform.get().loadedMods().keySet());
            result.add("missing_in_authoring_client", strings(missing));
        }
        result.add("authoring_validation", strings(review));
        return result;
    }

    private static JsonArray strings(Iterable<String> values) {
        var array = new JsonArray();
        values.forEach(array::add);
        return array;
    }
}
