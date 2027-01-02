package odyssey.game;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import odyssey.Brand;
import odyssey.lookup.Card;
import odyssey.lookup.Library;
import odyssey.platform.Canvas;
import odyssey.platform.Client;
import odyssey.platform.Gpu;
import odyssey.platform.Pane;
import odyssey.settings.Settings;
import odyssey.sidebar.Bookmarks;
import odyssey.sidebar.Box;
import odyssey.sidebar.Chest;
import odyssey.sidebar.Seen;
import odyssey.sidebar.SidebarView;
import odyssey.ui.Key;
import odyssey.ui.Quads;
import odyssey.ui.Ui;

public final class Sidebar {
    private static final int AHEAD = 4, REHEARSALS = 60;
    private static final float GONE = .3f;
    private static Bookmarks pins;
    private static SidebarView view;
    private static Screen shown;
    private static Slots slots;
    private static Typing typing;
    private static Library.Snapshot filled;
    private static double pointerX, pointerY;
    private static float hidden;
    private static int next, warmed, rehearsed;
    private static final Seen SEEN = new Seen();
    private static boolean pressed, broken, loading;

    private Sidebar() {}

    static void start(Path file) {
        pins = new Bookmarks(file, Health.LOG::warn);
        view = new SidebarView(pins);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Brand.ID, "seen"), Canvas.hud(new Canvas(), canvas -> SEEN.frame()));
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?> container) || screen != Client.shown()) return;
            if (screen != shown) {
                shown = null;
                slots = new Slots(container);
                typing = new Pane(Stage.overlay());
            }
            Client.front(screen, canvas -> show(container, canvas));
            ScreenEvents.remove(screen).register(over -> safely(() -> leave(over)));
            ScreenKeyboardEvents.allowKeyPress(screen).register((over, event) -> !safely(() -> key(container, event), false));
            Client.chars(screen, event -> live(screen) && ui().typing() && typing.charTyped(event));
            ScreenMouseEvents.allowMouseClick(screen).register((over, event) -> !safely(() -> press(over, event), false));
            ScreenMouseEvents.allowMouseRelease(screen).register((over, event) -> !safely(() -> release(), false));
            ScreenMouseEvents.allowMouseScroll(screen).register((over, x, y, across, down) -> !safely(() -> roll(over, down), false));
        });
    }

    private static void show(AbstractContainerScreen<?> screen, Canvas canvas) {
        if (broken) return;
        try {
            draw(screen, canvas);
        } catch (RuntimeException failed) {
            fail(failed);
        }
    }

    private static void fail(RuntimeException failed) {
        broken = true;
        Health.LOG.error("The sidebar failed and is off until the next start", failed);
    }

    private static void safely(Runnable work) {
        safely(() -> {
            work.run();
            return true;
        }, false);
    }

    private static boolean safely(BooleanSupplier work, boolean otherwise) {
        if (broken) return otherwise;
        try {
            return work.getAsBoolean();
        } catch (RuntimeException failed) {
            fail(failed);
            return otherwise;
        }
    }

    static Bookmarks bookmarks() { return pins; }
    static void stop() { pins.flush(); }
    static List<Box> places() { return broken || shown == null || !SEEN.lately(System.nanoTime(), 1) || !Settings.SIDEBAR.get() ? List.of() : view.places(); }

    public static boolean covers() { return !broken && Settings.SIDEBAR.get() && Library.snapshot().catalogue() != null; }

    private static boolean live(Screen screen) { return screen == shown && SEEN.lately(System.nanoTime(), 0) && Settings.SIDEBAR.get() && Stage.overlay().alive(); }
    private static Ui ui() { return Stage.overlay().ui(); }

    private static void draw(AbstractContainerScreen<?> screen, Canvas canvas) {
        Stage stage = Stage.overlay();
        if (shown != screen) {
            if (!Settings.SIDEBAR.get() || !slots.look(false)) return;
            view.enter(slots);
            shown = screen;
            rehearsed = REHEARSALS;
            hidden = 0;
            stage.put(view);
        }
        if (Settings.SIDEBAR.get()) hidden = 0;
        else if (hidden == 0) hidden = stage.now();
        else if (stage.now() - hidden > GONE) return;
        if (!slots.look(view.lights() || view.counts())) return;
        SEEN.drawn(System.nanoTime());
        point();
        stage.draw(canvas);
        if (view.tipped() >= 0 && screen.getMenu().getCarried().isEmpty()) Tips.draw(canvas, view.tipped(), view.tipX() < 0 ? (int) (pointerX / scale()) : view.tipX(), view.tipX() < 0 ? (int) (pointerY / scale()) : view.tipY());
        Typing.sync(screen, typing, ui().typing());
    }

    private static int scale() { return Minecraft.getInstance().getWindow().getGuiScale(); }

    private static void point() {
        Minecraft mc = Minecraft.getInstance();
        int scale = mc.getWindow().getGuiScale();
        double x = mc.mouseHandler.getScaledXPos(mc.getWindow()) * scale, y = mc.mouseHandler.getScaledYPos(mc.getWindow()) * scale;
        if (x == pointerX && y == pointerY) return;
        ui().point(pointerX = x, pointerY = y);
    }

    private static void leave(Screen screen) {
        if (screen != shown) return;
        Typing.sync(screen, typing, false);
        view.leave();
        Client.unfront();
        shown = null;
        slots = null;
        pressed = false;
        pointerX = -1;
    }

    private static boolean press(Screen screen, MouseButtonEvent event) {
        boolean second = event.button() == InputConstants.MOUSE_BUTTON_RIGHT;
        if (!live(screen) || event.button() != InputConstants.MOUSE_BUTTON_LEFT && !second) return false;
        point();
        boolean ours = Stage.overlay().safely(() -> view.press(second));
        pressed |= ours;
        return ours;
    }

    private static boolean release() {
        if (!pressed) return false;
        pressed = false;
        Stage.overlay().safely(() -> {
            ui().release();
            return true;
        });
        return true;
    }

    private static boolean roll(Screen screen, double down) {
        if (!live(screen) || !view.over()) return false;
        ui().wheel(down);
        return true;
    }

    private static boolean key(AbstractContainerScreen<?> screen, KeyEvent event) {
        if (live(screen) && ui().typing()) {
            Key key = Keys.of(event);
            if (key != null) Stage.overlay().safely(() -> ui().key(key, event.hasShiftDown(), event.hasControlDownWithQuirk()));
            return true;
        }
        if (busy(screen)) return false;
        if (live(screen) && event.key() == InputConstants.KEY_F && event.hasControlDownWithQuirk()) {
            view.find();
            return true;
        }
        if (live(screen) && !ui().focus().isEmpty() && inside(screen, event)) return true;
        boolean over = live(screen) && view.over();
        int id = over ? view.under() : -1;
        if (Keys.pressed(Keys.HIDE, InputConstants.KEY_N, event, false)) {
            Settings.SIDEBAR.set(!Settings.SIDEBAR.get());
            return true;
        }
        boolean uses = Keys.pressed(Keys.USES, InputConstants.KEY_U, event, over), pin = Keys.pressed(Keys.PIN, InputConstants.KEY_A, event, over);
        if (!uses && !pin && !Keys.pressed(Keys.FIND, InputConstants.KEY_R, event, over) || !pin && !Settings.LOOKUP.get()) return false;
        ItemStack item = over ? ItemStack.EMPTY : Client.hovered(screen);
        if (id < 0 && item.isEmpty()) return false;
        String name = item.getHoverName().getString();
        if (id < 0) id = Library.find(name);
        if (pin && (id < 0 || !live(screen))) return false;
        if (pin) view.pin(id);
        else if (id >= 0) Commands.explain(screen, id, uses);
        else Commands.explain(screen, name, uses);
        return true;
    }

    private static boolean inside(AbstractContainerScreen<?> screen, KeyEvent event) {
        Key key = Keys.of(event);
        int id = view.chosen();
        if (key != null) return Stage.overlay().safely(() -> ui().key(key, event.hasShiftDown(), false));
        if (id < 0) return false;
        boolean uses = Keys.pressed(Keys.USES, InputConstants.KEY_U, event, true);
        if (Keys.pressed(Keys.PIN, InputConstants.KEY_A, event, true)) view.pin(id);
        else if (Settings.LOOKUP.get() && (uses || Keys.pressed(Keys.FIND, InputConstants.KEY_R, event, true))) Commands.explain(screen, id, uses);
        else return false;
        return true;
    }

    private static boolean busy(Screen screen) {
        GuiEventListener focused = screen.getFocused();
        if (focused != null && focused != typing && !(focused instanceof AbstractWidget)) return !Client.slots(focused);
        for (GuiEventListener child : screen.children()) {
            if (child instanceof EditBox box ? box.canConsumeInput() : child instanceof AbstractWidget widget && widget.isFocused() && !(widget instanceof AbstractButton) && !Client.slots(widget)) return true;
        }
        return false;
    }

    static void ahead() { safely(Sidebar::prepare); }

    private static void prepare() {
        if (loading && !Client.loading()) {
            Stage.CELLS.clear();
            refill();
        }
        loading = Client.loading();
        if (!Settings.SIDEBAR.get() || loading || Minecraft.getInstance().level == null) return;
        Library.Snapshot data = Library.snapshot();
        if (data.catalogue() == null) return;
        if (warmed < 2) {
            Health.compileStep(Quads.LAYERS + Gpu.PASSES + warmed++);
            return;
        }
        if (rehearsed < REHEARSALS && Client.shown() == null && shown == null) {
            rehearsed++;
            var window = Minecraft.getInstance().getWindow();
            view.enter(new Chest.Bare(new Box((window.getGuiScaledWidth() - 176) / 2, (window.getGuiScaledHeight() - 166) / 2, 176, 166)));
            Stage.overlay().rehearse(view, 1);
            view.leave();
        }
        if (data != filled) next = 0;
        filled = data;
        Stage.CELLS.size(16 * Minecraft.getInstance().getWindow().getGuiScale());
        for (int found = 0; next < data.catalogue().size() && found < AHEAD && Stage.CELLS.room(); next++) if (Stage.CELLS.ahead(Card.picture(data.catalogue(), next))) found++;
        if (!Stage.CELLS.idle()) Stage.work(false);
    }

    static void refill() { next = warmed = 0; }
}
