package odyssey.chat;

import java.awt.Color;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import javax.imageio.ImageIO;
import odyssey.net.Wire;

public final class ItemCard {
    public record Row(String text, int color) {}

    public static byte[] png(List<Row> rows) throws IOException {
        var image = new BufferedImage(384, Math.min(512, 16 + 18 * rows.size()), BufferedImage.TYPE_INT_RGB);
        var pen = image.createGraphics();
        try {
            pen.setColor(new Color(0x0b1020));
            pen.fillRect(0, 0, image.getWidth(), image.getHeight());
            pen.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
            int y = 21;
            for (Row row : rows) {
                String text = row.text;
                var metrics = pen.getFontMetrics();
                if (metrics.stringWidth(text) > 364) {
                    int end = text.length();
                    while (end > 0 && metrics.stringWidth(text.substring(0, end) + "…") > 364) end = text.offsetByCodePoints(end, -1);
                    text = text.substring(0, end) + "…";
                }
                pen.setColor(new Color(Lines.safe(row.color)));
                pen.drawString(text, 10, y);
                y += 18;
                if (y > 508) break;
            }
        } finally { pen.dispose(); }
        var bytes = new ByteArrayOutputStream();
        try (var stream = new javax.imageio.stream.MemoryCacheImageOutputStream(bytes)) {
            ImageIO.write(image, "png", stream);
        }
        if (bytes.size() > 65536) throw new IOException("Item card too large");
        return bytes.toByteArray();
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
