package dev.skyblockoptimizer;

import java.util.*;
import java.lang.ref.WeakReference;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import static dev.skyblockoptimizer.PublicTools.Tool;

/** Local commands, no key conflict, account credentials or saved profile. */
public final class PublicClient implements ClientModInitializer {
    private Tool destination;
    private boolean requested;
    private final Page page = new Page();
    private WeakReference<Object> player = new WeakReference<>(null);
    private WeakReference<Object> world = new WeakReference<>(null);
    private int ticks;

    @Override public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) -> register(dispatcher));
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    void register(com.mojang.brigadier.CommandDispatcher<FabricClientCommandSource> dispatcher) {
        var root = LiteralArgumentBuilder.<FabricClientCommandSource>literal("skyopt").executes(ctx -> open(null));
        for (var tool : Tool.values()) {
            root.then(LiteralArgumentBuilder.<FabricClientCommandSource>literal(tool.name().toLowerCase(Locale.ROOT))
                    .executes(ctx -> open(tool)));
        }
        dispatcher.register(root);
    }

    // Let chat finish closing before presenting a new screen.
    private int open(Tool tool) {
        destination = tool;
        requested = true;
        return 1;
    }

    private void tick(Minecraft client) {
        if (player.get() != client.player || world.get() != client.level) {
            page.clear();
            player = new WeakReference<>(client.player);
            world = new WeakReference<>(client.level);
        }
        if (client.player == null || client.level == null) {
            requested = false;
            return;
        }
        if (requested) {
            requested = false;
            client.gui.setScreen(new PublicScreen(destination, page.recent(System.currentTimeMillis())));
        }
        if (++ticks % 8 != 0) return;
        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            page.leave();
            return;
        }
        String title = screen.getTitle().getString();
        if (!(title.contains("Bestiary") || title.contains("Fishing") || title.contains("Safari"))
                || !BestiaryMenus.menu(title)) {
            page.leave();
            return;
        }
        var items = new ArrayList<MenuReading.Item>();
        for (var slot : screen.getMenu().slots) {
            if (slot.container == client.player.getInventory()) continue;
            var stack = slot.getItem();
            if (stack.isEmpty()) continue;
            var lore = stack.get(DataComponents.LORE);
            items.add(new MenuReading.Item(slot.index, "", stack.getHoverName().getString(), stack.getCount(),
                    lore == null ? List.of() : lore.lines().stream().map(Component::getString).toList()));
        }
        page.read(screen.getMenu(), title, BestiaryMenus.parse(title,items), System.currentTimeMillis());
    }

    /** A server often populates a chest over multiple ticks. Accept only a stable page. */
    static final class Page {
        private Map<String,Long> pending = Map.of(), saved = Map.of();
        private WeakReference<Object> menu = new WeakReference<>(null);
        private String title;
        private long last, savedAt;

        void read(Object container, String name, Map<String,Long> counts, long now) {
            if (menu.get() == container && name.equals(title) && now > last && now - last <= 2000
                    && !counts.isEmpty() && pending.equals(counts)) {
                saved = Map.copyOf(counts);
                savedAt = now;
            }
            menu = new WeakReference<>(container);
            title = name;
            pending = counts;
            last = now;
        }
        Map<String,Long> recent(long now) {
            if (now < savedAt || now - savedAt > 120_000) clear();
            return saved;
        }
        void leave() {
            if (title == null) return;
            menu.clear();
            title = null;
            pending = Map.of();
        }
        void clear() {
            leave();
            saved = Map.of();
            savedAt = 0;
        }
    }
}
