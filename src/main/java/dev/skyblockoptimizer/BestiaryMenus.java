package dev.skyblockoptimizer;

import java.util.*;
import java.util.regex.Pattern;

/** Passive fallback. Only exact totals shown on a named Bestiary page count as observations. */
final class BestiaryMenus {
    private static final Pattern TITLE =
            Pattern.compile("(?i)^(?:\\(\\d+/\\d+\\) )?Bestiary(?:$|\\s|[➜➤→:»-])");
    private static final Pattern BRANCH =
            Pattern.compile("^(?:\\(\\d+/\\d+\\) )?(Fishing|Safari) ➜ (.+)$");
    private static final Pattern TIER =
            Pattern.compile(
                    "^Progress to Tier ([IVX]{1,6}|[1-9][0-9]?): ([0-9]{1,3}(?:\\.[0-9]{1,2})?)%$");
    private static final Pattern TIER_BAR =
            Pattern.compile("^[^0-9a-zA-Z,./]*([0-9,]+)\\s*/\\s*([0-9,]+[kK]?)$");
    private static final Pattern TOTAL =
            Pattern.compile("(?i)^(?:Total )?Kills\\s*:\\s*([0-9,]+)$");
    private static final Pattern BAR =
            Pattern.compile("(?i)(?:^|[^0-9a-z,.])([0-9,]+)\\s*/\\s*([0-9,.]+[km]?)\\s*$");
    private static final Pattern EXACT =
            Pattern.compile("[0-9]{1,13}|[0-9]{1,3}(?:,[0-9]{3}){1,4}");
    private static final Pattern LEVEL =
            Pattern.compile("^(.*) ([IVX]{1,6}|[0-9]{1,2})(?: ?[✔✓])?$");
    private static final Pattern NO_LETTERS = Pattern.compile("[^a-z0-9]+");

    static boolean menu(String title) {
        String clean = MenuReading.clean(title);
        return TITLE.matcher(clean).find() || branch(clean) != null;
    }

    private static String branch(String title) {
        var match = BRANCH.matcher(title);
        if (!match.matches()) return null;
        String child = words(match.group(2).replaceFirst("\\s*\\(\\d+/\\d+\\)$", ""));
        String zone = words(match.group(1)) + " " + child;
        return PAGES.containsKey(zone) ? zone : null;
    }

    private static String words(String raw) {
        return NO_LETTERS
                .matcher(MenuReading.clean(raw).toLowerCase(Locale.ROOT))
                .replaceAll(" ")
                .strip();
    }

    // Menu scans run repeatedly while the page is open. Normalize the catalog
    // once and require a whole area name. Several islands share family names.
    private static final Map<String, Map<String, Bestiary.Family>> PAGES = pages();

    private static Map<String, Map<String, Bestiary.Family>> pages() {
        Map<String, Map<String, Bestiary.Family>> pages = new HashMap<>();
        for (var f : Bestiary.ALL) {
            String name = f.name().toLowerCase(Locale.ROOT);
            String area = words(f.zone());
            var page = pages.computeIfAbsent(area, ignored -> new HashMap<>());
            page.put(name, f);
            page.put(HuntFishing.display(f).toLowerCase(Locale.ROOT), f);
        }
        for (var label : Bestiary.AREAS.values()) {
            int slash = label.indexOf(" / ");
            if (slash >= 0)
                pages.putIfAbsent(words(label.substring(slash + 3)), pages.get(words(label)));
        }
        pages.put("your island", pages.get("private island"));
        pages.put("farming islands", pages.get("the farming islands"));
        pages.put("end", pages.get("the end"));
        pages.put("spiders den", pages.get("spider s den"));
        pages.put("the catacombs", pages.get("catacombs"));
        pages.put("fishing spooky", pages.get("fishing spooky festival"));
        return Map.copyOf(pages);
    }

    private static Long number(String value) {
        if (!EXACT.matcher(value).matches()) return null;
        long n = Long.parseLong(value.replace(",", ""));
        return n <= 1_000_000_000_000L ? n : null;
    }

    // Canonical numbers only. For example, IIX and 08 never identify tier VIII.
    private static final List<String> ROMAN =
            List.of(
                    "", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII",
                    "XIII", "XIV", "XV", "XVI", "XVII", "XVIII", "XIX", "XX", "XXI", "XXII",
                    "XXIII", "XXIV", "XXV");

    private static int tier(String token) {
        if (token.charAt(0) >= '1' && token.charAt(0) <= '9') return Integer.parseInt(token);
        return ROMAN.indexOf(token);
    }

    private static boolean matchesGoal(String raw, int goal) {
        if (raw.endsWith("k") || raw.endsWith("K"))
            return goal % 1000 == 0 && raw.equalsIgnoreCase(goal / 1000 + "k");
        return Long.valueOf(goal).equals(number(raw));
    }

    /**
     * The tier bar resets at every unlock. Add its numerator to the previous
     * threshold only when the title, next tier, exact gap and displayed percent
     * agree. Never convert a rounded numerator or percentage into a kill count.
     */
    private static Long tierTotal(Bestiary.Family f, int level, String heading, String bar) {
        if (level <= 0 || level >= f.levels().size()) return null;
        var step = TIER.matcher(heading);
        var progress = TIER_BAR.matcher(bar);
        if (!step.matches()
                || tier(step.group(1)) != level + 1
                || !progress.matches()
                || bar.startsWith("-") && !bar.contains(" ")) return null;
        int start = f.levels().get(level - 1);
        int width = f.levels().get(level) - start;
        Long earned = number(progress.group(1));
        if (earned == null || earned >= width || !matchesGoal(progress.group(2), width))
            return null;
        String percent = step.group(2);
        double shown = Double.parseDouble(percent);
        double unit =
                percent.contains(".")
                        ? Math.pow(10, percent.indexOf('.') + 1 - percent.length())
                        : 1;
        if (shown > 100 || Math.abs(shown - 100d * earned / width) >= unit - 1e-9) return null;
        return start + earned;
    }

    private static Long readItem(MenuReading.Item item, Bestiary.Family f, int level) {
        boolean evidence = false, seenStep = false, overall = false, capped = false;
        Long result = null, derived = null, progress = null;
        String previous = "";
        for (String raw : item.lore()) {
            String line = MenuReading.clean(raw);
            var kills = TOTAL.matcher(line);
            Long value = null;
            if (kills.matches()) {
                value = number(kills.group(1));
                if (value == null) return null;
            } else if (line.startsWith("Kills:") || line.startsWith("Total Kills:")) {
                return null;
            } else if (previous.startsWith("Overall Progress")) {
                var bar = BAR.matcher(line);
                if (!bar.find() || !matchesGoal(bar.group(2), f.cap())) return null;
                // A completed bar stops at the cap. The separate Kills line
                // keeps counting. Preserve that lifetime total for pace readings.
                if (progress != null) return null;
                progress = number(bar.group(1));
                if (progress == null || progress > f.cap()) return null;
            } else if (previous.startsWith("Progress to Tier ")) {
                derived = tierTotal(f, level, previous, line);
            }
            if (line.startsWith("Progress to Tier ")) {
                if (seenStep) return null;
                seenStep = true;
            }
            if (line.startsWith("Overall Progress")) overall = true;
            if (line.startsWith("Capped at Tier ")) capped = true;
            if (line.equalsIgnoreCase(f.name() + " Bonuses")
                    || line.equalsIgnoreCase(HuntFishing.display(f) + " Bonuses")) evidence = true;
            if (value != null) {
                if (result != null && !result.equals(value)) return null;
                result = value;
            }
            previous = line;
        }
        if (progress != null) {
            if (result == null) result = progress;
            else if (result.longValue() != progress
                    && !(level == f.levels().size()
                            && result > f.cap()
                            && progress == f.cap()
                            && !seenStep)) return null;
        }
        if (result != null && (evidence || overall || seenStep || capped))
            return derived != null && !derived.equals(result) ? null : result;
        return overall || capped ? null : derived;
    }

    static Map<String, Long> parse(String title, List<MenuReading.Item> items) {
        if (!menu(title)) return Map.of();
        String zone = branch(MenuReading.clean(title));
        if (zone == null)
            zone =
                    words(
                            MenuReading.clean(title)
                                    .replaceFirst("(?i)^.*?Bestiary", "")
                                    .replaceFirst("\\s*\\(\\d+/\\d+\\)$", ""));
        if (zone.isEmpty()) return Map.of();
        var options = PAGES.get(zone);
        if (options == null) return Map.of();
        var result = new HashMap<String, Long>();
        for (var item : items) {
            String label = MenuReading.clean(item.name());
            var level = LEVEL.matcher(label);
            var family = options.get(label.toLowerCase(Locale.ROOT));
            int current = -1;
            if (family == null && level.matches()) {
                family = options.get(level.group(1).toLowerCase(Locale.ROOT));
                current = tier(level.group(2));
            }
            if (family == null) continue;
            var n = readItem(item, family, current);
            if (n != null && result.put(family.id(), n) != null) return Map.of();
        }
        return Map.copyOf(result);
    }

}
