package dev.skyblockoptimizer;

import java.util.*;
import java.util.regex.Pattern;

/** Cumulative Bestiary tiers. A player's count, their pace and the time budget are independent. */
final class Bestiary {
    record Family(
            String id,
            String area,
            String zone,
            String name,
            int bracket,
            boolean critter,
            List<Integer> levels,
            List<String> mobs) {
        Family {
            levels = List.copyOf(levels);
            mobs = List.copyOf(mobs);
        }

        int cap() {
            return levels.getLast();
        }

        int tier(long count) {
            int n = 0;
            while (n < levels.size() && count >= levels.get(n)) n++;
            return n;
        }

        long total(Map<String, Long> kills) {
            long n = 0;
            for (String mob : mobs) n += kills.getOrDefault(mob, 0L);
            return n;
        }

        boolean timed() {
            return switch (area) {
                case "spooky_festival",
                        "mythological_creatures",
                        "jerry",
                        "fishing.spooky_festival",
                        "fishing.fishing_festival",
                        "fishing.winter" ->
                        true;
                default ->
                        id.equals("hub.shiny_pig")
                                // Goblin Holdout Pitfighters credit Raiders outside an event.
                                || id.equals("mining_3.powder_ghast")
                                || id.equals("mining_3.star_sentry");
            };
        }
    }

    static final List<Family> ALL = List.of(Workshop.load("bestiary", Family[].class));
    static final Map<String, String> AREAS;
    static final Set<String> VARIANTS;
    static final int TIERS;

    static {
        var areas = new LinkedHashMap<String, String>();
        var variants = new HashSet<String>();
        int tiers = 0;
        for (var f : ALL) {
            areas.put(f.area(), f.zone());
            tiers += f.levels().size();
            for (var id : f.mobs())
                if (!variants.add(id)) throw new IllegalStateException("Duplicate mob ID");
        }
        AREAS = Collections.unmodifiableMap(areas);
        VARIANTS = Set.copyOf(variants);
        TIERS = tiers;
    }

    // Rough, editable starting assumptions in credited kills/hour. Brackets describe thresholds,
    // not spawn rates. None of these numbers are measured values or supplied by Hypixel.
    private static final int[] BASE = {0, 600, 360, 200, 100, 50, 24, 10, 3};
    private static final int[] CRITTER = {0, 90, 60, 40, 24, 12};
    private static final int[] FISH = {0, 80, 60, 45, 25, 15, 8, 3, 1};
    private static final int[] DUNGEON = {0, 350, 220, 90, 50, 25, 15, 5, 2};

    static double starter(Family f) {
        int b = f.bracket();
        if (f.critter()) return CRITTER[b];
        // Lotus Atoll and the two Foraging islands have fishing counters too.
        // Their usual pace comes from the same pool as the Fishing tab.
        if (f.area().startsWith("fishing.") || HuntFishing.forMob(f) != null) return FISH[b];
        if (f.area().equals("catacombs") || f.area().equals("kuudra")) return DUNGEON[b];
        if (f.area().equals("jerry")) return b > 5 ? 1 : 3;
        if (f.area().equals("garden")) return b > 6 ? 2 : 6;
        return switch (f.id()) {
            case "combat_3.enderman", "hub.crypt_ghoul", "mining_3.ghost" -> 600;
            case "combat_3.zealot", "combat_3.endermite", "combat_3.obsidian_defender" -> 180;
            case "combat_3.dragon", "combat_1.broodmother", "crystal_hollows.bal" -> 6;
            case "combat_3.end_stone_protector",
                    "crystal_hollows.stoneworm",
                    "mythological_creatures.minos_inquisitor",
                    "spooky_festival.headless_horseman",
                    "crimson_isle.vanquisher" ->
                    2;
            case "mining_3.powder_ghast", "mining_3.diamond_goblin", "foraging_2.nessie" -> 1;
            default -> BASE[b];
        };
    }

}
