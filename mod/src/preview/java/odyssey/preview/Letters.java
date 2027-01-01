package odyssey.preview;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;
import odyssey.ui.Type;

public final class Letters implements Type {
    private record Letter(int page, int u, int v, int w, int h, int advance, int top) {}

    public final List<BufferedImage> pages = new ArrayList<>();
    private final Map<Integer, Letter> letters = new HashMap<>();
    private final Map<String, Integer> widths = new HashMap<>();

    public static Letters game(Path client) throws IOException {
        Letters out = new Letters();
        try (ZipFile jar = new ZipFile(client.toFile())) {
            out.load(jar, "minecraft:default");
        }
        return out;
    }

    private void load(ZipFile jar, String id) throws IOException {
        JsonObject font = JsonParser.parseString(new String(read(jar, "font/" + id.substring(10) + ".json"), StandardCharsets.UTF_8)).getAsJsonObject();
        for (JsonElement element : font.getAsJsonArray("providers")) {
            JsonObject provider = element.getAsJsonObject();
            switch (provider.get("type").getAsString()) {
                case "reference" -> load(jar, provider.get("id").getAsString());
                case "space" -> provider.getAsJsonObject("advances").asMap().forEach((c, advance) -> letters.putIfAbsent(c.codePointAt(0), new Letter(0, 0, 0, 0, 0, advance.getAsInt(), 0)));
                case "bitmap" -> bitmap(jar, provider);
                default -> {}
            }
        }
    }

    private void bitmap(ZipFile jar, JsonObject provider) throws IOException {
        BufferedImage image = ImageIO.read(new java.io.ByteArrayInputStream(read(jar, "textures/" + provider.get("file").getAsString().substring(10))));
        List<JsonElement> rows = provider.getAsJsonArray("chars").asList();
        int w = image.getWidth() / rows.getFirst().getAsString().codePointCount(0, rows.getFirst().getAsString().length()), h = image.getHeight() / rows.size();
        for (int row = 0; row < rows.size(); row++) {
            int[] codes = rows.get(row).getAsString().codePoints().toArray();
            for (int i = 0; i < codes.length; i++) if (codes[i] != 0) add(codes[i], image, i * w, row * h, w, h, 7 - provider.get("ascent").getAsInt());
        }
        pages.add(image);
    }

    private void add(int code, BufferedImage image, int u, int v, int w, int h, int top) {
        int right = w;
        while (right > 0 && empty(image, u + right - 1, v, h)) right--;
        letters.putIfAbsent(code, new Letter(pages.size(), u, v, w, h, right + 1, top));
    }

    private static boolean empty(BufferedImage image, int x, int y, int h) {
        for (int i = 0; i < h; i++) if (image.getRGB(x, y + i) >>> 24 != 0) return false;
        return true;
    }

    private static byte[] read(ZipFile jar, String name) throws IOException {
        try (InputStream in = jar.getInputStream(jar.getEntry("assets/minecraft/" + name))) {
            return in.readAllBytes();
        }
    }

    public static Letters own() throws IOException {
        Letters out = new Letters();
        String source;
        try (InputStream in = Letters.class.getResourceAsStream("/letters.txt")) {
            source = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        BufferedImage image = new BufferedImage(256, 64, BufferedImage.TYPE_INT_ARGB);
        int index = 0;
        for (String line : source.lines().toList()) {
            int code = line.codePointAt(0), u = index % 32 * 8, v = index++ / 32 * 10;
            String[] rows = line.substring(Character.charCount(code) + 1).split("/");
            for (int y = 0; y < rows.length; y++) for (int x = 0; x < rows[y].length(); x++) if (rows[y].charAt(x) == '#') image.setRGB(u + x, v + y, -1);
            out.add(code, image, u, v, 8, 10, 0);
        }
        out.letters.put((int) ' ', new Letter(0, 0, 0, 0, 0, 4, 0));
        out.pages.add(image);
        return out;
    }

    private Letter letter(int code) {
        Letter letter = letters.get(code);
        return letter != null ? letter : letters.get((int) '?');
    }

    @Override
    public int width(String text, boolean bold) { return widths.computeIfAbsent(text, key -> key.codePoints().map(code -> letter(code).advance).sum()) + (bold ? text.codePointCount(0, text.length()) : 0); }

    @Override
    public boolean shape(String text, boolean bold, Glyphs out) {
        int x = 0;
        for (int code : text.codePoints().toArray()) {
            Letter l = letter(code);
            for (int i = 0; i < (bold ? 2 : 1) && l.w > 0; i++) out.glyph(x + i, l.top, x + i + l.w, l.top + l.h, l.u, l.v, l.u + l.w, l.v + l.h, l.page, false);
            x += l.advance + (bold ? 1 : 0);
        }
        return true;
    }
}
