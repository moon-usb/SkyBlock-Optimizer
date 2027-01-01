package dev.skyblockoptimizer;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Finite-depth optimizer for the Ember Ledger catalog. All amounts in coins, time in hours. */
final class Workshop {
    record Item(
            String name,
            String tier,
            String category,
            String requirement,
            double npc,
            int limit,
            boolean bound) {}

    record Recipe(int seconds, Map<String, Integer> inputs, int yieldCount) {}

    record Data(
            Map<String, Item> items,
            Map<String, Recipe> forge,
            Map<String, List<Recipe>> crafts,
            Set<String> auction,
            Map<String, double[]> pace,
            List<String> days,
            Map<String, double[][]> history) {}

    static <T> T load(String name, Class<T> type) {
        try (var in =
                        Workshop.class.getResourceAsStream(
                                "/assets/skyblock_optimizer/" + name + ".json");
                var reader =
                        new InputStreamReader(Objects.requireNonNull(in), StandardCharsets.UTF_8)) {
            return Core.JSON.fromJson(reader, type);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

}
