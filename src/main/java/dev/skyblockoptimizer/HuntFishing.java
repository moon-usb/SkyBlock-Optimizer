package dev.skyblockoptimizer;

import java.util.*;
import static dev.skyblockoptimizer.FishingBook.*;

/** Connect Bestiary counters to the fishing calculator without moving or relabeling a kill ID. */
record HuntFishing(String name, int level, Pool pool, Medal medal) {
    private static final Map<String, HuntFishing> TABLE = entries();

    private static Map<String, HuntFishing> entries() {
        var out = new HashMap<String, HuntFishing>();
        for (var m : MOBS)
            out.put(m.name(), new HuntFishing(m.name(), m.level(), m.pool(), m.medal()));
        // Overrides are rolled before the normal species table in Fishing.pool.
        out.put("Carrot King", new HuntFishing("Carrot King", 14, Pool.BASIC, Medal.NONE));
        out.put("Agarimoo", new HuntFishing("Agarimoo", 15, Pool.BASIC, Medal.NONE));
        out.put("Plhlegblast", new HuntFishing("Plhlegblast", 36, Pool.CRIMSON, Medal.NONE));
        return Map.copyOf(out);
    }

    static String display(Bestiary.Family f) {
        return switch (f.id()) {
            case "fishing.fishing.deep_sea_protector" -> "Outpost Protector";
            case "fishing.fishing.guardian_defender" -> "Hub Guardian";
            default -> f.name();
        };
    }

    static HuntFishing forMob(Bestiary.Family f) {
        // Match only fishing groups and islands with a known sea-creature pool.
        if (!f.area().startsWith("fishing.")
                && !f.area().equals("lotus_atoll")
                && !f.area().equals("foraging_2")
                && !f.area().equals("foraging_3")) return null;
        return TABLE.get(display(f));
    }

    boolean lava() {
        return switch (pool) {
            case CRIMSON, LAVA_HOT, LAVA_MOON, PRECURSOR, MAGMA -> true;
            default -> false;
        };
    }

    String spot() {
        return switch (name) {
            case "Carrot King" -> "Water · Carrot Bait";
            case "Agarimoo" -> "Water · Your Empty Chumcap Bucket";
            case "Plhlegblast" -> Site.POOL.label;
            default ->
                    switch (pool) {
                        case BASIC -> "Water without a special catch pool";
                        case HUB -> Site.HUB.label;
                        case BAYOU -> Site.BAYOU.label;
                        case ATOLL -> Site.ATOLL.label;
                        case MOON -> Site.MOON.label;
                        case TORRHUS -> Site.TORRHUS.label;
                        case WINTER -> Site.WINTER.label;
                        case CRIMSON -> Site.CRIMSON.label;
                        case SPOOKY -> "Spooky Festival and one hour either side";
                        case SHARK -> "Fishing Festival";
                        case WATER_HOT -> "Water hotspot";
                        case LAVA_HOT -> "Crimson Isle lava hotspot";
                        case QUARRY -> Site.QUARRY.label;
                        case OASIS -> Site.OASIS.label;
                        case GOBLIN -> Site.GOBLIN.label;
                        case MITHRIL -> "Mithril Deposits, Jungle or Precursor water";
                        case PRECURSOR -> Site.PRECURSOR.label;
                        case MAGMA -> Site.MAGMA.label;
                        case LAVA_MOON -> "Stride-Ember Fissure";
                    };
        };
    }

    String advice() {
        if (pool == Pool.LAVA_MOON)
            return "Hunt the wild spawn or use a lava rod at Fishing " + level + ".";
        String title =
                switch (medal) {
                    case NOVICE -> " · Check Novice Trophy Fisher";
                    case ADEPT -> " · Check Adept Trophy Fisher";
                    case NONE -> "";
                };
        return "Fishing " + level + " · " + (lava() ? "Lava rod" : "Water rod") + title;
    }

}
