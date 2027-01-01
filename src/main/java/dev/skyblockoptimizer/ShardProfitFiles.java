package dev.skyblockoptimizer;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import static dev.skyblockoptimizer.ShardPlanner.*;

/**
 * Read-only support for Shard Profits 0.1.7 by FrostingShadow. Only the two data
 * files are relevant. No class loading, executable imports or external prices.
 */
final class ShardProfitFiles {
    private ShardProfitFiles() {}

    private static final int MAX_BYTES = 512 * 1024, MAX_ROWS = 512;

    record Library(List<Route> routes, int skipped, boolean found) {
        Library {
            routes = List.copyOf(routes);
        }
    }

    /** Imported ingredient rates describe separate grinds, so their times add. */
    record Route(
            String output,
            double perHour,
            int yield,
            Map<String, Integer> farm,
            Map<String, Integer> buy,
            Map<String, Double> rates) {
        Route {
            farm = Map.copyOf(farm);
            buy = Map.copyOf(buy);
            rates = Map.copyOf(rates);
        }

        boolean recipe() {
            return !farm.isEmpty();
        }

        String missing() {
            for (String id : new TreeSet<>(farm.keySet())) if (!rates.containsKey(id)) return id;
            return "";
        }

        long batches() {
            double hours = 0;
            for (var entry : farm.entrySet()) {
                Double rate = rates.get(entry.getKey());
                if (rate == null) return 0;
                hours += entry.getValue() / rate;
            }
            return hours > 0 ? (long) Math.floor(1d / hours + 1e-9) : 0;
        }

        double quantity() {
            return recipe() ? batches() * yield : perHour;
        }

        ShardGrinds.Quote hourly(Core.Market market, double fee, long now) {
            if (!missing().isEmpty()) return ShardGrinds.Quote.missing("Need rate");
            if (quantity() <= 0) return ShardGrinds.Quote.missing("Over an hour");
            var required = new TreeMap<String, Double>();
            long crafts = batches();
            buy.forEach((k, n) -> required.put(k, (double) n * crafts));
            return ShardGrinds.price(Map.of(output, quantity()), required, market, fee, now);
        }

        /** Compare the exact input batch with selling those farmed pieces directly. */
        ShardGrinds.Quote raw(Core.Market market, double fee, long now) {
            if (!recipe() || batches() <= 0) return ShardGrinds.Quote.missing("No batch");
            var stack = new TreeMap<String, Double>();
            long crafts = batches();
            farm.forEach((k, n) -> stack.put(k, (double) n * crafts));
            return ShardGrinds.price(stack, Map.of(), market, fee, now);
        }
    }

    // Read on the background worker once per visit to Saved runs. Unknown or edited
    // records must never replace the player's measured catches or corrupt their profile.
    static Library load(Path config) {
        var root = config.resolve("ShardProfits");
        var rates = new LinkedHashMap<String, Double>();
        var routes = new ArrayList<Route>();
        if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS)) return new Library(routes, 0, false);
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS))
            return new Library(routes, 1, true);
        int errors = 0;
        var invalidRates = new HashSet<String>();
        try {
            for (var item : rows(root.resolve("shard_grind_rates.json"))) {
                try {
                    var row = item.getAsJsonObject();
                    String key = id(row);
                    double r = number(row, "perHour");
                    Double prior = rates.putIfAbsent(key, r);
                    if (prior != null && prior.doubleValue() != r) {
                        invalidRates.add(key);
                        throw new IllegalArgumentException();
                    }
                } catch (RuntimeException ignored) {
                    errors++;
                }
            }
        } catch (IOException | RuntimeException ignored) {
            errors++;
        }
        invalidRates.forEach(rates::remove);
        var seen = new HashSet<String>();
        try {
            for (var item : rows(root.resolve("shard_entries.json"))) {
                try {
                    var row = item.getAsJsonObject();
                    String key = id(row);
                    JsonObject recipe =
                            row.has("recipe") && !row.get("recipe").isJsonNull()
                                    ? row.getAsJsonObject("recipe")
                                    : new JsonObject();
                    var farm = inputs(recipe, "grind_shards");
                    var buy = inputs(recipe, "buy_shards");
                    if (farm.isEmpty() && buy.isEmpty()) {
                        double rate = number(row, "production");
                        routes.add(new Route(key, rate, 0, Map.of(), Map.of(), Map.of()));
                        seen.add(key);
                    } else {
                        // Require a real output and a source of timed production. Buying
                        // all inputs supplies no information about how long a run lasts.
                        int yield = whole(recipe, "shards_crafted");
                        if (farm.isEmpty() || !validFusion(key, yield, farm, buy))
                            throw new IllegalArgumentException();
                        var used = new HashMap<String, Double>();
                        for (String k : farm.keySet())
                            if (rates.containsKey(k)) used.put(k, rates.get(k));
                        routes.add(new Route(key, 0, yield, farm, buy, used));
                    }
                } catch (RuntimeException ignored) {
                    errors++;
                }
            }
        } catch (IOException | RuntimeException ignored) {
            errors++;
        }
        rates.forEach(
                (k, r) -> {
                    if (!seen.contains(k))
                        routes.add(new Route(k, r, 0, Map.of(), Map.of(), Map.of()));
                });
        return new Library(routes, errors, true);
    }

    // The imported file is a plan, not a new source of truth about game recipes.
    private static boolean validFusion(
            String key, int yield, Map<String, Integer> farm, Map<String, Integer> purchases) {
        var amounts = new TreeMap<>(farm);
        purchases.forEach((k, n) -> amounts.merge(k, n, Integer::sum));
        if (amounts.size() > 2 || amounts.containsKey(key)) return false;
        for (var edge : graph().edges[ShardGrinds.shard(key)]) {
            if (edge.yield() != yield) continue;
            var left = ALL[edge.a()];
            var right = ALL[edge.b()];
            if (edge.a() == edge.b()) {
                if (amounts.size() == 1 && amounts.getOrDefault(left.key(), 0) == 2 * left.fuse())
                    return true;
            } else if (amounts.getOrDefault(left.key(), 0) == left.fuse()
                    && amounts.getOrDefault(right.key(), 0) == right.fuse()) return true;
        }
        return false;
    }

    private static JsonArray rows(Path path) throws IOException {
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return new JsonArray();
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) > MAX_BYTES)
            throw new IOException();
        try (var in = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            var b = in.readNBytes(MAX_BYTES + 1);
            if (b.length > MAX_BYTES) throw new IOException();
            var a =
                    JsonParser.parseString(new String(b, StandardCharsets.UTF_8))
                            .getAsJsonObject()
                            .getAsJsonArray("list");
            if (a == null || a.size() > MAX_ROWS) throw new IOException();
            return a;
        }
    }

    private static String id(JsonObject o) {
        var key =
                o.getAsJsonPrimitive("id")
                        .getAsString()
                        .strip()
                        .toUpperCase(Locale.ROOT)
                        .replace(' ', '_');
        if (!key.startsWith("SHARD_")) key = "SHARD_" + key;
        ShardGrinds.shard(key);
        return key;
    }

    private static double number(JsonObject o, String name) {
        var s = o.getAsJsonPrimitive(name).getAsString().strip();
        if (s.length() > 24) throw new IllegalArgumentException();
        double n = Double.parseDouble(s);
        if (!Double.isFinite(n) || n <= 0 || n > 1_000_000) throw new IllegalArgumentException();
        return n;
    }

    private static int whole(JsonObject o, String name) {
        double n = number(o, name);
        if (n != Math.floor(n) || n > 1000) throw new IllegalArgumentException();
        return (int) n;
    }

    private static Map<String, Integer> inputs(JsonObject recipe, String name) {
        if (!recipe.has(name)) return Map.of();
        var array = recipe.getAsJsonArray(name);
        if (array.size() > 8) throw new IllegalArgumentException();
        var amounts = new TreeMap<String, Integer>();
        for (var entry : array) {
            var row = entry.getAsJsonObject();
            amounts.merge(id(row), whole(row, "shards_required"), Integer::sum);
        }
        return amounts;
    }
}
