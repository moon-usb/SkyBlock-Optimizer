package dev.skyblockoptimizer;

/** Optional one-request integration check. No login, player identifiers, retries or disk cache. */
public final class PublicMarketCheck {
    public static void main(String[] args) throws Exception {
        var client = new BazaarClient();
        client.refresh();
        long stop = System.currentTimeMillis() + 25_000;
        while (client.loading() && System.currentTimeMillis() < stop) Thread.sleep(80);
        var live = client.snapshot();
        if (live == null || !live.fresh(System.currentTimeMillis())) throw new AssertionError(client.status());
        System.out.println("Live Bazaar " + live.books().size() + " books, age " + (System.currentTimeMillis()-live.updated())/1000 + "s");
        PublicChecks.orders(live, 0);
    }
}
