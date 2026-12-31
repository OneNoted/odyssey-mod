package odyssey.game;

import com.mojang.blaze3d.font.GlyphInfo;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.BakedSheetGlyph;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import odyssey.Brand;
import odyssey.chat.Film;
import odyssey.platform.Client;
import odyssey.settings.Settings;

public final class Emoji {
    private record Ready(URI uri, Pictures.Texture texture) {}
    private record Icon(BakedGlyph[] glyphs, Film.Timing timing, Runnable release) {}
    private static volatile ConcurrentLinkedQueue<Ready> ready = new ConcurrentLinkedQueue<>();
    private static final LinkedHashMap<URI, Icon> icons = new LinkedHashMap<>();
    private static final java.util.IdentityHashMap<ClickEvent, URI> labels = new java.util.IdentityHashMap<>();
    private static int sequence, size;

    static void request(ClickEvent key, URI uri) {
        labels.put(key, uri);
        if (size == 0 || !Settings.EMOJI.get() || icons.containsKey(uri) || icons.size() >= 64) return;
        icons.put(uri, null);
        load(uri, ready, true);
    }

    private static void load(URI uri, ConcurrentLinkedQueue<Ready> batch, boolean retry) {
        Pictures.load(uri, size).whenComplete((image, failure) -> {
            if (retry && failure != null && batch == ready) {
                java.util.concurrent.CompletableFuture.delayedExecutor(3, java.util.concurrent.TimeUnit.SECONDS)
                    .execute(() -> { if (batch == ready) load(uri, batch, false); });
                return;
            }
            var result = new Ready(uri, image);
            batch.offer(result);
            if (batch != ready && batch.remove(result) && image != null) image.pixels().close();
        });
    }

    static void forget(ClickEvent key, String message) {
        var uri = labels.remove(key);
        if (uri == null) return;
        if (icons.get(uri) != null && Chat.retained(message)) Chat.refresh();
        if (labels.values().stream().anyMatch(uri::equals)) return;
        var icon = icons.remove(uri);
        if (icon != null) icon.release.run();
    }

    private static int pixels() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        return Math.clamp((int) Math.round(8 * mc.getWindow().getGuiScale() * mc.options.chatScale().get()), 1, 64);
    }

    private static void release() {
        var old = ready;
        ready = new ConcurrentLinkedQueue<>();
        for (Ready item; (item = old.poll()) != null;) if (item.texture != null) item.texture.pixels().close();
        for (Icon icon : icons.values()) if (icon != null) {
            Chat.refresh();
            icon.release.run();
        }
        icons.clear();
    }

    static void close() {
        release();
        labels.clear();
        size = 0;
    }

    static void tick() {
        if (labels.isEmpty() && ready.isEmpty()) return;
        int target = Settings.EMOJI.get() ? pixels() : 0;
        if (target != size) {
            release();
            size = target;
            if (target != 0) labels.forEach(Emoji::request);
        }
        for (int uploaded = 0; uploaded < 4; uploaded++) {
            var item = ready.poll();
            if (item == null) break;
            if (item.texture == null) { icons.remove(item.uri); continue; }
            if (!icons.containsKey(item.uri) || icons.get(item.uri) != null) { item.texture.pixels().close(); continue; }
            var id = Identifier.fromNamespaceAndPath(Brand.ID, "chat/emoji/" + sequence++);
            Runnable release = Client.texture(id, item.texture.pixels());
            try {
                var timing = item.texture.timing();
                var glyphs = new BakedGlyph[timing.ends().length];
                var type = GlyphRenderTypes.createForColorTexture(id);
                float unit = 8f / Math.max(timing.width(), timing.height());
                float x = 4 - timing.width() * unit / 2, y = 4 - timing.height() * unit / 2;
                for (int i = 0; i < glyphs.length; i++) {
                    float u = timing.x(i), v = timing.y(i);
                    glyphs[i] = new BakedSheetGlyph(GlyphInfo.simple(9), type, Client.textureView(id),
                        u, u + 1f / timing.columns(), v, v + 1f / timing.rows(), x, 8 - x, y, 8 - y);
                }
                icons.put(item.uri, new Icon(glyphs, timing, release));
                Chat.refresh();
            } catch (RuntimeException failed) { release.run(); icons.remove(item.uri); }
        }
    }

    public static BakedGlyph glyph(BakedGlyph original, Style style) {
        var icon = icons.get(labels.get(style.getClickEvent()));
        return icon == null ? original : icon.glyphs[icon.timing.frame(System.nanoTime() / 1000000, Settings.MOTION.get())];
    }

    static Component draw(Component stored) {
        if (icons.isEmpty() || !Settings.EMOJI.get()) return stored;
        MutableComponent copy = null;
        var children = stored.getSiblings();
        for (int i = 0; i < children.size(); i++) {
            var style = children.get(i).getStyle();
            if (icons.get(labels.get(style.getClickEvent())) == null) continue;
            if (copy == null) copy = stored.copy();
            copy.getSiblings().set(i, Component.literal("■").setStyle(style.withColor(0xffffff).withShadowColor(0)));
        }
        return copy == null ? stored : copy;
    }

    private Emoji() {}
}
