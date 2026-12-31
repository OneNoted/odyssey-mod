package odyssey.play;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import odyssey.Brand;
import odyssey.game.Health;
import odyssey.game.LocalChat;
import odyssey.game.Sky;
import odyssey.game.Stage;
import odyssey.game.StageScreen;
import odyssey.net.Model;
import odyssey.platform.Client;
import odyssey.platform.SkyGpu;
import odyssey.settings.Settings;
import odyssey.ui.Audit;
import odyssey.ui.Ui;

@SuppressWarnings("UnstableApiUsage")
final class Pages {
    private record Look(String name, int width, int height, int scale, boolean unicode, boolean contrast) {}

    private static final List<Look> LOOKS = List.of(new Look("small", 320, 240, 1, false, false), new Look("wide-1", 3440, 1440, 1, false, false), new Look("wide-6", 3440, 1440, 6, false, false),
        new Look("unicode", 1920, 1080, 4, true, false), new Look("contrast", 1920, 1080, 4, false, true), new Look("least", 960, 540, 2, true, true));
    private final Run run;
    private final ClientGameTestContext game;
    private final TestInput input;
    private final List<String> wrong = new ArrayList<>();

    Pages(Run run) {
        this.run = run;
        game = run.game;
        input = run.input;
    }

    void look() {
        run.overhead();
        new HomeRun(run).join();
        game.waitFor(mc -> Sky.ready() || !SkyGpu.aside(), 400);
        List<String> tabs = List.of("Home", "Shop", "Lookup", "Map", "Level", "Quests", "Settings");
        Settings.MOTION.set(false);
        run.gathering = true;
        for (Look look : LOOKS) {
            game.runOnClient(mc -> {
                mc.options.guiScale().set(look.scale);
                mc.options.forceUnicodeFont().set(look.unicode);
                mc.options.highContrast().set(look.contrast);
            });
            input.resizeWindow(look.width, look.height);
            game.waitTicks(10);
            game.waitFor(mc -> !Client.loading(), 1200);
            game.waitTicks(20);
            open("settings");
            game.waitFor(mc -> Client.shown() instanceof StageScreen, 40);
            game.waitTicks(10);
            for (String tab : tabs) {
                if (look.width >= 448 && !go(tab)) wrong(look.name + ", " + tab + ": the keyboard can't open it");
                game.waitTicks(12);
                if (tab.equals("Map") && look.width >= 448) filled(look);
                audit(look, tab, Stage.main());
                if (look.width < 448) break;
            }
            if (look.width >= 448) outside(look);
            close(look, "the page");
            open("hud");
            game.waitFor(mc -> Stage.hud().open(), 40);
            game.waitTicks(12);
            audit(look, "HUD", Stage.hud());
            close(look, "the HUD editor");
            input.pressKey(InputConstants.KEY_T);
            game.waitTicks(6);
            picture(look, "chat");
            input.pressKey(InputConstants.KEY_ESCAPE);
            game.waitTicks(4);
        }
        Settings.MOTION.set(true);
        held();
        run.gathering = false;
        for (String one : run.clashes) wrong("two things on top of each other, " + one);
        if (!wrong.isEmpty()) throw new AssertionError(wrong.size() + " mistakes on the pages");
    }

    void leaks() {
        held();
        if (!wrong.isEmpty()) throw new AssertionError(String.join(", ", wrong));
    }

    private void held() {
        String all;
        try {
            all = (String) java.lang.management.ManagementFactory.getPlatformMBeanServer().invoke(new javax.management.ObjectName("com.sun.management:type=DiagnosticCommand"), "gcClassHistogram", new Object[] {new String[0]}, new String[] {String[].class.getName()});
        } catch (javax.management.JMException failed) { throw new AssertionError(failed); }
        for (String line : all.split("\n")) {
            String[] part = line.trim().split("\\s+");
            if (part.length < 4 || !part[3].matches("odyssey\\.[a-z.]+\\.(Ui|Quads|WorldMap|Stage|HostScreen|[A-Z][a-z]+View)")) continue;
            Health.LOG.info("[play] held: {} {}", part[1], part[3]);
            if (Integer.parseInt(part[1]) > 8) wrong(part[1] + " of " + part[3] + " are still held");
        }
    }

    private void wrong(String what) {
        wrong.add(what);
        Health.LOG.info("[play] wrong: {}", what);
    }

    private static Ui ui() { return Stage.main().ui(); }
    private boolean shown() { return game.computeOnClient(mc -> Client.shown() instanceof StageScreen); }

    private static int lands() {
        try {
            var field = odyssey.map.World.class.getDeclaredField("lands");
            field.setAccessible(true);
            return ((java.util.Collection<?>) field.get(odyssey.map.WorldMap.get().world())).size();
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError(missing);
        }
    }

    private void filled(Look look) {
        boolean at = game.computeOnClient(mc -> odyssey.map.WorldMap.get().drawn() && lands() > 0);
        if (!at) picture(look, "map-early");
        long from = System.nanoTime();
        int ticks = 0;
        while (ticks < 400 && !game.computeOnClient(mc -> odyssey.map.WorldMap.get().drawn() && lands() > 0)) {
            game.waitTick();
            ticks++;
        }
        Run.say("the first map check on %s: %s, then %d more ticks, %.0f ms".formatted(look.name, at ? "complete after 12 ticks" : "not complete after 12 ticks", ticks, (System.nanoTime() - from) / 1e6));
        if (ticks == 400) wrong(look.name + ": the map stays empty");
        game.waitTicks(2);
    }

    void first() {
        run.overhead();
        input.resizeWindow(3440, 1440);
        game.runOnClient(mc -> mc.options.guiScale().set(1));
        game.waitTicks(30);
        open("map");
        game.waitFor(mc -> Client.shown() instanceof StageScreen, 40);
        long from = System.nanoTime();
        int ticks = 0;
        while (ticks < 400 && !game.computeOnClient(mc -> odyssey.map.WorldMap.get().drawn() && lands() > 0)) {
            if (ticks == 12) picture(LOOKS.get(1), "first-after-12");
            game.waitTick();
            ticks++;
        }
        Run.say("the first map was complete after %d ticks, %.0f ms".formatted(ticks, (System.nanoTime() - from) / 1e6));
        game.waitTicks(4);
        picture(LOOKS.get(1), "first-complete");
        int took = ticks;
        run.check("the first map fills in while it stays open", () -> took < 400);
        run.shut();
    }

    private void outside(Look look) {
        if (!go("Home")) wrong(look.name + ": the keyboard can't get back to Home");
        for (String state : List.of("unlinked", "none", "ended")) {
            HomeRun.tell("/as/" + state);
            game.waitFor(mc -> !Model.current().access().admitted() && "unlinked".equals(state) == "unlinked".equals(Model.current().access().state()), 60);
            game.waitTicks(20);
            audit(look, "Home " + state, Stage.main());
        }
        HomeRun.tell("/as/member");
        game.waitFor(mc -> LocalChat.tabs().containsAll(List.of("Home", "Shop", "Level")), 100);
        game.waitTicks(10);
    }

    private void open(String what) {
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        input.typeChars("/" + Brand.COMMAND + " " + what);
        input.pressKey(InputConstants.KEY_RETURN);
    }

    private void close(Look look, String what) {
        for (int i = 0; i < 8 && shown(); i++) {
            input.pressKey(InputConstants.KEY_ESCAPE);
            game.waitTicks(2);
        }
        if (!shown()) return;
        wrong(look.name + ": Escape does not close " + what);
        game.runOnClient(mc -> Client.show(null));
        game.waitTicks(2);
    }

    private void picture(Look look, String name) {
        game.takeScreenshot(TestScreenshotOptions.of("pages-" + look.name + "-" + name.toLowerCase(java.util.Locale.ROOT).replace(' ', '-')).disableCounterPrefix());
        run.apart("on " + name + ", " + look.name);
    }

    private void audit(Look look, String name, Stage stage) {
        picture(look, name);
        List<String> found = game.computeOnClient(mc -> {
            Audit audit = new Audit(stage.ui(), stage.ui()::again);
            List<String> all = new ArrayList<>(audit.look());
            all.addAll(audit.tab());
            return all;
        });
        if (game.computeOnClient(mc -> stage.ui().theme().contrast) != look.contrast) wrong(look.name + ", " + name + ": high contrast is not followed");
        for (String one : found) wrong(look.name + ", " + name + ": " + one);
        Health.LOG.info("[play] looked at {} {}: {} mistakes", look.name, name, found.size());
    }

    private boolean go(String tab) {
        for (int i = 0; i < 80; i++) {
            if (game.computeOnClient(mc -> ui().title().equals(tab))) return true;
            if (game.computeOnClient(mc -> ui().focus().equals("tab " + tab))) input.pressKey(InputConstants.KEY_RETURN);
            else input.pressKey(InputConstants.KEY_TAB);
            game.waitTick();
        }
        return false;
    }
}
