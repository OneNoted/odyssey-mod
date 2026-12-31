package odyssey.game;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import odyssey.Brand;
import odyssey.hud.Box;
import odyssey.level.Amount;
import odyssey.level.Dots;
import odyssey.level.News;
import odyssey.level.Peaks;
import odyssey.level.Progress;
import odyssey.level.Show;
import odyssey.level.Sign;
import odyssey.level.Waiting;
import odyssey.net.Model;
import odyssey.platform.Canvas;
import odyssey.platform.Client;
import odyssey.platform.SkyGpu;
import odyssey.platform.Stopwatch;
import odyssey.settings.Settings;

public final class Sky {
    private static final Minecraft MC = Minecraft.getInstance();
    private static final int[] ORDER = {SkyGpu.BODY, SkyGpu.CLOUDS, SkyGpu.SPECKS, SkyGpu.FALL, SkyGpu.GAS, SkyGpu.SKY, SkyGpu.DIM, SkyGpu.LAY};
    private static final int FALLS = 4;
    private static final long CALM = 5_000_000_000L, SLOW = 4_500_000, PATIENCE = 2_000_000_000L;
    private static final float JUDGED = .8f, SEEN = 2;
    private static final ByteBuffer LOOK = ByteBuffer.allocateDirect(Show.LOOK).order(ByteOrder.nativeOrder()), NOW = ByteBuffer.allocateDirect(Show.NOW).order(ByteOrder.nativeOrder());
    private static final Path MARK = Mod.FOLDERS.level();
    private static final Waiting WAITING = new Waiting();
    private static final int SHADE = 0x070B1F, LINE = 25, EDEL = 9;
    private static final Dots COIN = new Dots();
    private static final News.Heard HEARD = new News.Heard() {
        @Override
        public void level(int level, int coins) { Sky.level(level, coins); }
        @Override
        public void cheer(String person) { MC.execute(() -> Fireworks.cheer(person)); }
        @Override
        public void shards(String text, int amount) { MC.execute(() -> Rewards.pop(Sign.SHARD, text, "", amount)); }
        @Override
        public void card(String id, String text, int amount) { MC.execute(() -> Rewards.card(id, text, amount)); }
        @Override
        public void progress(String id, String icon, String text, long by, long done, long goal) { MC.execute(() -> Rewards.progress(id, icon, text, by, done, goal)); }
        @Override
        public void event(String text, String start) { MC.execute(() -> Rewards.pop(Sign.EVENT, text, News.when(start, ZonedDateTime.now()), 0)); }
        @Override
        public void fresh() { MC.execute(Rewards::clear); }
        @Override
        public void gift(String from) { MC.execute(() -> Rewards.pop(Sign.GIFT, News.gift(from), "", 0)); }
    };
    private static Show show;
    private static UUID owner;
    private static long epoch, hurt = System.nanoTime() - CALM, spent;
    private static float before, health;
    private static int compiled, drawn, width, height, missed, runs;
    private static boolean broken, light, judged, begun, opened, known, asked, rehearsed, reloaded, late;
    private static Component words = Component.empty();
    private static CompletableFuture<ByteBuffer> drawing;
    public static boolean forced;

    private Sky() {}

    public static void level(int level, int coins) { MC.execute(() -> WAITING.level(level, coins)); }

    static void start() {
        broken = Health.replaced();
        Model.events(news -> News.tell(news, Model::current, HEARD));
        Model.listen(now -> {
            Progress.show(Progress.of(now.me()));
            if (now.me() != null && now.me().level() == null && now.me().coins() == null) forget();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick());
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Brand.ID, "sky"), Canvas.hud(new Canvas(), Sky::words));
    }

    static void quit() {
        if (!broken) SkyGpu.quit();
    }
    public static boolean playing() { return show != null; }
    static List<Box> night() { return show == null || !begun ? List.of() : show.night(now()); }
    static boolean warm() { return compiled > 0; }
    public static boolean falls() { return compiled >= FALLS && !broken; }
    public static boolean ready() { return compiled == ORDER.length; }
    public static boolean isLight() { return light; }

    private static void tick() {
        boolean done = Client.reloaded(), hidden = done && !reloaded;
        reloaded = done;
        if (Client.loading() && !done && compiled > 0 && SkyGpu.forget()) compiled = drawn = 0;
        if (!rehearsed && !broken && covered() && MC.player != null) rehearse();
        boolean sky = Settings.SKY.get(), level = !broken && expected();
        int wanted = broken ? 0 : level && sky ? ORDER.length : FALLS;
        late &= covered();
        if (forced || SkyGpu.aside()) {
            if (compiled < wanted) compile();
        } else if (hidden || covered() && !(Client.loading() && SkyGpu.forget())) {
            compile(wanted);
            if (drawn < compiled && !broken) practise();
        }
        LocalPlayer player = MC.player;
        if (player == null || Client.loading()) {
            if (!MC.getUser().getProfileId().equals(owner)) {
                WAITING.clear();
                Rewards.clear();
            }
            owner = MC.getUser().getProfileId();
            if (show != null && before < SEEN) WAITING.again(show);
            stop();
            return;
        }
        feel(player);
        if (WAITING.isEmpty() || show != null || Client.shown() != null || !calm()) return;
        boolean on = Settings.SKY.get() && !broken, ready = compiled == ORDER.length;
        if (on && !ready && WAITING.sky() && (forced || SkyGpu.aside())) return;
        Show next = WAITING.take(!Settings.MOTION.get());
        if (on && ready && next.grand()) begin(next);
        else tell(next);
    }

    static boolean levelled() { return Progress.current() != null && Progress.current().level() != null; }
    private static boolean covered() { return Client.shown() instanceof LevelLoadingScreen || Client.shown() instanceof ConnectScreen; }

    private static boolean expected() {
        if (known) return true;
        known = levelled() || WAITING.sky();
        if (known) Util.backgroundExecutor().execute(Sky::remember);
        else if (!asked && covered()) {
            asked = true;
            known = Files.exists(MARK);
        }
        return known;
    }

    private static void forget() {
        known = false;
        Util.backgroundExecutor().execute(() -> {
            try {
                Files.deleteIfExists(MARK);
            } catch (IOException stuck) {
                Health.LOG.warn("Could not forget your level: {}", stuck.getMessage());
            }
        });
    }

    private static void remember() {
        try {
            Files.createDirectories(MARK.getParent());
            if (!Files.exists(MARK)) Files.createFile(MARK);
        } catch (IOException full) {
            Health.LOG.warn("Could not remember that you have a level: {}", full.getMessage());
        }
    }

    private static void rehearse() {
        rehearsed = true;
        try {
            if (!Settings.SKY.get()) return;
            show = Show.level(20, false);
            show.size(MC.getWindow().getWidth(), MC.getWindow().getHeight());
            open();
            moment(1);
            Stopwatch.frame();
            Stopwatch.begin(SkyGpu.GAS);
            Stopwatch.end();
            Stopwatch.frame();
            stop();
        } catch (RuntimeException broke) {
            fail("the rehearsal failed", broke);
        }
    }

    private static void practise() {
        drawn = compiled;
        boolean chosen = light;
        try {
            for (boolean each : Show.shrink(MC.getWindow().getHeight()) > 1 ? new boolean[] {false, true} : new boolean[] {false}) {
                light = each;
                draw(Show.level(20, false));
            }
        } catch (RuntimeException broke) {
            fail("a first drawing failed", broke);
        } finally {
            light = chosen;
            stop();
        }
    }

    private static void draw(Show one) {
        show = one;
        open();
        moment(3);
        SkyGpu.pass(SkyGpu.BODY);
        if (compiled < ORDER.length) return;
        SkyGpu.pass(SkyGpu.GAS);
        moment(one.length());
        if (shrink() > 1) SkyGpu.pass(SkyGpu.DIM);
        SkyGpu.pass(shrink() > 1 ? SkyGpu.LAY : SkyGpu.SKY);
    }

    private static void moment(float t) {
        show.now(NOW, t, shrink());
        SkyGpu.write(false, false, NOW);
    }

    private static void compile(int wanted) {
        long from = System.nanoTime();
        while (compiled < wanted && !broken && !late) {
            compile();
            late = System.nanoTime() - from > PATIENCE && compiled < wanted;
            if (late) Health.LOG.info("The graphics driver is slow with the mountains and the night sky: {} of {} parts after {} ms. The rest waits for another loading screen.", compiled, wanted, (System.nanoTime() - from) / 1_000_000);
        }
    }

    private static void compile() {
        try {
            if (!SkyGpu.peaked()) {
                if (drawing == null) drawing = CompletableFuture.supplyAsync(Sky::peaks, Util.backgroundExecutor());
                if (SkyGpu.aside() && !forced && !drawing.isDone()) return;
                SkyGpu.peaks(drawing.join());
                drawing = null;
            }
            if (SkyGpu.compile(ORDER[compiled])) compiled++;
        } catch (RuntimeException failed) {
            fail("its shader did not compile", failed);
        }
    }

    private static ByteBuffer peaks() {
        try (InputStream in = MC.getResourceManager().open(Identifier.fromNamespaceAndPath(Brand.ID, "peaks.png"))) {
            return Peaks.read(in);
        } catch (IOException missing) {
            throw new UncheckedIOException(missing);
        }
    }

    private static void fail(String why, RuntimeException cause) {
        broken = true;
        Health.LOG.warn("The night sky is off: {}.", why, cause);
        Show missedOut = show;
        stop();
        if (missedOut != null) tell(missedOut);
    }

    private static void begin(Show next) {
        begun = opened = false;
        before = -1;
        missed = 0;
        next.size(MC.getWindow().getWidth(), MC.getWindow().getHeight());
        words = Component.literal(next.text());
        show = next;
    }

    private static void stop() {
        if (show == null) return;
        show = null;
        SkyGpu.close();
        Stopwatch.close();
    }

    private static void open() {
        width = MC.getWindow().getWidth();
        height = MC.getWindow().getHeight();
        show.size(width, height);
        int shrink = shrink(), step = Show.step(light, shrink);
        SkyGpu.open(width, height, step, shrink);
        show.look(LOOK, Brand.MAIN, Brand.ACCENT, step, shrink);
        SkyGpu.write(false, true, LOOK);
    }

    private static int shrink() { return light ? Show.shrink(height) : 1; }
    private static float now() { return (Stage.clock.getAsLong() - epoch) * 1e-9f; }

    public static void frame() {
        try {
            if (playing()) draw();
            if (falls()) Rewards.frame();
        } catch (RuntimeException broke) {
            fail("the graphics card refused it", broke);
        }
    }

    private static void draw() {
        if (!begun && !opened) {
            opened = true;
            missed = 0;
            open();
            return;
        }
        if (!begun) {
            begun = true;
            epoch = Stage.clock.getAsLong();
            before = -1;
            spent = runs = 0;
        }
        if (width != MC.getWindow().getWidth() || height != MC.getWindow().getHeight()) open();
        missed = 0;
        float t = now();
        if (t >= show.length()) {
            stop();
            return;
        }
        weigh(t);
        moment(t);
        pass(SkyGpu.GAS);
        if (show.scale(t) > 0) pass(SkyGpu.BODY);
        if (shrink() > 1) pass(SkyGpu.DIM);
        pass(shrink() > 1 ? SkyGpu.LAY : SkyGpu.SKY);
        if (show.ignites(before, t)) Fireworks.party();
        if (Settings.SKY_SOUND.get()) Sounds.sky(show, before, t);
        before = t;
    }

    private static void pass(int kind) {
        Stopwatch.begin(kind);
        SkyGpu.pass(kind);
        Stopwatch.end();
    }

    static void fresh() { spent = runs = 0; }

    static void weigh(float t) {
        if (!judged) judge(t);
    }

    private static void judge(float t) {
        if (t < JUDGED || runs == 0) {
            long frame = Stopwatch.frame();
            if (frame <= 0) {
                if (frame < 0) Stopwatch.rest();
                return;
            }
            spent += frame;
            runs++;
            return;
        }
        judged = true;
        Stopwatch.rest();
        if (spent / runs < SLOW) return;
        light = true;
        Health.LOG.info("The night sky takes {} ms here, so the light version is used.", "%.1f".formatted(spent / runs / 1e6));
        if (show != null) open();
    }

    static boolean calm() {
        if (MC.player != null) feel(MC.player);
        return System.nanoTime() - hurt >= CALM;
    }

    private static void feel(LocalPlayer player) {
        if (player.getHealth() < health) hurt = System.nanoTime();
        health = player.getHealth();
    }

    private static void tell(Show missed) { Rewards.pop(Sign.STAR, missed.text(), "", missed.coins); }

    private static void words(Canvas canvas) {
        if (show == null) return;
        if (++missed > 60) {
            fail("the hook into the world did not apply", null);
            return;
        }
        if (!begun) return;
        float t = now(), seen = Math.min(1, show.words(t));
        int alpha = Math.round(seen * 255), dot = show.dot(), size = dot * 2;
        if (alpha < 8) return;
        canvas.begin(MC.getWindow().getGuiScale());
        int left = show.left(MC.font.width(words)), top = Math.round(show.y()) + Show.WORDS * dot;
        canvas.text(words, left + size, top + size, size, alpha << 24 | SHADE);
        canvas.text(words, left, top, size, alpha << 24 | 0xFFFFFF);
        coins(canvas, t, alpha, top + LINE * dot, size);
        canvas.end();
    }

    private static void coins(Canvas canvas, float t, int alpha, int top, int size) {
        alpha = Math.round(alpha * show.counts(t));
        if (show.coins == 0 || alpha < 8) return;
        Component much = Component.literal("+" + Amount.text(show.paid(t)));
        int wide = MC.font.width(much), left = Math.round(show.x()) - (wide + EDEL + 1) * size / 2;
        canvas.text(much, left + size, top + size, size, alpha << 24 | SHADE);
        canvas.text(much, left, top, size, alpha << 24 | 0xFFFFFF);
        canvas.dots(COIN.clear().edel(left / size + wide + 2, (top - size) / size, alpha / 255f), size);
    }
}
