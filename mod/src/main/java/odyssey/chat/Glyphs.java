package odyssey.chat;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

public final class Glyphs {
    public interface Files {
        List<InputStream> all(String space, String path) throws IOException;
        default BufferedImage picture(InputStream file) throws IOException { return ImageIO.read(file); }
    }
    public record Run(String text, String font, int color, int shadow, boolean bold) {}
    private record Glyph(BufferedImage sheet, int x, int y, int w, int h, double scale, int ascent, double advance) {}

    static final int ZOOM = 2;
    private static final int BASE = 7, DEEP = 8;
    private final Files files;
    private final Map<String, Map<Integer, Glyph>> fonts = new HashMap<>();

    public Glyphs(Files files) { this.files = files; }

    double width(List<Run> line) { return draw(null, line, 0, 0, false); }

    void draw(BufferedImage out, List<Run> line, double x, int y) {
        draw(out, line, x + 1, y + 1, true);
        draw(out, line, x, y, false);
    }

    private double draw(BufferedImage out, List<Run> line, double x, int y, boolean shadow) {
        for (Run run : line) {
            Map<Integer, Glyph> font = font(run.font, 0);
            for (int code : run.text.codePoints().toArray()) {
                Glyph glyph = font.get(code);
                if (glyph == null) continue;
                int color = shadow ? run.shadow : 0xFF000000 | run.color;
                if (out != null && glyph.sheet != null && color >>> 24 != 0) {
                    stamp(out, glyph, x, y, color);
                    if (run.bold) stamp(out, glyph, x + 1, y, color);
                }
                x += glyph.advance + (run.bold ? 1 : 0);
            }
        }
        return x;
    }

    private static void stamp(BufferedImage out, Glyph glyph, double x, int y, int color) {
        int w = (int) Math.round(glyph.w * glyph.scale * ZOOM), h = (int) Math.round(glyph.h * glyph.scale * ZOOM);
        int left = (int) Math.round(x * ZOOM), top = (y + BASE - glyph.ascent) * ZOOM;
        for (int down = Math.max(0, -top); down < Math.min(h, out.getHeight() - top); down++) for (int right = Math.max(0, -left); right < Math.min(w, out.getWidth() - left); right++) {
            int ink = glyph.sheet.getRGB(glyph.x + right * glyph.w / w, glyph.y + down * glyph.h / h), strong = (ink >>> 24) * (color >>> 24) / 255;
            if (strong == 0) continue;
            int under = out.getRGB(left + right, top + down), mixed = 0;
            for (int part = 0; part < 24; part += 8) mixed |= ((ink >> part & 255) * (color >> part & 255) / 255 * strong + (under >> part & 255) * (255 - strong)) / 255 << part;
            out.setRGB(left + right, top + down, mixed);
        }
    }

    private Map<Integer, Glyph> font(String id, int depth) {
        Map<Integer, Glyph> known = fonts.get(id);
        if (known != null || depth > DEEP) return known == null ? Map.of() : known;
        Map<Integer, Glyph> font = new HashMap<>();
        try {
            for (InputStream file : files.all(space(id), "font/" + path(id) + ".json").reversed()) try (var text = new InputStreamReader(file, StandardCharsets.UTF_8)) {
                for (var provider : JsonParser.parseReader(text).getAsJsonObject().getAsJsonArray("providers")) try {
                    add(font, provider.getAsJsonObject(), depth);
                } catch (IOException | RuntimeException ignored) {}
            }
        } catch (IOException | RuntimeException ignored) {}
        fonts.put(id, font);
        return font;
    }

    private void add(Map<Integer, Glyph> font, JsonObject from, int depth) throws IOException {
        if (from.has("filter") && from.getAsJsonObject("filter").entrySet().stream().anyMatch(rule -> rule.getValue().getAsBoolean())) return;
        switch (from.get("type").getAsString()) {
            case "reference" -> font(from.get("id").getAsString(), depth + 1).forEach(font::putIfAbsent);
            case "space" -> from.getAsJsonObject("advances").entrySet().forEach(one -> font.putIfAbsent(one.getKey().codePointAt(0), new Glyph(null, 0, 0, 0, 0, 1, 0, one.getValue().getAsDouble())));
            case "bitmap" -> sheet(font, from);
            default -> {}
        }
    }

    private void sheet(Map<Integer, Glyph> font, JsonObject from) throws IOException {
        String file = from.get("file").getAsString();
        List<InputStream> found = files.all(space(file), "textures/" + path(file));
        if (found.isEmpty()) return;
        BufferedImage sheet;
        try (InputStream last = found.getLast()) { sheet = files.picture(last); }
        JsonArray rows = from.getAsJsonArray("chars");
        int wide = sheet.getWidth() / (int) rows.get(0).getAsString().codePoints().count(), high = sheet.getHeight() / rows.size();
        double scale = (from.has("height") ? from.get("height").getAsInt() : 8) / (double) high;
        for (int row = 0; row < rows.size(); row++) {
            int[] codes = rows.get(row).getAsString().codePoints().toArray();
            for (int at = 0; at < codes.length; at++) {
                if (codes[at] == 0 || font.containsKey(codes[at])) continue;
                int used = wide;
                while (used > 0 && bare(sheet, at * wide + used - 1, row * high, high)) used--;
                font.put(codes[at], new Glyph(sheet, at * wide, row * high, wide, high, scale, from.get("ascent").getAsInt(), (int) (.5 + used * scale) + 1));
            }
        }
    }

    private static boolean bare(BufferedImage sheet, int x, int y, int high) {
        for (int i = 0; i < high; i++) if (sheet.getRGB(x, y + i) >>> 24 != 0) return false;
        return true;
    }

    private static String space(String id) { return id.contains(":") ? id.substring(0, id.indexOf(':')) : "minecraft"; }
    private static String path(String id) { return id.substring(id.indexOf(':') + 1); }
}
