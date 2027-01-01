package dev.skyblockoptimizer;

import java.util.*;
import static dev.skyblockoptimizer.Core.title;

/** Fishing references and IDs. Availability is checked again for each location and loadout. */
final class FishingBook {
    private FishingBook() {}

    enum Pool {
        BASIC,
        HUB,
        BAYOU,
        ATOLL,
        MOON,
        TORRHUS,
        WINTER,
        CRIMSON,
        SPOOKY,
        SHARK,
        WATER_HOT,
        LAVA_HOT,
        QUARRY,
        OASIS,
        GOBLIN,
        MITHRIL,
        PRECURSOR,
        MAGMA,
        LAVA_MOON
    }

    enum Site {
        HUB("Hub", Pool.HUB, 100),
        BAYOU("Backwater Bayou", Pool.BAYOU, 200),
        ATOLL("Lotus Atoll", Pool.ATOLL, 250),
        CAVE("Lotus Eater's Cave", Pool.ATOLL, 250),
        HIGHLANDS("Lotus Highlands", Pool.ATOLL, 250),
        PARK("The Park", Pool.BASIC),
        DEN("Spider's Den", Pool.BASIC),
        BASIC("Other public water", Pool.BASIC),
        WINTER("Jerry's Workshop", Pool.WINTER),
        MOON("Moonglade Marsh", Pool.MOON),
        TORRHUS("Torrhus Canyon", Pool.TORRHUS),
        OASIS("Oasis", Pool.OASIS),
        QUARRY("Abandoned Quarry", Pool.QUARRY),
        GOBLIN("Goblin Holdout", Pool.GOBLIN),
        MITHRIL("Mithril Deposits", Pool.MITHRIL),
        JUNGLE("Jungle water", Pool.MITHRIL),
        RUINS("Precursor water", Pool.MITHRIL),
        PRECURSOR("Precursor Remnants", Pool.PRECURSOR),
        MAGMA("Magma Fields", Pool.MAGMA),
        LAVA_MOON("Moonglade lava", Pool.LAVA_MOON),
        CRIMSON("Crimson Isle", Pool.CRIMSON, 350),
        VOLCANO("Blazing Volcano", Pool.CRIMSON, 350),
        DOJO("Dojo", Pool.CRIMSON, 350),
        MARSH("Mystic Marsh or Scarleton", Pool.CRIMSON, 350),
        DESERT("Burning Desert or Dragontail", Pool.CRIMSON, 350),
        STRONGHOLD("Stronghold", Pool.CRIMSON, 350),
        POOL("Plhlegblast Pool", Pool.CRIMSON, 350);
        final String label;
        final Pool pool;
        final int cap;

        Site(String label, Pool pool) {
            this(label, pool, 300);
        }

        Site(String label, Pool pool, int cap) {
            this.label = label;
            this.pool = pool;
            this.cap = cap;
        }

        boolean lava() {
            return pool == Pool.CRIMSON
                    || pool == Pool.PRECURSOR
                    || pool == Pool.MAGMA
                    || pool == Pool.LAVA_MOON;
        }

        boolean hotspot() {
            return pool == Pool.ATOLL
                    || pool == Pool.CRIMSON
                    || this == HUB
                    || this == BAYOU
                    || this == DEN
                    || this == PARK
                    || this == WINTER
                    || this == TORRHUS;
        }

        boolean basic() {
            return this == OASIS || this == QUARRY || this == GOBLIN || pool == Pool.MITHRIL;
        }
    }

    enum Rod {
        FISHING_ROD("Fishing Rod", 0, 20, 2, 0, 0),
        CHALLENGE_ROD("Challenging Rod", 5, 35, 4, .5, 0),
        CHAMP_ROD("Rod of Champions", 15, 50, 8, 1, 0),
        LEGEND_ROD("Rod of Legends", 20, 65, 12, 1.5, 0),
        ROD_OF_THE_SEA("Rod of the Sea", 24, 80, 15, 2, 0),
        GIANT_FISHING_ROD("Giant Fishing Rod", 0, 0, 0, 0, 0),
        STARTER_LAVA_ROD("Starter Lava Rod", 10, 10, 0, 0, 5),
        POLISHED_TOPAZ_ROD("Topaz Rod", 19, 40, 10, 0, 0),
        MAGMA_ROD("Magma Rod", 27, 40, 10, 0, 15),
        INFERNO_ROD("Inferno Rod", 30, 50, 15, 0, 20),
        HELLFIRE_ROD("Hellfire Rod", 35, 60, 20, 0, 25);
        final String label;
        final int level, speed, sea, trophy;
        final double treasure;

        Rod(String label, int level, int speed, int sea, double treasure, int trophy) {
            this.label = label;
            this.level = level;
            this.speed = speed;
            this.sea = sea;
            this.treasure = treasure;
            this.trophy = trophy;
        }

        boolean lava() {
            return ordinal() >= STARTER_LAVA_ROD.ordinal();
        }
    }

    enum Hook {
        NONE(0),
        COMMON(0),
        UNCOMMON(0),
        RARE(0),
        EPIC(0),
        PUDDLE_JUMPER(25),
        SPOOKY(21),
        HOTSPOT(20),
        TREASURE(25);
        final int level;

        Hook(int n) {
            level = n;
        }

        String id() {
            return this == NONE
                    ? "tripwire_hook"
                    : this == SPOOKY ? "PHANTOM_HOOK" : name() + "_HOOK";
        }
    }

    enum Line {
        NONE(0),
        SPEEDY(5),
        TROPHY(20),
        SHREDDED(20),
        TITAN(30);
        final int level;

        Line(int n) {
            level = n;
        }

        String id() {
            return this == NONE ? "string" : name() + "_LINE";
        }
    }

    enum Sinker {
        NONE(0),
        COD(0),
        PRISMARINE(5),
        ICY(5),
        FESTIVE(5),
        SPONGE(5),
        CHUM(5),
        JUNK(5),
        STINGY(5),
        LOTUS(15),
        HOTSPOT(20);
        final int level;

        Sinker(int n) {
            level = n;
        }

        String id() {
            return this == NONE ? "iron_nugget" : name() + "_SINKER";
        }
    }

    enum Bait {
        NONE,
        BASIC,
        FISH,
        COMMON,
        UNCOMMON,
        RARE,
        EPIC,
        LEGENDARY,
        MYTHIC,
        SPIKED,
        SPOOKY,
        CARROT,
        CORRUPTED,
        BLESSED,
        ICE,
        GLOWY_CHUM,
        SHARK,
        HOT,
        WORM,
        FROZEN,
        WHALE,
        GOLDEN,
        TREASURE,
        HOTSPOT,
        WOODEN,
        OBFUSCATED_1,
        OBFUSCATED_2;

        String id() {
            return switch (this) {
                case BASIC -> "MINNOW_BAIT";
                case EPIC -> "DARK_BAIT";
                case LEGENDARY -> "LIGHT_BAIT";
                case OBFUSCATED_1 -> "OBFUSCATED_FISH_1_BRONZE";
                case OBFUSCATED_2 -> "OBFUSCATED_FISH_2_BRONZE";
                case NONE -> "cod";
                default -> name() + "_BAIT";
            };
        }

        int speed() {
            return switch (this) {
                case BASIC, SPOOKY, ICE, GLOWY_CHUM, TREASURE -> 25;
                case FISH -> 45;
                case HOT -> 15;
                case WORM -> 60;
                case FROZEN -> 50;
                default -> 0;
            };
        }

        int sea() {
            return switch (this) {
                case SPIKED -> 6;
                case ICE -> 4;
                case GLOWY_CHUM -> 3;
                case FROZEN -> 8;
                default -> 0;
            };
        }

        boolean fits(Site site) {
            return switch (this) {
                case ICE, FROZEN -> site == Site.WINTER;
                case WORM -> site == Site.GOBLIN || site == Site.PRECURSOR;
                case OBFUSCATED_1, OBFUSCATED_2 -> site.pool == Pool.CRIMSON;
                default -> true;
            };
        }
    }

    enum Hot {
        NONE,
        SPEED,
        CREATURE,
        DOUBLE,
        TROPHY,
        TREASURE
    }

    enum Grade {
        BRONZE,
        SILVER,
        GOLD,
        DIAMOND
    }

    enum Rarity {
        COMMON,
        UNCOMMON,
        RARE,
        EPIC,
        LEGENDARY,
        MYTHIC
    }

    enum Medal {
        NONE,
        NOVICE,
        ADEPT
    }

    record Mob(String name, Pool pool, int level, int weight, Rarity rarity, Medal medal) {
        boolean elusive() {
            return rarity.ordinal() >= 4;
        }

        boolean worm() {
            return name.endsWith("Worm");
        }
    }

    private static final List<Mob> data = new ArrayList<>();

    private static void add(Pool pool, String name, int level, int weight, int rank) {
        Medal need =
                switch (name) {
                    case "Thunder" -> Medal.NOVICE;
                    case "Lord Jawbus" -> Medal.ADEPT;
                    default -> Medal.NONE;
                };
        data.add(new Mob(name, pool, level, weight, Rarity.values()[rank], need));
    }

    private static void six(Pool pool, String names, int... levels) {
        String[] group = names.split(",");
        for (int i = 0; i < 6; i++)
            add(
                    pool,
                    group[i],
                    levels.length == 1 ? levels[0] : levels[i],
                    new int[] {5000, 2875, 1500, 500, 100, 25}[i],
                    i);
    }

    static {
        add(Pool.BASIC, "Squid", 1, 1200, 0);
        add(Pool.BASIC, "Sea Witch", 7, 700, 1);
        add(Pool.BASIC, "Rider of the Deep", 11, 400, 1);
        add(Pool.BASIC, "Catfish", 13, 250, 2);
        six(
                Pool.HUB,
                "Sea Walker,Sea Archer,Sea Leech,Outpost Protector,Hub Guardian,Water Hydra",
                1);
        six(Pool.BAYOU, "Trash Gobbler,Dumpster Diver,Banshee,Bayou Sludge,Alligator,Titanoboa", 5);
        six(
                Pool.ATOLL,
                "Atoll Croaker,Lotus Guardian,gorF,Drowned Captain,Puddle Jumper,Frog Prince",
                10);
        six(Pool.MOON, "Bogged,Wetwing,Tadgang,Ent,The Loch Emperor,Nessie", 5, 7, 9, 12, 20, 25);
        six(Pool.TORRHUS, "Haggard,Brineling,Sprawl,Torrid,Silkbreeze,Giant Isopod", 15);
        six(
                Pool.WINTER,
                "Frozen Steve,Frosty,Grinch,Nutcracker,Yeti,Reindrake",
                1,
                1,
                13,
                18,
                25,
                35);
        six(
                Pool.SPOOKY,
                "Jumpin' Jack,Scarecrow,Nightmare,Werewolf,Phantom Fisher,Grim Reaper",
                6,
                9,
                14,
                17,
                21,
                26);
        six(
                Pool.WATER_HOT,
                "Frog Man,Inkling,Snapping Turtle,Manta Ray,Blue Ringed Octopus,Wiki Tiki",
                5,
                7,
                10,
                19,
                35,
                40);
        six(
                Pool.LAVA_HOT,
                "Fried Chicken,Volcanic Snail,Fireproof Witch,Magma Pillar,Fiery Scuttler,Ragnarok",
                14,
                17,
                22,
                31,
                37,
                47);
        add(Pool.SHARK, "Nurse Shark", 5, 2875, 1);
        add(Pool.SHARK, "Blue Shark", 10, 1500, 2);
        add(Pool.SHARK, "Tiger Shark", 18, 500, 3);
        add(Pool.SHARK, "Great White Shark", 24, 100, 4);
        add(Pool.CRIMSON, "Magma Slug", 27, 1600, 1);
        add(Pool.CRIMSON, "Moogma", 28, 1200, 1);
        add(Pool.CRIMSON, "Lava Leech", 30, 600, 2);
        add(Pool.CRIMSON, "Pyroclastic Worm", 31, 400, 2);
        add(Pool.CRIMSON, "Lava Flame", 33, 360, 2);
        add(Pool.CRIMSON, "Fire Eel", 34, 280, 2);
        add(Pool.CRIMSON, "Taurus", 35, 160, 3);
        add(Pool.CRIMSON, "Thunder", 36, 40, 4);
        add(Pool.CRIMSON, "Lord Jawbus", 45, 8, 5);
        add(Pool.QUARRY, "Mithril Grubber", 6, 385, 1);
        add(Pool.OASIS, "Oasis Sheep", 10, 700, 1);
        add(Pool.OASIS, "Oasis Rabbit", 10, 300, 1);
        add(Pool.GOBLIN, "Water Worm", 15, 300, 2);
        add(Pool.GOBLIN, "Poisoned Water Worm", 17, 300, 2);
        add(Pool.PRECURSOR, "Flaming Worm", 19, 180, 2);
        add(Pool.MAGMA, "Lava Blaze", 20, 36, 3);
        add(Pool.MAGMA, "Lava Pigman", 22, 36, 3);
        add(Pool.MITHRIL, "Abyssal Miner", 24, 90, 4);
        add(Pool.LAVA_MOON, "Stridersurfer", 17, 200, 2);
    }

    static final List<Mob> MOBS = List.copyOf(data);
    static final List<String> SPECIAL = List.of("Agarimoo", "Carrot King", "Plhlegblast");

    enum Target {
        BLOBFISH(25),
        GUSHER(20),
        OBFUSCATED_FISH_1(25),
        STEAMING_HOT_FLOUNDER(20),
        SULPHUR_SKITTER(30),
        FLYFISH(8),
        OBFUSCATED_FISH_2(20),
        SLUGFISH(15),
        LAVA_HORSE(4),
        MANA_RAY(0),
        OBFUSCATED_FISH_3(10),
        VANILLE(8),
        VOLCANIC_STONEFISH(4),
        KARATE_FISH(2),
        MOLDFIN(2),
        SKELETON_FISH(2),
        SOUL_FISH(2),
        GOLDEN_FISH(0),
        COMMON_FROG(25),
        EXPLODING_FROG(0),
        LEAP_FROG(20),
        WETLANDS_FROG(15),
        REALITY_HOPPER(10),
        BLESSED_FROG(10),
        BULLFROG(5),
        SEA_FROG(5),
        CAVE_FROG(2),
        HIGHLANDS_FROG(2),
        TREE_FROG(2),
        PUDDLE_JUMPER(0);
        final double base;

        Target(double chance) {
            base = chance;
        }

        boolean frog() {
            return ordinal() >= COMMON_FROG.ordinal();
        }

        boolean special() {
            return this == GOLDEN_FISH || this == EXPLODING_FROG || this == PUDDLE_JUMPER;
        }

        int gold() {
            return frog() && this != COMMON_FROG ? 50 : 100;
        }

        int diamond() {
            return gold() * 6;
        }

        String label() {
            return this == PUDDLE_JUMPER
                    ? "Puddle Jumper trophy"
                    : this == LAVA_HORSE
                            ? "Lavahorse"
                            : title(name()).replace("Obfuscated Fish ", "Obfuscated ");
        }

        String id(Grade grade) {
            return name() + "_" + grade;
        }
    }
}
