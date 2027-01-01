package dev.skyblockoptimizer;

import java.util.*;

/**
 * Bounded buy and craft search. Every alternative gets an independent copy of the
 * same inventory and price cursors. Keep the original whole route as a fallback.
 */
public final class Procurement {
    public record Plan(
            boolean complete,
            double cost,
            Map<String, Double> purchases,
            Map<String, Double> crafts,
            Map<String, Double> leftovers,
            Map<String, Double> usedOwned,
            List<String> issues) {}

    private final Core.Facts facts;
    private final Core.Market market;
    private int visits;
    private final Map<String, List<String>> variants = new HashMap<>();
    private boolean trySplits;

    public Procurement(Core.Facts facts, Core.Market market) {
        this.facts = facts;
        this.market = market;
        for (var key : new TreeSet<>(facts.recipes().keySet())) {
            var recipe = facts.recipes().get(key);
            if (!recipe.output().contains("_GENERATOR_") && !recipe.inputs().isEmpty())
                variants.computeIfAbsent(recipe.output(), k -> new ArrayList<>()).add(key);
        }
    }

    private static final class Ledger {
        double cost;
        Map<String, Double> used = new LinkedHashMap<>(),
                crafts = new LinkedHashMap<>(),
                stock = new LinkedHashMap<>(),
                ownedRemaining = new LinkedHashMap<>();

        Ledger copy() {
            var c = new Ledger();
            c.cost = cost;
            c.used.putAll(used);
            c.crafts.putAll(crafts);
            c.stock.putAll(stock);
            c.ownedRemaining.putAll(ownedRemaining);
            return c;
        }
    }

    public Plan plan(Map<String, Double> inputs) {
        return plan(inputs, Map.of());
    }

    /**
     * Minimise additional cash outlay. Report owned consumption separately; it is not free profit.
     */
    public Plan plan(Map<String, Double> inputs, Map<String, Double> owned) {
        trySplits = false;
        Plan whole = solve(inputs, owned, false, false);
        trySplits = true;
        Plan best = cheaper(whole, solve(inputs, owned, false, false));
        // An earlier flexible item can consume the only cheap stock needed by a later one.
        if (inputs.size() > 1) best = cheaper(best, solve(inputs, owned, false, true));
        return best;
    }

    /** Prorate ingredients and batch yields for valuation only. Never use as a shopping list. */
    Plan consumed(Map<String, Double> inputs) {
        trySplits = false;
        Plan whole = solve(inputs, Map.of(), true, false);
        trySplits = true;
        Plan best = cheaper(whole, solve(inputs, Map.of(), true, false));
        if (inputs.size() > 1) best = cheaper(best, solve(inputs, Map.of(), true, true));
        return best;
    }

    private static Plan cheaper(Plan a, Plan b) {
        if (!b.complete()) return a;
        return !a.complete() || b.cost() + 1e-7 < a.cost() ? b : a;
    }

    private Plan solve(
            Map<String, Double> inputs,
            Map<String, Double> owned,
            boolean prorate,
            boolean reverse) {
        visits = 0;
        var state = new Ledger();
        owned.forEach(
                (id, n) -> {
                    Core.range(n, 0, 1e12, "Owned amount");
                    if (n != Math.floor(n))
                        throw new IllegalArgumentException("Owned items must be whole");
                });
        state.stock.putAll(owned);
        state.ownedRemaining.putAll(owned);
        var issues = new ArrayList<String>();
        var roots = inputs.keySet().stream().sorted().toList();
        for (var id : reverse ? roots.reversed() : roots) {
            Core.range(inputs.get(id), 0, 1e12, "Supply quantity");
            var next = acquire(id, inputs.get(id), state, new HashSet<>(), prorate, trySplits);
            if (next == null) issues.add("Not enough priced supply: " + facts.name(id));
            else state = next;
        }
        if (visits > 12000) issues.add("Recipe search limit reached");
        var usedOwned = new LinkedHashMap<String, Double>();
        for (String id : owned.keySet()) {
            double n = owned.get(id) - state.ownedRemaining.getOrDefault(id, 0d);
            if (n > 0) usedOwned.put(id, n);
        }
        return new Plan(
                issues.isEmpty(),
                state.cost,
                Map.copyOf(state.used),
                Map.copyOf(state.crafts),
                Map.copyOf(state.stock),
                Map.copyOf(usedOwned),
                List.copyOf(issues));
    }

    private Ledger acquire(
            String id,
            double quantity,
            Ledger base,
            Set<String> path,
            boolean prorate,
            boolean split) {
        if (++visits > 12000 || path.size() > 8 || path.contains(id)) return null;
        var start = base.copy();
        double usedStock = Math.min(quantity, start.stock.getOrDefault(id, 0d));
        start.stock.merge(id, -usedStock, Double::sum);
        start.ownedRemaining.computeIfPresent(
                id, (key, value) -> value - Math.min(value, usedStock));
        quantity -= usedStock;
        if (quantity <= 0) return start;
        var best = buy(id, quantity, start, prorate);
        var keys = variants.getOrDefault(id, List.of());
        if (keys.isEmpty()) return best;
        var nextPath = new HashSet<>(path);
        nextPath.add(id);
        for (var key : keys) {
            if (!trySplits && !prorate && !key.equals(id)) continue;
            var r = facts.recipes().get(key);
            double count = prorate ? quantity / r.quantity() : Math.ceil(quantity / r.quantity());
            var made = make(key, count, quantity, start, nextPath, prorate, split);
            if (made != null && (best == null || made.cost < best.cost)) best = made;
            if (prorate && split && market.books().containsKey(id)) {
                // A partial charge can straddle both a finished-item price jump and
                // the last available ingredient. Fractions belong only in the burn cost.
                for (double units : portions(id, r, quantity, start)) {
                    if (visits >= 10000) break;
                    var bought = buy(id, quantity - units, start, true);
                    if (bought == null || best != null && bought.cost >= best.cost) continue;
                    var mix = make(key, units / r.quantity(), units, bought, nextPath, true, false);
                    if (mix != null && (best == null || mix.cost < best.cost)) best = mix;
                }
            }
            if (!split
                    || prorate
                    || count <= 1
                    || !market.books().containsKey(id)) continue;
            // Branch once per path. Descendants of a split can still use stock or whole recipes.
            for (long batches : candidates(id, r, quantity, count, start)) {
                if (visits >= 10000) break;
                double produced = batches * r.quantity();
                var baseBuy = buy(id, quantity - produced, start, false);
                if (baseBuy == null || best != null && baseBuy.cost >= best.cost) continue;
                var combined = make(key, batches, produced, baseBuy, nextPath, false, false);
                if (combined != null && (best == null || combined.cost < best.cost))
                    best = combined;
            }
        }
        if (split
                && !prorate
                && id.equals(SulphuricCoal.ITEM)
                && keys.contains(SulphuricCoal.LARGE)
                && keys.contains(id)
                && visits < 9000) {
            best = mixCoal(quantity, start, nextPath, best);
        }
        return best;
    }

    // Combine large batches with a plain remainder even when the Bazaar
    // has no finished coal. Both crafts draw on the same stock and buy depth.
    private Ledger mixCoal(double units, Ledger start, Set<String> path, Ledger best) {
        var large = facts.recipes().get(SulphuricCoal.LARGE);
        var plain = facts.recipes().get(SulphuricCoal.ITEM);
        double count = Math.ceil(units / large.quantity());
        if (count <= 1) return best;
        var options = candidates(SulphuricCoal.ITEM, large, units, count, start);
        for (long n : options) {
            if (visits >= 10000) break;
            double made = n * large.quantity();
            var first = make(SulphuricCoal.LARGE, n, made, start, path, false, false);
            if (first == null || best != null && first.cost >= best.cost) continue;
            double need = units - made;
            var mixed =
                    make(
                            SulphuricCoal.ITEM,
                            Math.ceil(need / plain.quantity()),
                            need,
                            first,
                            path,
                            false,
                            false);
            if (mixed != null && (best == null || mixed.cost < best.cost)) best = mixed;
        }
        return best;
    }

    private Ledger buy(String id, double quantity, Ledger start, boolean prorate) {
        var book = market.books().get(id);
        if (book == null) return null;
        double units = prorate ? quantity : Math.ceil(quantity);
        var fill = Core.fill(book.buy(), units, start.used.getOrDefault(id, 0d));
        if (!fill.complete() || fill.quantity() <= 0) return null;
        var result = start.copy();
        result.cost += fill.value();
        result.used.merge(id, units, Double::sum);
        result.stock.merge(id, units - quantity, Double::sum);
        return result;
    }

    private Ledger make(
            String key,
            double batches,
            double needed,
            Ledger base,
            Set<String> path,
            boolean prorate,
            boolean split) {
        var r = facts.recipes().get(key);
        Ledger next = base;
        for (String part : new TreeSet<>(r.inputs().keySet())) {
            next = acquire(part, batches * r.inputs().get(part), next, path, prorate, split);
            if (next == null) return null;
        }
        next.crafts.merge(key, batches, Double::sum);
        if (!prorate) next.stock.merge(r.output(), batches * r.quantity() - needed, Double::sum);
        return next;
    }

    private Set<Double> portions(String id, Core.Recipe recipe, double demand, Ledger state) {
        var points = new TreeSet<Double>();
        double filled = -state.used.getOrDefault(id, 0d);
        for (var level : market.books().get(id).buy()) {
            filled += level.quantity();
            if (filled >= demand) break;
            if (filled > 0) points.add(demand - filled);
        }
        for (var input : recipe.inputs().entrySet()) {
            var prices = market.books().get(input.getKey());
            if (prices == null) continue;
            double left = -state.used.getOrDefault(input.getKey(), 0d);
            for (var level : prices.buy()) {
                left += level.quantity();
                double units = left / input.getValue() * recipe.quantity();
                if (units >= demand) break;
                if (units > 0) points.add(units);
            }
        }
        return points;
    }

    /** Check every small split, otherwise test both sides of each marginal price change. */
    private Set<Long> candidates(
            String id, Core.Recipe r, double demand, double count, Ledger state) {
        var choices = new TreeSet<Long>();
        if (count <= 48) {
            for (long n = 1; n < count; n++) choices.add(n);
            return choices;
        }
        choices.add(1L);
        choices.add((long) count - 1);

        double capacity = -state.used.getOrDefault(id, 0d);
        var finished = market.books().get(id);
        if (finished != null)
            for (var level : finished.buy()) {
                capacity += level.quantity();
                near(choices, (demand - capacity) / r.quantity(), count);
            }
        for (var entry : r.inputs().entrySet()) {
            String input = entry.getKey();
            double stock = state.stock.getOrDefault(input, 0d);
            near(choices, stock / entry.getValue(), count);
            var book = market.books().get(input);
            if (book == null) continue;
            double capacityIn = stock - state.used.getOrDefault(input, 0d);
            for (var level : book.buy()) {
                capacityIn += level.quantity();
                near(choices, capacityIn / entry.getValue(), count);
            }
        }
        return choices;
    }

    private static void near(Set<Long> choices, double point, double limit) {
        long floor = (long) Math.floor(point);
        for (long n : new long[] {floor - 1, floor, floor + 1})
            if (n > 0 && n < limit) choices.add(n);
    }
}
