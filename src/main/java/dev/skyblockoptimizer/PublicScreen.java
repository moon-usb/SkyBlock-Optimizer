package dev.skyblockoptimizer;

import java.util.*;
import java.util.concurrent.CompletionException;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import static dev.skyblockoptimizer.PublicTools.*;
import static dev.skyblockoptimizer.SkyInk.*;

/** A compact catalogue with type-to-search, reversible filters and one scrollable explanation. */
final class PublicScreen extends Screen {
    private final PublicTasks tasks = new PublicTasks();
    private final Map<String, Long> kills;
    private final List<Hit> hits = new ArrayList<>();
    private final EnumMap<Tool, List<String>> choices = new EnumMap<>(Tool.class);
    private Tool tool;
    private List<Choice> controls = List.of();
    private List<Entry> rows = List.of(), shown = List.of();
    private List<Tool> cards = List.of(Tool.values());
    private Core.Market market;
    private String query = "", returnQuery = "", desired = "", details = "", error = "";
    private int selected, offset, capacity = 1, scroll, scrollMax, divider, columns = 2;
    private boolean allText, pickingCount;
    private ShardGuide.Tab tab = ShardGuide.Tab.ALL_SHARDS;
    private int group;
    private boolean pricesFirst;
    private long start;
    private TrophyMap map;
    private TrophySpot spot;

    PublicScreen(Tool initial, Map<String, Long> kills) {
        super(Component.literal("SkyBlock Optimizer"));
        this.kills = kills;
        open(initial);
    }

    private void open(Tool next) {
        if (tool == null) returnQuery = query;
        tab = ShardGuide.Tab.ALL_SHARDS;
        group = 0;
        pricesFirst = false;
        pickingCount = false;
        tool = next;
        hits.clear();
        query = next == null ? returnQuery : "";
        allText = false;
        market = null;
        desired = "";
        selected = offset = scroll = 0;
        start = System.currentTimeMillis();
        tasks.cancel();
        if (tool == null) {
            filter(false);
            return;
        }
        controls = options(tool);
        choices.computeIfAbsent(
                tool,
                key -> new ArrayList<>(controls.stream().map(c -> c.values().getFirst()).toList()));
        if (tool.prices) {
            market = PublicTasks.snapshot(start);
            PublicTasks.request();
        }
        rebuild(false);
    }

    private Entry current() {
        return selected < shown.size() ? shown.get(selected) : null;
    }

    private void rebuild(boolean retain) {
        if (retain && current() != null) desired = current().key();
        if (!retain) desired = "";
        selected = offset = scroll = 0;
        rows = shown = List.of();
        details = error = "";
        spot = null;
        hits.clear();
        if (tool == Tool.SHARDS) tasks.shards(tab, group, List.copyOf(choices.get(tool)), market);
        else tasks.build(tool, List.copyOf(choices.get(tool)), market, kills);
    }

    @Override
    public void tick() {
        if (tool == null) return;
        if (tool.prices) {
            var next = PublicTasks.snapshot(System.currentTimeMillis());
            if (market != next) {
                boolean keep = market != null || selected > 0 || !query.isBlank();
                market = next;
                if (next == null) PublicTasks.request();
                rebuild(keep);
            }
        }
        try {
            var fresh = tasks.rows();
            if (fresh != null) {
                rows = fresh;
                filter(true);
            }
            String result = tasks.result();
            if (result != null) {
                details = priceText(result);
                scroll = 0;
            }
        } catch (CompletionException failure) {
            System.getLogger("skyblock_optimizer")
                    .log(System.Logger.Level.WARNING, "Tool failed", failure.getCause());
            if (current() == null) error = "Reopen this tool to try again.";
            else details = "Could not compare this route. Choose another shard or refresh prices.";
        }
    }

    private void filter(boolean retain) {
        hits.clear();
        offset = selected = scroll = 0;
        if (tool == null) {
            cards = Arrays.stream(Tool.values()).filter(t -> t.matches(query)).toList();
            return;
        }
        shown = query.isBlank() ? rows : rows.stream().filter(r -> r.matches(query)).toList();
        if (retain && !desired.isEmpty())
            for (int i = 0; i < shown.size(); i++)
                if (shown.get(i).key().equals(desired)) {
                    selected = i;
                    break;
                }
        desired = "";
        choose(selected);
    }

    private void choose(int index) {
        tasks.cancelComparison();
        selected = Math.clamp(index, 0, Math.max(0, shown.size() - 1));
        scroll = 0;
        spot = null;
        var row = current();
        if (row == null) return;
        if (selected < offset) offset = selected;
        if (selected >= offset + capacity) offset = selected - capacity + 1;
        details = row.detail();
        if (tool == Tool.SHARDS && tab != ShardGuide.Tab.RUNS) {
            int id = Integer.parseInt(row.key());
            if (!ShardPlanner.ALL[id].quest()) {
                if (market == null)
                    details =
                            priceText(
                                    row.sub()
                                            + "\n\nRefresh Bazaar prices to compare direct purchases with fusions.");
                else {
                    details = priceText("Comparing purchases and fusions…");
                    tasks.compare(id, choices.get(tool).getFirst(), market);
                }
            }
        }
        if (tool == Tool.TROPHIES)
            for (var pin : TrophySpot.ALL) if (pin.key().equals(row.key())) spot = pin;
    }

    private String priceText(String quote) {
        if (tab == ShardGuide.Tab.ALL_SHARDS || current() == null) return quote;
        var info = current().detail();
        return pricesFirst ? quote + "\n\n" + info : info + "\n\n" + quote;
    }

    private void pickGuide(ShardGuide.Tab next, int section) {
        tab = next;
        group = section;
        query = "";
        pricesFirst = allText = false;
        rebuild(false);
    }

    private void cycle(int index, int step) {
        if (tool == Tool.INFERNO && index == 1 && step == 1) {
            pickingCount = true;
            hits.clear();
            return;
        }
        var values = controls.get(index).values();
        var settings = choices.get(tool);
        int i = values.indexOf(settings.get(index));
        settings.set(index, values.get(Math.floorMod(i + step, values.size())));
        rebuild(
                tool == Tool.SHARDS
                        || tool == Tool.FORGE && index == 1
                        || tool == Tool.BAZAAR && index == 0);
    }

    private void back() {
        if (tool == null) onClose();
        else open(null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        tasks.cancel();
        super.removed();
    }

    private record Hit(int x, int y, int w, int h, Runnable left, Runnable right) {
        boolean has(double mx, double my) {
            return mx >= x && my >= y && mx < x + w && my < y + h;
        }
    }

    private boolean zone(int x, int y, int w, int h, Runnable run) {
        var hit = new Hit(x, y, w, h, run, null);
        hits.add(hit);
        return hit.has(mx, my);
    }

    private int mx, my;

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        for (var hit : hits)
            if (hit.has(e.x(), e.y())) {
                if (e.button() == 0) hit.left.run();
                else if (e.button() == 1 && hit.right != null) hit.right.run();
                return true;
            }
        return false;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (pickingCount || tool == null || dy == 0) return false;
        int step = (int) Math.copySign(Math.ceil(Math.min(5, Math.abs(dy))), -dy);
        if (x >= divider) scroll = Math.clamp(scroll + step * 2, 0, scrollMax);
        else offset = Math.clamp(offset + step, 0, Math.max(0, shown.size() - capacity));
        return true;
    }

    private void search(String value) {
        allText = false;
        query = value;
        filter(false);
    }

    @Override
    public boolean charTyped(CharacterEvent c) {
        if (pickingCount || !c.isAllowedChatCharacter()) return false;
        String prefix = allText ? "" : query;
        if (prefix.length() < 48 && (!prefix.isEmpty() || !c.codepointAsString().isBlank()))
            search(prefix + c.codepointAsString());
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        int k = e.key();
        if (pickingCount) {
            if (k == 256) pickingCount = false;
            return true;
        }
        if (k == 256) {
            if (!query.isEmpty()) search("");
            else back();
        } else if ((k == 75 || k == 65 || k == 70) && e.hasControlDown()) allText = true;
        else if (k == 259 || k == 261) {
            if (!query.isEmpty())
                search(
                        allText || e.hasControlDown() || k == 261
                                ? ""
                                : query.substring(0, query.offsetByCodePoints(query.length(), -1)));
        } else if (tool == null) {
            if ((k == 257 || k == 335) && !cards.isEmpty()) open(cards.get(selected));
            else if (k >= 262 && k <= 265)
                selected =
                        Math.clamp(
                                selected
                                        + (k == 262
                                                ? 1
                                                : k == 263 ? -1 : k == 264 ? columns : -columns),
                                0,
                                Math.max(0, cards.size() - 1));
        } else if (k == 264 || k == 265) choose(selected + (k == 264 ? 1 : -1));
        else if (k == 266 || k == 267)
            scroll = Math.clamp(scroll + (k == 267 ? 5 : -5), 0, scrollMax);
        else if (k == 268 || k == 269) choose(k == 268 ? 0 : shown.size() - 1);
        return true;
    }

    private void chip(
            GuiGraphicsExtractor g,
            String title,
            int x,
            int y,
            int w,
            int accent,
            Runnable action) {
        boolean hover = zone(x, y, w, 20, action);
        edge(g, x, y, w, 20, hover ? accent : BORDER, hover ? mix(TILE, accent, 15) : TILE);
        center(g, title, x, y + 5, w, 10, true, hover ? TEXT : accent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        mx = mouseX;
        my = mouseY;
        hits.clear();
        int w = Math.min(width - 12, tool == null ? 658 : 800);
        int h = Math.min(height - 8, tool == null ? 372 : 526);
        long now = System.currentTimeMillis();
        int x = (width - w) / 2, y = (height - h) / 2;
        int hue = tool == null ? AQUA : tool.accent;
        int pad = w >= 480 ? 12 : 7;
        rect(g, 0, 0, width, height, 0xb8090e19);
        panel(g, x - 2, y + 3, w + 4, h, 0x77000000);
        edge(g, x, y, w, h, BORDER, CANVAS);
        rect(g, x + 6, y, w - 12, 1, mix(CANVAS, hue, 74));
        x += pad;
        w -= 2 * pad;
        int bottom = y + h - 20;
        y += 7;
        if (tool == null) {
            icon(g, "nether_star", x + 1, y, 20);
            text(g, "SkyBlock Optimizer", x + 27, y + 2, w - 78, 15, true, TEXT);
        } else {
            boolean over = zone(x, y, 24, 21, this::back);
            panel(g, x, y, 24, 21, over ? RAISED : TILE);
            backArrow(g, x + 12, y + 10, hue);
            icon(g, tool.icon, x + 30, y + 2, 16);
            int end = tool.prices ? (w >= 380 ? 183 : 99) : 36;
            text(g, tool.title, x + 51, y + 3, w - 51 - end, w > 440 ? 14 : 12, true, TEXT);
            if (tool.prices) {
                String status = PublicTasks.status(market, now);
                if (w >= 380)
                    right(
                            g,
                            status,
                            x + w - 92,
                            y + 5,
                            102,
                            10,
                            false,
                            market == null ? MUTED : GREEN);
                chip(g, "Refresh", x + w - 87, y, 59, hue, PublicTasks::refresh);
            }
        }
        chip(g, "×", x + w - 23, y, 23, MUTED, this::onClose);
        y += 27;
        boolean hover = zone(x, y, w - 26, 21, () -> allText = true);
        edge(g, x, y, w, 21, hover || allText ? hue : BORDER, NAV);
        if (allText && !query.isEmpty())
            panel(
                    g,
                    x + 5,
                    y + 3,
                    Math.min(w - 42, SkyInk.width(query, 10, false) + 6),
                    15,
                    mix(NAV, hue, 28));
        String hint =
                tool == null
                        ? "Type to find a tool"
                        : switch (tool) {
                            case SHARDS ->
                                    tab == ShardGuide.Tab.RUNS
                                            ? "Find a saved run"
                                            : "Search by attribute, shard or code";
                            case BESTIARY -> "Search by mob or area";
                            case TROPHIES -> "Search by catch or fishing spot";
                            case BAZAAR -> "Find a Bazaar item";
                            case FORGE -> "Find a Forge recipe";
                            case INFERNO -> "Search by fuel or material";
                        };
        text(
                g,
                query.isEmpty() ? hint : query,
                x + 8,
                y + 5,
                w - 62,
                10,
                false,
                query.isEmpty() ? MUTED : TEXT);
        if (query.isEmpty()) right(g, "Ctrl K", x + w - 8, y + 5, 46, 10, true, hue);
        else chip(g, "×", x + w - 25, y, 24, hue, () -> search(""));
        y += 27;
        int lift = (int) (4 * Math.pow(1 - Math.clamp((now - start) / 150d, 0d, 1d), 2));
        if (tool == null) {
            home(g, x, y + lift, w, bottom - y - 5);
            text(g, "Select a tool or type its name", x, bottom + 2, w - 70, 9, false, MUTED);
            right(g, "0.2.0 β1", x + w, bottom + 2, 72, 9, true, AQUA);
            return;
        }

        if (tool == Tool.SHARDS) {
            shardBar(g, x, y, w, hue);
            y += 24;
        }
        boolean runs = tab == ShardGuide.Tab.RUNS;
        boolean guided = tab != ShardGuide.Tab.ALL_SHARDS && !runs;
        int n = controls.size();
        int button =
                guided
                        ? (w >= 455 ? 104 : 79)
                        : Math.min(w >= 440 ? 153 : 134, (w - 4 * (n - 1)) / n);
        if (runs) {
            text(g, ShardGuide.CREDIT, x + 3, y + 5, w - 77, 10, true, hue);
            chip(g, "Reload", x + w - 67, y, 67, hue, () -> rebuild(true));
        } else {
            for (int i = 0; i < n; i++) {
                int j = i, left = x + i * (button + 4);
                var hit = new Hit(left, y, button, 20, () -> cycle(j, 1), () -> cycle(j, -1));
                hits.add(hit);
                var v = choices.get(tool).get(i);
                String label = controls.get(i).label();
                String caption = label + "   " + v;
                if (SkyInk.width(caption, 10, true) > button - 9) caption = v;
                edge(g, left, y, button, 20, hit.has(mx, my) ? hue : BORDER, mix(TILE, hue, 9));
                center(g, caption, left, y + 5, button, 10, true, hue);
            }
            int space = w - n * (button + 4);
            if (guided) guideControls(g, x + button + 4, y, space, hue);
            else if (space > 130)
                right(g, "Right-click a filter to go back", x + w, y + 5, space, 9, false, MUTED);
        }
        y += 26;
        int split = (w - 6) * 49 / 100;
        int body = bottom - y - 3;
        divider = x + split + 3;
        results(g, x, y + lift, split, body - lift, hue);
        detail(g, x + split + 6, y + lift, w - split - 6, body - lift, hue);
        if (pickingCount) countGrid(g, x, y, w, body, hue);
        String help =
                tool.prices && (market == null || w < 380)
                        ? PublicTasks.status(market, now)
                        : switch (tool) {
                            case BESTIARY -> "Open a Bestiary page in game to use its kills";
                            case TROPHIES -> "Check the area before casting";
                            case FORGE -> "Select Inputs to forge the parts yourself";
                            case SHARDS ->
                                    runs
                                            ? "Saved rates with current orders"
                                            : guided && !tasks.working()
                                                    ? tab.groups().get(group).hint()
                                                    : "Select a shard for its shopping list";
                            case BAZAAR -> "Prices cover the whole order";
                            case INFERNO -> "Adjust tier, count and time above";
                        };
        text(g, help, x, bottom + 2, w - 98, 9, false, MUTED);
        right(
                g,
                "Esc   " + (query.isBlank() ? "Back" : "Clear search"),
                x + w,
                bottom + 2,
                95,
                9,
                true,
                hue);
    }

    private void shardBar(GuiGraphicsExtractor g, int x, int y, int w, int hue) {
        var tabs = ShardGuide.Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            var choice = tabs[i];
            int left = x + i * (w + 3) / tabs.length;
            int width = x + (i + 1) * (w + 3) / tabs.length - left - 3;
            boolean hover = zone(left, y, width, 20, () -> pickGuide(choice, 0));
            boolean current = tab == choice;
            edge(g, left, y, width, 20, current || hover ? hue : BORDER, current ? hue : TILE);
            center(
                    g,
                    w < 376 ? choice.shortLabel : choice.label,
                    left,
                    y + 5,
                    width,
                    10,
                    true,
                    current ? NAV : hover ? hue : TEXT);
        }
    }

    private void guideControls(GuiGraphicsExtractor g, int x, int y, int w, int hue) {
        if (tasks.working()) return;
        var groups = tab.groups();
        int span = w - 74;
        if (groups.size() == 1) {
            text(g, groups.getFirst().label(), x + 6, y + 5, span - 10, 10, true, TEXT);
        } else if (span >= groups.size() * 64) {
            for (int j = 0; j < groups.size(); j++) {
                int i = j, size = span / groups.size(), left = x + i * size;
                chip(
                        g,
                        groups.get(i).label(),
                        left,
                        y,
                        size - 4,
                        group == i ? hue : MUTED,
                        () -> pickGuide(tab, i));
                if (i == group) rect(g, left + 4, y + 18, size - 12, 2, hue);
            }
        } else {
            var hit =
                    new Hit(
                            x,
                            y,
                            span - 4,
                            20,
                            () -> pickGuide(tab, (group + 1) % groups.size()),
                            () -> pickGuide(tab, Math.floorMod(group - 1, groups.size())));
            hits.add(hit);
            edge(g, x, y, span - 4, 20, hit.has(mx, my) ? hue : BORDER, TILE);
            center(
                    g,
                    groups.get(group).label() + "   " + (group + 1) + "/" + groups.size() + "  ›",
                    x,
                    y + 5,
                    span - 4,
                    10,
                    true,
                    hue);
        }
        if (current() != null && !ShardPlanner.ALL[Integer.parseInt(current().key())].quest())
            chip(
                    g,
                    pricesFirst ? "Effects" : "Prices",
                    x + w - 72,
                    y,
                    72,
                    hue,
                    () -> {
                        pricesFirst = !pricesFirst;
                        choose(selected);
                    });
    }

    private void countGrid(GuiGraphicsExtractor g, int x, int y, int w, int h, int hue) {
        hits.clear();
        int cols = 9;
        int cw = Math.min(38, (w - 12) / cols), ch = Math.min(27, (h - 24) / 4);
        int left = x + (w - cols * cw) / 2;
        int top = y + (h - 4 * ch - 22) / 2;
        rect(g, x, y, w, h, 0xec0f131d);
        text(g, "Choose your minion count", left + 3, top + 4, cols * cw - 10, 11, true, hue);
        for (int i = 0; i < Core.MAX_MINIONS; i++) {
            String value = Integer.toString(i + 1);
            int a = left + (i % cols) * cw, b = top + 21 + (i / cols) * ch;
            boolean over =
                    zone(
                            a,
                            b,
                            cw,
                            ch,
                            () -> {
                                choices.get(Tool.INFERNO).set(1, value);
                                pickingCount = false;
                                rebuild(false);
                            });
            boolean active = choices.get(Tool.INFERNO).get(1).equals(value);
            panel(g, a + 1, b + 1, cw - 2, ch - 2, over || active ? mix(TILE, hue, 28) : TILE);
            center(g, value, a, b + (ch - 10) / 2, cw, 10, true, over || active ? hue : TEXT);
        }
        zone(
                0,
                0,
                width,
                height,
                () -> {
                    pickingCount = false;
                    hits.clear();
                });
    }

    private void home(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        columns = w >= 505 ? 3 : 2;
        int gap = w >= 470 ? 7 : 4;
        int rows = 6 / columns;
        int cw = (w - gap * (columns - 1)) / columns, ch = (h - gap * (rows - 1)) / rows;
        if (cards.isEmpty())
            center(g, "No tools found. Press Esc to clear.", x, y + h / 2 - 7, w, 11, false, MUTED);
        for (int i = 0; i < cards.size(); i++) {
            var t = cards.get(i);
            int left = x + (i % columns) * (cw + gap), top = y + (i / columns) * (ch + gap);
            boolean over = zone(left, top, cw, ch, () -> open(t));
            boolean focus = over || i == selected;
            int tone = t.accent;
            edge(g, left, top, cw, ch, focus ? tone : BORDER, mix(NAV, tone, over ? 15 : 5));
            int mid = top + ch / 2;
            if (ch >= 78) {
                panel(g, left + 11, mid - 33, 30, 28, mix(TILE, tone, 17));
                icon(g, t.icon, left + 16, mid - 29, 20);
                text(g, t.title, left + 11, mid + 1, cw - 20, 13, true, TEXT);
                text(g, t.summary, left + 11, mid + 18, cw - 18, 10, false, MUTED);
                right(g, "›", left + cw - 12, mid - 31, 18, 15, true, tone);
            } else {
                icon(g, t.icon, left + 7, mid - 8, 16);
                text(g, t.title, left + 29, mid - 12, cw - 32, 11, true, TEXT);
                text(g, t.summary, left + 29, mid + 2, cw - 32, 9, false, MUTED);
            }
        }
    }

    private void track(
            GuiGraphicsExtractor g, int x, int y, int h, int pos, int max, int visible, int hue) {
        if (max < 1 || h < 8) return;
        int length = Math.max(7, h * visible / (max + visible));
        rect(g, x, y, 2, h, BORDER);
        rect(g, x, y + (h - length) * pos / max, 2, length, hue);
    }

    private void results(GuiGraphicsExtractor g, int x, int y, int w, int h, int hue) {
        panel(g, x, y, w, h, NAV);
        String heading =
                switch (tool) {
                    case BAZAAR -> "Buy now";
                    case SHARDS -> tab == ShardGuide.Tab.RUNS ? "Net per hour" : "Direct cost";
                    case INFERNO -> "Net profit";
                    case FORGE ->
                            choices.get(tool).getFirst().equals("Hourly")
                                    ? "Per hour"
                                    : "Net profit";
                    case BESTIARY -> "Rough time";
                    case TROPHIES -> "Location";
                };
        text(
                g,
                shown.size() == 1 ? "1 result" : shown.size() + " results",
                x + 7,
                y + 5,
                w - 75,
                9,
                true,
                MUTED);
        right(g, heading, x + w - 8, y + 5, 69, 9, true, hue);
        y += 19;
        h -= 22;
        capacity = Math.max(1, h / (h < 165 ? 28 : 32));
        int rh = Math.min(39, h / capacity);
        int max = Math.max(0, shown.size() - capacity);
        offset = Math.min(max, offset);
        if (shown.isEmpty()) {
            String msg =
                    tasks.working()
                            ? "Loading…"
                            : !error.isEmpty()
                                    ? error
                                    : tool == Tool.BAZAAR && market == null
                                            ? "Waiting for prices"
                                            : tool == Tool.BESTIARY && rows.isEmpty()
                                                    ? "No recent page"
                                                    : "No matches";
            center(g, msg, x, y + 8, w, 10, false, MUTED);
            return;
        }
        for (int i = 0; i < capacity && offset + i < shown.size(); i++) {
            int index = offset + i;
            var row = shown.get(index);
            int top = y + rh * i;
            boolean hover = zone(x + 2, top, w - 5, rh, () -> choose(index));
            boolean active = selected == index;
            if (active || hover) {
                panel(g, x + 3, top, w - 7, rh - 1, active ? mix(TILE, hue, 16) : RAISED);
                if (active) rect(g, x + 3, top + 3, 2, rh - 7, hue);
            }
            int line = top + (rh - 24) / 2;
            int valueWidth = Math.min(w / 2, SkyInk.width(row.value(), 10, true) + 4);
            text(g, row.title(), x + 9, line, w - 19 - valueWidth, 10, true, TEXT);
            right(
                    g,
                    row.value(),
                    x + w - 9,
                    line,
                    valueWidth,
                    10,
                    true,
                    row.value().startsWith("−") ? CORAL : active ? hue : TEXT);
            text(g, row.sub(), x + 9, line + 13, w - 17, 9, false, MUTED);
        }
        track(g, x + w - 3, y, h, offset, max, capacity, hue);
    }

    private String lastBody;
    private int lastWidth;
    private List<String> wrapped = List.of();

    private void detail(GuiGraphicsExtractor g, int x, int y, int w, int h, int hue) {
        panel(g, x, y, w, h, TILE);
        int stop = y + h - 5;
        x += 8;
        y += 7;
        w -= 16;
        String title, body;
        var row = current();
        if (row == null) {
            title = tool.title;
            if (tasks.working()) body = "Preparing results…";
            else if (!error.isEmpty()) body = error;
            else if (tool == Tool.BAZAAR && market == null)
                body =
                        "This page needs public Bazaar prices. If prices stay offline, try Refresh in a moment.";
            else if (tool == Tool.BESTIARY && rows.isEmpty())
                body =
                        "Open the matching Bestiary section in game for one second, then return within two minutes. Only the last page is used.";
            else body = "Try a shorter search or change the filters above.";
        } else {
            title = row.title();
            body = details;
        }
        var heading = wrap(title, w, 11, true);
        for (int i = 0; i < Math.min(2, heading.size()); i++) {
            text(g, heading.get(i), x, y, w, 11, true, hue);
            y += 13;
        }
        rect(g, x, y + 3, w, 1, mix(TILE, hue, 23));
        y += 9;
        if (row != null && spot != null && spot.fixed() && w >= 98 && stop - y >= 79) {
            int height = Math.clamp((stop - y) * 4 / 10, 36, 136);
            map = TrophyMap.fit(map, spot.frogs(), w, height, Set.of(spot.key()));
            panel(g, x, y, w, height, CANVAS);
            if (TrophySurface.draw(g, map, x, y)) {
                for (var marker : map.markers) {
                    int a = x + marker.anchorX(), b = y + marker.anchorY();
                    panel(g, a - 4, b - 4, 9, 9, CANVAS);
                    panel(g, a - 3, b - 3, 7, 7, GOLD);
                    rect(g, a - 1, b - 1, 3, 3, CANVAS);
                }
                y += height + 5;
            }
        }
        if (lastWidth != w || !body.equals(lastBody)) {
            lastWidth = w;
            lastBody = body;
            wrapped = wrap(body, w - 3, 10, false);
        }
        int lines = Math.max(1, (stop - y) / 13);
        scrollMax = Math.max(0, wrapped.size() - lines);
        scroll = Math.min(scroll, scrollMax);
        for (int i = 0; i < lines && i + scroll < wrapped.size(); i++) {
            int j = scroll + i;
            String line = wrapped.get(j);
            boolean section = j == 0 || wrapped.get(j - 1).isBlank();
            text(g, line, x, y + i * 13, w - 1, 10, false, section ? hue : TEXT);
        }
        track(g, x + w + 4, y, stop - y, scroll, scrollMax, lines, hue);
    }
}
