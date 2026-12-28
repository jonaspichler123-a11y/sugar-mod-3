package de.sugar.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Rechnet mit allen Crafting-Rezepten aus dem Spiel bis zu den Grundmaterialien. */
public final class Recipes {
    private record Recipe(boolean primary, int output, Map<String, Integer> in) {}

    /** Werden nie weiter zerlegt, sonst dreht sich die Rechnung im Kreis */
    private static final Set<String> BASE = Set.of("iron_ingot", "gold_ingot", "copper_ingot", "diamond",
            "emerald", "redstone", "lapis_lazuli", "coal", "wheat", "slime_ball", "bone_meal", "string",
            "quartz", "resin_clump", "dried_kelp");

    private static Map<String, Recipe> all;

    private static Map<String, Recipe> all() {
        if (all != null) return all;
        all = new TreeMap<>();
        var pack = ServerPacksSource.createVanillaPackSource();
        pack.listResources(PackType.SERVER_DATA, "minecraft", "recipe", (id, supplier) -> {
            try (Reader reader = new InputStreamReader(supplier.get(), StandardCharsets.UTF_8)) {
                read(id.getPath(), JsonParser.parseReader(reader).getAsJsonObject());
            } catch (Exception e) {
                SugarClient.LOG.debug("Rezept {} übersprungen", id, e);
            }
        });
        return all;
    }

    private static void read(String path, JsonObject json) {
        String type = json.get("type").getAsString();
        Map<String, Integer> in = new LinkedHashMap<>();
        if (type.equals("minecraft:crafting_shaped")) {
            JsonObject key = json.getAsJsonObject("key");
            for (JsonElement row : json.getAsJsonArray("pattern")) {
                for (char symbol : row.getAsString().toCharArray()) {
                    if (symbol != ' ') in.merge(ingredient(key.get(String.valueOf(symbol))), 1, Integer::sum);
                }
            }
        } else if (type.equals("minecraft:crafting_shapeless")) {
            for (JsonElement element : json.getAsJsonArray("ingredients")) {
                in.merge(ingredient(element), 1, Integer::sum);
            }
        } else {
            return;
        }
        JsonObject result = json.getAsJsonObject("result");
        String item = plain(result.get("id").getAsString());
        int count = result.has("count") ? result.get("count").getAsInt() : 1;
        boolean primary = path.endsWith("/" + item + ".json");
        Recipe old = all.get(item);
        if (old == null || (primary && !old.primary())) all.put(item, new Recipe(primary, count, in));
    }

    private static String ingredient(JsonElement element) {
        if (element.isJsonArray()) element = element.getAsJsonArray().get(0);
        String id = element.getAsString();
        if (!id.startsWith("#")) return plain(id);
        String tag = plain(id.substring(1));
        if (tag.equals("planks")) return "oak_planks";
        if (tag.equals("oak_logs") || tag.equals("logs")) return "oak_log";
        if (tag.startsWith("stone_")) return "cobblestone";
        if (tag.equals("wooden_slabs")) return "oak_slab";
        return "#" + tag;
    }

    private static String plain(String id) {
        return id.replace("#minecraft:", "").replace("minecraft:", "");
    }

    /** Name in der Sprache des Spiels */
    public static String name(String id) {
        if (id.startsWith("#")) return "Beliebig: " + id.substring(1).replace('_', ' ');
        return new ItemStack(item(id)).getHoverName().getString();
    }

    public static Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id.startsWith("#") ? "air" : id));
    }

    public static List<String> search(String text) {
        String query = text.toLowerCase(Locale.ROOT).trim();
        List<String> found = new ArrayList<>();
        if (query.isEmpty()) return found;
        for (String id : all().keySet()) {
            if (name(id).toLowerCase(Locale.ROOT).contains(query) || id.replace('_', ' ').contains(query)) {
                found.add(id);
            }
        }
        // Beste Treffer zuerst: kurze Namen
        found.sort((a, b) -> name(a).length() - name(b).length());
        return found;
    }

    public static List<String> solve(String id, int amount) {
        Map<String, Integer> raw = new LinkedHashMap<>();
        need(id, amount, raw, new LinkedHashMap<>(), new HashSet<>());
        List<String> out = new ArrayList<>();
        raw.forEach((item, n) -> out.add(n + " x " + name(item)
                + (n >= 64 ? "  (" + n / 64 + " Stacks + " + n % 64 + ")" : "")));
        return out;
    }

    private static void need(String id, int amount, Map<String, Integer> raw, Map<String, Integer> spare,
                             Set<String> path) {
        Recipe recipe = all().get(id);
        if (recipe == null || (!path.isEmpty() && (BASE.contains(id) || path.contains(id)))) {
            raw.merge(id, amount, Integer::sum);
            return;
        }
        int left = spare.getOrDefault(id, 0);
        int used = Math.min(left, amount);
        amount -= used;
        int crafts = (amount + recipe.output() - 1) / recipe.output();
        spare.put(id, left - used + crafts * recipe.output() - amount);
        if (crafts == 0) return;
        path.add(id);
        recipe.in().forEach((item, n) -> need(item, n * crafts, raw, spare, path));
        path.remove(id);
    }
}
