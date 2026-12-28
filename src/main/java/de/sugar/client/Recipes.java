package de.sugar.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Rechnet Crafting-Zutaten bis zu den Grundmaterialien aus. */
public final class Recipes {
    private record Recipe(int output, Map<String, Integer> in) {}

    private static final Map<String, Recipe> ALL = new LinkedHashMap<>();
    public static final List<String> CHOICES = new ArrayList<>();

    private static void r(boolean choice, String name, int output, Object... in) {
        Map<String, Integer> map = new LinkedHashMap<>();
        for (int i = 0; i < in.length; i += 2) map.put((String) in[i], (Integer) in[i + 1]);
        ALL.put(name, new Recipe(output, map));
        if (choice) CHOICES.add(name);
    }

    static {
        r(true, "End-Kristall", 1, "Glas", 7, "Enderauge", 1, "Ghasttraene", 1);
        r(true, "Seelenanker", 1, "Weinender Obsidian", 6, "Glowstone", 3);
        r(true, "TNT", 1, "Schwarzpulver", 5, "Sand", 4);
        r(true, "Goldapfel", 1, "Goldbarren", 8, "Apfel", 1);
        r(true, "Goldene Karotte", 1, "Goldklumpen", 8, "Karotte", 1);
        r(true, "Amboss", 1, "Eisenblock", 3, "Eisenbarren", 4);
        r(true, "Trichter", 1, "Eisenbarren", 5, "Truhe", 1);
        r(true, "Shulkerkiste", 1, "Shulkerschale", 2, "Truhe", 1);
        r(true, "Endertruhe", 1, "Obsidian", 8, "Enderauge", 1);
        r(true, "Leuchtfeuer", 1, "Glas", 5, "Obsidian", 3, "Netherstern", 1);
        r(true, "Kolben", 1, "Bretter", 3, "Bruchstein", 4, "Eisenbarren", 1, "Redstone", 1);
        r(true, "Klebriger Kolben", 1, "Kolben", 1, "Schleimball", 1);
        r(true, "Beobachter", 1, "Bruchstein", 6, "Redstone", 2, "Netherquarz", 1);
        r(true, "Zaubertisch", 1, "Obsidian", 4, "Diamant", 2, "Buch", 1);
        r(true, "Netheritbarren", 1, "Netheritplatte", 4, "Goldbarren", 4);
        r(false, "Enderauge", 1, "Enderperle", 1, "Lohenstaub", 1);
        r(false, "Lohenstaub", 2, "Lohenrute", 1);
        r(false, "Glas", 1, "Sand", 1);
        r(false, "Glowstone", 1, "Glowstonestaub", 4);
        r(false, "Eisenblock", 1, "Eisenbarren", 9);
        r(false, "Goldklumpen", 9, "Goldbarren", 1);
        r(false, "Truhe", 1, "Bretter", 8);
        r(false, "Bretter", 4, "Holzstamm", 1);
        r(false, "Buch", 1, "Papier", 3, "Leder", 1);
        r(false, "Papier", 3, "Zuckerrohr", 3);
    }

    public static List<String> solve(String item, int amount) {
        Map<String, Integer> raw = new LinkedHashMap<>();
        Map<String, Integer> spare = new LinkedHashMap<>();
        need(item, amount, raw, spare);
        List<String> out = new ArrayList<>();
        raw.forEach((name, n) -> out.add(n + " x " + name
                + (n >= 64 ? "  (" + n / 64 + " Stacks + " + n % 64 + ")" : "")));
        return out;
    }

    private static void need(String item, int amount, Map<String, Integer> raw, Map<String, Integer> spare) {
        Recipe recipe = ALL.get(item);
        if (recipe == null) {
            raw.merge(item, amount, Integer::sum);
            return;
        }
        int left = spare.getOrDefault(item, 0);
        int used = Math.min(left, amount);
        amount -= used;
        int crafts = (amount + recipe.output() - 1) / recipe.output();
        spare.put(item, left - used + crafts * recipe.output() - amount);
        if (crafts > 0) recipe.in().forEach((name, n) -> need(name, n * crafts, raw, spare));
    }
}
