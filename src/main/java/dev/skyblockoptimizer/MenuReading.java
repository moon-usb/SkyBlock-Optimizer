package dev.skyblockoptimizer;
import java.util.*;
import java.util.regex.Pattern;
final class MenuReading {
    public record Item(
            int slot, String id, String name, int count, List<String> lore, Integer stars) {
        public Item(int slot, String id, String name, int count, List<String> lore) {
            this(slot, id, name, count, lore, null);
        }

        public Item {
            lore = List.copyOf(lore);
        }
    }

    private static final Pattern FORMATTING = Pattern.compile("§.");
    public static String clean(String text) {
        return text.indexOf('§') < 0
                ? text.strip()
                : FORMATTING.matcher(text).replaceAll("").strip();
    }
}
