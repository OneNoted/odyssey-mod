package odyssey.chat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import javax.imageio.ImageIO;
import odyssey.net.Wire;

public final class ItemCard {
    private static final int EDGE = 6, TOP = 11, LINE = 10, WIDEST = 1024, TALLEST = 2048, LARGEST = 65536;

    public static byte[] png(List<List<Glyphs.Run>> rows, Glyphs glyphs) throws IOException {
        double wide = rows.stream().mapToDouble(glyphs::width).max().orElse(0);
        var image = new BufferedImage(Math.min(WIDEST, ((int) Math.ceil(wide) + 2 * EDGE) * Glyphs.ZOOM), Math.min(TALLEST, (rows.size() * LINE + TOP + EDGE) * Glyphs.ZOOM), BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) image.setRGB(x, y, 0x0b1020);
        for (int i = 0; i < rows.size(); i++) glyphs.draw(image, rows.get(i), EDGE, TOP + i * LINE);
        var bytes = new ByteArrayOutputStream();
        try (var stream = new javax.imageio.stream.MemoryCacheImageOutputStream(bytes)) {
            ImageIO.write(image, "png", stream);
        }
        return bytes.size() > LARGEST && rows.size() > 1 ? png(rows.subList(0, rows.size() * 3 / 4), glyphs) : bytes.toByteArray();
    }

    static String labels(Wire.Chat chat) {
        String text = chat.text();
        if (chat.items() != null) for (var item : chat.items()) {
            if (item.encoded().isEmpty() || item.name().length() > 128) continue;
            String label = "[" + item.name() + "]";
            if ("wynntils".equals(item.kind())) text = text.replace(item.encoded(), label);
            else {
                int at = text.indexOf(item.encoded());
                if (at >= 0) text = text.substring(0, at) + label + text.substring(at + item.encoded().length());
            }
        }
        return text;
    }

    private ItemCard() {}
}
