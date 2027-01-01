package dev.skyblockoptimizer;

import java.util.*;
import static dev.skyblockoptimizer.SkyInk.*;

/** Pure catalogue and price calculations. No game, file or network access on the render path. */
final class PublicTools {
    static final double FEE = .0125;

    enum Tool {
        INFERNO("Inferno minions", "Fuel, drops and costs", "blaze_powder", 0xffff9c69, true),
        FORGE("Forge", "Profit and materials", "gold_ingot", GOLD, true),
        SHARDS("Attributes", "Buy or fuse a shard", "amethyst_shard", IRIS, true),
        BESTIARY("Bestiary", "Where and how long", "writable_book", GREEN, false),
        TROPHIES("Trophy spots", "Fish and frog maps", "fishing_rod", AQUA, false),
        BAZAAR("Bazaar", "Buy and sell prices", "emerald", BLUE, true);
        final String title, summary, icon;
        final int accent;
        final boolean prices;

        Tool(String t, String desc, String i, int hue, boolean prices) {
            title = t;
            summary = desc;
            icon = i;
            accent = hue;
            this.prices = prices;
        }

        boolean matches(String query) {
            return match(
                    name()
                            + " "
                            + title
                            + " "
                            + summary
                            + switch (this) {
                                case TROPHIES -> " fishing vanille slugfish frogs";
                                case SHARDS ->
                                        " fusion hunting fishing honey echoes shard profits rates grinds runs";
                                case BESTIARY -> " mobs kills hunt";
                                default -> "";
                            },
                    query);
        }
    }

    record Choice(String label, List<String> values) {
        Choice(String label, String... values) {
            this(label, List.of(values));
        }
    }

    static List<Choice> options(Tool tool) {
        return switch (tool) {
            case INFERNO ->
                    List.of(
                            new Choice(
                                    "Tier", "4", "5", "6", "7", "8", "9", "10", "11", "1", "2",
                                    "3"),
                            new Choice(
                                    "Minions",
                                    java.util.stream.IntStream.rangeClosed(1, Core.MAX_MINIONS)
                                            .mapToObj(Integer::toString)
                                            .toList()),
                            new Choice("Hours", "24", "48", "72", "12", "8", "4", "1"));
            case FORGE ->
                    List.of(
                            new Choice("Sort", "Hourly", "Profit", "Name"),
                            new Choice("Inputs", "Buy", "Forge layers"),
                            new Choice("Time", "Any", "2h", "8h", "24h", "48h"));
            case SHARDS -> List.of(new Choice("Amount", "One", "Rank 1", "Rank 5", "Rank 10"));
            case BESTIARY ->
                    List.of(
                            new Choice("Goal", "Next tier", "Max"),
                            new Choice("Show", "All", "Read in game"),
                            new Choice("Sort", "Time", "Name"));
            case TROPHIES -> List.of(new Choice("Map", "Both", "Fish", "Frogs"));
            case BAZAAR ->
                    List.of(
                            new Choice("Units", "1", "16", "64", "160", "1024"),
                            new Choice("Order", "Most traded", "Name"));
        };
    }

    record Entry(
            String key,
            String title,
            String sub,
            String value,
            String extra,
            String detail,
            double sort) {
        boolean matches(String query) {
            return query.isEmpty() || match(title + " " + sub + " " + key + " " + extra, query);
        }
    }

    static boolean match(String value, String query) {
        String text = value.toLowerCase(Locale.ROOT).replace('_', ' ').replace('-', ' ');
        for (String part :
                query.toLowerCase(Locale.ROOT)
                        .replace('_', ' ')
                        .replace('-', ' ')
                        .strip()
                        .split("\\s+")) if (!text.contains(part)) return false;
        return true;
    }

    static String dec(double amount) {
        if (!Double.isFinite(amount)) return "Unavailable";
        if (amount == 0) return "0";
        if (amount < 0) return "−" + dec(-amount);
        if (amount < .001) return "<0.001";
        var df =
                new java.text.DecimalFormat(
                        "#,##0.###", java.text.DecimalFormatSymbols.getInstance(Locale.US));
        return df.format(amount);
    }

    static String coins(Double price) {
        if (price == null) return "No quote";
        if (price < 0) return "−" + coins(-price);
        if (price >= 1e9) return dec(Math.round(price / 1e7) / 100d) + "b";
        if (price >= 1e6) return dec(Math.round(price / 1e4) / 100d) + "m";
        if (price >= 1e3) return dec(Math.round(price / 10) / 100d) + "k";
        return dec(Math.round(price * 100) / 100d);
    }

    static String time(long seconds) {
        if (seconds <= 0) return "Instant";
        if (seconds < 60) return seconds + "s";
        long minutes = (seconds + 59) / 60, h = minutes / 60, m = minutes % 60;
        return (h > 0 ? h + "h" : "") + (m > 0 ? (h > 0 ? " " : "") + m + "m" : "");
    }

    static Double price(Core.Market market, String id, long count, boolean buying) {
        if (id.equals("SKYBLOCK_COIN")) return (double) count;
        var book = market == null ? null : market.books().get(id);
        if (book == null) return null;
        var fill = Core.fill(buying ? book.buy() : book.sell(), count, 0);
        return fill.complete() && fill.quantity() == count
                ? fill.value() * (buying ? 1 : 1 - FEE)
                : null;
    }

    static List<Entry> build(
            Tool tool,
            List<String> filters,
            Core.Market snapshot,
            long now,
            Map<String, Long> kills) {
        var market = snapshot != null && snapshot.fresh(now) ? snapshot : null;
        return switch (tool) {
            case INFERNO ->
                    inferno(
                            market,
                            Integer.parseInt(filters.get(0)),
                            Integer.parseInt(filters.get(1)),
                            Integer.parseInt(filters.get(2)),
                            now);
            case FORGE -> ForgeBoard.all(market, filters);
            case SHARDS -> shards(market, filters.getFirst());
            case BESTIARY -> FieldNotes.hunts(kills, filters);
            case TROPHIES -> FieldNotes.pins(filters.getFirst());
            case BAZAAR -> bazaar(market, Integer.parseInt(filters.getFirst()), filters.get(1));
        };
    }

    static final Comparator<Entry> BY_NAME =
            Comparator.comparing(Entry::title, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(Entry::key);
    static final Comparator<Entry> BY_GAIN =
            Comparator.comparingDouble(Entry::sort).reversed().thenComparing(BY_NAME);

    private static final class Facts {
        static final Core.Facts INFO = Core.Facts.load();
        static final Core MODEL = new Core(INFO);
    }

    /** Compare 24-hour fuel units with the value actually consumed in the interval. */
    static List<Entry> inferno(Core.Market market, int tier, int count, int hours, long now) {
        var rows = new ArrayList<Entry>();
        for (var fuel : Core.Fuel.values())
            for (String part : Core.DISTILLATES) {
                if (fuel == Core.Fuel.NONE && !part.equals(Core.DISTILLATES.getFirst())) continue;
                for (int drop = 0; drop <= (fuel == Core.Fuel.HYPERGOLIC ? 1 : 0); drop++) {
                    var s = new Core.Setup();
                    s.slots = count;
                    s.hours = hours;
                    s.collectionReviewed = true;
                    var group = new Core.Group();
                    group.count = count;
                    group.tier = tier;
                    group.fuel = fuel;
                    group.distillate = part;
                    group.eyedrops = drop == 1;
                    s.groups.add(group);
                    var output = Facts.MODEL.produce(s);
                    var average = Facts.MODEL.outlook(s, output, market, now);
                    var refill =
                            market == null
                                    ? null
                                    : new Procurement(Facts.INFO, market).plan(output.shopping());
                    Double profit = average.afterCosts();
                    String label =
                            fuel == Core.Fuel.NONE
                                    ? "No fuel"
                                    : fuel.label + "  ·  " + Facts.INFO.name(part);
                    if (group.eyedrops) label += " + eyedrops";
                    StringBuilder desc = new StringBuilder();
                    desc.append("Expected net    ").append(coins(profit)).append("\n");
                    if (profit != null)
                        desc.append("Per hour    ").append(coins(profit / hours)).append("\n");
                    desc.append("Fuel used    ").append(coins(average.consumedCost())).append("\n");
                    if (refill != null && refill.complete())
                        desc.append("Refill now    ").append(coins(refill.cost())).append("\n");
                    if (!average.issues().isEmpty())
                        desc.append(average.issues().getFirst()).append("\n");
                    desc.append("\nExpected output\n");
                    new TreeMap<>(output.loot())
                            .forEach(
                                    (id, n) ->
                                            desc.append(dec(n))
                                                    .append("  ")
                                                    .append(Facts.INFO.name(id))
                                                    .append("\n"));
                    if (refill != null && refill.complete() && !refill.purchases().isEmpty()) {
                        desc.append("\nBuy for fresh fuel\n");
                        new TreeMap<>(refill.purchases())
                                .forEach(
                                        (id, n) ->
                                                desc.append(dec(n))
                                                        .append("  ")
                                                        .append(Facts.INFO.name(id))
                                                        .append("\n"));
                        if (!refill.crafts().isEmpty()) {
                            desc.append("\nCraft batches\n");
                            refill.crafts()
                                    .forEach(
                                            (id, n) ->
                                                    desc.append(dec(n))
                                                            .append("  ")
                                                            .append(Facts.INFO.name(id))
                                                            .append("\n"));
                        }
                    }
                    desc.append(
                            "\nBase speed, full uptime, regular collections and no upgrades. Rare drops are averages. Auction fish excluded. Sale fee 1.25%.");
                    rows.add(
                            new Entry(
                                    fuel + "." + part + "." + drop,
                                    label,
                                    (group.eyedrops ? "With eyedrops" : "Base setup")
                                            + "  ·  "
                                            + hours
                                            + "h",
                                    coins(profit),
                                    fuel.name(),
                                    desc.toString(),
                                    profit == null ? Double.NEGATIVE_INFINITY : profit));
                }
            }
        rows.sort(BY_GAIN);
        return List.copyOf(rows);
    }

    static List<Entry> bazaar(Core.Market market, int count, String order) {
        if (market == null) return List.of();
        var rows = new ArrayList<Entry>();
        market.books()
                .forEach(
                        (id, b) -> {
                            var buy = price(market, id, count, true);
                            var sell = price(market, id, count, false);
                            if (buy == null && sell == null) return;
                            var label = Core.title(id.replace(':', '_'));
                            rows.add(
                                    new Entry(
                                            id,
                                            label,
                                            "Sell  " + coins(sell),
                                            coins(buy),
                                            id,
                                            (count == 1
                                                            ? "For 1 unit"
                                                            : "For " + dec(count) + " units")
                                                    + "\n\nBuy now    "
                                                    + coins(buy)
                                                    + "\nSell now    "
                                                    + coins(sell)
                                                    + "\n\nBought in 7 days    "
                                                    + dec(b.buysPerWeek())
                                                    + "\nSold in 7 days    "
                                                    + dec(b.sellsPerWeek())
                                                    + "\n\nThe total uses all the prices needed to fill this order. Selling includes a 1.25% fee. No quote means there are too few orders.",
                                            b.buysPerWeek() + b.sellsPerWeek()));
                        });
        rows.sort(order.equals("Name") ? BY_NAME : BY_GAIN);
        return List.copyOf(rows);
    }

    static int quantity(ShardPlanner.Shard item, String choice) {
        return choice.equals("One") ? 1 : item.need(0, 0, Integer.parseInt(choice.substring(5)));
    }

    private static List<Entry> shards(Core.Market market, String choice) {
        var rows = new ArrayList<Entry>();
        for (int i = 0; i < ShardPlanner.ALL.length; i++) {
            var item = ShardPlanner.ALL[i];
            int count = item.quest() ? 0 : quantity(item, choice);
            String value = item.quest() ? "Quest" : coins(price(market, item.key(), count, true));
            rows.add(
                    new Entry(
                            Integer.toString(i),
                            item.name(),
                            item.ability(),
                            value,
                            item.code() + " " + item.key(),
                            item.quest()
                                    ? item.questHelp()
                                    : count
                                            + " shards  ·  "
                                            + item.code()
                                            + "\nSelect to compare routes.",
                            0));
        }
        rows.sort(BY_NAME);
        return List.copyOf(rows);
    }

    private static String shard(int id) {
        return ShardPlanner.ALL[id].name();
    }

    static String compare(ShardPlanner engine, int id, int count) {
        if (ShardPlanner.ALL[id].quest()) return ShardPlanner.ALL[id].questHelp();
        var result = engine.plan(id, count);
        var best = result.recommended();
        if (best == null) return "No complete order found. Try a smaller amount or refresh prices.";
        boolean combine = best == result.fuse();
        var text =
                new StringBuilder(combine ? "Fuse for " : "Buy for ")
                        .append(coins(best.cash()))
                        .append(" coins\n");
        text.append("For ")
                .append(count)
                .append(count == 1 ? " shard" : " shards")
                .append("  ·  No stock used\n\n");
        if (result.buy() != null)
            text.append("Direct    ").append(coins(result.buy().cash())).append("\n");
        var route = result.fuse();
        if (route != null) text.append("Fusion    ").append(coins(route.cash())).append("\n");
        if (route != null && !combine)
            text.append("\nBuy ")
                    .append(count)
                    .append("  ")
                    .append(shard(id))
                    .append(" directly.\n\nOptional fusion route\n");
        else if (route == null) text.append("\nNo priced fusion route.\n");
        var plan = route != null ? route : best;
        text.append(route != null && !combine ? "For fusion only\n" : "\nShopping list\n");
        new TreeMap<>(plan.buy())
                .forEach((n, qty) -> text.append(qty).append("  ").append(shard(n)).append("\n"));
        if (!plan.steps().isEmpty()) {
            text.append("\nFuse in this order\n");
            int n = 0;
            for (var step : plan.steps()) {
                text.append(++n)
                        .append(". ")
                        .append(shard(step.id()))
                        .append("\n")
                        .append(step.amountA())
                        .append(" ")
                        .append(shard(step.recipe().a()))
                        .append(" + ")
                        .append(step.amountB())
                        .append(" ")
                        .append(shard(step.recipe().b()))
                        .append("\n");
            }
        }
        text.append(
                "\nRank totals start from zero. Assumes standard yields and no extra fusion fees.");
        return text.toString();
    }
}
