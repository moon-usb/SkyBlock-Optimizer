package dev.skyblockoptimizer;

/**
 * Two planning scenarios for one Bestiary counter. Rates are editable estimates
 * of credited encounters during active play, not drop odds or confidence limits.
 * Personal and rod-based predictions bypass these guesses entirely.
 */
record HuntWindow(double slow, double fast, String basis) {
    HuntWindow {
        if (!(slow > 0 && fast >= slow && Double.isFinite(fast)))
            throw new IllegalArgumentException("Pace");
    }

    // A shaft cycle includes finding the next portal and checking its mobs.
    // The wiki's 1% is per ordinary mob, not per mineshaft. Dedicated dens
    // and extra spawning bonuses can shorten either scenario.
    private static HuntWindow shafts(boolean littlefoot) {
        if (littlefoot)
            return new HuntWindow(
                    4 * 5 * .01,
                    10 * 10 * .01,
                    "Assumes 4 to 10 shafts an hour and 5 to 10 mobs each. Uses 1% per mob before bonuses or dens.");
        return new HuntWindow(
                4, 30, "Assumes 4 to 10 shafts an hour and 1 to 3 matching mobs per shaft.");
    }

    static HuntWindow forMob(
            String id, String area, boolean critter, int bracket, double starter, String pace) {
        if (pace.equals("SHAFT")) return shafts(id.equals("mining_3.littlefoot"));
        if (pace.equals("ROAM"))
            return new HuntWindow(
                    starter * .6, starter * 1.5, "Assumes steady kills in a populated area.");
        if (pace.equals("FISH")) {
            if (id.endsWith(".lord_jawbus")
                    || id.endsWith(".thunder")
                    || id.endsWith(".plhlegblast")
                    || id.endsWith(".reindrake")
                    || id.endsWith(".the_loch_emperor"))
                return new HuntWindow(
                        .25,
                        2,
                        "Rare catch. Assumes one every 30 minutes to 4 hours of active fishing.");
            return new HuntWindow(
                    starter * .35,
                    starter * 1.7,
                    "Includes other catches. Hold a matching rod at the spot for a better estimate.");
        }
        if (critter)
            return new HuntWindow(
                    starter * .25,
                    starter,
                    "Includes looking for the creature, travel and missed catches.");
        if (area.equals("catacombs") || area.equals("kuudra")) {
            if (id.endsWith(".mimic") || id.endsWith(".king_midas"))
                return new HuntWindow(
                        .5,
                        5,
                        "Assumes 5 to 10 runs an hour, finding this room every 2 to 10 runs.");
            return new HuntWindow(
                    starter * .3, starter * 1.2, "Includes time in other rooms and between runs.");
        }
        return switch (id) {
            case "combat_1.broodmother" ->
                    new HuntWindow(6, 22, "Includes waiting at the summit and missing spawns.");
            case "crystal_hollows.boss_corleone" ->
                    new HuntWindow(1, 8, "Includes the search for a room and repeated spawns.");
            case "combat_3.dragon",
                    "combat_3.end_stone_protector",
                    "crystal_hollows.bal",
                    "crimson_isle.ashfang",
                    "crimson_isle.magma_boss" ->
                    new HuntWindow(
                            2, 8, "Assumes one boss every 8 to 30 minutes, including the wait.");
            case "mining_3.diamond_goblin",
                    "mining_3.powder_ghast",
                    "mythological_creatures.minos_inquisitor",
                    "crimson_isle.vanquisher",
                    "mythological_creatures.king_minos" ->
                    new HuntWindow(
                            .3,
                            2,
                            "Assumes one encounter every 30 minutes to about 3 hours of active hunting.");
            default ->
                    new HuntWindow(
                            starter * .25,
                            starter,
                            "Allows time for spawns and travel between encounters.");
        };
    }

    /** Setup is paid once. Only the encounter portion scales with player pace. */
    long seconds(long left, int setup, double scale, boolean quick) {
        if (left <= 0) return 0;
        if (!(scale > 0 && Double.isFinite(scale))) throw new IllegalArgumentException("Speed");
        return (long) Math.ceil(setup * 60d + left * 3600d / ((quick ? fast : slow) * scale));
    }

    String label(long left, int setup, double scale) {
        long low = seconds(left, setup, scale, true), high = seconds(left, setup, scale, false);
        if (low == 0) return "Maxed";
        // Compact units avoid clipping in the tracker and the list's price column.
        var a = compact(low);
        var b = compact(high);
        return "~" + a + (a.equals(b) ? "" : "–" + b);
    }

    private static String compact(long seconds) {
        if (seconds < 60) return seconds + "s";
        if (seconds < 3600) return (seconds + 59) / 60 + "m";
        if (seconds < 259200) return (seconds + 3599) / 3600 + "h";
        return (seconds + 86399) / 86400 + "d";
    }
}
