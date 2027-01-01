package dev.skyblockoptimizer;

import java.util.*;

/** Gabagool the Fish is an auction collectible, not a standing Bazaar bid.
 * Completed sales provide context. Never turn its price into part of a guaranteed sale. */
final class InfernoAuction {
    static final String ID = "GABAGOOL_THE_FISH";
    static final String NOTE = "Gabagool the Fish is sold at auction. Bazaar profit excludes it.";

    static boolean separate(String item, Core.Market market) {
        return ID.equals(item) && (market == null || !market.books().containsKey(item));
    }

    }
