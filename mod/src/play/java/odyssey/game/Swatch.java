package odyssey.game;

import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.MemoryCacheImageOutputStream;

public final class Swatch {
    private Swatch() {}

    public static void install() {
        var cache = Mod.FOLDERS.pictures();
        try {
            java.nio.file.Files.createDirectories(cache);
            for (int i = 0; i < 50; i++) {
                var uri = java.net.URI.create("https://cdn.discordapp.com/emojis/" + (910000000000001000L + i) + ".gif");
                java.nio.file.Files.write(cache.resolve(odyssey.chat.Media.key(uri)), gif(i, 12));
            }
        } catch (Exception failed) { throw new AssertionError(failed); }
    }

    public static long textures() {
        try {
            var icons = odyssey.game.Emoji.class.getDeclaredField("icons");
            icons.setAccessible(true);
            var map = (java.util.Map<?, ?>) icons.get(null);
            long bytes = 0;
            int count = 0;
            for (var entry : map.entrySet()) {
                var icon = entry.getValue();
                if (icon == null || !entry.getKey().toString().endsWith(".gif")) continue;
                var field = icon.getClass().getDeclaredField("timing");
                field.setAccessible(true);
                var film = (odyssey.chat.Film.Timing) field.get(icon);
                if (film.ends().length != 12) throw new AssertionError("Animation truncated");
                bytes += 4L * film.width() * film.height() * film.columns() * film.rows();
                count++;
            }
            return count == 50 ? bytes : 0;
        } catch (ReflectiveOperationException failed) { throw new AssertionError(failed); }
    }

    public static void reference() {
        var id = net.minecraft.resources.Identifier.fromNamespaceAndPath(odyssey.Brand.ID, "test/emoji");
        var image = face(0, 0);
        var pixels = new com.mojang.blaze3d.platform.NativeImage(128, 128, false);
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) pixels.setPixel(x, y, image.getRGB(x, y));
        odyssey.platform.Client.texture(id, pixels);
        var label = net.minecraft.network.chat.Component.literal("Source · 128 px");
        var canvas = new odyssey.platform.Canvas();
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(id, odyssey.platform.Canvas.hud(canvas, drawn -> {
            var window = net.minecraft.client.Minecraft.getInstance().getWindow();
            int left = window.getWidth() - 230, top = window.getHeight() - 400;
            drawn.begin(window.getGuiScale());
            drawn.fill(left - 24, top - 20, left + 152, top + 175, 0xd910192a);
            drawn.image(id, left, top, 128, 128);
            drawn.text(label, left - 12, top + 139, 2, 0xfff8faff);
            drawn.end();
        }));
    }

    private static BufferedImage face(int seed, int frame) {
        var image = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int bob = (int) Math.round(5 * Math.sin(frame * Math.PI / 6));
            g.translate(0, bob);
            var dark = new Color(32, 27, 62);
            g.setColor(dark);
            g.fillOval(6, 6, 116, 116);
            g.setColor(Color.getHSBColor((seed * .618f + .12f) % 1, .83f, .9f));
            g.fillOval(11, 11, 106, 106);
            g.setColor(Color.getHSBColor((seed * .618f + .14f) % 1, .61f, 1));
            g.fillOval(14, 11, 100, 91);
            g.setColor(dark);
            for (int x : new int[]{39, 78}) {
                g.fillRoundRect(x, 36, 13, frame == 7 ? 6 : 25, 12, 12);
                if (frame != 7) {
                    g.setColor(Color.WHITE);
                    g.fillOval(x + 2, 39, 6, 7);
                    g.setColor(dark);
                }
            }
            g.fillArc(32, 48, 64, 51, 180, 180);
            g.setColor(new Color(250, 94, 114));
            g.fillArc(46, 83, 37, 16, 0, 180);
            g.setColor(Color.WHITE);
            g.fillRoundRect(44, 75, 40, 6, 6, 6);
            g.fillOval(31, 24, 14, 8);
        } finally { g.dispose(); }
        return image;
    }

    public static byte[] gif(int seed, int count) throws IOException {
        var data = new ByteArrayOutputStream();
        var writer = ImageIO.getImageWritersByFormatName("gif").next();
        try (var stream = new MemoryCacheImageOutputStream(data)) {
            writer.setOutput(stream);
            writer.prepareWriteSequence(null);
            var params = writer.getDefaultWriteParam();
            for (int i = 0; i < count; i++) {
                var image = face(seed, i);
                var meta = writer.getDefaultImageMetadata(javax.imageio.ImageTypeSpecifier.createFromRenderedImage(image), params);
                String format = meta.getNativeMetadataFormatName();
                var root = (IIOMetadataNode) meta.getAsTree(format);
                var control = (IIOMetadataNode) root.getElementsByTagName("GraphicControlExtension").item(0);
                control.setAttribute("delayTime", "8");
                control.setAttribute("disposalMethod", "restoreToBackgroundColor");
                meta.setFromTree(format, root);
                writer.writeToSequence(new IIOImage(image, null, meta), params);
            }
            writer.endWriteSequence();
        } finally { writer.dispose(); }
        return data.toByteArray();
    }
}
