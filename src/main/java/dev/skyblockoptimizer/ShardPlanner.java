package dev.skyblockoptimizer;

import java.util.*;
import java.io.*;

/**
 * Coin-mode relaxation and yield rounding adapted from Campionnn/SkyShards.
 * See SKYSHARDS-LICENSE.txt. Actual purchases use aggregated order depth.
 */
final class ShardPlanner {
    static final double INF = Double.POSITIVE_INFINITY;

    record Shard(
            String code,
            String name,
            String ability,
            String rarity,
            String key,
            String attr,
            int fuse,
            boolean reptile,
            int[] levels) {
        boolean quest() {
            return code.equals("L49");
        }

        String route() {
            return "Critter Safari    Hunting 20";
        }

        String questHelp() {
            return "Find all seven bells in Critter Safari. Return to Hunter Tobias and finish the scene. "
                    + "It raises Miracle Chance to rank 10. There is no loose Rainbug shard to buy or fuse.";
        }

        int need(int current, int partial, int target) {
            if (current < 0
                    || current > levels.length
                    || target < current
                    || target > levels.length
                    || partial < 0
                    || partial >= (current == levels.length ? 1 : levels[current]))
                throw new IllegalArgumentException(
                        "Check current rank and progress toward the next one.");
            int count = 0;
            for (int i = current; i < target; i++) count += levels[i];
            return Math.max(0, count - partial);
        }
    }

    record Edge(int a, int b, int yield) {}

    static final Shard[] ALL = Workshop.load("shards", Shard[].class);
    static final Map<String, Integer> INDEX = index();

    private static Map<String, Integer> index() {
        var keys = new TreeMap<String, Integer>(String.CASE_INSENSITIVE_ORDER);
        for (int i = 0; i < ALL.length; i++)
            for (String key : List.of(ALL[i].code, ALL[i].key, ALL[i].name, ALL[i].ability))
                keys.put(key, i);
        return Collections.unmodifiableMap(keys);
    }

    static int lookup(String key) {
        return INDEX.getOrDefault(key.strip(), -1);
    }

    static final class Settings {
        String selected = "L29";
        boolean craft = true, orders, useStock = true, levels, box = true, profile = true;
        int quantity = 1, crocodile = 0, target = 10;
        double fee;
        Map<String, Integer> stock = new TreeMap<>(),
                rank = new TreeMap<>(),
                progress = new TreeMap<>();
        Map<String, Double> manual = new TreeMap<>();
        Set<String> noBuy = new TreeSet<>();

        void validate() {
            Core.range(quantity, 1, 100000, "Shard quantity");
            Core.range(crocodile, 0, 10, "Crocodile");
            Core.range(target, 1, 10, "Target rank");
            Core.range(fee, 0, 1e9, "Fusion cost");
            for (var list :
                    List.of(
                            stock.keySet(),
                            rank.keySet(),
                            progress.keySet(),
                            manual.keySet(),
                            noBuy,
                            Set.of(selected)))
                for (String k : list)
                    if (lookup(k) < 0 || !ALL[lookup(k)].code.equals(k))
                        throw new IllegalArgumentException("Unknown shard.");
            stock.values().forEach(n -> Core.range(n, 0, 1e9, "Shard stock"));
            manual.values().forEach(n -> Core.range(n, .01, 1e12, "Shard price"));
            for (var x : ALL) {
                int cur = rank.getOrDefault(x.code, 0);
                x.need(cur, progress.getOrDefault(x.code, 0), cur);
            }
        }

        void assign(Settings next) {
            selected = next.selected;
            craft = next.craft;
            orders = next.orders;
            useStock = next.useStock;
            levels = next.levels;
            box = next.box;
            profile = next.profile;
            quantity = next.quantity;
            crocodile = next.crocodile;
            target = next.target;
            fee = next.fee;
            stock = next.stock;
            rank = next.rank;
            progress = next.progress;
            manual = next.manual;
            noBuy = next.noBuy;
        }

        Settings copy() {
            return Core.JSON.fromJson(Core.JSON.toJson(this), Settings.class);
        }

        int count(Shard sh) {
            if (!levels || sh.levels.length == 0) return quantity;
            int current = rank.getOrDefault(sh.code, 0);
            return sh.need(current, progress.getOrDefault(sh.code, 0), Math.max(current, target));
        }
    }

    /** Loaded once on the calculation worker. Keep all input pairs, including alternate yields. */
    static final class Graph {
        final Edge[][] edges = new Edge[ALL.length][];
        final int[][] uses = new int[ALL.length][];
        final int size;

        Graph() {
            var byOutput = new ArrayList<ArrayList<Edge>>();
            var dependent = new BitSet[ALL.length];
            for (int i = 0; i < ALL.length; i++) {
                byOutput.add(new ArrayList<>());
                dependent[i] = new BitSet();
            }
            try (var in =
                    new DataInputStream(
                            new BufferedInputStream(
                                    Objects.requireNonNull(
                                            ShardPlanner.class.getResourceAsStream(
                                                    "/assets/skyblock_optimizer/fusions.bin"))))) {
                if (in.readInt() != 0x53424631 || in.readInt() != ALL.length)
                    throw new IOException("Unknown fusion data");
                size = in.readInt();
                if (size <= 0 || size > 500000) throw new IOException("Invalid recipe count");
                for (int i = 0; i < size; i++) {
                    int id = in.readUnsignedShort(),
                            a = in.readUnsignedShort(),
                            b = in.readUnsignedShort(),
                            n = in.readUnsignedByte();
                    if (n <= 0 || n > 10 || ALL[a].fuse <= 0 || ALL[b].fuse <= 0)
                        throw new IOException("Bad input");
                    byOutput.get(id).add(new Edge(a, b, n));
                    dependent[a].set(id);
                    dependent[b].set(id);
                }
                if (in.read() != -1) throw new IOException("Extra data");
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            for (int i = 0; i < ALL.length; i++) {
                edges[i] = byOutput.get(i).toArray(Edge[]::new);
                uses[i] = dependent[i].stream().toArray();
            }
        }
    }

    private static final class Holder {
        static final Graph GRAPH = new Graph();
    }

    static Graph graph() {
        return Holder.GRAPH;
    }

    record Costs(double[] unit, Edge[] chosen) {}

    private final Settings cfg;
    private final Core.Market market;
    private final double[] direct = new double[ALL.length];
    final Costs best;
    private final Costs inventory;
    // Conservative coin values for cutting expensive alternatives, never for displayed totals.
    private final double[][] floors;

    record Limits(
            double hours, double share, int slots, double daily, Map<String, Integer> manualCaps) {}

    private final Limits limits;

    ShardPlanner(Settings settings, Core.Market snapshot, long now) {
        this(settings, snapshot, now, null);
    }

    ShardPlanner(Settings settings, Core.Market snapshot, long now, Limits limits) {
        this.limits = limits;
        cfg = settings.copy();
        cfg.validate();
        market = snapshot != null && snapshot.fresh(now) ? snapshot : null;
        for (int i = 0; i < ALL.length; i++) direct[i] = quote(i, 1, 0);
        best = relax(direct);
        if (cfg.useStock && !cfg.stock.isEmpty()) {
            var owned = direct.clone();
            cfg.stock.forEach(
                    (k, n) -> {
                        if (n > 0 && !ALL[lookup(k)].quest()) owned[lookup(k)] = 0;
                    });
            inventory = relax(owned);
        } else inventory = best;
        // With loose stock, test three safe lower bounds. Full credit handles cheap stock,
        // zero handles very expensive stock, and a small fraction helps mixed recipes.
        // The fraction only affects pruning speed. Actual purchases always use the ledger.
        floors =
                inventory == best
                        ? new double[][] {floorPrices(1)}
                        : new double[][] {floorPrices(1), floorPrices(.02), floorPrices(0)};
    }

    /** Explain an unavailable direct route using the same book and limits as purchase().
     * A live bid is not an offer for immediate sale. */
    String missingPurchase(int id, long count) {
        var item = ALL[id];
        if (item.quest()) return "Quest";
        if (cfg.noBuy.contains(item.code())) return "Off";
        if (cfg.manual.containsKey(item.code())) return "Price limit";
        if (market == null) return "Check prices";
        var book = market.books().get(item.key());
        if (book == null) return "No quote";
        if (!cfg.orders) {
            if (book.buy().isEmpty()) return "No sellers";
            if (!Core.fill(book.buy(), count, 0).complete()) return "Low stock";
        } else {
            if (limits != null && limits.slots <= 0) return "No slots";
            if (book.sell().isEmpty()) return "No bids";
            return "Order limit";
        }
        return "Check price";
    }

    private double quote(int id, long count, long offset) {
        if (count == 0) return 0;
        if (ALL[id].quest()) return INF;
        String key = ALL[id].code;
        if (cfg.noBuy.contains(key)) return INF;
        if (cfg.manual.containsKey(key)) {
            if (limits != null
                    && offset + count > limits.manualCaps.getOrDefault(key, Integer.MAX_VALUE))
                return INF;
            return cfg.manual.get(key) * count;
        }
        var book = market == null ? null : market.books().get(ALL[id].key);
        if (book == null) return INF;
        if (cfg.orders) {
            if (book.sell().isEmpty() || offset + count > 71680) return INF;
            if (limits != null
                    && (limits.slots <= 0
                            || offset + count
                                    > Math.floor(
                                            book.sellsPerWeek()
                                                            / 168
                                                            * limits.hours
                                                            * limits.share
                                                            / 100
                                                    + 1e-9))) return INF;
            return book.sell().getFirst().price() * count;
        }
        var fill = Core.fill(book.buy(), count, offset);
        return fill.complete() ? fill.value() : INF;
    }

    Integer observedRank(Shard shard) {
        return cfg.rank.get(shard.code());
    }

    double direct(int i) {
        return direct[i];
    }

    double output(Edge e) {
        return e.yield * ((ALL[e.a].reptile || ALL[e.b].reptile) ? 1 + cfg.crocodile * .02 : 1);
    }

    static long batches(long count, double yield) {
        double n = count / yield, nearest = Math.rint(n);
        return (long)
                Math.ceil(Math.abs(n - nearest) <= 1e-12 * Math.max(1, Math.abs(n)) ? nearest : n);
    }

    double recipeCost(Edge e, double[] unit) {
        return (unit[e.a] * ALL[e.a].fuse + unit[e.b] * ALL[e.b].fuse + cfg.fee) / output(e);
    }

    // As in SkyShards coin mode, revisit dependents when a route improves by over 0.01 coin.
    private Costs relax(double[] initial) {
        return relax(initial, .01);
    }

    private Costs relax(double[] initial, double tolerance) {
        double[] cost = initial.clone();
        var choices = new Edge[ALL.length];
        var pending = new BitSet();
        pending.set(0, ALL.length);
        var queue = new ArrayDeque<Integer>();
        for (int i = 0; i < ALL.length; i++) queue.add(i);
        int iterations = 0;
        while (!queue.isEmpty()) {
            if (++iterations > 100000)
                throw new IllegalArgumentException("Circular pricing. Check shard settings.");
            int i = queue.remove();
            pending.clear(i);
            double price = cost[i];
            Edge choice = choices[i];
            for (var r : graph().edges[i]) {
                double candidate = recipeCost(r, cost);
                if (candidate < price - tolerance) {
                    price = candidate;
                    choice = r;
                }
            }
            if (choice != choices[i] || price < cost[i] - tolerance) {
                choices[i] = choice;
                cost[i] = price;
                for (int j : graph().uses[i])
                    if (!pending.get(j)) {
                        pending.set(j);
                        queue.add(j);
                    }
            }
        }
        return new Costs(cost, choices);
    }

    /**
     * Ignore batch rounding, depth and limits. Each possible fusion must cost at least
     * the fractional value of its output. Tighten the normal one-cent relaxation so
     * tiny per-unit gaps cannot accumulate in deeply nested recipes. An owned shard
     * with no replacement route must be treated as free, including its dependents.
     */
    private double[] floorPrices(double fraction) {
        var seed = best.unit.clone();
        if (cfg.useStock)
            cfg.stock.forEach(
                    (code, n) -> {
                        int i = lookup(code);
                        if (n > 0 && !ALL[i].quest())
                            seed[i] = Double.isFinite(seed[i]) ? seed[i] * fraction : 0;
                    });
        return relax(seed, 0).unit;
    }

    private double stockCredit(Ledger start, double[] floor) {
        if (!cfg.useStock || cfg.stock.isEmpty()) return 0;
        double credit = 0;
        for (var e : cfg.stock.entrySet()) {
            int i = lookup(e.getKey());
            long n = e.getValue() - start.used.getOrDefault(i, 0L);
            if (n > 0 && !ALL[i].quest()) credit += n * floor[i];
        }
        return credit;
    }

    record Step(int id, Edge recipe, long batches, long amountA, long amountB, double expected) {}

    record Plan(
            double cost,
            double penalty,
            Map<Integer, Long> buy,
            Map<Integer, Long> used,
            Map<Integer, Long> extra,
            List<Step> steps) {
        boolean viable() {
            return Double.isFinite(cost);
        }

        double cash() {
            return cost - penalty;
        }
    }

    record Result(int id, int quantity, Plan buy, Plan fuse, Plan recommended, int checked) {}

    private static final class Ledger {
        Map<Integer, Long> buy = new TreeMap<>(), used = new TreeMap<>(), extra = new TreeMap<>();
        List<Step> steps = new ArrayList<>();
        double cost, penalty;

        Ledger() {}

        Ledger(Plan plan) {
            buy.putAll(plan.buy);
            used.putAll(plan.used);
            extra.putAll(plan.extra);
            steps.addAll(plan.steps);
            cost = plan.cost;
            penalty = plan.penalty;
        }

        Ledger(Ledger old) {
            buy.putAll(old.buy);
            used.putAll(old.used);
            extra.putAll(old.extra);
            steps.addAll(old.steps);
            cost = old.cost;
            penalty = old.penalty;
        }

        Plan done() {
            return new Plan(
                    cost,
                    penalty,
                    Map.copyOf(buy),
                    Map.copyOf(used),
                    Map.copyOf(extra),
                    List.copyOf(steps));
        }
    }

    private long deduct(Ledger l, int i, long count) {
        if (ALL[i].quest()) return count;
        long extra = l.extra.getOrDefault(i, 0L);
        long take = Math.min(count, extra);
        count -= take;
        if (take > 0) {
            if (extra == take) l.extra.remove(i);
            else l.extra.put(i, extra - take);
        }
        long left =
                cfg.useStock
                        ? cfg.stock.getOrDefault(ALL[i].code, 0) - l.used.getOrDefault(i, 0L)
                        : 0;
        long use = Math.min(count, left);
        if (use > 0) l.used.merge(i, use, Long::sum);
        return count - use;
    }

    private Ledger purchase(Ledger l, int i, long n) {
        if (n == 0) return l;
        double q = quote(i, n, l.buy.getOrDefault(i, 0L));
        if (!Double.isFinite(q)) return null;
        if (limits != null && cfg.orders && !cfg.manual.containsKey(ALL[i].code)) {
            double total = q;
            int slots = l.buy.containsKey(i) ? 0 : 1;
            for (var e : l.buy.entrySet())
                if (!cfg.manual.containsKey(ALL[e.getKey()].code)) {
                    slots++;
                    total += quote(e.getKey(), e.getValue(), 0);
                }
            if (slots > limits.slots || total > limits.daily) return null;
        }
        var result = new Ledger(l);
        result.buy.merge(i, n, Long::sum);
        result.cost += q;
        return result;
    }

    private static Ledger cheaper(Ledger a, Ledger b) {
        return a == null || b != null && b.cost < a.cost - .00001 ? b : a;
    }

    private static final class Search {
        final BitSet active = new BitSet();
        int remaining = 900;
    }

    // Compare purchases to the relaxed subtrees again after rounding to real crafts.
    private Ledger obtain(Ledger l, int i, long n, Search trace) {
        if (l == null || n > 1_000_000_000L) return null;
        n = deduct(l, i, n);
        if (n == 0) return l;
        var bought = purchase(l, i, n);
        if (trace.active.get(i) || trace.active.cardinality() > 22 || --trace.remaining < 0)
            return bought;
        Edge unit = best.chosen[i], owned = inventory.chosen[i];
        Ledger result = bought;
        if (unit != null) result = cheaper(result, make(l, i, n, unit, trace));
        if (owned != null && owned != unit) result = cheaper(result, make(l, i, n, owned, trace));
        return result;
    }

    private Ledger make(Ledger start, int id, long n, Edge recipe, Search trace) {
        long runs = batches(n, output(recipe));
        if (runs <= 0 || runs > 1_000_000_000L) return null;
        int a = recipe.a, b = recipe.b;
        long qa = runs * ALL[a].fuse, qb = runs * ALL[b].fuse;
        trace.active.set(id);
        try {
            var l = new Ledger(start);
            if (a == b) l = obtain(l, a, qa + qb, trace);
            else {
                l = obtain(l, a, qa, trace);
                l = obtain(l, b, qb, trace);
            }
            if (l == null || l.steps.size() > 256) return null;
            double out = runs * output(recipe);
            if (out + 1e-8 < n) return null;
            long extra = (long) Math.floor(out + 1e-9) - n;
            if (extra > 0) l.extra.merge(id, extra, Long::sum);
            l.cost += cfg.fee * runs;
            l.penalty += cfg.fee * runs;
            l.steps.add(new Step(id, recipe, runs, qa, qb, out));
            return l;
        } finally {
            trace.active.clear(id);
        }
    }

    Result plan(int id, int count) {
        return extend(null, id, count);
    }

    /** Spend from the same inventory and the next available price levels. The prior plan remains immutable. */
    Result extend(Plan prefix, int id, int count) {
        Core.range(count, 0, 100000, "Requested shards");
        if (count > 0 && ALL[id].quest()) return new Result(id, count, null, null, null, 0);
        var start = prefix == null ? new Ledger() : new Ledger(prefix);
        long n = deduct(start, id, count);
        Ledger direct = purchase(start, id, n), fused = null;
        int checked = 0;
        double[] credit = new double[floors.length];
        for (int i = 0; i < floors.length; i++) credit[i] = stockCredit(start, floors[i]);
        if (cfg.craft && n > 0)
            candidates:
            for (var edge : graph().edges[id]) {
                checked++;
                if (start.extra.isEmpty()
                        && (!Double.isFinite(inventory.unit[edge.a])
                                || !Double.isFinite(inventory.unit[edge.b]))) continue;
                if (fused != null && start.extra.isEmpty()) {
                    // Even spending every remaining loose shard on this route could not beat it.
                    for (int i = 0; i < floors.length; i++) {
                        double[] floor = floors[i];
                        double raw =
                                floor[edge.a] * ALL[edge.a].fuse
                                        + floor[edge.b] * ALL[edge.b].fuse
                                        + cfg.fee;
                        double lower = raw * batches(n, output(edge));
                        if (lower > credit[i] + fused.cost + 1) continue candidates;
                    }
                }
                fused = cheaper(fused, make(start, id, n, edge, new Search()));
            }
        var selected = cheaper(direct, fused);
        Plan buy = direct == null ? null : direct.done(),
                fuse = fused == null ? null : fused.done();
        return new Result(id, count, buy, fuse, selected == direct ? buy : fuse, checked);
    }

    /** One row per independently planned target. A fractional batch is never a price quote. */
    record Target(int quantity, double total, boolean fused) {
        static Target from(Result r) {
            Plan plan = r.recommended();
            return new Target(
                    r.quantity(),
                    plan == null ? INF : plan.cost(),
                    plan != null && !plan.steps().isEmpty());
        }

        double sortCost() {
            return quantity == 0 ? INF : total;
        }
    }

    record Comparison(Result selected, List<Target> targets, List<Integer> rank) {}

    Comparison compare() {
        int selected = lookup(cfg.selected);
        var result = plan(selected, cfg.count(ALL[selected]));
        var targets = new ArrayList<Target>(ALL.length);
        var order = new ArrayList<Integer>(ALL.length);
        for (int i = 0; i < ALL.length; i++) {
            order.add(i);
            targets.add(Target.from(i == selected ? result : plan(i, cfg.count(ALL[i]))));
        }
        order.sort(Comparator.comparingDouble(i -> targets.get(i).sortCost()));
        return new Comparison(result, List.copyOf(targets), List.copyOf(order));
    }

    double lineCost(int id, long n) {
        return quote(id, n, 0);
    }

    double withReplacement(Plan p) {
        return p.cost() + replacement(p);
    }

    double replacement(Plan p) {
        double value = 0;
        for (var x : p.used.entrySet())
            value += quote(x.getKey(), x.getValue(), p.buy.getOrDefault(x.getKey(), 0L));
        return value;
    }
}
