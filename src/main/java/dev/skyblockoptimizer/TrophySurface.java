package dev.skyblockoptimizer;

import java.awt.image.BufferedImage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Fixed island textures. Changing a target, grade or map size only moves the pins. */
final class TrophySurface {
    private static final Identifier[] TEXTURES = new Identifier[2];

    private static BufferedImage relief(TrophySurvey data, boolean frogs) {
        var image = new BufferedImage(data.width, data.height, BufferedImage.TYPE_INT_ARGB);
        int low = frogs ? 0x114142 : 0x492735;
        int high = frogs ? 0x428675 : 0x965846;
        int crest = frogs ? 0x9fd5b1 : 0xf2b56f;
        int shadow = frogs ? 0x081c2c : 0x1b1729;
        for (int row = 0; row < data.height; row++) {
            for (int col = 0; col < data.width; col++) {
                int band = data.band(col, row);
                if (band == 0) continue;
                int y = data.elevation(col, row);
                int level = frogs ? (y - 61) * 2 : (y - 60);
                int color = SkyInk.mix(low, high, Math.clamp(level, 0, 100));
                // Side light picks out ridges. Fade the edges of each surveyed
                // corridor so an unvisited area does not read as a path.
                int nw = data.elevation(col - 1, row - 1);
                int slope = nw == 0 ? 4 : Math.clamp(y - nw, -10, 10);
                if (slope > 0) color = SkyInk.mix(color, crest, slope * 3);
                if (slope < 0) color = SkyInk.mix(color, shadow, -slope * 4);
                if (band == 1) color = SkyInk.mix(color, crest, frogs ? 26 : 16);
                else color = SkyInk.mix(color, shadow, band * 4);
                image.setRGB(col, row, color);
            }
        }
        return image;
    }

    static boolean draw(GuiGraphicsExtractor g, TrophyMap map, int x, int y) {
        var data = TrophySurvey.forIsland(map.frogs);
        if (data == null) return false;
        int slot = map.frogs ? 1 : 0;
        if (TEXTURES[slot] == null)
            TEXTURES[slot] =
                    SkyInk.register(
                            map.frogs ? "survey_lotus" : "survey_crimson", relief(data, map.frogs));
        int left = map.x(data.west), top = map.y(data.north);
        int width = map.x(data.west + data.stride * data.width) - left;
        int height = map.y(data.north + data.stride * data.height) - top;
        g.enableScissor(x + 2, y + 2, x + map.width - 2, y + map.height - 2);
        try {
            g.blit(
                    RenderPipelines.GUI_TEXTURED,
                    TEXTURES[slot],
                    x + left,
                    y + top,
                    0f,
                    0f,
                    width,
                    height,
                    data.width,
                    data.height,
                    data.width,
                    data.height);
        } finally {
            g.disableScissor();
        }
        return true;
    }
}
