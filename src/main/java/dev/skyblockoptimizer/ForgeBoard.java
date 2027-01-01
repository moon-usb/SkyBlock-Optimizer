package dev.skyblockoptimizer;

import java.util.*;
import static dev.skyblockoptimizer.PublicTools.*;

/** Serial, one-slot Forge routes. Pool repeated materials before walking the order book. */
final class ForgeBoard {
    static final Workshop.Data DATA = Workshop.load("plates", Workshop.Data.class);

    private static String name(String key) {
        var item = DATA.items().get(key);
        return key.equals("SKYBLOCK_COIN") ? "Coins" : item == null ? Core.title(key) : item.name();
    }

    record Route(Map<String,Long> buy, Map<String,Long> batches, long seconds) {}

    // Expand the dependency graph once. Visit parents before their shared children so
    // a multi-output job is rounded up only once, even when several stages need it.
    private static void visit(String id, boolean layers, Set<String> open, Set<String> done) {
        if (done.contains(id)) return;
        if (!open.add(id)) throw new IllegalArgumentException("Cyclic recipe " + id);
        if (layers) for (String child : new TreeSet<>(DATA.forge().get(id).inputs().keySet())) {
            var part = DATA.forge().get(child);
            if (part != null && part.seconds() > 0) visit(child, true, open, done);
        }
        open.remove(id);
        done.add(id);
    }

    static Route route(String id, boolean layers) {
        var order = new LinkedHashSet<String>();
        visit(id, layers, new HashSet<>(), order);
        var buy = new TreeMap<String,Long>();
        var jobs = new LinkedHashMap<String,Long>();
        buy.put(id, (long) Math.max(1, DATA.forge().get(id).yieldCount()));
        long seconds = 0;
        for (String key : order.reversed()) {
            var recipe = DATA.forge().get(key);
            long total = buy.remove(key);
            long n = Math.ceilDiv(total, Math.max(1, recipe.yieldCount()));
            jobs.putFirst(key, n);
            seconds = Math.addExact(seconds, Math.multiplyExact(n, recipe.seconds()));
            recipe.inputs().forEach((part, qty) -> buy.merge(part, Math.multiplyExact(n, qty), Math::addExact));
        }
        return new Route(buy, jobs, seconds);
    }

    static List<Entry> all(Core.Market market, List<String> filters) {
        boolean hourly = filters.get(0).equals("Hourly");
        boolean layers = filters.get(1).equals("Forge layers");
        String limit = filters.get(2);
        long max = limit.equals("Any") ? Long.MAX_VALUE : 3600L * Integer.parseInt(limit.substring(0, limit.length()-1));
        var rows = new ArrayList<Entry>();
        DATA.forge().forEach((key, recipe) -> {
            if (recipe.seconds() <= 0) return;
            var route = route(key, layers);
            if (route.seconds > max) return;
            var output = DATA.items().get(key);
            boolean bound = output != null && output.bound();
            Double sale = bound ? null : price(market, key, Math.max(1,recipe.yieldCount()), false);
            boolean complete = market != null;
            double cost = 0;
            var materials = new StringBuilder();
            for (var part : route.buy.entrySet()) {
                Double value = price(market, part.getKey(), part.getValue(), true);
                if (value == null) complete = false;
                else cost += value;
                materials.append(dec(part.getValue())).append("  ").append(name(part.getKey()))
                        .append("    ").append(coins(value)).append("\n");
            }
            Double profit = complete && sale != null ? sale - cost : null;
            Double perHour = profit == null ? null : profit * 3600 / route.seconds;
            Double rank = hourly ? perHour : profit;
            String reason = market == null ? "Waiting for Bazaar prices" : bound ? "Bound output"
                    : sale == null ? "No instant sale" : "Missing input prices";
            var detail = new StringBuilder();
            detail.append(profit == null ? reason : coins(profit)+" profit  ·  "+coins(perHour)+" per hour");
            detail.append("\nTime    ").append(time(route.seconds)).append(" in one slot\n")
                    .append("Materials    ").append(coins(complete ? cost : null)).append("\n")
                    .append("After sale fee    ").append(coins(sale)).append("\n\nBuy first\n").append(materials)
                    .append("\nForge in order\n");
            int stage = 0;
            for (var job : route.batches.entrySet()) {
                detail.append(++stage).append(".  ").append(job.getValue()).append(" × ").append(name(job.getKey()))
                        .append("    ").append(time(job.getValue() * DATA.forge().get(job.getKey()).seconds())).append("\n");
            }
            detail.append("\nBase times. Check unlocks first. Instant trades include a 1.25% sale fee. Missing or thin markets stay unranked.");
            rows.add(new Entry(key, name(key),
                    time(route.seconds)+"  ·  "+(profit == null ? reason : layers ? "Forge parts" : "Buy parts"),
                    profit == null ? "Recipe" : coins(rank), "", detail.toString(),
                    rank == null ? Double.NEGATIVE_INFINITY : rank));
        });
        rows.sort(filters.get(0).equals("Name") ? BY_NAME : BY_GAIN);
        return List.copyOf(rows);
    }
}
