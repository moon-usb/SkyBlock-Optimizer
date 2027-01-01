package dev.skyblockoptimizer;

import com.mojang.blaze3d.platform.NativeImage;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** Interface type at the window's actual pixel density. Uses the system UI font, no bundled font files. */
final class SkyInk {
    private SkyInk() {}

    static final int CANVAS = 0xff0f131d,
            NAV = 0xff151b28,
            TILE = 0xff1b2332,
            RAISED = 0xff252f41,
            BORDER = 0xff303b4d,
            TEXT = 0xfff4f6ff,
            MUTED = 0xffa4b3cb,
            AQUA = 0xff69edd1,
            IRIS = 0xffbea9ff,
            BLUE = 0xff8fbfff,
            GOLD = 0xffffca79,
            CORAL = 0xffff9485,
            GREEN = 0xffa9e690;

    static void rect(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        if (w > 0 && h > 0) g.fill(x, y, x + w, y + h, color);
    }

    /** Centre on the control. Use the same shape even with a replacement resource-pack font. */
    static void backArrow(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x - 5, y - 1, x + 6, y + 1, color);
        for (int i = 1; i <= 4; i++) {
            g.fill(x - 5 + i, y - 1 - i, x - 3 + i, y - i, color);
            g.fill(x - 5 + i, y + i, x - 3 + i, y + i + 1, color);
        }
    }

    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        if (w < 10 || h < 10) {
            rect(g, x, y, w, h, color);
            return;
        }
        rect(g, x + 3, y, w - 6, 1, color);
        rect(g, x + 1, y + 1, w - 2, 2, color);
        rect(g, x, y + 3, w, h - 6, color);
        rect(g, x + 1, y + h - 3, w - 2, 2, color);
        rect(g, x + 3, y + h - 1, w - 6, 1, color);
    }

    static void edge(GuiGraphicsExtractor g, int x, int y, int w, int h, int edge, int fill) {
        panel(g, x, y, w, h, edge);
        panel(g, x + 1, y + 1, w - 2, h - 2, fill);
    }

    static int mix(int bg, int fg, int percent) {
        int r = 100 - percent;
        return 0xff000000
                | (((bg >> 16 & 255) * r + (fg >> 16 & 255) * percent) / 100) << 16
                | (((bg >> 8 & 255) * r + (fg >> 8 & 255) * percent) / 100) << 8
                | ((bg & 255) * r + (fg & 255) * percent) / 100;
    }

    static void bar(GuiGraphicsExtractor g, int x, int y, int w, double p, int accent) {
        rect(g, x, y, w, 3, BORDER);
        rect(g, x, y, (int) Math.round(w * Math.clamp(p, 0, 1)), 3, accent);
    }

    private record Style(int size, boolean bold, int density) {}

    private record Label(String s, Style style) {}

    private record Stamp(Identifier id, int w, int h, int pixels) {}

    private static final LinkedHashMap<Label, Stamp> cache = new LinkedHashMap<>(128, .75f, true);
    private static final Map<Style, FontMetrics> metrics = new HashMap<>();
    private static int serial, pixels;
    private static boolean fallback;

    private static int density() {
        return Math.clamp(
                (int) Math.round(Minecraft.getInstance().getWindow().getGuiScale()), 1, 4);
    }

    private static Style style(int size, boolean bold) {
        return new Style(size, bold, density());
    }

    private static FontMetrics face(Style st) {
        return metrics.computeIfAbsent(
                st,
                k -> {
                    var g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
                    try {
                        var f =
                                new Font(
                                        "Segoe UI",
                                        k.bold ? Font.BOLD : Font.PLAIN,
                                        k.size * k.density);
                        g.setRenderingHint(
                                RenderingHints.KEY_TEXT_ANTIALIASING,
                                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                        return g.getFontMetrics(f);
                    } finally {
                        g.dispose();
                    }
                });
    }

    static int width(String s, int size, boolean bold) {
        if (s == null || s.isEmpty()) return 0;
        if (!fallback)
            try {
                var st = style(size, bold);
                return Math.ceilDiv(face(st).stringWidth(s), st.density);
            } catch (LinkageError | RuntimeException | AWTError ex) {
                fallback = true;
            }
        return Minecraft.getInstance().font.width(s);
    }

    static String clip(String s, int max, int size, boolean bold) {
        if (max <= 1 || s == null || s.isEmpty()) return "";
        if (width(s, size, bold) <= max) return s;
        int a = 0, b = s.length();
        while (a < b) {
            int i = (a + b + 1) / 2;
            if (width(s.substring(0, i) + "…", size, bold) <= max) a = i;
            else b = i - 1;
        }
        return a > 0 ? s.substring(0, a).stripTrailing() + "…" : "";
    }

    static List<String> wrap(String s, int w, int size, boolean bold) {
        List<String> rows = new ArrayList<>();
        for (String line : s.split("\n", -1)) {
            while (line.length() > 1 && width(line, size, bold) > w) {
                int n = Math.max(1, clip(line, w, size, bold).length() - 1);
                int space = line.lastIndexOf(' ', n);
                if (space > n / 3) n = space;
                rows.add(line.substring(0, n));
                line = line.substring(n).stripLeading();
            }
            rows.add(line);
        }
        return rows;
    }

    static Identifier register(String path, BufferedImage src) {
        int w = src.getWidth(), h = src.getHeight();
        var image = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) image.setPixel(x, y, src.getRGB(x, y));
        var id = Identifier.fromNamespaceAndPath("skyblock_optimizer", "ui/" + path);
        Minecraft.getInstance()
                .getTextureManager()
                .register(id, new DynamicTexture(() -> "SkyOpt interface", image));
        return id;
    }

    private static Stamp stamp(Label label) {
        var fm = face(label.style);
        int d = label.style.density;
        int w = 2 + Math.ceilDiv(fm.stringWidth(label.s), d),
                h = 2 + Math.ceilDiv(fm.getHeight(), d);
        var bitmap = new BufferedImage(w * d, h * d, BufferedImage.TYPE_INT_ARGB);
        var gr = bitmap.createGraphics();
        try {
            gr.setRenderingHint(
                    RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            gr.setFont(fm.getFont());
            gr.setColor(Color.WHITE);
            gr.drawString(label.s, d, d + fm.getAscent());
        } finally {
            gr.dispose();
        }
        int count = w * h * d * d;
        pixels += count;
        return new Stamp(register("label_" + (++serial), bitmap), w, h, count);
    }

    static void text(
            GuiGraphicsExtractor g,
            String s,
            int x,
            int y,
            int max,
            int size,
            boolean bold,
            int color) {
        if (max <= 2 || s == null || s.isEmpty()) return;
        String out = clip(s, max, size, bold);
        if (out.isEmpty()) return;
        if (!fallback)
            try {
                var st = style(size, bold);
                var a = cache.computeIfAbsent(new Label(out, st), SkyInk::stamp);
                var manager = Minecraft.getInstance().getTextureManager();
                while ((pixels > 1_200_000 || cache.size() > 360) && cache.size() > 1) {
                    var old = cache.pollFirstEntry().getValue();
                    pixels -= old.pixels;
                    manager.release(old.id);
                }
                g.blit(
                        RenderPipelines.GUI_TEXTURED,
                        a.id,
                        x - 1,
                        y - (a.h - size) / 2,
                        0f,
                        0f,
                        a.w,
                        a.h,
                        a.w * st.density,
                        a.h * st.density,
                        a.w * st.density,
                        a.h * st.density,
                        color);
                return;
            } catch (LinkageError | RuntimeException | AWTError ex) {
                fallback = true;
            }
        g.text(Minecraft.getInstance().font, out, x, y, color, false);
    }

    static void right(
            GuiGraphicsExtractor g,
            String s,
            int x,
            int y,
            int w,
            int size,
            boolean bold,
            int color) {
        var out = clip(s, w, size, bold);
        text(g, out, x - width(out, size, bold), y, w, size, bold, color);
    }

    static void center(
            GuiGraphicsExtractor g,
            String s,
            int x,
            int y,
            int w,
            int size,
            boolean bold,
            int color) {
        var out = clip(s, w, size, bold);
        text(g, out, x + (w - width(out, size, bold)) / 2, y, w, size, bold, color);
    }

    static void icon(GuiGraphicsExtractor g, String name, int x, int y, int size) {
        if (size < 5) return;
        g.blit(
                RenderPipelines.GUI_TEXTURED,
                iconLocation(name),
                x,
                y,
                0f,
                0f,
                size,
                size,
                16,
                16,
                16,
                16);
    }

    static Identifier iconLocation(String name) {
        // Vanilla renders these instruments from numbered frames. Resolve the
        // short name here so every panel has the same fallback behind pack art.
        name =
                switch (name) {
                    case "compass" -> "compass_16";
                    case "clock" -> "clock_00";
                    case "recovery_compass" -> "recovery_compass_16";
                    default -> name;
                };
        String folder =
                switch (name) {
                    case "brown_mushroom",
                            "red_mushroom",
                            "pumpkin_side",
                            "cactus_side",
                            "tripwire_hook" ->
                            "block";
                    default -> "item";
                };
        var id =
                Identifier.tryBuild(
                        "minecraft",
                        "textures/"
                                + (name.startsWith("block/") ? name : folder + "/" + name)
                                + ".png");
        // Never let a malformed optional icon close a screen.
        return id == null ? Identifier.withDefaultNamespace("textures/item/book.png") : id;
    }
}
