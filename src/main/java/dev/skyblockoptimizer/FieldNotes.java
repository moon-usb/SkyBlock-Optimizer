package dev.skyblockoptimizer;

import java.util.*;
import static dev.skyblockoptimizer.Fishing.Flag.*;
import static dev.skyblockoptimizer.PublicTools.*;

/** Offline reference pages. Unread families must never look like zero-kill account data. */
final class FieldNotes {
    record Habitat(String id, String pace, String spot, String hint, String aliases) {}

    private static final class Locations {
        static final Map<String, Habitat> MAP = load();

        static Map<String, Habitat> load() {
            var result = new HashMap<String, Habitat>();
            for (var h : Workshop.load("hunt_habitats", Habitat[].class)) result.put(h.id, h);
            return Map.copyOf(result);
        }
    }

    static List<Entry> hunts(Map<String, Long> kills, List<String> filters) {
        boolean max = filters.getFirst().equals("Max");
        boolean seen = filters.get(1).equals("Read in game");
        var rows = new ArrayList<Entry>();
        for (var f : Bestiary.ALL) {
            boolean known = kills.containsKey(f.id());
            if (seen && !known) continue;
            long n = kills.getOrDefault(f.id(), 0L);
            int tier = f.tier(n);
            var h = Locations.MAP.get(f.id());
            var fish = HuntFishing.forMob(f);
            var pace = fish != null ? "FISH" : h == null ? "WAIT" : h.pace;
            boolean done = n >= f.cap();
            int target = max || done ? f.cap() : f.levels().get(tier);
            long left = Math.max(0, target - n);
            double starter = Bestiary.starter(f);
            var range =
                    HuntWindow.forMob(f.id(), f.area(), f.critter(), f.bracket(), starter, pace);
            String estimate = range.label(left, 0, 1);
            String place = fish != null ? fish.spot() : h == null ? f.zone() : h.spot();
            String hint = fish != null ? fish.advice() : h == null ? "" : h.hint();
            String credit = dec(n) + (n == 1 ? " kill" : " kills");
            String note = known ? credit + " on your last page" : "Example from zero kills";
            String detail = note + "\n";
            if (done) detail += "All tiers complete";
            else
                detail +=
                        dec(left)
                                + " to "
                                + (max ? "max" : "tier " + (tier + 1))
                                + "  ·  "
                                + dec(target)
                                + " total\nActive time    "
                                + estimate;
            detail += "\n\n" + place + "\n" + hint;
            if (f.timed()) detail += "\nOnly while the event is active.";
            if (!done)
                detail +=
                        "\n\nHow long it might take\n"
                                + dec(range.slow())
                                + " to "
                                + dec(range.fast())
                                + " per hour. "
                                + range.basis()
                                        .replace(
                                                " Hold a matching rod at the spot for a better estimate.",
                                                "")
                                + " Actual times can vary.";
            if (!known)
                detail +=
                        "\n\nOpen the matching Bestiary page in game for a second, then return here within two minutes.";
            rows.add(
                    new Entry(
                            f.id(),
                            HuntFishing.display(f),
                            f.zone() + "  ·  " + (known ? credit : "From zero"),
                            estimate,
                            place
                                    + " "
                                    + f.name()
                                    + " "
                                    + (fish != null
                                            ? hint
                                            : h == null || h.aliases == null ? "" : h.aliases),
                            detail,
                            done ? Double.NEGATIVE_INFINITY : -range.seconds(left, 0, 1, false)));
        }
        rows.sort(filters.get(2).equals("Time") ? BY_GAIN : BY_NAME);
        return List.copyOf(rows);
    }

    static List<Entry> pins(String filter) {
        var rows = new ArrayList<Entry>();
        for (var s : TrophySpot.ALL) {
            if (!filter.equals("Both") && s.frogs() != filter.equals("Frogs")) continue;
            String target =
                    switch (s.site()) {
                        case VOLCANO -> "Volcanic Stonefish";
                        case DESERT -> "Skeleton Fish";
                        case MARSH -> "Moldfin";
                        case DOJO -> "Karate Fish";
                        case STRONGHOLD -> "Soul Fish";
                        case CAVE -> "Cave Frog";
                        case HIGHLANDS -> "Highlands Frog";
                        case ATOLL ->
                                s.ring()
                                        ? "Reality Hopper"
                                        : s.conditions().contains(JUMPING)
                                                ? "Leap Frog"
                                                : s.conditions().contains(SUBMERGED)
                                                        ? "Sea Frog"
                                                        : "Common Frog";
                        default -> "Vanille or Slugfish";
                    };
            if (s.extra() != null) target += " + " + s.extra().label();
            if (s.conditions().contains(LEAVES)) target += " + Tree Frog";
            if (s.conditions().contains(HIGH_CAST)) target += " + Flyfish";
            if (s.conditions().contains(GEYSER)) target += " + Steaming-Hot Flounder";
            String note =
                    s.fixed() ? "X  " + s.x() + "    Y  " + s.y() + "    Z  " + s.z() + "\n" : "";
            note += target + "\n\n" + s.directions() + "\n" + s.evidence();
            if (!s.fixed())
                note +=
                        "\n\nVanille\nKeep an unenchanted Starter Lava Rod equipped. Reforges are fine."
                                + "\n\nSlugfish\nLeave the bobber for 20s, or 10s with a level 100 Slug. Avoid special bait and extra rolls.";
            if (s.site() == FishingBook.Site.VOLCANO)
                note +=
                        "\n\nSulphur Skitter\nStand within four blocks of live sulphur ore. Check the rim before you cast.";
            rows.add(
                    new Entry(
                            s.key(),
                            s.name(),
                            target,
                            s.frogs() ? "Atoll" : "Isle",
                            s.site().label + " " + (s.frogs() ? "frog" : "fish") + " " + note,
                            note,
                            0));
        }
        return List.copyOf(rows);
    }
}
