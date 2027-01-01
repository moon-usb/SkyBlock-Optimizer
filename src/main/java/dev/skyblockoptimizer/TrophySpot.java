package dev.skyblockoptimizer;

import java.util.*;
import static dev.skyblockoptimizer.FishingBook.*;
import static dev.skyblockoptimizer.FishingBook.Site.*;
import static dev.skyblockoptimizer.Fishing.Flag;

/** Survey anchors, not boundaries or guaranteed catches. Several casts can share
 * an anchor. A live ore block or temporary wormhole must be checked at the spot. */
record TrophySpot(
        String id,
        String name,
        Site site,
        int x,
        int y,
        int z,
        Target extra,
        String directions,
        Set<Flag> conditions) {
    static final List<TrophySpot> ALL = atlas();

    boolean frogs() {
        return site.pool == Pool.ATOLL;
    }

    boolean fixed() {
        return y > 0;
    }

    boolean ring() {
        return conditions.contains(Flag.WORMHOLE);
    }

    String xyz() {
        return fixed() ? x + "  " + y + "  " + z : "Open lava";
    }

    String key() {
        return "spot." + id;
    }

    String evidence() {
        if (!fixed()) return "Area rule only. No fixed pin.";
        if (ring()) return "Possible ring location. Check for a live ring.";
        if (extra != null || conditions.contains(Flag.LEAVES))
            return "Reported overlap. Verify the cast in game.";
        return frogs() ? "Area landmark. Check the water." : "Community waypoint. Check the lava.";
    }

    private static TrophySpot pin(
            String id,
            String name,
            Site site,
            int x,
            int y,
            int z,
            Target extra,
            String directions,
            Flag... conditions) {
        return new TrophySpot(id, name, site, x, y, z, extra, directions, Set.of(conditions));
    }

    private static List<TrophySpot> atlas() {
        var spots = new ArrayList<TrophySpot>();
        spots.add(
                pin(
                        "west",
                        "Desert rim",
                        VOLCANO,
                        -458,
                        118,
                        -779,
                        Target.SKELETON_FISH,
                        "Try the lava on the Burning Desert edge of the volcano. Adjust the cast across the border."));
        spots.add(
                pin(
                        "east",
                        "Marsh rim",
                        VOLCANO,
                        -313,
                        160,
                        -784,
                        Target.MOLDFIN,
                        "Cast along the seam between Mystic Marsh and the volcano."));
        spots.add(
                pin(
                        "dojoedge",
                        "Dojo border",
                        DOJO,
                        -251,
                        106,
                        -638,
                        Target.MOLDFIN,
                        "Try the half of the Dojo pool nearest Mystic Marsh."));
        spots.add(
                pin(
                        "ledge",
                        "Volcano ledge",
                        VOLCANO,
                        -384,
                        199,
                        -761,
                        null,
                        "Aim down into the lower pool. Keep the bobber at least 8 blocks below you.",
                        Flag.HIGH_CAST));
        spots.add(
                pin(
                        "spout",
                        "Geyser pool",
                        VOLCANO,
                        -397,
                        118,
                        -772,
                        null,
                        "Find white particles. Land within 2 blocks of a geyser. For Flyfish also stand 8 blocks above it.",
                        Flag.GEYSER));
        spots.add(
                pin(
                        "stone",
                        "Lower volcano",
                        VOLCANO,
                        -390,
                        118,
                        -754,
                        null,
                        "Stay low in the volcano pool. Cast away from the geysers for fewer extra rolls."));
        spots.add(
                pin(
                        "north",
                        "North geyser",
                        VOLCANO,
                        -386,
                        118,
                        -795,
                        null,
                        "Look for a second geyser. Cast within 2 blocks of the white spray.",
                        Flag.GEYSER));
        spots.add(
                pin(
                        "desert",
                        "Burning Desert",
                        DESERT,
                        -464,
                        99,
                        -741,
                        null,
                        "Keep the cast inside the desert pool, clear of the volcano."));
        spots.add(
                pin(
                        "tail",
                        "Dragontail",
                        DESERT,
                        -607,
                        158,
                        -782,
                        null,
                        "Use the Dragontail lava for Skeleton Fish away from volcano rolls."));
        spots.add(
                pin(
                        "marsh",
                        "Mystic Marsh",
                        MARSH,
                        -244,
                        77,
                        -729,
                        null,
                        "Use a marsh pool away from the volcano. Scarleton also works."));
        spots.add(
                pin(
                        "dojo",
                        "Dojo",
                        DOJO,
                        -220,
                        108,
                        -565,
                        null,
                        "Try the side pool. Check that you are in the Dojo area."));
        spots.add(
                pin(
                        "soul",
                        "Stronghold",
                        STRONGHOLD,
                        -312,
                        107,
                        -576,
                        null,
                        "Use the lava near the Stronghold bridge. Check the area when you move."));
        spots.add(
                pin(
                        "quiet",
                        "Open lava",
                        CRIMSON,
                        0,
                        0,
                        0,
                        null,
                        "Find ordinary Crimson Isle lava outside special fishing areas. Avoid volcano and border pools."));
        spots.add(
                pin(
                        "cavetree",
                        "Cave leaves",
                        CAVE,
                        80,
                        70,
                        2,
                        null,
                        "Stand on leaves in the cave area and cast toward its pool. Stay on the leaves through the catch.",
                        Flag.LEAVES));
        spots.add(
                pin(
                        "cave",
                        "Cave pool",
                        CAVE,
                        90,
                        66,
                        -4,
                        null,
                        "Use the Lotus Eater's Cave pool. A Frogcoin blessing also enables Blessed Frog for 30 minutes."));
        spots.add(
                pin(
                        "uplands",
                        "Highland leaves",
                        HIGHLANDS,
                        28,
                        142,
                        -60,
                        null,
                        "Ask Researcher Kay for access. This pin is the Highlands landmark. Find leaves beside the pool and stay on them.",
                        Flag.LEAVES));
        spots.add(
                pin(
                        "high",
                        "Highlands pool",
                        HIGHLANDS,
                        28,
                        142,
                        -60,
                        null,
                        "Go up with Researcher Kay. Stand off the leaves and fish the high pool."));
        spots.add(
                pin(
                        "shore",
                        "Spawn pond",
                        ATOLL,
                        13,
                        63,
                        -5,
                        null,
                        "Use open water by spawn. Stay off leaves for a simpler roll order."));
        spots.add(
                pin(
                        "leap",
                        "Air catch",
                        ATOLL,
                        25,
                        64,
                        3,
                        null,
                        "Fish beside the big lily pad. Reel while airborne. Stay out of the water.",
                        Flag.JUMPING));
        spots.add(
                pin(
                        "sea",
                        "Under the bridge",
                        ATOLL,
                        16,
                        64,
                        -14,
                        null,
                        "Submerge yourself when the catch lands. Skip the jump.",
                        Flag.SUBMERGED));
        // These are possible ring centers on the Atoll. They do not predict the current spawn.
        int[][] rings = {
            {13, 72, 28},
            {78, 59, -19},
            {83, 88, -4},
            {98, 78, -5},
            {25, 64, 3},
            {16, 64, -14},
            {54, 63, -20},
            {67, 59, -6},
            {37, 62, 7},
            {27, 63, -11},
            {52, 62, 5},
            {73, 60, 7},
            {13, 63, -5},
            {41, 63, 17},
            {37, 63, -20},
            {17, 63, 3},
            {62, 63, -30},
            {43, 62, -12},
            {92, 78, -4},
            {25, 64, 20},
            {36, 64, -37}
        };
        for (int i = 0; i < rings.length; i++) {
            int[] p = rings[i];
            spots.add(
                    pin(
                            "ring" + (i + 1),
                            "Wormhole " + (i + 1),
                            ATOLL,
                            p[0],
                            p[1],
                            p[2],
                            null,
                            "Wear Froggles to see rings. Only cast here if a ring is active.",
                            Flag.WORMHOLE));
        }
        return List.copyOf(spots);
    }
}
