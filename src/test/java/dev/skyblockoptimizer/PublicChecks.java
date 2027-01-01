package dev.skyblockoptimizer;

import java.util.*;
import java.nio.file.*;
import static dev.skyblockoptimizer.PublicTools.*;

/** Run only against the packaged public mod. Replays are test inputs and never shipped. */
public final class PublicChecks {
    static int checks;

    static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
        checks++;
    }

    static List<String> defaults(Tool t) {
        return options(t).stream().map(c -> c.values().getFirst()).toList();
    }

    static Entry find(List<Entry> rows, String key) {
        return rows.stream().filter(r -> r.key().equals(key)).findFirst().orElseThrow();
    }

    static void atlas() {
        var hunts = FieldNotes.hunts(Map.of(), defaults(Tool.BESTIARY));
        check(hunts.size() == 360, "family count " + hunts.size());
        for (var row : hunts) {
            check(row.value().startsWith("~") && row.sub().contains("From zero"), row.key());
            check(row.detail().contains("per hour") && !row.detail().contains("null"), row.title());
        }
        int catches = 0;
        for (var family : Bestiary.ALL) {
            var mob = HuntFishing.forMob(family);
            var row = find(hunts, family.id());
            if (mob == null) continue;
            catches++;
            check(
                    row.detail().contains(mob.spot()) && row.detail().contains(mob.advice()),
                    family.id());
        }
        check(catches == 84, "Expected 84 fishing families");
        check(find(hunts, "foraging_2.nessie").detail().contains("Fishing 25"), "Nessie");
        check(find(hunts, "fishing.lava.lord_jawbus").detail().contains("Lava rod"), "Jawbus");
        check(
                find(hunts, "foraging_2.stridersurfer").detail().contains("wild spawn"),
                "Stridersurfer");
        String id = "mining_3.littlefoot";
        check(find(hunts, id).value().equals("~5h–25h"), find(hunts, id).toString());
        var home = FieldNotes.hunts(Map.of(id, 4L), List.of("Next tier", "Read in game", "Time"));
        check(home.size() == 1 && home.getFirst().value().equals("~1h–5h"), "one mob");
        var complete =
                FieldNotes.hunts(Map.of(id, 1000000L), List.of("Max", "Read in game", "Name"));
        check(complete.getFirst().value().equals("Maxed"), "maxed");
        String name = "Bestiary ➜ Dwarven Mines";
        var icon =
                new MenuReading.Item(
                        11, "", "Littlefoot", 1, List.of("Littlefoot Bonuses", "Kills: 4"));
        var counts = BestiaryMenus.parse(name, List.of(icon));
        check(counts.equals(Map.of(id, 4L)), "page parse " + counts);
        check(BestiaryMenus.parse(name, List.of(icon, icon)).isEmpty(), "duplicate reading");
        check(BestiaryMenus.parse("Storage", List.of(icon)).isEmpty(), "foreign page");
        var page = new PublicClient.Page();
        Object a = new Object(), b = new Object();
        page.read(a, name, counts, 1000);
        page.read(b, name, counts, 1400);
        check(page.recent(1500).isEmpty(), "unstable");
        page.read(b, name, counts, 1800);
        check(page.recent(1900).equals(counts), "stable");
        page.leave();
        check(page.recent(122000).isEmpty(), "expired");
        var spots = FieldNotes.pins("Both");
        check(
                spots.size() == FieldNotes.pins("Fish").size() + FieldNotes.pins("Frogs").size(),
                "island filter");
        check(spots.stream().anyMatch(r -> r.matches("vanille slugfish")), "open lava");
        check(spots.stream().anyMatch(r -> r.matches("tree frog cave")), "cave");
        for (var spot : TrophySpot.ALL)
            if (spot.fixed()) {
                check(TrophySurvey.forIsland(spot.frogs()) != null, "relief");
                var m =
                        TrophyMap.fit(null, spot.frogs(), 98, 36, Set.of(spot.key()))
                                .markers
                                .getFirst();
                check(
                        m.anchorX() >= 0
                                && m.anchorX() < 98
                                && m.anchorY() >= 0
                                && m.anchorY() < 36,
                        spot.key());
            }
        System.out.println(
                "Offline    " + hunts.size() + " families, " + spots.size() + " trophy routes");
    }

    static void orders(Core.Market market, int replay) {
        long now = market.updated();
        var book = build(Tool.BAZAAR, defaults(Tool.BAZAAR), market, now, Map.of());
        check(book.size() > 500, "quotes " + book.size());
        check(
                build(Tool.BAZAAR, defaults(Tool.BAZAAR), market, now + 300001, Map.of()).isEmpty(),
                "expired");
        var forge = ForgeBoard.all(market, defaults(Tool.FORGE));
        var layered = ForgeBoard.all(market, List.of("Profit", "Forge layers", "Any"));
        int quoted = 0;
        for (var route : forge) {
            check(!route.detail().contains("null"), "missing price");
            if (Double.isFinite(route.sort())) quoted++;
        }
        check(quoted > 5, "no prices");
        check(
                book.stream().noneMatch(r -> r.detail().contains("For 1 units")),
                "singular quantity");
        var first = find(forge, "GOLDEN_PLATE");
        var nested = find(layered, "GOLDEN_PLATE");
        check(
                first.detail().contains("Refined Diamond")
                        && nested.detail().contains("Enchanted Diamond Block"),
                nested.detail());
        check(ForgeBoard.route("GOLDEN_PLATE", true).seconds() > 21600, "lower job time");
        check(!ForgeBoard.route("PERFECT_PLATE", true).buy().containsKey("UMBER_PLATE"), "nested");
        check(
                ForgeBoard.all(market, List.of("Name", "Buy", "2h")).stream()
                        .noneMatch(r -> r.key().equals("GOLDEN_PLATE")),
                "time");
        var inferno = build(Tool.INFERNO, defaults(Tool.INFERNO), market, now, Map.of());
        check(inferno.size() == 21, "fuel options " + inferno.size());
        check(inferno.stream().anyMatch(r -> Double.isFinite(r.sort())), "no minion prices");
        var shards = build(Tool.SHARDS, defaults(Tool.SHARDS), market, now, Map.of());
        check(shards.size() == 326, "shards " + shards.size());
        check(shards.stream().anyMatch(r -> r.matches("nature elemental C1 grove")), "search");
        var engine = new ShardPlanner(new ShardPlanner.Settings(), market, now);
        int fusion = 0;
        for (int i = 0; i < ShardPlanner.ALL.length; i += 13) {
            var shard = ShardPlanner.ALL[i];
            if (shard.quest()) continue;
            String result = compare(engine, i, quantity(shard, "Rank 5"));
            check(!result.isBlank() && !result.contains("NaN"), shard.name());
            if (result.contains("Fuse in this order")) fusion++;
        }
        check(fusion > 0, "fusion");
        System.out.println(
                "Replay "
                        + replay
                        + "    "
                        + book.size()
                        + " markets, "
                        + quoted
                        + " ranked Forge jobs, "
                        + fusion
                        + " sample fusions, "
                        + inferno.stream().filter(r -> Double.isFinite(r.sort())).count()
                        + " fuel prices");
    }

    static void guide() throws Exception {
        long now = System.currentTimeMillis();
        var all = build(Tool.SHARDS, defaults(Tool.SHARDS), null, now, Map.of());
        for (var tab : ShardGuide.Tab.values()) {
            for (int i = 0; i < tab.groups().size(); i++) {
                var filtered = ShardGuide.select(all, tab, i);
                check(filtered.size() == tab.groups().get(i).items().size(), tab.label);
                for (var row : filtered)
                    check(
                            row.detail().contains("At rank 10") && !row.detail().contains("null"),
                            row.title());
            }
        }
        var echoes = ShardGuide.select(all, ShardGuide.Tab.ECHOES, 0);
        check(
                echoes.size() == 14
                        && echoes.getFirst().detail().startsWith("Boosts active ranks")
                        && echoes.getFirst().detail().contains("Coralot"),
                "Echo targets");
        var honey = ShardGuide.select(all, ShardGuide.Tab.HONEY, 1);
        check(
                honey.size() == 2 && honey.stream().allMatch(r -> r.value().equals("No quote")),
                "offline hives");
        Path config = Files.createTempDirectory("skyopt-public-rates");
        Path home = config.resolve("ShardProfits");
        Path rates = home.resolve("shard_grind_rates.json");
        Path recipes = home.resolve("shard_entries.json");
        try {
            var empty = ShardGuide.runs(config, null, now);
            check(
                    empty.getFirst().detail().contains("FrostingShadow") && !Files.exists(home),
                    "no writes");
            Files.createDirectory(home);
            String source =
                    """
                {"list":[{"id":"SHARD_HAWK","perHour":"51.25"},{"id":"SHARD_EMBER","perHour":"NaN"}]}
                """;
            String plans =
                    """
                {"list":[{"id":"SHARD_JUNE_BUG","production":"0","recipe":{"shards_crafted":"1",
                "grind_shards":[{"id":"SHARD_HAWK","shards_required":"5"}],
                "buy_shards":[{"id":"SHARD_CHAMELEON","shards_required":"1"}]}}]}
                """;
            Files.writeString(rates, source);
            Files.writeString(recipes, plans);
            var market =
                    new Core.Market(
                            now,
                            Map.of(
                                    "SHARD_CHAMELEON",
                                            new Core.Book(
                                                    List.of(
                                                            new Core.Level(100, 4),
                                                            new Core.Level(150, 6)),
                                                    List.of()),
                                    "SHARD_HAWK",
                                            new Core.Book(
                                                    List.of(), List.of(new Core.Level(20, 50))),
                                    "SHARD_JUNE_BUG",
                                            new Core.Book(
                                                    List.of(), List.of(new Core.Level(1000, 10)))));
            var rows = ShardGuide.runs(config, market, now);
            check(rows.size() == 2 && rows.getFirst().sort() == 8575, "full batches and fees");
            String info = rows.getFirst().detail();
            check(
                    info.contains("Fuse for 7.59k more")
                            && rows.getFirst().matches("FrostingShadow")
                            && info.contains("Skipped 1")
                            && info.contains("10 full batches"),
                    info);
            check(
                    ShardGuide.runs(config, market, now + 900000).stream()
                            .noneMatch(row -> Double.isFinite(row.sort())),
                    "stale prices");
            check(
                    source.equals(Files.readString(rates))
                            && plans.equals(Files.readString(recipes)),
                    "preserve files");
        } finally {
            Files.deleteIfExists(recipes);
            Files.deleteIfExists(rates);
            Files.deleteIfExists(home);
            Files.deleteIfExists(config);
        }
    }

    public static void main(String[] args) throws Exception {
        guide();
        check(Tool.values().length == 6, "tools");
        atlas();
        check(Core.Facts.load().maxSlots() == Core.MAX_MINIONS, "max slots in catalogue");
        check(options(Tool.INFERNO).get(1).values().getLast().equals("33"), "last minion choice");
        var tooMany = new Core.Setup();
        try {
            tooMany.setSlots(34);
            throw new AssertionError("34 minions accepted");
        } catch (IllegalArgumentException expected) {
            check(tooMany.slots == 0, "out of range limit rejected");
        }
        for (int tier = 1; tier <= 11; tier++) {
            var variants = inferno(null, tier, 33, 72, 0);
            check(variants.size() == 21, "maximum fleet at tier " + tier);
        }
        for (Tool t : Tool.values()) {
            var rows = build(t, defaults(t), null, 1L, Map.of());
            if (t == Tool.BAZAAR) check(rows.isEmpty(), "offline market");
            else check(!rows.isEmpty(), t.name());
            if (t == Tool.FORGE || t == Tool.INFERNO)
                check(rows.stream().noneMatch(r -> Double.isFinite(r.sort())), "offline profits");
        }
        check(args.length == 5, "five market examples");
        for (int n = 0; n < args.length; n++)
            orders(BazaarClient.parse(Files.readString(Path.of(args[n]))), n + 1);
        System.out.println("Public checks passed    " + checks);
    }
}
