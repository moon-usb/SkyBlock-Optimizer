package dev.skyblockoptimizer;

import java.util.*;

/** North is up. Project true block coordinates first, then give each route
 * a separate target. A line connects a displaced marker to the original point.
 * Two different casts can deliberately start on the same block. */
final class TrophyMap {
    record Marker(TrophySpot spot, int anchorX, int anchorY, int x, int y) {}

    final int width, height;
    final boolean frogs;
    final double scale;
    final List<Marker> markers;
    private final Set<String> choices;

    static TrophyMap fit(
            TrophyMap previous, boolean frogs, int width, int height, Set<String> choices) {
        if (previous != null
                && previous.width == width
                && previous.height == height
                && previous.frogs == frogs
                && previous.choices.equals(choices)) return previous;
        return new TrophyMap(frogs, width, height, choices);
    }

    private TrophyMap(boolean frogs, int width, int height, Set<String> choices) {
        this.width = width;
        this.height = height;
        this.frogs = frogs;
        this.choices = Set.copyOf(choices);
        scale = Math.min((width - 22d) / (frogs ? 97 : 415), (height - 12d) / (frogs ? 103 : 262));
        // The smallest supported map is 98 by 36. A nine-unit grid still
        // has room for all 28 fixed Atoll routes, including temporary rings.
        if (width < 98 || height < 36) throw new IllegalArgumentException("Map needs more room.");
        int step = 9;
        int cols = 1 + (width - 11) / step, rows = 1 + (height - 11) / step;
        int left = (width - 1 - (cols - 1) * step) / 2, top = (height - 1 - (rows - 1) * step) / 2;
        boolean[] occupied = new boolean[cols * rows];
        var placed = new ArrayList<Marker>();
        // Atlas order stays fixed when the preferred catch or prices change.
        for (var spot : TrophySpot.ALL) {
            if (!spot.fixed() || spot.frogs() != frogs || !choices.contains(spot.key())) continue;
            int ax = x(spot.x()), ay = y(spot.z());
            int best = -1;
            long distance = Long.MAX_VALUE;
            for (int cell = 0; cell < occupied.length; cell++) {
                if (occupied[cell]) continue;
                long dx = left + (cell % cols) * step - ax, dy = top + (cell / cols) * step - ay;
                long d = dx * dx + dy * dy;
                if (d < distance) {
                    best = cell;
                    distance = d;
                }
            }
            if (best < 0) continue;
            occupied[best] = true;
            placed.add(
                    new Marker(spot, ax, ay, left + best % cols * step, top + best / cols * step));
        }
        markers = List.copyOf(placed);
    }

    // Inverse of the projection below. This uses world anchors, never the
    // clickable positions displaced to separate overlapping casts.
    int blockX(int pixel) {
        return (int) Math.round((pixel - width * .5) / scale + (frogs ? 55.5 : -412.5));
    }

    int blockZ(int pixel) {
        return (int) Math.round((pixel - height * .5) / scale + (frogs ? -16.5 : -679));
    }

    int x(int block) {
        return (int) Math.round(width * .5 + scale * (block - (frogs ? 55.5 : -412.5)));
    }

    int y(int block) {
        return (int) Math.round(height * .5 + scale * (block - (frogs ? -16.5 : -679)));
    }
}
