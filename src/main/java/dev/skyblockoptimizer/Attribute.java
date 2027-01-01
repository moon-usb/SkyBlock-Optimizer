package dev.skyblockoptimizer;

import java.util.*;
import static dev.skyblockoptimizer.ShardPlanner.ALL;
import static dev.skyblockoptimizer.ShardPlanner.lookup;
import static dev.skyblockoptimizer.Core.range;

/** Attribute levels are personal. A shard used to earn a level is no longer an ingredient. */
final class Attribute {
    enum Goal {
        NEXT,
        MAX,
        CHOSEN
    }

    enum Order {
        CHEAPEST,
        PER_RANK,
        REPLACE,
        NAME
    }

    enum Gate {
        OPEN,
        UNKNOWN,
        LOCKED,
        DISABLED,
        COMPLETE,
        FUSION,
        QUEST
    }

    enum Group {
        ALL,
        FOREST,
        WATER,
        COMBAT
    }

    enum Lens {
        ALL,
        READY,
        AFFORDABLE,
        STARTED,
        LOCKED,
        DISABLED,
        FINISHED,
        SAVED
    }

    record Guide(
            String code,
            int hunting,
            List<String> family,
            String group,
            String effect,
            double[][] scales,
            List<String> sources) {
        String groupText() {
            return group + (family.isEmpty() ? "" : "    " + String.join("    ", family));
        }

        double at(int n, int rank) {
            range(rank, 1, 10, "Rank");
            return scales[n][0] + (scales[n][1] - scales[n][0]) * (rank - 1) / 9;
        }

        String benefit(int rank) {
            if (rank == 0) return "No bonus";
            String text = effect;
            for (int n = 0; n < scales.length; n++)
                text = text.replace("{" + n + "}", number(at(n, rank)));
            return text;
        }

        String transition(int before, int end, boolean off) {
            if (code.equals("L4")) return "Only used in fusion";
            if (off) return "Disabled. No active gain.";
            if (end <= before) return "Already reached";
            if (scales.length == 0) return "Check the rank in game";
            StringJoiner z = new StringJoiner("    ");
            for (int i = 0; i < scales.length; i++) {
                double diff = at(i, end) - (before > 0 ? at(i, before) : 0);
                String unit =
                        effect.contains("{" + i + "}%")
                                ? " pts"
                                : effect.contains("{" + i + "}s") ? "s" : "";
                if (before == 0 && scales[i][1] < scales[i][0])
                    z.add("Starts at " + number(diff) + unit);
                else z.add((diff > 0 ? "+" : "") + number(diff) + unit);
            }
            return z.toString();
        }
    }

    static String number(double x) {
        return java.math.BigDecimal.valueOf(x)
                .setScale(5, java.math.RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString();
    }

    static final Guide[] data = load();

    private static Guide[] load() {
        var a = Workshop.load("attribute-guide", Guide[].class);
        if (a.length != ALL.length)
            throw new IllegalArgumentException("Incomplete attribute guide");
        for (int i = 0; i < a.length; i++)
            if (!a[i].code.equals(ALL[i].code()))
                throw new IllegalArgumentException("Attribute order changed");
        return a;
    }

    static int find(String code) {
        if (code == null || lookup(code) < 0 || !ALL[lookup(code)].code().equals(code))
            throw new IllegalArgumentException("Check the shard ID.");
        return lookup(code);
    }

}
