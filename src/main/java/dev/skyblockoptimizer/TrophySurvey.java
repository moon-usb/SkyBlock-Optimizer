package dev.skyblockoptimizer;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.zip.GZIPInputStream;

/**
 * A sparse survey built by tools/trophy_surface.py. Cells hold a nearby path's
 * elevation and distance band, not block or biome data. Crossing routes keep the
 * higher sample. The suggested standing height always comes from TrophySpot.
 */
final class TrophySurvey {
    private static final String SOURCE = "/assets/skyblock_optimizer/trophy-survey.bin";
    private static final TrophySurvey[] ISLANDS = load();

    final int west, north, stride, width, height;
    private final byte[] cells;

    private TrophySurvey(DataInputStream in) throws IOException {
        west = in.readShort();
        north = in.readShort();
        stride = in.readUnsignedByte();
        width = in.readUnsignedShort();
        height = in.readUnsignedShort();
        if (stride < 1 || width < 1 || height < 1 || width > 512 || height > 512)
            throw new IOException("Invalid survey size");
        cells = new byte[width * height * 2];
        in.readFully(cells);
    }

    // Maps are optional. A damaged install can still use all the original pins.
    private static TrophySurvey[] load() {
        try (var raw = TrophySurvey.class.getResourceAsStream(SOURCE)) {
            if (raw == null) return null;
            try (var in = new DataInputStream(new GZIPInputStream(raw))) {
                if (in.readInt() != 0x534b5931) return null;
                var data = new TrophySurvey[] {new TrophySurvey(in), new TrophySurvey(in)};
                return in.read() == -1 ? data : null;
            }
        } catch (IOException e) {
            return null;
        }
    }

    static TrophySurvey forIsland(boolean frogs) {
        return ISLANDS == null ? null : ISLANDS[frogs ? 1 : 0];
    }

    int elevation(int col, int row) {
        if (col < 0 || row < 0 || col >= width || row >= height) return 0;
        return cells[2 * (row * width + col)] & 255;
    }

    int band(int col, int row) {
        return cells[2 * (row * width + col) + 1] & 255;
    }

    int heightAt(int x, int z) {
        return elevation(
                (int) Math.rint((x - west) / (float) stride),
                (int) Math.rint((z - north) / (float) stride));
    }
}
