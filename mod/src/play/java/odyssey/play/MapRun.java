package odyssey.play;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.DoubleSupplier;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import odyssey.Brand;
import odyssey.game.Health;
import odyssey.game.Stage;
import odyssey.game.StageScreen;
import odyssey.game.Wynncraft;
import odyssey.map.Claims;
import odyssey.map.Pins;
import odyssey.map.Terrain;
import odyssey.map.World;
import odyssey.map.WorldMap;
import odyssey.platform.Client;
import odyssey.platform.Gpu;
import odyssey.settings.Settings;

@SuppressWarnings("UnstableApiUsage")
final class MapRun {
    private final Run run;
    private final ClientGameTestContext game;
    private final TestInput input;

    MapRun(Run run) {
        this.run = run;
        game = run.game;
        input = run.input;
    }

    private void begin() {
        run.command("gamemode spectator @a");
        run.command("tp @a 480 150 -1580 200 35");
        Wynncraft.rehearsal = true;
        Path list = Path.of(System.getProperty("play.owners"));
        Claims.start(tag -> new Claims.Answer(200, "one", Files.readString(list)));
        game.waitFor(mc -> Terrain.now() != null, 1200);
        Settings.MAP_LIST.write("shut,gathering");
        game.waitTicks(20);
    }

    private void open() {
        input.setCursorPos(960, 1070);
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        input.typeChars("/" + Brand.COMMAND + " map");
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitFor(mc -> Client.shown() instanceof StageScreen, 40);
        game.waitFor(mc -> !WorldMap.get().owners().guilds().isEmpty(), 200);
        settle();
    }

    private void settle() {
        game.waitTicks(10);
        game.waitFor(mc -> WorldMap.get().settled(), 400);
    }

    private void fly(double x, double z, double far) {
        game.runOnClient(mc -> WorldMap.get().view.fly(x, z, far, Stage.main().now()));
        game.waitTicks(36);
        settle();
    }

    private void shut() {
        run.check("our own look is still on", () -> Health.reason().isEmpty() && Gpu.missing() == null);
        run.shut();
        input.setCursorPos(960, 1070);
        game.waitTick();
    }

    private void shot(String name) { Run.say("picture " + game.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix())); }

    void page() {
        begin();
        open();
        fly(480, -1592, .2);
        run.aim(300, 190);
        game.waitTicks(6);
        shot("map");
        run.click(300, 190);
        run.press("layers");
        game.waitTicks(10);
        shot("map-card");
        run.press("layers");
        game.runOnClient(mc -> WorldMap.get().choose(null));
        run.shut();
    }

    void tour() {
        begin();
        open();
        run.check("the map opened where the player stands", () -> Math.abs(WorldMap.get().view.x() - WorldMap.player().x()) < 2);
        run.press("layers");
        run.point("layer Dungeons");
        game.waitTicks(10);
        shot("map-list");
        run.check("pointing at a row shows only that kind", () -> WorldMap.get().pointed() == World.Layer.DUNGEONS);
        run.press("layers");
        input.pressKey(InputConstants.KEY_HOME);
        game.waitTicks(40);
        shot("map-all");
        run.press("button Where I am");
        game.waitTicks(40);
        run.check("where I am flew to the player", () -> Math.abs(WorldMap.get().view.x() - WorldMap.player().x()) < 2);
        double before = game.computeOnClient(mc -> WorldMap.get().view.x());
        run.aim(250, 130);
        input.holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
        for (int i = 1; i < 8; i++) run.aim(250 + i * 12, 130);
        input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
        double let = game.computeOnClient(mc -> WorldMap.get().view.x());
        game.waitTicks(20);
        run.check("dragging moved the land and it kept gliding", () -> let < before - 20 && WorldMap.get().view.x() < let);
        double far = game.computeOnClient(mc -> WorldMap.get().view.far());
        input.scroll(-2);
        game.waitTicks(20);
        run.check("scrolling zoomed out", () -> WorldMap.get().view.far() < far - .5);
        run.click(300, 180);
        game.waitTicks(20);
        run.check("a click chose a place", () -> WorldMap.get().chosen() != null);
        int pins = Pins.all().size();
        run.press("button Pin");
        run.check("a pin was set", () -> Pins.all().size() == pins + 1);
        game.runOnClient(mc -> Pins.all().forEach(Pins::remove));
        input.typeChars("mine");
        game.waitTicks(6);
        shot("map-search");
        input.pressKey(InputConstants.KEY_DOWN);
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitTicks(40);
        run.check("Enter chose a place", () -> WorldMap.get().chosen() != null);
        shut();
    }

    void land() {
        begin();
        open();
        double[][] steps = {{-256, -3500, -9}, {-300, -2000, -2.1}, {300, -1700, -1.125}, {480, -1592, -.375}, {480, -1592, .875}};
        for (String time : new String[] {"day", "night"}) for (int i = 0; i < steps.length; i++) {
            run.command("time set " + time);
            fly(steps[i][0], steps[i][1], steps[i][2]);
            shot("land-" + time + "-" + (i + 1));
        }
        Settings.MAP_LAND.set(false);
        game.waitTicks(20);
        run.check("without the land the map is bare", () -> WorldMap.get().tiles() == null);
        shot("land-off");
        Settings.MAP_LAND.set(true);
        shut();
    }

    private void reach(String name) {
        for (int i = 0; i < 60 && !focus().equals(name); i++) {
            input.pressKey(InputConstants.KEY_TAB);
            game.waitTick();
        }
        run.check("Tab reaches " + name, () -> focus().equals(name));
    }

    private void enter(String name) {
        reach(name);
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitTicks(30);
        settle();
    }

    private static String focus() { return Stage.main().ui().focus(); }

    private void tap(int key, String what, DoubleSupplier value, boolean more) {
        double before = game.computeOnClient(mc -> value.getAsDouble());
        input.pressKey(key);
        game.waitTicks(20);
        run.check(what, () -> more ? value.getAsDouble() > before : value.getAsDouble() < before);
    }

    void keys() {
        begin();
        open();
        WorldMap map = WorldMap.get();
        tap(InputConstants.KEY_LEFT, "the left arrow moves the land", map.view::x, false);
        tap(InputConstants.KEY_DOWN, "the down arrow too", map.view::z, true);
        tap(InputConstants.KEY_PAGEUP, "Page Up comes closer", map.view::far, true);
        tap(InputConstants.KEY_PAGEDOWN, "Page Down goes away", map.view::far, false);
        tap(InputConstants.KEY_HOME, "Home shows the whole world", map.view::far, false);
        input.typeChars("detlas");
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitTicks(30);
        settle();
        run.check("a search ends at a place", () -> map.chosen() != null);
        for (String name : new String[] {"guilds", "guild ESI", "land Mine Base Plains"}) enter(name);
        run.check("the guild leads to its headquarters", () -> map.chosen() instanceof World.Land land && land.name().equals("Mine Base Plains"));
        shot("map-keys");
        enter("button Pin");
        run.check("a pin was set", () -> Pins.all().size() == 1);
        enter("button Unpin");
        for (String name : new String[] {"layers", "layer Caves", "button Treasury"}) enter(name);
        run.check("a layer and a colour were changed", () -> !map.shows(World.Layer.CAVES) && map.tint() == WorldMap.Tint.TREASURY);
        shot("map-keys-layers");
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(4);
        run.check("Escape closes the card first", () -> map.chosen() == null && Client.shown() instanceof StageScreen);
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(20);
        run.check("and then the page", () -> !(Client.shown() instanceof StageScreen));
        Settings.MAP_LIST.write(Settings.MAP_LIST.fallback);
        shut();
    }
}
