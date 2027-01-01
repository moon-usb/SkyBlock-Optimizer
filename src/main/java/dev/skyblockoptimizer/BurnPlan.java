package dev.skyblockoptimizer;

import java.util.*;
import java.util.regex.*;

/** One forecast starting at the entered remaining charge. No real-time mutation of the draft. */
final class BurnPlan {
    static final long FUEL = 86400, CRYSTAL = 172800;

    record Cycle(double powered, double consumed, int fresh, int expired, double left) {
        static final Cycle OFF = new Cycle(0, 0, 0, 0, 0);
    }

    record Work(double fueled, double bare) {
        double harvests() {
            return fueled + bare;
        }
    }

    static Cycle cycles(double hours, int secondsLeft, long period, boolean replace) {
        Core.range(hours, .01, 8760, "Hours");
        if (period != FUEL && period != CRYSTAL)
            throw new IllegalArgumentException("Unsupported cycle.");
        Core.range(secondsLeft, 0, period, "Seconds remaining");
        // Milliseconds avoid off-by-one purchases at exact expiry when hours come from a decimal
        // edit.
        long length = period * 1000,
                opening = secondsLeft * 1000L,
                elapsed = Math.round(hours * 3600000d);
        long used = replace ? elapsed : Math.min(elapsed, opening > 0 ? opening : length);
        int fresh = (int) Math.ceilDiv(Math.max(0L, used - opening), length);
        int expired = (int) ((used + (opening > 0 ? length - opening : 0)) / length);
        return new Cycle(
                used / 3600000d,
                used / (double) length,
                fresh,
                expired,
                (opening + fresh * length - used) / 3600000d);
    }

    static Cycle fuel(Core.Setup s, Core.Group g) {
        return g.fuel == Core.Fuel.NONE
                ? Cycle.OFF
                : cycles(s.hours, g.fuelSeconds, FUEL, !g.stopFuel);
    }

    static Cycle beacon(Core.Setup s) {
        return s.beaconTier == 0 || s.count() == 0
                ? Cycle.OFF
                : cycles(s.hours, s.crystalSeconds, CRYSTAL, !s.stopCrystal);
    }

    /** Overlap hours, so a fuel multiplier is applied only to work actually done while fueled. */
    static Work work(Core.Facts facts, Core.Setup s, Core.Group g) {
        return work(facts, s, g, s.hours);
    }

    static Work work(Core.Facts facts, Core.Setup s, Core.Group g, double hours) {
        return work(facts, s, g, hours, MinionTerm.NONE);
    }

    /** Output-equivalent harvests. Turbo doubles the items from the active part
     * of the interval, never the elapsed fuel time or number of expired charges. */
    static Work work(Core.Facts facts, Core.Setup s, Core.Group g, double hours, MinionTerm term) {
        double base =
                1
                        + Math.min(10, s.count()) * .18
                        + (s.postcard ? .05 : 0)
                        + (g.infused ? .1 : 0)
                        + (g.loyal ? .1 : 0)
                        + g.first.speed
                        + g.second.speed
                        + g.extraSpeed;
        double boost = s.beaconTier * .02 + (s.scorched ? .01 : 0);
        double rate = 3600d / (2 * facts.tiers().get(g.tier - 1).seconds()) * g.count * g.uptime;
        double fuel = Math.min(hours, fuel(s, g).powered),
                beacon = Math.min(hours, beacon(s).powered);
        double overlap = Math.min(beacon, fuel);
        double extra = term.overlap(hours);
        // Fuel and beacon both start at zero and can expire in either order.
        // Integrate the boosted prefix against each interval separately.
        double powered = fuel + Math.min(extra, fuel);
        double lit = overlap + Math.min(extra, overlap);
        double fast = rate * (base * powered + boost * lit) * g.fuel.multiplier;
        double bare =
                rate
                        * (base * Math.max(0, hours + extra - powered)
                                + boost * Math.max(0, beacon + Math.min(extra, beacon) - lit));
        return new Work(fast, bare);
    }

    }
