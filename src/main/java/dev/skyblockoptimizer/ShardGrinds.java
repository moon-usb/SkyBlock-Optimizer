package dev.skyblockoptimizer;

import java.util.*;
import static dev.skyblockoptimizer.ShardPlanner.*;

/** A profile's saved samples contain elapsed time and counts only. Prices are always live. */
final class ShardGrinds {
    private ShardGrinds() {}

    static final int LIMIT = 24;
    static final long MIN_SAMPLE = 60_000L;

    static int shard(String key) {
        int i = key == null || key.length() > 90 ? -1 : lookup(key);
        if (i < 0 || !ALL[i].key().equals(key) || ALL[i].quest())
            throw new IllegalArgumentException("Unknown shard.");
        return i;
    }

    record Run(long ended, long millis, Map<String, Integer> catches) {
        Run {
            if (ended <= 0
                    || millis < 0
                    || millis > ended
                    || catches == null
                    || catches.isEmpty()
                    || catches.size() > ALL.length)
                throw new IllegalArgumentException("Invalid shard run.");
            catches.forEach(
                    (key, n) -> {
                        shard(key);
                        if (n == null || n <= 0)
                            throw new IllegalArgumentException("Check saved catches.");
                    });
            catches = Map.copyOf(catches);
        }

        String lead() {
            return catches.entrySet().stream()
                    .sorted(
                            Map.Entry.<String, Integer>comparingByValue()
                                    .reversed()
                                    .thenComparing(Map.Entry.comparingByKey()))
                    .findFirst()
                    .orElseThrow()
                    .getKey();
        }

        long size() {
            return catches.values().stream().mapToLong(Integer::longValue).sum();
        }

        LootValuation.Report sale(Core.Market market, double fee, long now) {
            Map<String, Double> stack = new TreeMap<>();
            catches.forEach((key, n) -> stack.put(key, n.doubleValue()));
            return sell(stack, market, fee, now);
        }

        /** Reprice an hour of output against the available bids once. Scaling the first sale
         * instead would reuse the same buyers after every short sample. */
        Quote hourly(Core.Market market, double fee, long now) {
            if (millis < MIN_SAMPLE) return Quote.missing("Under 1 min");
            var products = new TreeMap<String, Double>();
            catches.forEach((key, n) -> products.put(key, n * 3_600_000d / millis));
            return price(products, Map.of(), market, fee, now);
        }
    }

    static LootValuation.Report sell(
            Map<String, Double> stack, Core.Market book, double fee, long now) {
        return LootValuation.inspect(
                stack, book != null && book.updated() <= now ? book : null, fee, now);
    }

    record Quote(Double net, double proceeds, double expenses, String note) {
        static Quote missing(String why) {
            return new Quote(null, 0, 0, why);
        }
    }

    static Quote price(
            Map<String, Double> output,
            Map<String, Double> purchases,
            Core.Market market,
            double fee,
            long now) {
        if (market == null || !market.fresh(now) || market.updated() > now)
            return Quote.missing("Refresh prices");
        double paid = 0;
        for (var input : purchases.entrySet()) {
            var book = market.books().get(input.getKey());
            if (book == null || book.buy().isEmpty()) return Quote.missing("No sellers");
            var fill = Core.fill(book.buy(), input.getValue(), 0);
            if (!fill.complete()) return Quote.missing("Low stock");
            paid += fill.value();
        }
        var sale = sell(output, market, fee, now);
        if (!sale.complete())
            return Quote.missing(sale.hasQuote() ? "Few buyers" : sale.missingLabel());
        return new Quote(sale.net() - paid, sale.net(), paid, "");
    }

    static void validate(List<Run> list) {
        if (list == null || list.size() > LIMIT || list.stream().anyMatch(Objects::isNull))
            throw new IllegalArgumentException("Check saved shard runs.");
    }

    /** Copy on write so a failed save cannot lose either the running or the saved sample. */
}
