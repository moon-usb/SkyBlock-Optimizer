package dev.skyblockoptimizer;

import java.util.*;
import static dev.skyblockoptimizer.Core.*;

/** Common-output capacity for one identical minion. Rare drops require a user-chosen reserve.
 * The common stream uses the mean item mix and checks stack changes before the final snapshot.
 * Full, fractional and observed loot remain distinct in Core's valuation.
 */
final class StoragePlan {
    record Result(int slots, int peak, long blockedAt, double collectBy, BurnPlan.Work limited) {
        boolean blocked() {
            return blockedAt > 0;
        }
    }

    record Route(int first, int second) {
        static final Route RAW = new Route(0, 0);

        int slots(long n) {
            if (n == 0) return 0;
            if (first == 0) return stacks(n);
            long one = n / first;
            return stacks(n % first)
                    + (second == 0 ? stacks(one) : stacks(one % second) + stacks(one / second));
        }

        private static int stacks(long n) {
            return (int) Math.ceilDiv(n, 64L);
        }
    }

    private static int batch(Facts f, String item) {
        var r = f.recipes().get(item);
        double n = r.inputs().values().iterator().next();
        if (r.inputs().size() != 1 || r.quantity() != 1 || n < 1 || n % 32 != 0)
            throw new IllegalArgumentException("Check the storage recipe for " + item);
        return (int) n;
    }

    static Route route(Facts f, String item, boolean compact) {
        if (!compact) return Route.RAW;
        return switch (item) {
            case "CRUDE_GABAGOOL" -> new Route(batch(f, "VERY_CRUDE_GABAGOOL"), 0);
            case "BLAZE_ROD" ->
                    new Route(batch(f, "ENCHANTED_BLAZE_POWDER"), batch(f, "ENCHANTED_BLAZE_ROD"));
            case "GLOWSTONE_DUST" ->
                    new Route(
                            batch(f, "ENCHANTED_GLOWSTONE_DUST"), batch(f, "ENCHANTED_GLOWSTONE"));
            case "NETHER_STALK" -> new Route(batch(f, "ENCHANTED_NETHER_STALK"), 0);
            case "MAGMA_CREAM" -> new Route(batch(f, "ENCHANTED_MAGMA_CREAM"), 0);
            default -> throw new IllegalArgumentException("Unknown common output.");
        };
    }

    // All stack boundaries and recipe multiples are divisible by 32. Inspect the boundary
    // and the first item after it. Other counts cannot change the number of occupied slots.
    static long advance(long tenths, int rate) {
        if (rate == 0) return Long.MAX_VALUE;
        long amount = tenths / 10;
        long next = amount % 32 == 0 ? amount + 1 : (amount / 32 + 1) * 32;
        return Math.ceilDiv(10 * next - tenths, rate);
    }

    static Result forecast(Facts facts, Setup s, Group g) {
        return forecast(facts, s, g, MinionTerm.NONE);
    }

    static Result forecast(Facts facts, Setup s, Group g, MinionTerm term) {
        var work = BurnPlan.work(facts, s, g, s.hours, term);
        var total = work.harvests() / g.count;
        double fast = work.fueled() / g.count;
        int slots = facts.tiers().get(g.tier - 1).storage() / 64 + g.extraSlots - g.reservedSlots;
        if (slots < 0)
            throw new IllegalArgumentException("Reserved slots exceed storage for this tier.");
        boolean compacts = g.first.compacts() || g.second.compacts();
        var crude = route(facts, "CRUDE_GABAGOOL", compacts);
        var other = route(facts, g.distillate, compacts);
        int c = 10, d = 0;
        if (g.fuel != Fuel.NONE) {
            var f = facts.fuels().get("INFERNO_" + g.fuel.name() + "_" + g.distillate);
            d = (int) Math.round(4 * (f.min() + f.max()));
            c = 2;
            if (g.distillate.equals("CRUDE_GABAGOOL")) {
                c += d;
                d = 0;
            }
        }
        long end = (long) Math.floor(total + 1e-10), split = (long) Math.floor(fast + 1e-10);
        int peak = 0;
        for (long k = 1; k <= end; ) {
            long powered = Math.min(k, split);
            long a = powered * c + (k - powered) * 10, b = powered * d;
            int need = crude.slots(a / 10) + other.slots(b / 10);
            if (need > slots) {
                double kept = (k - 1d) * g.count;
                var limited =
                        new BurnPlan.Work(
                                Math.min(kept, work.fueled()), Math.max(0, kept - work.fueled()));
                return new Result(slots, peak, k, when(facts, s, g, k, term), limited);
            }
            peak = Math.max(peak, need);
            long next =
                    k >= split
                            ? advance(a, 10)
                            : Math.min(split - k, Math.min(advance(a, c), advance(b, d)));
            k += Math.max(next, 1);
        }
        return new Result(slots, peak, 0, 0, work);
    }

    private static double when(Facts facts, Setup s, Group g, long harvest, MinionTerm term) {
        double low = 0, high = s.hours;
        for (int i = 0; i < 38; i++) {
            double mid = (low + high) / 2;
            if (BurnPlan.work(facts, s, g, mid, term).harvests() / g.count >= harvest) high = mid;
            else low = mid;
        }
        return high;
    }

    static BurnPlan.Work output(Facts facts, Setup s, Group g) {
        return output(facts, s, g, MinionTerm.NONE);
    }

    static BurnPlan.Work output(Facts facts, Setup s, Group g, MinionTerm term) {
        return g.limitStorage
                ? forecast(facts, s, g, term).limited
                : BurnPlan.work(facts, s, g, s.hours, term);
    }
}
