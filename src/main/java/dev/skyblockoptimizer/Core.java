package dev.skyblockoptimizer;

import com.google.gson.*;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Minecraft-independent Inferno model. All durations are hours except tier action seconds. Expected
 * inventory, consumed supplies, whole purchases and immediate sale cash stay separate.
 */
public final class Core {
    /** Upper bound for validation only. The confirmed island limit can be lower. */
    public static final int MAX_MINIONS = 33;

    public static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();

    public record Tier(int tier, double seconds, int storage, int apexCount) {}

    public record FuelFact(
            double multiplier, String specialty, double min, double max, double hours) {}

    public record Recipe(String output, double quantity, Map<String, Double> inputs) {}

    public record RareDrop(String item, double denominator) {}

    public record Facts(
            String reviewedAt,
            String commit,
            List<Tier> tiers,
            Map<String, FuelFact> fuels,
            Map<String, Recipe> recipes,
            Map<String, String> names,
            List<RareDrop> rareDrops,
            int maxSlots) {
        public static Facts load() {
            var stream =
                    Core.class.getResourceAsStream("/assets/skyblock_optimizer/inferno-data.json");
            if (stream == null) throw new IllegalStateException("Inferno facts missing");
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return JSON.fromJson(reader, Facts.class);
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
        }

        public String name(String id) {
            if (id.equals("SULPHUR_ORE")) return "Sulphur";
            if (id.equals("MUTANT_NETHER_STALK")) return "Mutant Nether Wart";
            // All fuel variants share a game display name; keep grade and output visible in
            // choices/logs.
            if (fuels.containsKey(id)) {
                for (var fuel : Fuel.values()) {
                    String prefix = "INFERNO_" + fuel.name() + "_";
                    if (fuel != Fuel.NONE && id.startsWith(prefix))
                        return fuel.label
                                + " Inferno Fuel ["
                                + name(id.substring(prefix.length()))
                                + "]";
                }
            }
            return names.getOrDefault(id, title(id));
        }
    }

    static String title(String id) {
        var words = id.toLowerCase(Locale.ROOT).split("_");
        for (int i = 0; i < words.length; i++)
            if (!words[i].isEmpty())
                words[i] = Character.toUpperCase(words[i].charAt(0)) + words[i].substring(1);
        return String.join(" ", words);
    }

    public enum Fuel {
        NONE("None", 1),
        FUEL("Rare", 10),
        HEAVY("Epic", 15),
        HYPERGOLIC("Legendary", 20);
        public final String label;
        public final double multiplier;

        Fuel(String label, double multiplier) {
            this.label = label;
            this.multiplier = multiplier;
        }
    }

    public enum Upgrade {
        NONE("None", 0),
        EXPANDER("Minion Expander", .05),
        FLYCATCHER("Flycatcher", .2),
        COMPACTOR("Super Compactor 3000", 0),
        DWARVEN("Dwarven Super Compactor", 0);
        public final String label;
        public final double speed;

        Upgrade(String label, double speed) {
            this.label = label;
            this.speed = speed;
        }

        public boolean compacts() {
            return this == COMPACTOR || this == DWARVEN;
        }
    }

    public static final List<String> DISTILLATES =
            List.of("CRUDE_GABAGOOL", "BLAZE_ROD", "MAGMA_CREAM", "NETHER_STALK", "GLOWSTONE_DUST");

    /** Identical minions can share a row; partial stacks are compacted per minion. */
    public static final class Group {
        public int tier = 1, count = 1;
        public Fuel fuel = Fuel.NONE;
        public String distillate = "CRUDE_GABAGOOL";
        public Upgrade first = Upgrade.NONE, second = Upgrade.NONE;
        public boolean infused, loyal, eyedrops;
        public double uptime = 1, extraSpeed;
        public int fuelSeconds;
        public boolean stopFuel, limitStorage;
        public int extraSlots, reservedSlots;
    }

    /** Neutral local defaults. No personal stats, fleet or authentication data. */
    public static final class Setup {
        public int version = 1, slots, beaconTier, crystalSeconds;
        public boolean stopCrystal;
        public Boolean useIslandSlots;

        public double hours = 24, fee = .0125, otherCosts;
        public boolean scorched, postcard, collectionReviewed, useObserved, guideSeen;
        public List<Group> groups = new ArrayList<>();
        public Map<String, Double> observed = new LinkedHashMap<>(), extras = new LinkedHashMap<>();

        public int count() {
            return groups.stream().mapToInt(g -> g.count).sum();
        }

        /** The other groups already occupy their slots; this group can only use what remains. */
        public int groupCapacity(int index) {
            return Math.max(0, slots - (count() - groups.get(index).count));
        }

        /** Add only the two reviewed groups. Leave individual upgrades and island settings untouched. */
        public void addInfernoTemplate(boolean includeEyedrops) {
            validate();
            if (!groups.isEmpty())
                throw new IllegalArgumentException("Use the template on an empty fleet.");
            if (slots > 0 && slots < 27)
                throw new IllegalArgumentException("Check your unlocked slots first.");
            var rare = new Group();
            rare.count = 26;
            rare.tier = 4;
            rare.fuel = Fuel.FUEL;
            var legendary = new Group();
            legendary.tier = 10;
            legendary.fuel = Fuel.HYPERGOLIC;
            legendary.eyedrops = includeEyedrops;
            slots = Math.max(27, slots);
            groups = new ArrayList<>(List.of(rare, legendary));
            collectionReviewed = false;
        }

        public void setSlots(int value) {
            range(value, count(), MAX_MINIONS, "Slots (remove minions before lowering this)");
            slots = value;
        }

        public void setGroupCount(int index, int value) {
            range(value, 1, groupCapacity(index), "Minions in this group");
            groups.get(index).count = value;
        }

        public void validate() {
            if (version != 1) throw new IllegalArgumentException("Unsupported settings version");
            range(slots, 0, MAX_MINIONS, "Slots");
            range(hours, .01, 8760, "Hours");
            range(beaconTier, 0, 5, "Beacon");
            range(
                    crystalSeconds,
                    0,
                    beaconTier == 0 ? 0 : BurnPlan.CRYSTAL,
                    "Crystal seconds left");
            range(fee, 0, .1, "Sale tax");
            range(otherCosts, 0, 1e15, "Other costs");
            if (scorched && beaconTier == 0)
                throw new IllegalArgumentException("Scorched crystal needs a beacon");
            if (groups == null || groups.size() > MAX_MINIONS)
                throw new IllegalArgumentException("At most " + MAX_MINIONS + " groups");
            for (var g : groups) {
                if (g == null) throw new IllegalArgumentException("Invalid group");
                range(g.tier, 1, 11, "Tier");
                range(g.count, 1, MAX_MINIONS, "Count");
                range(g.uptime, 0, 1, "Productive time");
                range(
                        g.fuelSeconds,
                        0,
                        g.fuel == Fuel.NONE ? 0 : BurnPlan.FUEL,
                        "Fuel seconds left");
                range(g.extraSlots, 0, 90, "Extra storage slots");
                range(g.reservedSlots, 0, 120, "Reserved storage slots");
                range(g.extraSpeed, 0, 10, "Extra speed");
                if (g.fuel == null
                        || g.first == null
                        || g.second == null
                        || !DISTILLATES.contains(g.distillate))
                    throw new IllegalArgumentException("Unknown fuel or upgrade");
                if (g.eyedrops && g.fuel != Fuel.HYPERGOLIC)
                    throw new IllegalArgumentException("Eyedrops need Legendary fuel");
                if (g.first.compacts() && g.second.compacts())
                    throw new IllegalArgumentException("Only one compactor per minion");
            }
            if (count() > slots)
                throw new IllegalArgumentException("Minions exceed unlocked slots");
            validateLoot(observed);
            validateLoot(extras);
        }
    }

    private static void validateLoot(Map<String, Double> map) {
        if (map == null || map.size() > 100)
            throw new IllegalArgumentException("At most 100 loot items");
        map.forEach(
                (id, n) -> {
                    if (id == null || !id.matches("[A-Z0-9_;:-]{1,100}") || n == null)
                        throw new IllegalArgumentException("Invalid loot item");
                    range(n, 0, 1e12, "Loot quantity");
                    if (n != Math.floor(n))
                        throw new IllegalArgumentException("Collected loot must be whole items");
                });
    }

    public static void range(double n, double min, double max, String label) {
        if (!Double.isFinite(n) || n < min || n > max)
            throw new IllegalArgumentException(label + " must be between " + min + " and " + max);
    }

    public record Level(double price, double quantity) {
        public Level {
            if (!Double.isFinite(price)
                    || price <= 0
                    || !Double.isFinite(quantity)
                    || quantity <= 0) throw new IllegalArgumentException("Invalid price level");
        }
    }

    public record Book(List<Level> buy, List<Level> sell, double sellsPerWeek, double buysPerWeek) {
        public Book(List<Level> buy, List<Level> sell) {
            this(buy, sell, 0, 0);
        }

        public Book {
            range(sellsPerWeek, 0, 1e15, "Weekly sales");
            range(buysPerWeek, 0, 1e15, "Weekly buys");
            buy = buy.stream().sorted(Comparator.comparingDouble(Level::price)).toList();
            sell =
                    sell.stream()
                            .sorted(Comparator.comparingDouble(Level::price).reversed())
                            .toList();
        }
    }

    public record Market(long updated, Map<String, Book> books) {
        public Market {
            books = Map.copyOf(books);
        }

        public boolean fresh(long now) {
            return updated > 0 && now - updated <= 300_000 && updated <= now + 60_000;
        }
    }

    public record Fill(double quantity, double value, double unfilled) {
        public boolean complete() {
            return unfilled < 1e-7;
        }
    }

    /** `used` advances the shared ingredient cursor. Published book depth is not unlimited stock. */
    public static Fill fill(List<Level> levels, double quantity, double used) {
        range(quantity, 0, 1e15, "Quantity");
        range(used, 0, 1e15, "Used quantity");
        double left = quantity, money = 0, skip = used;
        for (var l : levels) {
            double offset = Math.min(skip, l.quantity());
            skip -= offset;
            double take = Math.min(left, l.quantity() - offset);
            left -= take;
            money += take * l.price();
            if (left < 1e-7) break;
        }
        return new Fill(quantity - left, money, left);
    }

    public record Production(
            Map<String, Double> loot, Map<String, Double> consumed, Map<String, Double> shopping) {}

    public record Sale(String item, double produced, double sold, double net, double unsold) {}

    public record Valuation(List<Sale> sales, Double supplies, Double cash, List<String> issues) {
        boolean partial() {
            return sales.stream().anyMatch(row -> Math.floor(row.produced()) > row.sold() + 1e-7);
        }
    }

    /** Average quantities valued at one snapshot, never included in whole-item receipts. */
    public record Outlook(
            Map<String, Double> proceeds,
            Double consumedCost,
            Double afterCosts,
            List<String> issues,
            double heldFish) {
        public Outlook(
                Map<String, Double> proceeds,
                Double consumedCost,
                Double afterCosts,
                List<String> issues) {
            this(proceeds, consumedCost, afterCosts, issues, 0);
        }
    }

    private final Facts facts;

    private final MinionTerm term;

    public Core(Facts facts) {
        this(facts, MinionTerm.NONE);
    }

    // Election data belongs to this calculation. It never goes into a settings code or save file.
    Core(Facts facts, MinionTerm term) {
        this.facts = facts;
        this.term = term;
    }

    public double harvests(Setup s, Group g) {
        return StoragePlan.output(facts, s, g, term).harvests();
    }

    /** Value all consumed time, but shop only for refills missing from the installed supply. */
    public Production produce(Setup s) {
        s.validate();
        Map<String, Double> loot = new LinkedHashMap<>(),
                consumed = new LinkedHashMap<>(),
                shopping = new LinkedHashMap<>();
        for (var g : s.groups) {
            var local = new LinkedHashMap<String, Double>();
            var burn = BurnPlan.fuel(s, g);
            var work = StoragePlan.output(facts, s, g, term);
            double h = work.fueled();
            if (work.bare() > 0) add(local, "CRUDE_GABAGOOL", work.bare());
            if (g.fuel != Fuel.NONE) {
                String id = "INFERNO_" + g.fuel.name() + "_" + g.distillate;
                var f = facts.fuels().get(id);
                add(local, "CRUDE_GABAGOOL", h * .2);
                add(local, g.distillate, h * .8 * (f.min() + f.max()) / 2);
                facts.recipes()
                        .get(id)
                        .inputs()
                        .forEach(
                                (part, n) -> {
                                    add(consumed, part, n * g.count * burn.consumed());
                                    add(shopping, part, n * g.count * burn.fresh());
                                });
            }
            if (g.fuel == Fuel.HYPERGOLIC) {
                add(local, "HYPERGOLIC_IONIZED_CERAMICS", g.count * burn.expired());
                for (var drop : facts.rareDrops()) {
                    double n = h / drop.denominator() * (g.eyedrops ? 1.3 : 1);
                    if (drop.item().equals("INFERNO_APEX"))
                        n *= facts.tiers().get(g.tier - 1).apexCount();
                    add(local, drop.item(), n);
                }
                if (g.eyedrops) {
                    add(consumed, "CAPSAICIN_EYEDROPS_NO_CHARGES", g.count * burn.consumed());
                    add(shopping, "CAPSAICIN_EYEDROPS_NO_CHARGES", g.count * burn.fresh());
                }
            }
            if (g.first.compacts() || g.second.compacts())
                for (var id :
                        List.of(
                                "VERY_CRUDE_GABAGOOL",
                                "ENCHANTED_BLAZE_POWDER",
                                "ENCHANTED_BLAZE_ROD",
                                "ENCHANTED_MAGMA_CREAM",
                                "ENCHANTED_NETHER_STALK",
                                "ENCHANTED_GLOWSTONE_DUST",
                                "ENCHANTED_GLOWSTONE")) {
                    var r = facts.recipes().get(id);
                    var in = r.inputs().entrySet().iterator().next();
                    double batches =
                            Math.floor(
                                    local.getOrDefault(in.getKey(), 0d) / g.count / in.getValue());
                    add(local, in.getKey(), -batches * in.getValue() * g.count);
                    add(local, id, batches * r.quantity() * g.count);
                }
            local.forEach((id, n) -> add(loot, id, n));
        }
        if (s.count() > 0 && s.beaconTier > 0) {
            String id = s.scorched ? "SCORCHED_POWER_CRYSTAL" : "POWER_CRYSTAL";
            var beacon = BurnPlan.beacon(s);
            add(consumed, id, beacon.consumed());
            add(shopping, id, beacon.fresh());
        }
        if (s.useObserved) {
            loot.clear();
            loot.putAll(s.observed);
        }
        s.extras.forEach((id, n) -> add(loot, id, n));
        loot.entrySet().removeIf(e -> e.getValue() <= 0);
        shopping.values().removeIf(n -> n <= 0);
        return new Production(Map.copyOf(loot), Map.copyOf(consumed), Map.copyOf(shopping));
    }

    /**
     * Cash illustration is not expected long-run profit. Fractional rare loot is retained as
     * inventory.
     */
    public Valuation value(Setup s, Production p, Market m, long now) {
        s.validate();
        if (m == null || !m.fresh(now))
            return new Valuation(
                    List.of(),
                    null,
                    null,
                    List.of("Refresh prices: missing or over five minutes old."));
        var plan = new Procurement(facts, m).plan(p.shopping());
        var issues = new ArrayList<>(plan.issues());
        var sales = new ArrayList<Sale>();
        double revenue = 0;
        for (var e : p.loot().entrySet()) {
            var book = m.books().get(e.getKey());
            var fill = fill(book == null ? List.of() : book.sell(), Math.floor(e.getValue()), 0);
            double net = fill.value() * (1 - term.fee(s));
            revenue += net;
            if (!fill.complete() && InfernoAuction.separate(e.getKey(), m))
                issues.add(InfernoAuction.NOTE);
            else if (!fill.complete())
                issues.add(
                        facts.name(e.getKey())
                                + ": there are not enough buyers for all these items right now.");
            sales.add(
                    new Sale(
                            e.getKey(),
                            e.getValue(),
                            fill.quantity(),
                            net,
                            e.getValue() - fill.quantity()));
        }
        Double cost = plan.complete() ? plan.cost() : null,
                cash = cost == null ? null : revenue - cost - s.otherCosts;
        if (!s.useObserved && !s.collectionReviewed) {
            cash = null;
            issues.add("Check storage and Time working in My minions first.");
        }
        if (s.count() == 0) {
            cash = null;
            issues.add("Add your minions so fuel and other costs can be counted.");
        }
        return new Valuation(List.copyOf(sales), cost, cash, List.copyOf(issues));
    }

    /**
     * A planning estimate, not the expectation of a nonlinear order fill. Price the mean
     * quantities once against finite depth. Prorate the fuel and crystal actually used.
     * With measured loot there is no independent forecast to display.
     */
    public Outlook outlook(Setup s, Production p, Market m, long now) {
        s.validate();
        if (s.useObserved)
            return new Outlook(
                    Map.of(), null, null, List.of("Switch to predicted loot for an average."));
        if (m == null || !m.fresh(now))
            return new Outlook(Map.of(), null, null, List.of("Refresh prices for an average."));
        var plan = new Procurement(facts, m).consumed(p.consumed());
        var issues = new ArrayList<>(plan.issues());
        var proceeds = new LinkedHashMap<String, Double>();
        double revenue = 0;
        for (var e : p.loot().entrySet()) {
            if (e.getValue() == 0) continue;
            // Keep the known auction-only collectible separate. Unpriced Bazaar
            // products and insufficient buyer depth must still block the total.
            if (InfernoAuction.separate(e.getKey(), m)) continue;
            var book = m.books().get(e.getKey());
            var sale = fill(book == null ? List.of() : book.sell(), e.getValue(), 0);
            if (!sale.complete() || sale.quantity() <= 0) {
                issues.add("More buyers needed to value " + facts.name(e.getKey()) + ".");
                continue;
            }
            double net = sale.value() * (1 - term.fee(s));
            proceeds.put(e.getKey(), net);
            revenue += net;
        }
        if (s.count() == 0) issues.add("Add your minions first.");
        if (!s.collectionReviewed) issues.add("Check storage and Time working first.");
        return new Outlook(
                Map.copyOf(proceeds),
                plan.complete() ? plan.cost() : null,
                issues.isEmpty() ? revenue - plan.cost() - s.otherCosts : null,
                List.copyOf(issues),
                InfernoAuction.separate(InfernoAuction.ID, m)
                        ? p.loot().getOrDefault(InfernoAuction.ID, 0d)
                        : 0);
    }

    private static void add(Map<String, Double> map, String id, double n) {
        map.merge(id, n, Double::sum);
    }
}
