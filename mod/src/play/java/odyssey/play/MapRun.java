package odyssey.play;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.function.IntConsumer;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.world.level.chunk.LevelChunk;
import odyssey.Brand;
import odyssey.game.Health;
import odyssey.game.Painter;
import odyssey.game.Stage;
import odyssey.game.StageScreen;
import odyssey.map.MapView;
import odyssey.map.Pins;
import odyssey.map.Tiles;
import odyssey.map.WorldMap;
import odyssey.platform.Client;
import odyssey.platform.Gpu;
import odyssey.settings.Settings;

@SuppressWarnings("UnstableApiUsage")
final class MapRun {
    private final Run run;
    private final ClientGameTestContext game;
    private final TestInput input;
    private final TestSingleplayerContext world;

    MapRun(Run run, ClientGameTestContext game, TestInput input, TestSingleplayerContext world) {
        this.run = run;
        this.game = game;
        this.input = input;
        this.world = world;
    }

    private void command(String text) { world.getServer().runCommand(text); }

    private void stand(int x, int z) {
        command("tp @a %d 190 %d 200 35".formatted(x, z));
        game.waitTicks(30);
    }

    private void unknown() {
        game.waitTicks(160);
        run.check("a world the player list does not name leaves no mark", () -> !java.nio.file.Files.exists(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("." + Brand.ID + "-map").resolve("painted.bin")));
        Painter.rehearsal = true;
    }

    private void fly() {
        game.runOnClient(mc -> mc.options.renderDistance().set(10));
        command("gamemode spectator @a");
        command("gamerule advance_time false");
        int[][] route = {{-1300, -3300}, {-700, -2700}, {100, -2900}, {600, -2300}};
        for (int leg = 0; leg + 1 < route.length; leg++) for (int step = 0; step < 6; step++) {
            command("tp @a %d 190 %d 200 35".formatted(route[leg][0] + (route[leg + 1][0] - route[leg][0]) * step / 6, route[leg][1] + (route[leg + 1][1] - route[leg][1]) * step / 6));
            game.waitTicks(30);
        }
        game.waitTicks(60);
    }

    void first() {
        look();
        walk();
    }

    void look() {
        command("gamemode spectator @a");
        game.runOnClient(mc -> mc.options.renderDistance().set(8));
        Settings.MAP_PAINT.set(false);
        Painter.rehearsal = true;
        command("tp @a 452 150 -1570 200 35");
        game.waitTicks(60);
        open();
        run.check("the map opened where the player stands", () -> Math.abs(WorldMap.get().view.x() - mcX()) < 2 && Math.abs(WorldMap.get().view.z() - WorldMap.player().z()) < 2);
        shot("map-new-player");
        shut();
        Settings.MAP_PAINT.set(true);
    }

    void walk() {
        command("gamemode spectator @a");
        game.runOnClient(mc -> mc.options.renderDistance().set(8));
        Painter.rehearsal = true;
        double x = 452, z = -1570;
        for (int step = 0; step < 90; step++) {
            double way = 2.6 + Math.sin(step / 14.0) * 1.1;
            x += Math.cos(way) * 18;
            z += Math.sin(way) * 18;
            command("tp @a %d 150 %d 90 35".formatted((int) x, (int) z));
            game.waitTicks(8);
        }
        game.waitTicks(300);
        open();
        shot("map-after-a-walk");
        shut();
    }

    void land() {
        command("gamemode spectator @a");
        command("tp @a -200 190 -1500 200 35");
        game.waitTicks(Integer.getInteger("play.wait", 400));
        int missing = game.computeOnClient(mc -> {
            int none = 0;
            for (int z = -4; z <= 4; z++) for (int x = -4; x <= 4; x++) if (WorldMap.painted() == null || !WorldMap.painted().covers((mc.player.getBlockX() >> 4) + x, (mc.player.getBlockZ() >> 4) + z)) none++;
            return none;
        });
        Run.say("around the landing spot %d of 81 chunks are missing".formatted(missing));
        run.check("the land around a jump is painted", () -> missing == 0);
        ours();
    }

    void real() {
        command("gamemode spectator @a");
        Painter.rehearsal = true;
        input.resizeWindow(2560, 1440);
        game.runOnClient(mc -> mc.options.guiScale().set(0));
        command("tp @a 480 150 -1580 200 35");
        game.waitTicks(20);
        open();
        run.check("nothing is loaded while the land is turned off", () -> odyssey.map.Terrain.now() == null);
        shot("land-0-off");
        Settings.MAP_LAND.set(true);
        long from = System.nanoTime();
        game.waitFor(mc -> odyssey.map.Terrain.now() != null && odyssey.map.Terrain.now().whole(), 20 * 120);
        Run.say("the land was complete %.1f s after it was turned on, in the same world".formatted((System.nanoTime() - from) / 1e9));
        game.waitTicks(20);
        game.waitFor(mc -> WorldMap.get().settled(), 400);
        run.check("the real land is on the map", () -> odyssey.map.Terrain.now().whole() && WorldMap.get().tiles() != null && WorldMap.get().tiles().shown() > 0);
        ours();
        shot("land-1-near");
        game.runOnClient(mc -> WorldMap.get().view.fly(-110, -3000, -9, Stage.main().now()));
        game.waitTicks(40);
        game.waitFor(mc -> WorldMap.get().settled(), 400);
        shot("land-2-far");
        for (int[] close : new int[][] {{480, -1580, 1}, {-440, -4900, 0}}) {
            game.runOnClient(mc -> WorldMap.get().view.fly(close[0], close[1], close[2], Stage.main().now()));
            game.waitTicks(40);
            game.waitFor(mc -> WorldMap.get().settled(), 400);
            shot("land-close-" + close[2]);
        }
        Settings.MAP_LAND.set(false);
        game.waitTicks(20);
        shot("land-3-off-again");
        Settings.MAP_LAND.set(true);
        run.shut();
    }

    void page() {
        command("gamemode spectator @a");
        Painter.rehearsal = true;
        command("tp @a 480 150 -1580 200 35");
        java.nio.file.Path list = java.nio.file.Path.of(System.getProperty("play.owners"));
        odyssey.map.Claims.start(tag -> new odyssey.map.Claims.Answer(200, "one", java.nio.file.Files.readString(list)));
        game.waitFor(mc -> odyssey.map.Terrain.now() != null && odyssey.map.Terrain.now().whole(), 1200);
        Settings.MAP_LIST.write("shut,gathering");
        open();
        game.waitFor(mc -> !WorldMap.get().owners().guilds().isEmpty(), 200);
        game.runOnClient(mc -> WorldMap.get().view.fly(480, -1592, .2, Stage.main().now()));
        game.waitTicks(40);
        game.waitFor(mc -> WorldMap.get().settled(), 400);
        boolean found = false;
        for (int y = 740; y > 300 && !found; y -= 60) for (int x = 760; x < 1300 && !found; x += 60) {
            input.setCursorPos(x, y);
            game.waitTicks(2);
            found = game.computeOnClient(mc -> WorldMap.get().hovered() instanceof odyssey.map.World.Land land && land.name().equals("Detlas"));
        }
        Run.say("found the territory " + found);
        game.waitTicks(16);
        shot("map");
        game.runOnClient(mc -> {
            WorldMap.get().choose(WorldMap.get().hovered());
            Stage.main().ui().invalidate();
        });
        run.press("Layers");
        game.waitTicks(10);
        shot("map-card");
        run.press("Layers");
        game.runOnClient(mc -> WorldMap.get().choose(null));
        run.shut();
    }

    void clip() {
        run.packs("file/wynncraft.zip", true);
        command("gamemode spectator @a");
        Painter.rehearsal = true;
        input.resizeWindow(2560, 1440);
        command("tp @a 480 150 -1580 200 35");
        java.nio.file.Path list = java.nio.file.Path.of(System.getProperty("play.owners"));
        odyssey.map.Claims.start(tag -> new odyssey.map.Claims.Answer(200, "one", java.nio.file.Files.readString(list)));
        game.waitFor(mc -> odyssey.map.Terrain.now() != null && odyssey.map.Terrain.now().whole(), 1200);
        for (int scale : new int[] {0, 3}) {
            Settings.MAP_LIST.write("shut,gathering");
            game.runOnClient(mc -> mc.options.guiScale().set(scale));
            open();
            Run.say(game.computeOnClient(mc -> "the page is %d by %d dots, a dot is %d pixels".formatted(Stage.main().ui().wide(), Stage.main().ui().high(), Stage.main().ui().dot())));
            game.waitFor(mc -> !WorldMap.get().owners().guilds().isEmpty(), 200);
            game.runOnClient(mc -> WorldMap.get().view.fly(-110, -3300, -9, Stage.main().now()));
            game.waitTicks(40);
            game.waitFor(mc -> WorldMap.get().settled(), 400);
            run.freeze();
            run.roll(.4);
            for (double[] at : new double[][] {{300, -1900, -2}, {480, -1554, 0}}) {
                game.runOnClient(mc -> WorldMap.get().view.fly(at[0], at[1], at[2], Stage.main().now()));
                run.roll(1.3);
                game.waitFor(mc -> WorldMap.get().settled(), 400);
            }
            run.glide("map", .2);
            run.roll(.6);
            run.check("pointing at a territory shows its owner", () -> WorldMap.get().hovered() instanceof odyssey.map.World.Land land && WorldMap.get().owners().owner(land.name()) != null);
            run.glide("layers", .4);
            run.tap();
            run.roll(.2);
            run.glide("layer Dungeons", .3);
            run.roll(.7);
            run.check("pointing at a row shows only that kind", () -> WorldMap.get().pointed() == odyssey.map.World.Layer.DUNGEONS);
            run.thaw();
            run.shut();
        }
    }

    private void cost() {
        double[] took = game.computeOnClient(mc -> {
            LevelChunk chunk = mc.level.getChunkAt(mc.player.blockPosition());
            double all = 0, worst = 0;
            for (int i = 0; i < 400; i++) {
                long from = System.nanoTime();
                Painter.copy(chunk);
                double one = (System.nanoTime() - from) / 1e3;
                if (i < 200) continue;
                all += one;
                worst = Math.max(worst, one);
            }
            return new double[] {all / 200, worst};
        });
        Run.say("copying a chunk took %.1f us on the render thread, %.1f us at worst".formatted(took[0], took[1]));
    }

    void ours() { run.check("our own look is still on", () -> Health.reason().isEmpty() && Gpu.missing() == null); }

    void shut() {
        ours();
        run.shut();
        input.setCursorPos(960, 1070);
        game.waitTick();
    }

    void open() {
        input.setCursorPos(960, 1070);
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        input.typeChars("/" + Brand.COMMAND + " map");
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitFor(mc -> Client.shown() instanceof StageScreen, 40);
        game.waitFor(mc -> WorldMap.get().settled(), 200);
        game.waitTicks(10);
    }

    void shot(String name) { Run.say("picture " + game.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix())); }

    void tour() {
        if (!Painter.rehearsal) unknown();
        Settings.MAP_LIST.write("shut,gathering");
        land();
        fly();
        cost();
        run.check("land was painted", () -> WorldMap.painted() != null);
        screens();
    }

    void screens() {
        open();
        run.check("our own look is on", () -> Health.reason().isEmpty() && Gpu.missing() == null);
        run.check("the map opened where the player stands", () -> Math.abs(WorldMap.get().view.x() - mcX()) < 2);
        shot("map-start");
        run.press("layers");
        game.waitTicks(6);
        shot("map-list");
        run.point("layer Dungeons");
        game.waitTicks(10);
        shot("map-list-pointing");
        run.check("pointing at a row shows only that kind", () -> WorldMap.get().pointed() == odyssey.map.World.Layer.DUNGEONS);
        run.press("layers");
        game.waitTicks(6);
        game.runOnClient(mc -> WorldMap.get().view.fly(-256, -3280, -9, Stage.main().now()));
        game.waitTicks(40);
        shot("map-all");
        run.press("button Where I am");
        game.waitTicks(40);
        run.check("where I am flew to the player", () -> Math.abs(WorldMap.get().view.x() - mcX()) < 2);
        shot("map-here");
        pins();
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
        shot("map-out");
        for (int i = 0; i < 6 && game.computeOnClient(mc -> WorldMap.get().chosen() == null); i++) {
            run.click(300, 180);
            game.waitTicks(40);
        }
        run.check("a click chose a place", () -> WorldMap.get().chosen() != null);
        shot("map-card");
        int pins = Pins.all().size();
        run.press("button Pin");
        run.check("a pin was set", () -> Pins.all().size() == pins + 1);
        game.waitTicks(20);
        run.check("the pin is in the file", () -> kept().contains(Pins.all().getLast().name()));
        shot("map-pin");
        game.runOnClient(mc -> Pins.all().forEach(Pins::remove));
        game.waitTicks(20);
        run.check("a removed pin is gone from the file", () -> kept().equals("[]"));
        input.typeChars("mine");
        game.waitTicks(6);
        shot("map-search");
        shut();
        Settings.MAP.set(false);
        game.runOnClient(mc -> Stage.main().open(new odyssey.settings.SettingsView(() -> {})));
        game.waitTicks(16);
        shot("map-off");
        Settings.MAP.set(true);
        shut();
    }

    private void pins() {
        double[] was = game.computeOnClient(mc -> new double[] {WorldMap.get().view.x(), WorldMap.get().view.z(), WorldMap.get().view.far()});
        game.runOnClient(mc -> WorldMap.get().view.fly(480, -1580, -.625, Stage.main().now()));
        game.waitTicks(40);
        game.waitFor(mc -> WorldMap.get().settled(), 400);
        int[] group = game.computeOnClient(mc -> odyssey.map.MapPlace.group(WorldMap.get()));
        run.aim(group[0] + 1, group[1] + 2);
        game.waitTicks(6);
        run.check("pointing at a group of pins finds all of them", () -> odyssey.map.MapPlace.places(WorldMap.get().hovered()) > 2);
        shot("map-pins");
        game.runOnClient(mc -> WorldMap.get().view.fly(was[0], was[1], was[2], Stage.main().now()));
        game.waitTicks(40);
    }

    private static String kept() {
        try {
            return java.nio.file.Files.readString(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve(Brand.ID).resolve("pins.json"));
        } catch (java.io.IOException missing) {
            throw new java.io.UncheckedIOException(missing);
        }
    }

    private static double mcX() { return WorldMap.player().x(); }

    private void probe(String what, int ticks, IntConsumer each) {
        game.runOnClient(mc -> {
            Tiles.uploads = Tiles.busiest = 0;
            Probe.reset();
            Probe.once = false;
            Probe.on = true;
        });
        for (int i = 0; i < ticks; i++) {
            int at = i;
            game.runOnClient(mc -> each.accept(at));
            game.waitTick();
        }
        game.runOnClient(mc -> Probe.on = false);
        double n = Probe.frames;
        long small = java.util.Arrays.stream(Probe.SENT, 2, Probe.frames).filter(bytes -> bytes == 32).count(), free = java.util.Arrays.stream(Probe.FRAMES, 1, Probe.frames).filter(bytes -> bytes == 0).count(), most = java.util.Arrays.stream(Probe.SENT, 2, Probe.frames).max().orElse(0);
        Run.say("%s: %.0f frames, ours %.0f us each and %.0f us at worst, the game's calls %.0f us; %d frames sent 32 bytes, the most was %d; %d frames allocated nothing; %d tiles, at most %d in a frame".formatted(what, n, Probe.NANOS[Probe.OURS] / 1e3 / n,
            Probe.worst / 1e3, Probe.NANOS[Probe.GAME] / 1e3 / n, small, most, free, Tiles.uploads, Tiles.busiest));
    }

    private static double[] memory() {
        for (int i = 0; i < 3; i++) System.gc();
        long direct = java.lang.management.ManagementFactory.getPlatformMXBeans(java.lang.management.BufferPoolMXBean.class).stream().filter(pool -> pool.getName().equals("direct")).mapToLong(pool -> pool.getMemoryUsed()).sum();
        return new double[] {(Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1e6, direct / 1e6};
    }

    void speed() {
        if (!Painter.rehearsal) unknown();
        command("gamemode spectator @a");
        stand(0, -2700);
        cost();
        double[] before = game.computeOnClient(mc -> memory());
        game.runOnClient(mc -> Stage.main().open(new odyssey.settings.SettingsView(() -> {})));
        game.waitTicks(20);
        run.shut();
        for (int i = 0; i < 3; i++) {
            double took = game.computeOnClient(mc -> {
                Probe.reset();
                Probe.on = Probe.once = true;
                long from = System.nanoTime();
                Stage.main().open(new MapView());
                return (System.nanoTime() - from) / 1e6;
            });
            long from = System.nanoTime();
            game.waitFor(mc -> !Probe.on, 40);
            double ours = game.computeOnClient(mc -> Probe.NANOS[Probe.OURS] / 1e6), theirs = game.computeOnClient(mc -> Probe.NANOS[Probe.GAME] / 1e6);
            Run.say("map %s opening: %.2f ms".formatted(i == 0 ? "first" : "later", took + ours));
            game.waitFor(mc -> WorldMap.get().settled(), 200);
            if (i == 0) Run.say(game.computeOnClient(mc -> "the page is %d by %d dots, a dot is %d pixels".formatted(Stage.main().ui().wide(), Stage.main().ui().high(), Stage.main().ui().dot())));
            Run.say("opening %d: %.2f ms to open, the first frame took %.2f ms of ours and %.2f ms in the game's calls, everything there after %.0f ms, %d quads in %d layers".formatted(i + 1, took, ours, theirs, (System.nanoTime() - from) / 1e6, WorldMap.get().chart.count(), Stage.main().ui().quads.layers()));
            game.waitTicks(10);
            if (i < 2) run.shut();
        }
        for (int round = 0; round < 2; round++) {
            String mark = round == 0 ? "(warm-up) " : "";
            weigh(mark + "before moving");
            probe(mark + "at rest", 40, i -> {});
            probe(mark + "flying across the map", 90, i -> {
                if (i % 30 == 0) WorldMap.get().view.fly(i % 60 == 0 ? -1200 : 500, i % 60 == 0 ? -3200 : -2400, -.375, Stage.main().now());
            });
            probe(mark + "zooming in and out", 60, i -> {
                if (i % 10 == 0) WorldMap.get().view.zoom(i % 20 == 0 ? -3 : 3, 200, 120, Stage.main().now());
            });
            probe(mark + "dragging", 60, i -> {
                if (i % 20 == 0) WorldMap.get().view.take(Stage.main().now());
                WorldMap.get().view.pull(i % 40 < 20 ? -14 : 14, i % 40 < 20 ? 6 : -6, Stage.main().now());
                if (i % 20 == 19) WorldMap.get().view.leave(Stage.main().now());
            });
        }
        String[] looks = {"everything on, whole world, dragging", "everything on, without guild areas, whole world, dragging", "everything on, middle distance, dragging"};
        for (int look = 0; look < looks.length; look++) {
            int kind = look;
            game.runOnClient(mc -> {
                WorldMap map = WorldMap.get();
                for (odyssey.map.World.Layer layer : odyssey.map.World.Layer.values()) map.show(layer, true);
                map.lands(kind != 1);
                map.view.fly(-256, -3280, kind == 2 ? -2 : -9, Stage.main().now());
            });
            game.waitTicks(60);
            game.waitFor(mc -> WorldMap.get().settled(), 600);
            for (int round = 0; round < 2; round++) probe((round == 0 ? "(warm-up) " : "") + looks[look], 60, i -> {
                if (i % 20 == 0) WorldMap.get().view.take(Stage.main().now());
                WorldMap.get().view.pull(i % 40 < 20 ? -14 : 14, i % 40 < 20 ? 6 : -6, Stage.main().now());
                if (i % 20 == 19) WorldMap.get().view.leave(Stage.main().now());
            });
            int pieces = game.computeOnClient(mc -> WorldMap.get().chart.count());
            Run.say(pieces + " pieces");
        }
        game.waitTicks(60);
        probe("at rest, with everything warm", 40, i -> {});
        double rest = game.computeOnClient(mc -> Probe.NANOS[Probe.OURS] / 1e3 / Probe.frames);
        Run.say("map at rest: %.0f us per frame".formatted(rest));
        weigh("after moving");
        run.shut();
        game.waitTicks(10);
        double[] after = game.computeOnClient(mc -> memory());
        Run.say("memory went from %.1f to %.1f MB on the heap and from %.1f to %.1f MB in buffers after opening and closing".formatted(before[0], after[0], before[1], after[1]));
        ours();
    }

    private static void weigh(String when) {
        try {
            Run.say(when + ", the whole game holds " + java.nio.file.Files.readAllLines(java.nio.file.Path.of("/proc/self/status")).stream().filter(line -> line.matches("(VmRSS|VmSwap).*")).map(line -> line.replaceAll("\\s+", " ")).toList());
        } catch (java.io.IOException missing) {
            throw new java.io.UncheckedIOException(missing);
        }
    }
}
