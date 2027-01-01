package dev.skyblockoptimizer;

/** Public comparisons always use base production and the displayed sale fee.
 * They make no assumptions about a future election or the player's perks. */
enum MinionTerm {
    NONE;

    double fee(double base, double additional) {
        return base;
    }

    double overlap(double hours) {
        return 0;
    }

    double fee(Core.Setup settings) {
        return settings.fee;
    }
}
