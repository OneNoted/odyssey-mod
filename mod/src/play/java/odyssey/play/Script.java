package odyssey.play;

import com.mojang.blaze3d.platform.InputConstants;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import odyssey.Brand;
import odyssey.game.Apart;
import odyssey.game.Health;
import odyssey.game.LocalChat;
import odyssey.game.Overhead;
import odyssey.game.Stage;
import odyssey.game.StageScreen;
import odyssey.hud.Goals;
import odyssey.hud.HudLook;
import odyssey.lookup.Catalogue;
import odyssey.lookup.Library;
import odyssey.map.Pins;
import odyssey.net.Model;
import odyssey.platform.Client;
import odyssey.ui.Ui;

@SuppressWarnings("UnstableApiUsage")
class Script {
    static final int PORT = Integer.getInteger("play.port", 58483), CHAT = 58482;
    static final int LEFT = InputConstants.MOUSE_BUTTON_LEFT, RIGHT = InputConstants.MOUSE_BUTTON_RIGHT, ESCAPE = InputConstants.KEY_ESCAPE, ENTER = InputConstants.KEY_RETURN;
    static final List<String> CLASHES = new ArrayList<>();
    private static boolean gathering;
    private static long frozen;
    ClientGameTestContext game;
    TestInput input;
    TestSingleplayerContext world;

    Script() {}

    Script(Script from) {
        game = from.game;
        input = from.input;
        world = from.world;
    }

    static void say(String text) { Health.LOG.info("[play] {}", text); }

    static Ui ui() { return Stage.main().ui(); }

    static boolean modded(String mod) { return FabricLoader.getInstance().isModLoaded(mod); }

    void check(String what, BooleanSupplier good) {
        if (!game.computeOnClient(mc -> good.getAsBoolean())) {
            still("failed");
            throw new AssertionError("Not true: " + what);
        }
        say("good: " + what);
    }

    Path still(String name) {
        Path file = game.takeScreenshot(TestScreenshotOptions.of(name.toLowerCase(Locale.ROOT).replace(' ', '-')).disableCounterPrefix());
        say("picture " + file);
        return file;
    }

    static BufferedImage read(Path file) {
        try {
            return ImageIO.read(file.toFile());
        } catch (IOException missing) {
            throw new AssertionError(missing);
        }
    }

    void shot(String name) {
        Path file = still(name);
        if (!game.computeOnClient(mc -> Client.shown() instanceof StageScreen && !Stage.hud().open() && !ui().title().equals("Shop"))) return;
        int[] at = game.computeOnClient(mc -> ui().aim("tab " + ui().title()));
        int dot = game.computeOnClient(mc -> ui().dot());
        BufferedImage image = read(file);
        if (IntStream.range(-7, 7).map(i -> image.getRGB(at[0], at[1] + i * dot)).noneMatch(Script::main)) throw new AssertionError("Not true: %s shows our screen, its tab is not lit".formatted(name));
    }

    private static boolean main(int got) { return IntStream.of(16, 8, 0).allMatch(shift -> Math.abs((got >> shift & 255) - (Brand.MAIN >> shift & 255)) <= 40); }

    void gather(boolean on) { gathering = on; }

    void apart(String where) {
        String clash = game.computeOnClient(mc -> Apart.clash());
        if (gathering && !clash.isEmpty()) {
            CLASHES.add(where + ": " + clash);
            say("OVERLAP " + CLASHES.getLast());
            still("overlap-" + CLASHES.size());
        } else check("nothing of ours lies on something else " + where + (clash.isEmpty() ? "" : ": " + clash), clash::isEmpty);
    }

    void command(String... lines) { for (String line : lines) world.getServer().runCommand(line); }

    void press(int key, int ticks) {
        input.pressKey(key);
        game.waitTicks(ticks);
    }

    void type(String text) {
        press(InputConstants.KEY_T, 1);
        input.typeChars(text);
    }

    void slash(String rest) {
        type("/" + Brand.COMMAND + rest);
        press(ENTER, 6);
    }

    void open(String page) {
        slash(page.isEmpty() ? "" : " " + page);
        game.waitFor(mc -> Client.shown() instanceof StageScreen, 60);
        game.waitTicks(20);
    }

    void show(String tab) {
        game.runOnClient(mc -> LocalChat.show(tab));
        game.waitTicks(20);
        check(tab + " is open", () -> Client.shown() instanceof StageScreen && ui().title().equals(tab));
    }

    void shut() {
        for (int i = 0; i < 8 && game.computeOnClient(mc -> Client.shown() != null); i++) press(ESCAPE, 2);
        check("every screen closed", () -> Client.shown() == null);
        game.waitTicks(4);
    }

    void inventory() {
        press(InputConstants.KEY_E, 0);
        game.waitFor(mc -> Client.shown() instanceof AbstractContainerScreen, 60);
        game.waitTicks(16);
    }

    void control(char letter) {
        game.runOnClient(mc -> {
            try {
                var maker = KeyEvent.class.getConstructors()[0];
                int key = InputConstants.KEY_A + letter - 'a';
                var event = maker.getParameterCount() == 4 ? maker.newInstance(key, (int) letter, 0x40, false) : maker.newInstance(key, 0, 2);
                for (var method : mc.keyboardHandler.getClass().getDeclaredMethods()) {
                    Class<?>[] takes = method.getParameterTypes();
                    if (takes.length != 3 || takes[0] != long.class || takes[1] != int.class || takes[2] != KeyEvent.class) continue;
                    method.setAccessible(true);
                    for (int down = 1; down >= 0; down--) method.invoke(mc.keyboardHandler, mc.getWindow().handle(), down, event);
                    return;
                }
                throw new AssertionError("No way to press a key");
            } catch (ReflectiveOperationException changed) {
                throw new AssertionError(changed);
            }
        });
        game.waitTicks(4);
    }

    String clipboard() { return game.computeOnClient(mc -> mc.keyboardHandler.getClipboard()); }

    void press(String name) {
        point(name);
        tap();
    }

    void point(String name) {
        int[] at = game.computeOnClient(mc -> ui().aim(name));
        game.waitTicks(6);
        move(at);
    }

    void tap() {
        input.pressMouse(LEFT);
        game.waitTicks(2);
    }

    void aim(int x, int y) { move(game.computeOnClient(mc -> place(x, y))); }

    void click(int x, int y) {
        aim(x, y);
        tap();
    }

    private void move(int[] at) {
        for (int i = 1; i >= 0; i--) {
            input.setCursorPos(at[0] - i, at[1]);
            game.waitTick();
        }
    }

    static int[] place(int x, int y) {
        var window = Minecraft.getInstance().getWindow();
        int dot = ui().dot();
        return new int[] {((window.getWidth() / dot - ui().wide()) / 2 + x) * dot + 1, ((window.getHeight() / dot - ui().high()) / 2 + y) * dot + 1};
    }

    void scale(int scale) {
        game.runOnClient(mc -> {
            mc.options.guiScale().set(scale);
            Client.resize();
        });
        game.waitTicks(20);
    }

    void mode(String mode) {
        command("gamemode " + mode + " @a");
        game.waitTicks(6);
    }

    void look(boolean bright) {
        command(bright ? "tp @a 0 -59 8 0 0" : "tp @a 0 -59 -8 180 8", bright ? "time set 6000" : "time set 18000");
        game.waitTicks(30);
    }

    void wynncraft() { packs("file/wynncraft.zip", true); }

    void packs(String pack, boolean on) {
        game.runOnClient(mc -> {
            var packs = mc.getResourcePackRepository();
            packs.reload();
            List<String> chosen = new ArrayList<>(packs.getSelectedIds());
            if (on && chosen.contains(pack)) return;
            chosen.remove(pack);
            if (on) chosen.add(pack);
            if (on && !packs.getAvailableIds().contains(pack)) throw new IllegalStateException("No pack " + pack + " in " + packs.getAvailableIds());
            packs.setSelected(chosen);
            mc.reloadResourcePacks();
        });
        game.waitFor(mc -> !Client.loading(), 1200);
        game.waitTicks(16);
    }

    void overhead() {
        wynncraft();
        game.waitFor(mc -> Library.snapshot().catalogue() != null, 400);
        int[] at = game.computeOnClient(mc -> {
            Catalogue all = Library.snapshot().catalogue();
            for (int id = 0; id < all.size(); id++) if (all.kind(id) == Catalogue.Kind.TERRITORY && all.details(id).notes().size() == 3) return new int[] {all.details(id).sources().getFirst().x(), all.details(id).sources().getFirst().z()};
            return new int[2];
        });
        int x = at[0], z = at[1];
        command("recipe give @a *", "tp @a %d -59 %d 0 0".formatted(x, z), "give @a minecraft:stick[custom_name=\"Amber Ingot\"] 7", "give @a minecraft:stick[custom_name=\"Kelp String\"] 5", "time set 6000");
        game.waitTicks(40);
        command("fill %d -61 %d %d -61 %d minecraft:grass_block".formatted(x - 40, z, x + 40, z + 60), "fill %d -60 %d %d -54 %d minecraft:quartz_block".formatted(x - 16, z + 26, x - 8, z + 30),
            "fill %d -60 %d %d -52 %d minecraft:spruce_planks".formatted(x + 7, z + 28, x + 14, z + 34));
        game.runOnClient(mc -> {
            Overhead.everywhere = true;
            Pins.all().forEach(Pins::remove);
            Pins.add(new Pins.Pin("Old Mill", x + 90, 60, z + 200, Brand.ACCENT));
            Pins.add(new Pins.Pin("Camp", x - 160, 60, z + 120, 0xFF7CF58A));
            if (!Goals.has("Boots 60-65")) Goals.toggle(new Goals.Goal("Boots 60-65", List.of(new Goals.Need("Amber Ingot", 7), new Goals.Need("Kelp String", 14))));
        });
        game.waitTicks(150);
    }

    void beside() {
        if (!modded("wynntils")) return;
        game.runOnClient(mc -> {
            Class<?> kind = Secret.type("com.wynntils.models.worlds.type.WorldState");
            Object model = Secret.get(Secret.type("com.wynntils.core.components.Models"), null, "WorldState");
            Secret.call(model.getClass(), model, "setState", Secret.get(kind, null, "WORLD"), "WC1", false);
            try {
                Class.forName("odyssey.play.Previews").getMethod("show").invoke(null);
            } catch (ReflectiveOperationException older) {
                say("no previews of its HUD in this version");
            }
        });
        game.waitTicks(40);
    }

    void arrange() {
        slash(" hud");
        game.waitFor(mc -> Stage.hud().open(), 40);
        game.waitTicks(12);
    }

    void aimAt(double x, double y) {
        int dot = game.computeOnClient(mc -> Stage.hud().ui().dot());
        input.setCursorPos(x * dot, y * dot);
        game.waitTick();
    }

    double[] middle(String element) {
        int[] box = game.computeOnClient(mc -> HudLook.spot(element));
        int dot = game.computeOnClient(mc -> Stage.hud().ui().dot());
        return new double[] {(box[0] + box[2] / 2.0) / dot, (box[1] + box[3] / 2.0) / dot};
    }

    static void tell(int port, String path) {
        try (var client = HttpClient.newHttpClient()) {
            var answer = client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).build(), HttpResponse.BodyHandlers.ofString());
            if (answer.statusCode() != 200) throw new AssertionError(path + " returned " + answer.statusCode());
        } catch (IOException | InterruptedException failed) {
            throw new AssertionError(failed);
        }
    }

    static void tell(String path) { tell(PORT, path); }

    void join() {
        game.runOnClient(mc -> LocalChat.connect(PORT));
        game.waitFor(mc -> Model.current().after() >= 4124, 200);
    }

    long heap() {
        for (int i = 0; i < 3; i++) {
            System.gc();
            game.waitTicks(4);
        }
        return (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1048576;
    }

    static boolean saved(Path file, String text) {
        try {
            return Files.readString(FabricLoader.getInstance().getConfigDir().resolve(file)).contains(text);
        } catch (IOException missing) {
            return false;
        }
    }

    void freeze() {
        game.runOnClient(mc -> {
            frozen = System.nanoTime();
            Stage.clock = () -> frozen;
        });
    }

    void ahead(double seconds) { game.runOnClient(mc -> frozen += Math.round(seconds * 1e9)); }

    void thaw() { game.runOnClient(mc -> Stage.clock = System::nanoTime); }

    void roll(double seconds) {
        for (int i = 0; i < seconds * 60; i++) {
            ahead(1 / 60.0);
            Film.take(game);
        }
    }

    void sweep(double[] from, double toX, double toY, double seconds) {
        double x = from[0], y = from[1];
        int steps = Math.max(1, (int) Math.round(seconds * 60));
        for (int i = 1; i <= steps; i++) {
            double k = (double) i / steps, eased = k * k * (3 - 2 * k);
            from[0] = x + (toX - x) * eased;
            from[1] = y + (toY - y) * eased;
            input.setCursorPos(from[0], from[1]);
            roll(1 / 60.0);
        }
    }

    void glide(String name, double seconds) {
        int[] to = game.computeOnClient(mc -> ui().aim(name));
        sweep(game.computeOnClient(mc -> new double[] {ui().pointerX() * ui().dot(), ui().pointerY() * ui().dot()}), to[0], to[1], seconds);
    }
}
