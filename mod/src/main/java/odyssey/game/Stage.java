package odyssey.game;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.sounds.SoundEvents;
import odyssey.Brand;
import odyssey.home.Rehearsal;
import odyssey.lookup.Library;
import odyssey.lookup.LookupView;
import odyssey.map.MapView;
import odyssey.map.Tiles;
import odyssey.map.WorldMap;
import odyssey.platform.Canvas;
import odyssey.platform.Client;
import odyssey.platform.Gpu;
import odyssey.platform.HostScreen;
import odyssey.platform.Layer;
import odyssey.settings.Settings;
import odyssey.ui.Chart;
import odyssey.ui.Host;
import odyssey.ui.Paint;
import odyssey.ui.Quads;
import odyssey.ui.Theme;
import odyssey.ui.Tray;
import odyssey.ui.Type;
import odyssey.ui.Ui;

public final class Stage implements Host {
    private static final Minecraft MC = Minecraft.getInstance();
    private static final Stage[] ALL = new Stage[Gpu.SURFACES];
    private static Stage main;
    private static final int WARM = 3;
    private static int warmed;
    static final Cells CELLS = new Cells();
    private final GameType type = new GameType();
    private final Layer[] layers = new Layer[Quads.LAYERS];
    private static final float KEEP = 30, CALM = .3f;
    private boolean charted, told;
    private static boolean mapped, studied;
    private float closed;
    private final Ui ui = new Ui(this, new Theme(Brand.MAIN, Brand.ACCENT, false));
    public static LongSupplier clock = System::nanoTime;
    private StageScreen host;
    private Screen back;
    private long epoch;
    private boolean showing, dirty, loading;

    private final int surface;

    private Stage(int surface) {
        this.surface = surface;
        ALL[surface] = this;
        if (surface > 0) ui.calm();
    }

    public static Stage main() { return main == null ? main = new Stage(0) : main; }
    public static Stage at(int surface) { return surface == 0 ? main() : ALL[surface] == null ? new Stage(surface) : ALL[surface]; }
    public static Stage overlay() { return at(1); }
    public static Stage hud() { return at(2); }

    public void put(Ui.View view) {
        epoch = clock.getAsLong();
        ui.theme(new Theme(Brand.MAIN, Brand.ACCENT, MC.options.highContrast().get()));
        ui.open(view, 0);
        showing = true;
    }

    public Ui ui() { return ui; }
    public float now() { return (clock.getAsLong() - epoch) * 1e-9f; }

    public void show() { Client.show(host = new HostScreen(this)); }
    public void hide() { showing = false; }
    public boolean open() { return host != null && Client.shown() == host; }
    void shown() { ui.view().shown(); }

    public void open(Ui.View view) { open(view, null); }

    void open(Ui.View view, Screen back) {
        this.back = back;
        if (!showing || ui.gone(now())) epoch = clock.getAsLong();
        Health.recheck();
        ui.coins(() -> {
            odyssey.level.Progress me = odyssey.level.Progress.of(Home.DOOR.now().data().me());
            return me == null ? null : me.coins();
        });
        Icons.forget();
        ui.theme(new Theme(Brand.MAIN, Brand.ACCENT, MC.options.highContrast().get()));
        ui.tabs(Commands.tabs());
        if (Settings.MAP.get()) MapView.prepare();
        if (open()) ui.turn(view);
        else {
            ui.covered(covers());
            ui.open(view, now());
        }
        showing = true;
        Client.show(host = new HostScreen(this));
    }

    void removed(StageScreen screen) {
        if (screen != host) return;
        if (surface > 0) ui.view().left();
        else ui.close(closed = now());
        Client.writing(null, 0, 0, 0, 0);
    }

    static void leaving(Canvas canvas) {
        if (main == null || Client.shown() instanceof StageScreen) return;
        if (main.showing && !covers() && !main.ui.gone(main.now())) {
            main.ui.covered(false);
            main.draw(canvas);
        } else {
            if (main.showing) Bodies.close();
            main.showing = false;
            if (main.charted && main.now() - main.closed > KEEP) main.rest();
        }
    }

    private static boolean covers() { return Client.shown() != null && !(Client.shown() instanceof StageScreen) && !(Client.shown() instanceof ChatScreen); }

    private void rest() {
        charted = false;
        Gpu.rest();
        WorldMap.get().rest();
    }

    boolean alive() { return showing; }
    private boolean closing() { return !(Client.shown() instanceof StageScreen); }

    public void draw(Canvas canvas) {
        if (surface > 0 && !showing) return;
        try {
            if (this == hud() && open()) Overhead.see(canvas);
            paint(canvas);
        } catch (RuntimeException broken) {
            fail(broken);
        }
    }

    boolean safely(BooleanSupplier input) {
        try {
            return input.getAsBoolean();
        } catch (RuntimeException broken) {
            fail(broken);
            return true;
        }
    }

    private void fail(RuntimeException broken) {
        Health.LOG.error("The screen failed and was closed", broken);
        if (Client.shown() instanceof StageScreen) Client.show(null);
        showing = false;
    }

    private void paint(Canvas canvas) {
        int width = MC.getWindow().getWidth(), height = MC.getWindow().getHeight(), scale = MC.getWindow().getGuiScale();
        if (width == 0 || height == 0) return;
        if (surface > 0 && now() > 3600) {
            epoch = clock.getAsLong();
            ui.reset();
        }
        boolean ready = !Client.loading() && loading;
        loading = Client.loading();
        if (ready) Health.recheck();
        if (ready || type.stale()) {
            type.clear();
            if (WorldMap.known() != null) WorldMap.known().forgetTexts();
            Icons.forget();
            CELLS.clear();
            Sidebar.refill();
            ui.reset();
        }
        CELLS.size(16 * scale);
        if (ui.theme().contrast != MC.options.highContrast().get()) ui.theme(new Theme(Brand.MAIN, Brand.ACCENT, !ui.theme().contrast));
        boolean gpu = Health.ready(canvas.reaches()), changed = ui.frame(now(), width, height, scale, !Settings.MOTION.get() || !gpu, !gpu);
        if (!told && ui.quads.full()) {
            told = true;
            Health.LOG.warn("{} draws more than {} pieces at once, so some are missing.", ui.title(), Quads.MAX);
        }
        if (gpu && changed) {
            if (ui.quads.crowded()) Health.plain("the text needs more font pages than fit");
            else if (ui.quads.count() > 0 && Health.compile(ui.quads.layers())) rebuild(width, height);
        }
        if (gpu && Health.reason().isEmpty()) {
            for (int i = 0; i < ui.quads.layers(); i++) canvas.layer(layers[i]);
        }
        if (gpu && ui.labels().isEmpty() && ui.items().isEmpty()) return;
        canvas.begin(scale);
        if (!gpu) Plain.draw(canvas, ui, width, height, ui.dot());
        items(canvas);
        Plain.labels(canvas, ui);
        canvas.end();
    }

    private void items(Canvas canvas) {
        int dot = ui.dot(), from = -1, to = -1;
        for (int i = 0; i < ui.items().size(); i++) {
            Paint.Item item = ui.items().get(i);
            float x = item.x() + ui.shift(item, false), y = item.y() + ui.shift(item, true);
            if (!ui.shown() || y + item.h() * dot < item.clip0() >>> 16 || y > item.clip1() >>> 16) continue;
            if (from != item.clip0() || to != item.clip1()) {
                if (from != -1) canvas.unclip();
                canvas.clip((from = item.clip0()) & 0xFFFF, from >>> 16, (to = item.clip1()) & 0xFFFF, to >>> 16);
            }
            if (!canvas.reaches()) {
                float size = item.turn() == null ? item.w() / 16f : Math.min(item.w(), item.h()) * .72f / 16;
                canvas.stack(Icons.plain(item.icon()), x + (item.w() - 16 * size) / 2 * dot, y + (item.h() - 16 * size) / 2 * dot, dot * size);
            } else if (item.turn() == null) canvas.item(Icons.small(item.icon()), 0, 0, Math.round(x), Math.round(y), dot * item.w() / 16);
            else {
                Picture model = Icons.large(item.icon());
                float now = ui.now();
                model.stand(item.w(), item.h(), Math.min(item.w(), item.h()) * .72f * item.turn().zoom(now, ui.still()), item.turn().yaw(now, ui.still()), item.turn().pitch());
                canvas.item(model, item.w() / 2 - 8, item.h() / 2 - 8, x, y, dot);
            }
        }
        if (from != -1) canvas.unclip();
    }

    private void rebuild(int width, int height) {
        dirty = true;
        Gpu.resize(width, height);
        for (int i = 0; i < ui.quads.layers(); i++) {
            boolean chart = ui.quads.chart(i);
            int first = ui.quads.first(i), page = (chart ? ui.chart().pair() : ui.quads.pair(i)) * 2;
            layers[i] = Gpu.layer(surface * Quads.LAYERS + i, chart ? 1 : first, chart ? ui.chart().count() - 1 : ui.quads.first(i + 1) - first, type.page(page), type.page(page + 1), chart);
        }
    }

    public void upload() {
        try {
            if (dirty) Gpu.quads(surface, ui.quads.data());
            dirty = false;
            Chart chart = ui.chart();
            if (chart == null && surface == 0 && Settings.MAP.get() && !closing() && now() > CALM && WorldMap.get().ahead(ui)) {
                chart = WorldMap.get().chart;
                Gpu.prepare();
            }
            if (chart != null) {
                charted = true;
                if (chart.dirty()) chart.send(Gpu::chart);
                Tiles tiles = WorldMap.get().tiles();
                if (tiles != null) tiles.send(Gpu::tile);
            }
            Gpu.frame(surface, ui.frame().rewind());
            work(ui.sprites());
            if (surface > 0) return;
            Bodies.draw(ui);
            Gpu.pass(0, -1, 0);
            Gpu.pass(0, 0, 1);
            for (int i = 0; i < 2; i++) {
                Gpu.pass(1, 1, 2);
                Gpu.pass(2, 2, 1);
            }
            if (ui.clouded()) Gpu.pass(Gpu.CLOUDS, 1, 0);
            if (Health.proving()) prove();
        } catch (RuntimeException broken) {
            dirty = true;
            ui.invalidate();
            Health.refused(broken);
        }
    }

    static void work(boolean seen) {
        if (CELLS.work(clock.getAsLong(), seen)) for (Stage stage : ALL) if (stage != null) stage.ui.invalidate();
    }

    private void prove() {
        Health.asked();
        ByteBuffer settled = ui.settled(ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()));
        ByteBuffer corners = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder());
        for (int i = 0; i < 4; i++) corners.putFloat(i / 2).putFloat((i + 1) / 2 % 2).putFloat(0).putInt(0xFF000000);
        Gpu.prove(settled, corners.flip(), layers[0], Health::proven);
    }

    static void warm(Supplier<Ui.View> view) {
        if (!Client.loading()) Heads.ALL.ready();
        if (Client.loading()) warmed = 0;
        else if (warmed <= Gpu.PASSES) Health.compileStep(warmed++);
        else if (warmed == Gpu.PASSES + 1) {
            warmed++;
            if (!main().showing) main.safely(() -> main.rehearse(view.get()));
        } else if (warmed <= WARM + Gpu.PASSES) Health.compileStep(warmed++ - 1);
        else if (!studied && Settings.LOOKUP.get() && MC.level != null && Library.snapshot().catalogue() != null) {
            studied = true;
            Rehearsal.of(Brand.MAIN, Brand.ACCENT, List.of(LookupView::rehearsal));
        }
        else if (!mapped && !main.showing && WorldMap.wantsLand(Wynncraft.there())) {
            MapView.prepare();
            main.safely(() -> mapped = !WorldMap.get().ahead(main.ui) || WorldMap.get().drawn());
        }
    }

    void rehearse(Ui.View view, float then) {
        put(view);
        showing = false;
        for (float at : new float[] {0, then}) ui.frame(at, MC.getWindow().getWidth(), MC.getWindow().getHeight(), MC.getWindow().getGuiScale(), false, false);
    }

    private boolean rehearse(Ui.View view) {
        epoch = clock.getAsLong();
        ui.open(view, 0);
        ui.frame(0, MC.getWindow().getWidth(), MC.getWindow().getHeight(), MC.getWindow().getGuiScale(), false, false);
        ui.close(-1);
        Commands.tabs();
        Client.prepare();
        if (Health.reason().isEmpty()) Gpu.resize(MC.getWindow().getWidth(), MC.getWindow().getHeight());
        return new HostScreen(this).isPauseScreen();
    }

    void retab() {
        ui.tabs(Commands.tabs());
        ui.invalidate();
    }

    void learn(String text) { type.shape(text, false, (x0, y0, x1, y1, u0, v0, u1, v1, page, gray) -> {}); }

    @Override
    public Type type() { return type; }

    @Override
    public Tray tray() { return CELLS; }

    @Override
    public String clipboard() { return MC.keyboardHandler.getClipboard(); }

    @Override
    public void clipboard(String text) { MC.keyboardHandler.setClipboard(text); }

    @Override
    public void close() {
        Screen to = back;
        back = null;
        Client.show(to);
    }

    @Override
    public boolean living() { return Sky.warm(); }

    @Override
    public void tick() { Client.sound(SoundEvents.NOTE_BLOCK_CHIME, 2, .2f); }

    @Override
    public void writing(boolean on, int x, int y, int w, int h) {
        int scale = MC.getWindow().getGuiScale();
        if (on && Client.shown() instanceof StageScreen screen) Client.writing(screen, x / scale, y / scale, (x + w) / scale, (y + h) / scale);
    }
}
