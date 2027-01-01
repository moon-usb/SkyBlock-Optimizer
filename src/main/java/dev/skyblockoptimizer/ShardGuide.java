package dev.skyblockoptimizer;

import java.nio.file.Path;
import java.util.*;
import static dev.skyblockoptimizer.PublicTools.*;
import static dev.skyblockoptimizer.ShardPlanner.ALL;

/** A catalogue, not an account scan. Never assume a rank or that an Echo is active. */
final class ShardGuide {
    enum Tab {
        ALL_SHARDS("All", "All"),
        FISHING("Fishing", "Fish"),
        HONEY("Honey", "Honey"),
        HUNTING("Hunting", "Hunt"),
        ECHOES("Echoes", "Echoes"),
        RUNS("Runs", "Runs");
        final String label, shortLabel;

        Tab(String label, String shortLabel) {
            this.label = label;
            this.shortLabel = shortLabel;
        }

        List<ShardFocus.Group> groups() {
            return this == RUNS || this == ALL_SHARDS
                    ? List.of()
                    : ShardFocus.groups(ShardFocus.Topic.valueOf(name()));
        }
    }

    static List<Entry> select(List<Entry> catalogue, Tab tab, int index) {
        if (tab == Tab.ALL_SHARDS) return catalogue;
        var group = tab.groups().get(index);
        var byId = new HashMap<Integer, Entry>();
        for (var item : catalogue) byId.put(Integer.parseInt(item.key()), item);
        var result = new ArrayList<Entry>();
        for (var id : group.items()) {
            var row = byId.get(id);
            String info = describe(id);
            result.add(
                    new Entry(
                            row.key(),
                            row.title(),
                            row.sub(),
                            row.value(),
                            row.extra() + " " + info,
                            info + (ALL[id].quest() ? "\n\n" + row.detail() : ""),
                            row.sort()));
        }
        return List.copyOf(result);
    }

    private static String describe(int id) {
        var shard = ALL[id];
        var guide = Attribute.data[id];
        var s = new StringBuilder();
        var targets = ShardFocus.boosts(id);
        // Name the affected shards before the rank explanation, even on a 320-wide screen.
        if (!targets.isEmpty()) {
            s.append("Boosts active ranks");
            for (int item : targets)
                s.append("\n").append(ALL[item].name()).append("  ·  ").append(ALL[item].ability());
            s.append("\n\n");
        }
        s.append(shard.code()).append("  ·  ").append(shard.ability());
        if (guide.hunting() > 0) s.append("  ·  Hunting ").append(guide.hunting());
        s.append("\nAt rank 10   ").append(ShardFocus.effect(id, 10));
        var parents = ShardFocus.sources(id);
        if (!parents.isEmpty()) {
            s.append("\n\nBoosted by");
            for (int item : parents)
                s.append("\n").append(ALL[item].name()).append("  ·  ").append(ALL[item].ability());
        }
        String caveat = ShardFocus.caveat(id);
        if (!caveat.isBlank()) s.append("\n\n").append(caveat);
        return s.toString();
    }

    static final String CREDIT = "Shard Profits by FrostingShadow";

    /** Called only on the background worker after selecting Runs. Never execute another mod. */
    static List<Entry> runs(Path config, Core.Market market, long now) {
        var book = ShardProfitFiles.load(config);
        if (book.routes().isEmpty()) {
            String reason =
                    book.skipped() == 0
                            ? "No saved rates found."
                            : "No usable rates. Check the saved shard IDs and recipes.";
            return List.of(
                    new Entry(
                            "runs.empty",
                            "Saved runs",
                            "Shard Profits",
                            "",
                            CREDIT,
                            reason
                                    + "\n\n"
                                    + CREDIT
                                    + "\n\nReads two local files from config/ShardProfits\nshard_grind_rates.json\nshard_entries.json"
                                    + "\n\nChoose Runs again to reload. Files stay on this PC.",
                            0));
        }
        List<Entry> rows = new ArrayList<>();
        int i = 0;
        for (var route : book.routes()) {
            var output = ALL[ShardGrinds.shard(route.output())];
            var quote = route.hourly(market, FEE, now);
            String name = output.name();
            String pace = dec(route.quantity()) + " per hour";
            String sub = route.recipe() ? "Fuse  ·  " + pace : "Grind  ·  " + pace;
            StringBuilder summary = new StringBuilder();
            if (quote.net() == null) {
                summary.append(quote.note());
                if (!route.missing().isEmpty())
                    summary.append(" for ").append(ALL[ShardGrinds.shard(route.missing())].name());
                else if (quote.note().equals("Over an hour")) summary.append(" for a whole batch");
                else summary.append(". No full order to price.");
                if (route.quantity() == 0) sub = "Fusion recipe";
            } else {
                summary.append(coins(quote.net())).append(" coins per hour");
                if (route.recipe()) {
                    var alt = route.raw(market, FEE, now);
                    if (alt.net() != null) {
                        double delta = quote.net() - alt.net();
                        summary.append("\n")
                                .append(
                                        delta == 0
                                                ? "Both routes pay the same"
                                                : (delta > 0
                                                                ? "Fuse for "
                                                                : "Sell ingredients for ")
                                                        + coins(Math.abs(delta))
                                                        + " more")
                                .append("\nSell uncombined   ")
                                .append(coins(alt.net()));
                    } else summary.append("\nSell uncombined   ").append(alt.note());
                    summary.append("\n\nAfter tax   ")
                            .append(coins(quote.proceeds()))
                            .append("\nPurchases   ")
                            .append(coins(quote.expenses()));
                }
            }
            if (route.recipe()) {
                summary.append("\n\nPer batch   ").append(route.yield()).append(" ").append(name);
                ingredients(summary, "Grind", route.farm());
                ingredients(summary, "Buy", route.buy());
                summary.append("\n").append(route.batches()).append(" full batches per hour");
            }
            summary.append("\n\nInstant sales after 1.25% tax. Prices can change.");
            if (book.skipped() > 0)
                summary.append("\nSkipped ").append(book.skipped()).append(" invalid entries.");
            rows.add(
                    new Entry(
                            "runs." + output.code() + "." + i++,
                            name,
                            sub,
                            quote.net() == null ? quote.note() : coins(quote.net()),
                            output.ability() + " " + output.code() + " " + CREDIT,
                            summary.toString(),
                            quote.net() == null ? Double.NEGATIVE_INFINITY : quote.net()));
        }
        rows.sort(Comparator.comparingDouble(Entry::sort).reversed().thenComparing(Entry::title));
        return List.copyOf(rows);
    }

    private static void ingredients(StringBuilder s, String action, Map<String, Integer> amounts) {
        new TreeMap<>(amounts)
                .forEach(
                        (key, n) ->
                                s.append("\n")
                                        .append(action)
                                        .append(" ")
                                        .append(n)
                                        .append(" ")
                                        .append(ALL[ShardGrinds.shard(key)].name()));
    }

    private ShardGuide() {}
}
