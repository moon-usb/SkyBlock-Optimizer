package dev.skyblockoptimizer;

import com.google.gson.*;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

/** Background public market requests. No API key or player information is sent. */
public final class BazaarClient {
    private final ExecutorService worker =
            Executors.newSingleThreadExecutor(
                    r -> {
                        var t = new Thread(r, "sbo-prices");
                        t.setDaemon(true);
                        return t;
                    });
    private final HttpClient client =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private volatile Core.Market snapshot;
    private volatile String status = "Prices not loaded. Choose Refresh prices.";
    private volatile boolean loading;
    private long lastAttempt;

    public Core.Market snapshot() {
        return snapshot;
    }

    boolean loading() {
        return loading;
    }

    public String status() {
        return status;
    }

    /** Opening a priced tool may request a public quote. Keep failures quiet until
     * the next two-minute window and leave manual refresh available after 30 seconds. */
    static boolean needsQuote(
            boolean enabled, boolean busy, Core.Market market, long attempted, long now) {
        return enabled
                && !busy
                && (attempted == 0 || now - attempted >= 120_000)
                && (market == null || !market.fresh(now));
    }

    // Rejoining after a failed request should wait only for the rest of the
    // existing cooldown. Do not start another full wait at the next island.
    synchronized long nextCheck(long now) {
        return nextCheck(lastAttempt, now);
    }

    static long nextCheck(long attempted, long now) {
        return attempted <= 0 || attempted > now ? now + 120_000 : attempted + 120_000;
    }

    synchronized void requestIfNeeded(boolean enabled, long now) {
        if (needsQuote(enabled, loading, snapshot, lastAttempt, now)) refresh();
    }

    // A visible planner keeps using the last valid price during a refresh.
    // Allow thirty seconds for the reply, without extending the server timestamp.
    static boolean dueOnScreen(boolean busy, Core.Market market, long attempted, long now) {
        if (needsQuote(true, busy, market, attempted, now)) return true;
        return !busy
                && market != null
                && market.fresh(now)
                && now - market.updated() >= 270_000
                && (attempted == 0 || now - attempted >= 120_000);
    }

    synchronized void requestVisible(long now) {
        if (dueOnScreen(loading, snapshot, lastAttempt, now)) refresh();
    }

    /** The same cooldown applies to the header, Forge results and individual shard orders. */
    record Hint(String title, String detail, boolean refresh) {}

    synchronized Hint hint(long now) {
        return hint(snapshot, loading, lastAttempt, now);
    }

    static Hint hint(Core.Market snapshot, boolean loading, long lastAttempt, long now) {
        if (snapshot != null && snapshot.fresh(now)) return null;
        if (loading) return new Hint("Checking prices", "The results will update here.", false);
        if (lastAttempt > 0 && now >= lastAttempt && now - lastAttempt < 30_000) {
            long seconds = Math.ceilDiv(30_000 - (now - lastAttempt), 1000L);
            return new Hint(
                    "Waiting for prices",
                    "Prices are unavailable. Try again in "
                            + seconds
                            + (seconds == 1 ? " second." : " seconds."),
                    false);
        }
        return snapshot == null
                ? new Hint(
                        "Get current prices", "Check public Bazaar prices to compare costs.", true)
                : new Hint(
                        "Refresh old prices",
                        "Prices expire after five minutes. Check again for a current comparison.",
                        true);
    }

    public synchronized void refresh() {
        if (loading) return;
        if (System.currentTimeMillis() - lastAttempt < 30000) {
            status = "Wait 30 seconds between refreshes.";
            return;
        }
        loading = true;
        lastAttempt = System.currentTimeMillis();
        status = "Refreshing prices...";
        CompletableFuture.runAsync(
                () -> {
                    try {
                        var request =
                                HttpRequest.newBuilder(
                                                URI.create(
                                                        "https://api.hypixel.net/v2/skyblock/bazaar"))
                                        .timeout(Duration.ofSeconds(20))
                                        .header("Accept", "application/json")
                                        .GET()
                                        .build();
                        var response =
                                client.send(
                                        request,
                                        HttpResponse.BodyHandlers.limiting(
                                                HttpResponse.BodyHandlers.ofByteArray(),
                                                8 * 1024 * 1024));
                        if (response.statusCode() != 200
                                || response.body().length > 8 * 1024 * 1024)
                            throw new IllegalStateException("Unavailable prices");
                        var next =
                                parse(
                                        new String(
                                                response.body(),
                                                java.nio.charset.StandardCharsets.UTF_8));
                        if (!next.fresh(System.currentTimeMillis()))
                            throw new IllegalStateException("Stale server response");
                        snapshot = next;
                        status = "Prices updated. Usable for five minutes.";
                    } catch (Exception e) {
                        status = "Prices unavailable. Try Refresh prices again later.";
                    } finally {
                        loading = false;
                    }
                },
                worker);
    }

    /** Hypixel buy_summary is the offer side paid by instant buyers. Do not swap the sides. */
    public static Core.Market parse(String json) {
        var root = JsonParser.parseString(json).getAsJsonObject();
        if (!root.has("success") || !root.get("success").getAsBoolean())
            throw new IllegalArgumentException("API failure");
        var books = new LinkedHashMap<String, Core.Book>();
        for (var e : root.getAsJsonObject("products").entrySet())
            try {
                var p = e.getValue().getAsJsonObject();
                books.put(
                        e.getKey(),
                        new Core.Book(
                                levels(p.getAsJsonArray("buy_summary")),
                                        levels(p.getAsJsonArray("sell_summary")),
                                volume(p, "sellMovingWeek"), volume(p, "buyMovingWeek")));
            } catch (RuntimeException ignored) {
                /* Bad products remain unpriced, never free. */
            }
        if (books.isEmpty()) throw new IllegalArgumentException("No valid products");
        return new Core.Market(root.get("lastUpdated").getAsLong(), books);
    }

    private static double volume(JsonObject product, String key) {
        try {
            double n = product.getAsJsonObject("quick_status").get(key).getAsDouble();
            return Double.isFinite(n) && n > 0 && n <= 1e15 ? n : 0;
        } catch (RuntimeException ignored) {
            return 0;
        }
    }

    private static List<Core.Level> levels(JsonArray array) {
        if (array == null || array.size() > 100)
            throw new IllegalArgumentException("Invalid summary");
        var list = new ArrayList<Core.Level>();
        for (var row : array) {
            var o = row.getAsJsonObject();
            list.add(
                    new Core.Level(
                            o.get("pricePerUnit").getAsDouble(), o.get("amount").getAsDouble()));
        }
        return list;
    }
}
