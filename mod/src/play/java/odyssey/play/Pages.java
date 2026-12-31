package odyssey.play;

import com.mojang.blaze3d.platform.InputConstants;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import javax.management.JMException;
import javax.management.ObjectName;
import odyssey.game.LocalChat;
import odyssey.game.Sky;
import odyssey.game.Stage;
import odyssey.game.StageScreen;
import odyssey.map.World;
import odyssey.map.WorldMap;
import odyssey.net.Model;
import odyssey.platform.Client;
import odyssey.platform.SkyGpu;
import odyssey.settings.Settings;
import odyssey.ui.Audit;

@SuppressWarnings("UnstableApiUsage")
final class Pages extends Script {
    private record Look(String name, int width, int height, int scale, boolean unicode, boolean contrast) {
        boolean cramped() { return width / scale < 448; }
    }

    private static final List<Look> LOOKS = List.of(new Look("small", 320, 240, 1, false, false), new Look("wide-1", 3440, 1440, 1, false, false), new Look("wide-6", 3440, 1440, 6, false, false),
        new Look("unicode", 1920, 1080, 4, true, false), new Look("contrast", 1920, 1080, 4, false, true), new Look("least", 960, 540, 2, true, true));
    private final List<String> wrong = new ArrayList<>();

    Pages(Script from) { super(from); }

    void look() {
        overhead();
        join();
        game.waitFor(mc -> Sky.ready() || !SkyGpu.aside(), 400);
        Settings.MOTION.set(false);
        gather(true);
        for (Look look : LOOKS) {
            game.runOnClient(mc -> {
                mc.options.forceUnicodeFont().set(look.unicode);
                mc.options.highContrast().set(look.contrast);
            });
            input.resizeWindow(look.width, look.height);
            scale(look.scale);
            game.waitFor(mc -> !Client.loading(), 1200);
            game.waitTicks(20);
            open("settings");
            if (look.cramped()) audit(look, "Settings", Stage.main());
            else for (String tab : List.of("Home", "Shop", "Lookup", "Map", "Level", "Quests", "Settings")) {
                go(look, tab);
                game.waitTicks(12);
                if (tab.equals("Map")) filled(look);
                audit(look, tab, Stage.main());
            }
            if (!look.cramped()) outside(look);
            shut();
            arrange();
            audit(look, "HUD", Stage.hud());
            shut();
            press(InputConstants.KEY_T, 6);
            picture(look, "chat");
            press(ESCAPE, 4);
        }
        game.runOnClient(mc -> {
            mc.options.forceUnicodeFont().set(false);
            mc.options.highContrast().set(false);
        });
        input.resizeWindow(1920, 1080);
        scale(4);
        game.waitFor(mc -> !Client.loading(), 1200);
        Settings.MOTION.set(true);
        gather(false);
        for (String one : CLASHES) wrong("two things on top of each other, " + one);
        leaks();
    }

    void leaks() {
        String all;
        try {
            all = (String) ManagementFactory.getPlatformMBeanServer().invoke(new ObjectName("com.sun.management:type=DiagnosticCommand"), "gcClassHistogram", new Object[] {new String[0]}, new String[] {String[].class.getName()});
        } catch (JMException failed) {
            throw new AssertionError(failed);
        }
        for (String line : all.split("\n")) {
            String[] part = line.trim().split("\\s+");
            if (part.length > 3 && part[3].matches("odyssey\\.[a-z.]+\\.(Ui|Quads|WorldMap|Stage|HostScreen|[A-Z][a-z]+View)") && Integer.parseInt(part[1]) > 8) wrong(part[1] + " of " + part[3] + " are still held");
        }
        if (!wrong.isEmpty()) throw new AssertionError(String.join(", ", wrong));
    }

    private void wrong(String what) {
        wrong.add(what);
        say("wrong: " + what);
    }

    private static boolean drawn() { return WorldMap.get().drawn() && !((Collection<?>) Secret.get(World.class, WorldMap.get().world(), "lands")).isEmpty(); }

    private void filled(Look look) {
        for (int i = 0; i < 400 && !game.computeOnClient(mc -> drawn()); i++) game.waitTick();
        if (!game.computeOnClient(mc -> drawn())) wrong(look.name + ": the map stays empty");
        game.waitTicks(2);
    }

    private void outside(Look look) {
        go(look, "Home");
        for (String state : List.of("unlinked", "none", "ended")) {
            tell("/as/" + state);
            game.waitFor(mc -> !Model.current().access().admitted() && "unlinked".equals(state) == "unlinked".equals(Model.current().access().state()), 60);
            game.waitTicks(20);
            audit(look, "Home " + state, Stage.main());
        }
        tell("/as/member");
        game.waitFor(mc -> LocalChat.tabs().containsAll(List.of("Home", "Shop", "Level")), 100);
        game.waitTicks(10);
    }

    private void picture(Look look, String name) {
        still("pages-" + look.name + "-" + name);
        apart("on " + name + ", " + look.name);
    }

    private void audit(Look look, String name, Stage stage) {
        picture(look, name);
        List<String> found = game.computeOnClient(mc -> {
            Audit audit = new Audit(stage.ui(), stage.ui()::again);
            List<String> all = new ArrayList<>(audit.look());
            all.addAll(audit.tab());
            if (stage.ui().theme().contrast != look.contrast) all.add("high contrast is not followed");
            return all;
        });
        for (String one : found) wrong(look.name + ", " + name + ": " + one);
    }

    private void go(Look look, String tab) {
        if (tab.equals("Shop")) {
            show(tab);
            return;
        }
        for (int i = 0; i < 80 && !game.computeOnClient(mc -> ui().title().equals(tab)); i++) press(game.computeOnClient(mc -> ui().focus().equals("tab " + tab)) ? ENTER : InputConstants.KEY_TAB, 1);
        if (!game.computeOnClient(mc -> Client.shown() instanceof StageScreen && ui().title().equals(tab))) wrong(look.name + ": the keyboard can't open " + tab);
    }
}
