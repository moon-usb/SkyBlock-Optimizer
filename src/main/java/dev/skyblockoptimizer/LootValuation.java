package dev.skyblockoptimizer;

import java.util.*;

/** One explanation of instant-sale value, shared by tracker chat, menus and the HUD. */
public final class LootValuation {
    public enum Availability {
        FRESH,
        MISSING,
        OLD
    }

    public enum Coverage {
        COMPLETE,
        LIMITED_BUYERS,
        NO_BUYERS,
        NO_PRICE,
        UNAVAILABLE
    }

    /** A fill is an amount matched to one visible buyer price, before tax. */
    public record Item(
            String id,
            double amount,
            double priced,
            double gross,
            double tax,
            double net,
            double unpriced,
            Coverage coverage,
            List<Core.Level> fills) {
        public Item {
            fills = List.copyOf(fills);
        }
    }

    /** Missing or old snapshots have no usable value, even if an earlier price is still cached. */
    public record Report(
            Availability availability, long updated, long checkedAt, double fee, List<Item> items) {
        public Report {
            items = List.copyOf(items);
        }

        public double gross() {
            return items.stream().mapToDouble(Item::gross).sum();
        }

        public double tax() {
            return items.stream().mapToDouble(Item::tax).sum();
        }

        public double net() {
            return items.stream().mapToDouble(Item::net).sum();
        }

        public double amount() {
            return items.stream().mapToDouble(Item::amount).sum();
        }

        public double priced() {
            return items.stream().mapToDouble(Item::priced).sum();
        }

        public double unpriced() {
            return items.stream().mapToDouble(Item::unpriced).sum();
        }

        public boolean complete() {
            return availability == Availability.FRESH && unpriced() < 1e-7;
        }

        /** A valid empty session can be zero. Unmatched loot has no price. */
        public boolean hasQuote() {
            return availability == Availability.FRESH && (complete() || priced() > 0);
        }

        public String missingLabel() {
            if (availability != Availability.FRESH) return "Refresh";
            if (!items.isEmpty()
                    && items.stream().allMatch(i -> i.coverage() == Coverage.NO_BUYERS))
                return "No buyers";
            return "Unpriced";
        }

        public String missingLabel(Item item) {
            return switch (item.coverage()) {
                case NO_BUYERS -> "No instant buyers";
                case NO_PRICE -> "No Bazaar price";
                case UNAVAILABLE ->
                        availability == Availability.OLD ? "Refresh prices" : "Waiting for prices";
                default -> "";
            };
        }

    }
    private LootValuation() {}

    /** Stable item order makes missing prices easy to find and keeps the page still on refresh. */
    public static Report inspect(
            Map<String, Double> amounts, Core.Market market, double fee, long now) {
        return inspect(amounts, market, fee, now, MinionTerm.NONE);
    }

    static Report inspect(
            Map<String, Double> amounts,
            Core.Market market,
            double base,
            long now,
            MinionTerm term) {
        Core.range(base, 0, .1, "Sale tax");
        double fee = term.fee(base, 0);
        var availability =
                market == null
                        ? Availability.MISSING
                        : market.fresh(now) ? Availability.FRESH : Availability.OLD;
        var items = new ArrayList<Item>();
        for (var entry : new TreeMap<>(amounts).entrySet()) {
            checkAmount(entry.getKey(), entry.getValue());
            if (entry.getValue() == 0) continue;
            items.add(
                    availability == Availability.FRESH
                            ? priceItem(
                                    entry.getKey(),
                                    entry.getValue(),
                                    market.books().get(entry.getKey()),
                                    fee)
                            : new Item(
                                    entry.getKey(),
                                    entry.getValue(),
                                    0,
                                    0,
                                    0,
                                    0,
                                    entry.getValue(),
                                    Coverage.UNAVAILABLE,
                                    List.of()));
        }
        return new Report(availability, market == null ? 0 : market.updated(), now, fee, items);
    }

    /** Used by both detailed reports and StockAdvisor's aggregate sale comparisons. */
    static Item priceItem(String id, double amount, Core.Book book, double fee) {
        checkAmount(id, amount);
        // Base settings stop at ten percent. A current Quad Taxes sale can reach forty.
        Core.range(fee, 0, .4, "Sale tax");
        if (book == null)
            return new Item(id, amount, 0, 0, 0, 0, amount, Coverage.NO_PRICE, List.of());
        var fill = Core.fill(book.sell(), amount, 0);
        var fills = new ArrayList<Core.Level>();
        double remaining = fill.quantity();
        // Keep only the buyer levels actually used, not the full book or its top-price average.
        for (var level : book.sell()) {
            if (remaining <= 0) break;
            double taken = Math.min(remaining, level.quantity());
            fills.add(new Core.Level(level.price(), taken));
            remaining -= taken;
        }
        Coverage coverage =
                fill.complete()
                        ? Coverage.COMPLETE
                        : fill.quantity() == 0 ? Coverage.NO_BUYERS : Coverage.LIMITED_BUYERS;
        double tax = fill.value() * fee;
        return new Item(
                id,
                amount,
                fill.quantity(),
                fill.value(),
                tax,
                fill.value() - tax,
                fill.unfilled(),
                coverage,
                fills);
    }

    private static void checkAmount(String id, Double amount) {
        if (id == null || id.isBlank() || amount == null)
            throw new IllegalArgumentException("Missing item or amount");
        Core.range(amount, 0, 1e15, "Loot amount");
    }

}
