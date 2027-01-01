package dev.skyblockoptimizer;

import java.util.*;
import static dev.skyblockoptimizer.Attribute.find;
import static dev.skyblockoptimizer.ShardPlanner.ALL;

/**
 * Small, curated paths through the same shard catalogue used for quotes. Use game
 * codes for membership, then read the actual name, effect and gate from that catalogue.
 * A link describes the text of a bonus. It never alters a price or multiplies stats.
 */
final class ShardFocus {
    enum Topic {
        FISHING("Fishing"),
        HONEY("Honey"),
        HUNTING("Hunting"),
        ECHOES("Echoes");
        final String title;

        Topic(String title) {
            this.title = title;
        }

        static Topic parse(String query) {
            for (var topic : values())
                if (topic.title.equalsIgnoreCase(query.strip())) return topic;
            return null;
        }
    }

    record Group(String label, String hint, List<Integer> items) {}

    // Membership is explicit. "Trophy Hunter" and "Cold Resistance" have a
    // matching word but questionable interaction. See docs/SHARD-GUIDE.md.
    private static final Map<Integer, List<Integer>> TARGETS = targets();
    private static final Map<Integer, List<Integer>> SOURCES = reverse();
    private static final Map<Topic, List<Group>> GROUPS = activities();

    static List<Integer> boosts(int id) {
        return TARGETS.getOrDefault(id, List.of());
    }

    static List<Integer> sources(int id) {
        return SOURCES.getOrDefault(id, List.of());
    }

    static boolean echo(int id) {
        return TARGETS.containsKey(id);
    }

    static List<Group> groups(Topic topic) {
        return GROUPS.get(topic);
    }

    static String caveat(int id) {
        return switch (ALL[id].code()) {
            case "E32", "E14" ->
                    "Trophy Hunter is disputed. Skip Sea Serpent if that's your only goal.";
            case "E6", "L60" ->
                    "Cold Resistance is a separate stat. Its Echo bonus is unconfirmed.";
            default -> "";
        };
    }

    private static List<Integer> codes(String names) {
        return Arrays.stream(names.split(" ")).map(Attribute::find).toList();
    }

    private static Map<Integer, List<Integer>> targets() {
        var links = new LinkedHashMap<Integer, List<Integer>>();
        links.put(find("R92"), codes("C23 U56"));
        links.put(find("L7"), codes("E20 E35 E4 E36 E37 E58 L12 L31"));
        links.put(find("E32"), codes("L29 U21 R9 R54 E9"));
        links.put(find("L21"), codes("C40 U23 U50 U51 U53 U72 R40 R69 R80 R82 E39"));
        links.put(find("U9"), codes("C10 C16 C43 U7 R13 R22 L25"));
        links.put(find("R61"), codes("C19 U16 R19"));
        links.put(find("E6"), codes("C6 C8 C15 C18 C21 C30 C31 C39 C42 C44 C46 C47 C58"));
        links.put(find("E10"), codes("R21 R31 R51 R88"));
        links.put(find("E22"), codes("R6 R24 R26 R27 R49 R57 R60 R86"));
        links.put(
                find("E30"),
                codes("C12 U14 U22 U24 U29 U33 U36 U38 U42 U46 U48 U58 U60 U71 U75 U79 E18"));
        links.put(find("L35"), codes("C25 U52 U63 U67 U70 U88 R43"));
        links.put(find("L42"), codes("L9 L17 L36 L39"));

        // Starborn uses the game family, not the ability name. Doomspiral is both an
        // Elemental and an Echo. Tiamat targets all OTHER Echoes, including Starborn.
        int starborn = find("L44");
        var elemental = new ArrayList<Integer>();
        for (int i = 0; i < ALL.length; i++)
            if (i != starborn && Attribute.data[i].family().contains("Elemental")) elemental.add(i);
        links.put(starborn, List.copyOf(elemental));
        links.put(find("L6"), List.copyOf(links.keySet()));
        return Collections.unmodifiableMap(links);
    }

    private static Map<Integer, List<Integer>> reverse() {
        var index = new HashMap<Integer, List<Integer>>();
        TARGETS.forEach(
                (source, children) -> {
                    for (int id : children)
                        index.computeIfAbsent(id, k -> new ArrayList<>()).add(source);
                });
        index.replaceAll((id, list) -> List.copyOf(list));
        return Map.copyOf(index);
    }

    private static Group group(String label, String hint, String ids) {
        return new Group(label, hint, codes(ids));
    }

    private static Map<Topic, List<Group>> activities() {
        return Map.of(
                Topic.FISHING,
                        List.of(
                                group(
                                        "Rod",
                                        "Start with speed, sea creatures, XP and bait.",
                                        "E17 C14 E20 C32 U32 R89 R68"),
                                group(
                                        "Loot",
                                        "Check treasure quality, chum and junk separately.",
                                        "L38 C5 R74 E23 U20 E11 C23 U56 U49 R65"),
                                group(
                                        "Location",
                                        "Match the island or fishing spot before buying.",
                                        "C11 L5 C38 L47 E47 C41 L26 U69 U47"),
                                group(
                                        "Trophies",
                                        "Check whether the bonus applies to fish or frogs.",
                                        "E14 C26 U5 L20 R32 U41 R5"),
                                group(
                                        "Boosts",
                                        "Echoes help only when a matching attribute is in use.",
                                        "R92 L7")),
                Topic.HONEY,
                        List.of(
                                group(
                                        "Trees",
                                        "Honeybug helps Garden Visitors. It won't lure mobs.",
                                        "C45 C67 U57 E52"),
                                group(
                                        "Hives",
                                        "These improve Honeycomb supply before you lather trees.",
                                        "C64 E49"),
                                group(
                                        "Tools & XP",
                                        "General hunt bonuses. Pick the ones that fit your tool.",
                                        "L29 E35 U21 R9 R54 E9"),
                                group(
                                        "Boosts",
                                        "These help general Hunting. None boosts Honey Speed.",
                                        "E32 L7")),
                Topic.HUNTING,
                        List.of(
                                group(
                                        "General",
                                        "Choose Fortune for drops or Wisdom for XP.",
                                        "L29 E35 L34"),
                                group(
                                        "Rarity",
                                        "Match the rarity of the attribute you hunt.",
                                        "C35 U8 R8 E5"),
                                group(
                                        "Tools",
                                        "Use the bonus for your own tool or trap.",
                                        "U21 R9 R54 E9 R53 U11 U65"),
                                group(
                                        "Tracking",
                                        "These depend on island, creature or event.",
                                        "R82 R80 R40 R69 U50 U53 U23 U51 U72 C40 E39"),
                                group(
                                        "Boosts",
                                        "Check your matching ranks before buying an Echo.",
                                        "E32 L7 L21")),
                Topic.ECHOES,
                        List.of(
                                new Group(
                                        "All Echoes",
                                        "Choose an Echo to see exactly which ranks could benefit.",
                                        List.copyOf(TARGETS.keySet()))));
    }

    /** Only count known, usable ranks as a match. A completed target can
     * still have a Hunting requirement, so check the gate independently. */
    record State(boolean known, int level, int required, int hunting, boolean disabled) {
        boolean applies() {
            return known && level > 0 && !disabled && (required == 0 || hunting >= required);
        }

        String label() {
            if (disabled) return "Off";
            if (required > 0 && hunting < required)
                return hunting < 0 ? "Check skill" : "Hunt " + required;
            if (!known) return "Unseen";
            return level == 0 ? "Unranked" : "Rank " + level;
        }
    }

    static String effect(int id, int rank) {
        return Attribute.data[id].benefit(rank).replace("%stronger", "% stronger");
    }
}
