package dev.skyblockoptimizer;

import java.util.*;
import java.util.concurrent.*;
import static dev.skyblockoptimizer.PublicTools.*;

/** Only the worker touches the fusion graph and plans. Each screen keeps one result in flight.
 * Discarding a stale request never overwrites a newer selection. */
final class PublicTasks {
    private static final ExecutorService WORK =
            new ThreadPoolExecutor(
                    0,
                    1,
                    15,
                    TimeUnit.SECONDS,
                    new LinkedBlockingQueue<>(),
                    job -> {
                        Thread thread = new Thread(job, "skyopt-catalogue");
                        thread.setPriority(Thread.NORM_PRIORITY - 1);
                        thread.setDaemon(true);
                        return thread;
                    });
    private static volatile BazaarClient prices;
    private Core.Market compared;
    private ShardPlanner planner;
    private CompletableFuture<List<Entry>> list;
    private CompletableFuture<String> comparison;

    static Core.Market snapshot(long now) {
        var q = prices == null ? null : prices.snapshot();
        return q != null && q.fresh(now) ? q : null;
    }

    static void request() {
        WORK.execute(
                () -> {
                    if (prices == null) prices = new BazaarClient();
                    prices.requestIfNeeded(true, System.currentTimeMillis());
                });
    }

    static void refresh() {
        if (prices == null) request();
        else prices.refresh();
    }

    static String status(Core.Market showing, long now) {
        if (prices == null || prices.loading()) return "Checking prices";
        if (showing == null) return prices.status().startsWith("Wait") ? "Wait 30s" : "Offline";
        long seconds = Math.max(0, (now - showing.updated()) / 1000);
        return "Prices  " + (seconds < 60 ? "< 1m" : seconds / 60 + "m") + " ago";
    }

    void build(Tool tool, List<String> filters, Core.Market data, Map<String, Long> kills) {
        cancel();
        list =
                CompletableFuture.supplyAsync(
                        () ->
                                PublicTools.build(
                                        tool, filters, data, System.currentTimeMillis(), kills),
                        WORK);
    }

    void shards(ShardGuide.Tab tab, int group, List<String> filters, Core.Market data) {
        cancel();
        list =
                CompletableFuture.supplyAsync(
                        () -> {
                            long now = System.currentTimeMillis();
                            if (tab == ShardGuide.Tab.RUNS)
                                return ShardGuide.runs(
                                        net.fabricmc.loader.api.FabricLoader.getInstance()
                                                .getConfigDir(),
                                        data,
                                        now);
                            var rows = PublicTools.build(Tool.SHARDS, filters, data, now, Map.of());
                            return ShardGuide.select(rows, tab, group);
                        },
                        WORK);
    }

    void compare(int id, String amount, Core.Market data) {
        cancelComparison();
        comparison =
                CompletableFuture.supplyAsync(
                        () -> {
                            if (compared != data) {
                                planner =
                                        new ShardPlanner(
                                                new ShardPlanner.Settings(),
                                                data,
                                                System.currentTimeMillis());
                                compared = data;
                            }
                            return PublicTools.compare(
                                    planner, id, quantity(ShardPlanner.ALL[id], amount));
                        },
                        WORK);
    }

    boolean working() {
        return list != null;
    }

    boolean comparing() {
        return comparison != null;
    }

    List<Entry> rows() {
        if (list == null || !list.isDone()) return null;
        var done = list;
        list = null;
        return done.join();
    }

    String result() {
        if (comparison == null || !comparison.isDone()) return null;
        var done = comparison;
        comparison = null;
        return done.join();
    }

    void cancelComparison() {
        if (comparison != null) comparison.cancel(false);
        comparison = null;
    }

    void cancel() {
        cancelComparison();
        if (list != null) list.cancel(false);
        list = null;
    }
}
