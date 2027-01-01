package odyssey.game;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import odyssey.Brand;
import odyssey.chat.Film;
import odyssey.chat.Lines;
import odyssey.chat.Media;
import odyssey.chat.Pings;
import odyssey.home.PictureView;
import odyssey.home.PictureView.State;
import odyssey.net.Wire;
import odyssey.platform.Canvas;
import odyssey.platform.Client;
import odyssey.settings.Settings;
import odyssey.ui.Key;

public final class Pictures {
    private static final Identifier ID = Identifier.fromNamespaceAndPath(Brand.ID, "chat/picture");
    private static final Media CACHE = new Media(Mod.FOLDERS.pictures());
    private static final LinkedHashMap<ClickEvent, Link> links = new LinkedHashMap<>();
    private static Link shown;
    record Texture(NativeImage pixels, Film.Timing timing) {}
    private static Film.Timing timing;
    private static CompletableFuture<Texture> ready;
    private static Runnable release;
    private static Large large;
    private static boolean error;
    private static long hover;
    private static int width, height, next;
    private record Link(Wire.Chat chat, URI url, String name, int[] size, boolean emoji) {}

    private Pictures() {}

    private static void words(MutableComponent out, String text, Wire.Chat chat, Style style) {
        int start = 0;
        for (var tag : Pings.mentions(text, odyssey.net.Model.current(), chat)) {
            if (start < tag.start()) out.append(Component.literal(text.substring(start, tag.start())).setStyle(style));
            Style base = tag.mine() ? style.withUnderlined(true) : style;
            String mention = text.substring(tag.start(), tag.end());
            if (tag.colors().isEmpty()) out.append(Component.literal(mention).setStyle(base.withColor(Brand.ACCENT)));
            else Lines.gradient(mention, tag.colors(), (glyph, color) ->
                out.append(Component.literal(glyph).setStyle(NameColors.style(base, color))));
            start = tag.end();
        }
        if (start < text.length()) out.append(Component.literal(text.substring(start)).setStyle(style));
    }

    static void append(MutableComponent out, String text, Wire.Chat chat, Style style) {
        var matcher = Media.EMOJI.matcher(text);
        int start = 0;
        while (matcher.find()) {
            words(out, text.substring(start, matcher.start()), chat, style);
            String label = ":" + matcher.group(2) + ":";
            String end = matcher.group(1).isEmpty() ? ".png" : ".gif";
            URI url = URI.create("https://cdn.discordapp.com/emojis/" + matcher.group(3) + end);
            link(out, label, new Link(chat, url, matcher.group(2) + end, new int[] {96, 96}, true));
            start = matcher.end();
        }
        words(out, text.substring(start), chat, style);
        if (chat.files() == null || !Settings.PICTURES.get()) return;
        for (var file : chat.files()) {
            URI url = Media.allowed(file.url());
            if (url == null || file.size() < 0 || file.size() > Media.LIMIT) continue;
            String name = Lines.clean(file.name());
            if (name.length() > 32) name = name.substring(0, 31) + "…";
            if ("image/png".equals(file.type()) || "image/jpeg".equals(file.type()) || "image/gif".equals(file.type()))
                link(out, "image/gif".equals(file.type()) ? " [GIF]" : " [Image · " + name + "]", new Link(chat, url, file.name(), PictureView.expected(file), false));
            else out.append(Component.literal(" [" + name + "]").withColor(Brand.ACCENT).withStyle(s -> s.withClickEvent(new ClickEvent.OpenUrl(url))));
        }
    }

    private static void link(MutableComponent out, String label, Link link) {
        var key = new ClickEvent.Custom(Identifier.fromNamespaceAndPath(Brand.ID, "picture/" + ++next), java.util.Optional.empty());
        links.put(key, link);
        if (links.size() > 256) {
            var old = links.pollFirstEntry();
            Emoji.forget(old.getKey(), old.getValue().chat.id());
        }
        if (link.emoji) Emoji.request(key, link.url);
        out.append(Component.literal(label).withColor(Brand.ACCENT).withStyle(s -> s.withClickEvent(key)));
    }

    static void remove(String message) {
        links.entrySet().removeIf(entry -> {
            Link link = entry.getValue();
            if (!link.chat.id().equals(message)) return false;
            if (shown == link || large != null && large.link == link) clear();
            Emoji.forget(entry.getKey(), message);
            if (!link.emoji) CACHE.remove(link.url);
            return true;
        });
    }

    static void close() {
        clear();
        links.clear();
        Emoji.close();
    }

    public static void clear() {
        shut();
        error = false;
        shown = null;
        if (ready != null) ready.thenAccept(texture -> texture.pixels.close());
        ready = null;
        if (release != null) release.run();
        release = null;
    }

    private static void shut() {
        if (large != null) large.release();
        large = null;
    }

    static boolean open() { return large != null; }

    static Object page() { return large == null ? null : large.page; }

    public static boolean click(Style style) {
        if (style == null) return false;
        Link link = links.get(style.getClickEvent());
        if (link == null) return style.getClickEvent() instanceof ClickEvent.Custom custom && Brand.ID.equals(custom.id().getNamespace());
        if (!(link.emoji ? Settings.EMOJI.get() : Settings.PICTURES.get())) return true;
        clear();
        large = new Large(link);
        large.view = new PictureView(large, Heads.ALL, link.chat.from(), link.chat.author(), link.chat.account());
        Stage.overlay().put(large.view);
        return true;
    }

    static boolean escape() {
        boolean was = large != null;
        shut();
        return was;
    }

    static boolean key(int key) {
        Key known = switch (key) {
            case InputConstants.KEY_TAB, InputConstants.KEY_RIGHT -> Key.TAB;
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> Key.ENTER;
            case InputConstants.KEY_ESCAPE -> Key.ESCAPE;
            default -> null;
        };
        if (large == null || known == null) return false;
        Stage.overlay().safely(() -> Stage.overlay().ui().key(known, false, false));
        return true;
    }

    static void start() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof ChatScreen) listen(screen);
        });
    }

    private static void listen(Screen screen) {
        ScreenMouseEvents.allowMouseClick(screen).register((over, event) -> !mouse(() -> Stage.overlay().ui().press(event.button() == InputConstants.MOUSE_BUTTON_RIGHT)));
        ScreenMouseEvents.allowMouseRelease(screen).register((over, event) -> !mouse(() -> {
            Stage.overlay().ui().release();
            return true;
        }));
        ScreenMouseEvents.allowMouseScroll(screen).register((over, x, y, across, down) -> large == null);
    }

    private static boolean mouse(BooleanSupplier input) {
        if (large == null) return false;
        point();
        Stage.overlay().safely(input);
        return true;
    }

    private static void point() {
        Minecraft mc = Minecraft.getInstance();
        int scale = mc.getWindow().getGuiScale();
        Stage.overlay().ui().point(mc.mouseHandler.getScaledXPos(mc.getWindow()) * scale, mc.mouseHandler.getScaledYPos(mc.getWindow()) * scale);
    }

    static CompletableFuture<Texture> load(URI uri, int size) {
        return CACHE.load(uri, size).thenApplyAsync(film -> {
            var image = film.sheet();
            int w = image.getWidth(), h = image.getHeight();
            var pixels = new NativeImage(w, h, false);
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++)
                pixels.setPixel(x, y, image.getRGB(x, y));
            return new Texture(pixels, film.timing());
        });
    }

    private static final class Large implements PictureView.Source {
        private static final Identifier ID = Identifier.fromNamespaceAndPath(Brand.ID, "chat/large");
        private final Link link;
        private CompletableFuture<Texture> coming;
        private Runnable release;
        private Object page;
        private State state = State.LOADING;
        private int[] size;
        private Film.Timing film;
        private PictureView view;

        Large(Link link) {
            this.link = link;
            size = link.size;
            again();
        }

        @Override
        public void again() {
            state = State.LOADING;
            var window = Minecraft.getInstance().getWindow();
            coming = load(link.url, Math.clamp(Math.max(window.getWidth(), window.getHeight()), 768, 4096));
        }

        @Override
        public State state() {
            if (coming == null || !coming.isDone()) return state;
            state = coming.isCompletedExceptionally() ? State.FAILED : State.READY;
            if (state == State.READY) {
                Texture image = coming.getNow(null);
                film = image.timing;
                size = new int[] {film.width(), film.height()};
                release = Client.texture(ID, image.pixels);
                page = Client.textureView(ID);
            }
            coming = null;
            return state;
        }

        void release() {
            if (coming != null) coming.thenAccept(texture -> texture.pixels.close());
            if (release != null) release.run();
            page = null;
        }

        @Override
        public int frame() { return film == null ? 0 : film.frame(System.nanoTime() / 1000000, Settings.MOTION.get()); }

        @Override
        public int[] corner(int frame) { return film == null ? new int[2] : new int[] {frame % film.columns() * film.width(), frame / film.columns() * film.height()}; }

        @Override
        public int[] size() { return size; }

        @Override
        public void open() { Client.browse(link.url); }

        @Override
        public void save(Consumer<Boolean> saved) {
            CACHE.save(link.url, Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots"), link.name).whenCompleteAsync((path, failed) -> {
                if (failed != null) Health.LOG.warn("Could not save the picture");
                saved.accept(failed == null);
            }, Minecraft.getInstance());
        }

        @Override
        public void close() { shut(); }

        @Override
        public String link() { return link.url.toString(); }
    }

    static void draw(Canvas canvas) {
        if (links.isEmpty()) return;
        if (large != null) {
            large(canvas);
            return;
        }
        var style = canvas.hovered();
        Link target = style == null ? null : links.get(style.getClickEvent());
        if (target != null && !(target.emoji ? Settings.EMOJI.get() : Settings.PICTURES.get())) target = null;
        if (target != shown) { clear(); shown = target; hover = System.nanoTime(); }
        if (shown == null || System.nanoTime() - hover < 150000000L) return;
        if (ready == null && release == null && !error) ready = load(shown.url, 768);
        if (ready != null && ready.isDone()) {
            error = ready.isCompletedExceptionally();
            if (!error) {
                var image = ready.getNow(null);
                timing = image.timing;
                width = timing.width();
                height = timing.height();
                release = Client.texture(ID, image.pixels);
            }
            ready = null;
        }
        var window = Minecraft.getInstance().getWindow();
        int w = window.getGuiScaledWidth(), h = window.getGuiScaledHeight();
        if (release == null) {
            canvas.text(error ? FAILED : LOADING, w / 2 - 46, 16, 1, Brand.ACCENT);
            return;
        }
        float scale = Math.min((w - 32f) / width, (shown.emoji ? 48f : h / 3f) / height);
        int wide = Math.max(1, Math.round(width * scale)), tall = Math.max(1, Math.round(height * scale));
        int x = (w - wide) / 2, y = 12;
        canvas.fill(x - 3, y - 3, x + wide + 3, y + tall + 3, 0xff0a1020);
        frame(canvas, ID, timing, x, y, wide, tall);
    }

    private static void frame(Canvas canvas, Identifier id, Film.Timing film, int x, int y, int wide, int tall) {
        int frame = film.frame(System.nanoTime() / 1000000, Settings.MOTION.get());
        canvas.image(id, x, y, wide, tall, film.x(frame), film.y(frame), 1f / film.columns(), 1f / film.rows());
    }

    private static void large(Canvas canvas) {
        point();
        Stage.overlay().draw(canvas);
        if (Health.reason().isEmpty() || large.page == null) return;
        int scale = Minecraft.getInstance().getWindow().getGuiScale();
        PictureView.Place place = large.view.place();
        canvas.begin(scale);
        frame(canvas, Large.ID, large.film, place.left(), place.top(), place.wide(), place.tall());
        canvas.end();
    }

    private static final Component FAILED = Component.literal("Couldn't load");
    private static final Component LOADING = Component.literal("Loading picture…");
}
