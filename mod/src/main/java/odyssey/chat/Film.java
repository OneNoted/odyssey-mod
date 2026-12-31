package odyssey.chat;

import java.awt.AlphaComposite;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.w3c.dom.Node;

public record Film(BufferedImage sheet, Timing timing) {
    public record Timing(int width, int height, int columns, int rows, long[] ends) {
        public int frame(long millis, boolean motion) {
            if (!motion || ends.length == 1) return 0;
            long at = Math.floorMod(millis, ends[ends.length - 1]);
            int index = 0;
            while (at >= ends[index]) index++;
            return index;
        }

        public float x(int i) { return (float) (i % columns) / columns; }
        public float y(int i) { return (float) (i / columns) / rows; }
    }

    private static final long WORK = 1L << 28;
    private static final int PIXELS = 2_500_000, STEP = 1 << 16, FRAMES = 48;

    private static final ReentrantLock LARGE = new ReentrantLock();

    private record Frame(int x, int y, int delay, String disposal) {}

    private static int word(byte[] raw, int i) { return (raw[i] & 255) | ((raw[i + 1] & 255) << 8); }

    static Film decode(byte[] raw, int limit) throws IOException {
        if (raw.length < 10 || raw.length > Media.LIMIT) throw new IOException();
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(raw))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException();
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(java.util.Locale.ROOT);
                if (!List.of("png", "jpeg", "gif").contains(format)) throw new IOException();
                boolean gif = format.equals("gif");
                reader.setInput(input, !gif, !gif);
                int w = gif ? word(raw, 6) : reader.getWidth(0), h = gif ? word(raw, 8) : reader.getHeight(0);
                if (w < 1 || h < 1 || w > 4096 || h > 4096) throw new IOException();
                double scale = Math.min(1, (double) limit / Math.max(w, h));
                int width = Math.max(1, (int) Math.round(w * scale)), height = Math.max(1, (int) Math.round(h * scale));
                boolean large = w * h > PIXELS;
                if (large) LARGE.lock();
                try { return gif ? gif(reader, w, h, width, height) : still(read(reader, width, height)); }
                finally { if (large) LARGE.unlock(); }
            } finally { reader.dispose(); }
        }
    }

    private static int attribute(Node node, String key) {
        return Integer.parseInt(node.getAttributes().getNamedItem(key).getNodeValue());
    }

    private static Film still(BufferedImage image) {
        return new Film(image, new Timing(image.getWidth(), image.getHeight(), 1, 1, new long[]{1}));
    }

    private static BufferedImage read(ImageReader reader, int width, int height) throws IOException {
        int w = reader.getWidth(0), h = reader.getHeight(0), skip = 1;
        while ((long) Math.ceilDiv(w, skip) * Math.ceilDiv(h, skip) > PIXELS) skip++;
        var sparse = reader.getDefaultReadParam();
        sparse.setSourceSubsampling(skip, skip, 0, 0);
        var image = reader.read(0, sparse);
        var plain = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        var g = plain.createGraphics();
        try {
            g.setComposite(AlphaComposite.Src);
            g.drawImage(image, 0, 0, null);
        } finally { g.dispose(); }
        return shrink(plain, width, height);
    }

    private static Frame frame(ImageReader reader, int index, int w, int h) throws IOException {
        int x = 0, y = 0, delay = 100;
        String disposal = "none";
        for (Node node = reader.getImageMetadata(index).getAsTree("javax_imageio_gif_image_1.0").getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node.getNodeName().equals("ImageDescriptor")) {
                x = attribute(node, "imageLeftPosition");
                y = attribute(node, "imageTopPosition");
            } else if (node.getNodeName().equals("GraphicControlExtension")) {
                delay = attribute(node, "delayTime") * 10;
                if (delay <= 10) delay = 100;
                disposal = node.getAttributes().getNamedItem("disposalMethod").getNodeValue();
            }
        }
        if (x + reader.getWidth(index) > w || y + reader.getHeight(index) > h) throw new IOException();
        return new Frame(x, y, delay, disposal);
    }

    private static Film first(ImageReader reader, int w, int h, int width, int height) throws IOException {
        var at = frame(reader, 0, w, h);
        double across = (double) width / w, down = (double) height / h;
        var picture = read(reader, Math.max(1, (int) Math.round(reader.getWidth(0) * across)), Math.max(1, (int) Math.round(reader.getHeight(0) * down)));
        var out = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        var g = out.createGraphics();
        try { g.drawImage(picture, (int) Math.round(at.x * across), (int) Math.round(at.y * down), null); }
        finally { g.dispose(); }
        return still(out);
    }

    private static Film gif(ImageReader reader, int w, int h, int width, int height) throws IOException {
        int total = 0, canvasSize = w * h;
        long work = 0;
        try {
            for (; work <= WORK && reader.getWidth(total) > 0; total++) work += STEP + (long) reader.getWidth(total) * reader.getHeight(total);
        } catch (IndexOutOfBoundsException | IOException end) {}
        if (total == 0) throw new IOException("No complete GIF frame");
        int cap = (int) Math.min(Math.min(FRAMES, total), (WORK - work) / canvasSize);
        if (cap < 2 || canvasSize > PIXELS) return first(reader, w, h, width, height);
        int columns = (int) Math.ceil(Math.sqrt(cap)), rows = Math.ceilDiv(cap, columns);
        double scale = Math.min(1, Math.sqrt(4194304.0 / (width * height * columns * rows)));
        width = Math.max(1, (int) (width * scale));
        height = Math.max(1, (int) (height * scale));
        var canvas = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var sheet = new BufferedImage(width * columns, height * rows, BufferedImage.TYPE_INT_ARGB);
        int count = 0;
        long[] ends = new long[cap];
        long elapsed = 0;
        for (int i = 0; i < total; i++) {
            var at = frame(reader, i, w, h);
            int x = at.x, y = at.y, fw = reader.getWidth(i), fh = reader.getHeight(i);
            var previous = at.disposal.equals("restoreToPrevious") ? canvas.getRGB(x, y, fw, fh, null, 0, fw) : null;
            var g = canvas.createGraphics();
            try {
                try { g.drawImage(reader.read(i), x, y, null); }
                catch (IOException truncated) {
                    if (count == 0) throw truncated;
                    break;
                }
                if (i == Math.round((double) count * (total - 1) / (cap - 1))) {
                    shrink(canvas, sheet.getSubimage(count % columns * width, count / columns * height, width, height));
                    count++;
                }
                elapsed += at.delay;
                ends[count - 1] = elapsed;
                if (previous != null) canvas.setRGB(x, y, fw, fh, previous, 0, fw);
                else if (at.disposal.equals("restoreToBackgroundColor")) {
                    g.setComposite(AlphaComposite.Clear);
                    g.fillRect(x, y, fw, fh);
                }
            } finally { g.dispose(); }
        }
        return new Film(sheet, new Timing(width, height, columns, rows, java.util.Arrays.copyOf(ends, count)));
    }

    static BufferedImage shrink(BufferedImage source, int width, int height) {
        var out = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        shrink(source, out);
        return out;
    }

    private static void shrink(BufferedImage source, BufferedImage out) {
        int w = source.getWidth(), h = source.getHeight();
        int width = out.getWidth(), height = out.getHeight();
        int[] fast = source.getType() == BufferedImage.TYPE_INT_ARGB ? ((java.awt.image.DataBufferInt) source.getRaster().getDataBuffer()).getData() : null;
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            int x0 = x * w, x1 = x0 + w, y0 = y * h, y1 = y0 + h;
            long a = 0, r = 0, g = 0, b = 0;
            for (int v = y0 / height; v * height < y1; v++) {
                int dy = Math.min(y1, (v + 1) * height) - Math.max(y0, v * height);
                for (int u = x0 / width; u * width < x1; u++) {
                    int dx = Math.min(x1, (u + 1) * width) - Math.max(x0, u * width);
                    int pixel = fast == null ? source.getRGB(u, v) : fast[v * w + u];
                    long weight = (long) dx * dy * (pixel >>> 24);
                    a += weight;
                    r += (pixel >> 16 & 255) * weight;
                    g += (pixel >> 8 & 255) * weight;
                    b += (pixel & 255) * weight;
                }
            }
            if (a > 0) out.setRGB(x, y, (int) (((a + w * h / 2) / (w * h)) << 24 | ((r + a / 2) / a) << 16 |
                ((g + a / 2) / a) << 8 | (b + a / 2) / a));
        }
    }
}
