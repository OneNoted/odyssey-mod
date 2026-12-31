package odyssey.play;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import odyssey.game.Stage;
import odyssey.lookup.Library;
import odyssey.lookup.LookupView;
import odyssey.map.MapView;
import odyssey.platform.Client;
import odyssey.settings.SettingsView;
import odyssey.ui.Ui;

final class Calm {
    private final Run run;
    private final ClientGameTestContext game;
    private final TestInput input;

    Calm(Run run) {
        this.run = run;
        game = run.game;
        input = run.input;
    }

    void keys() {
        run.packs("file/wynncraft.zip", true);
        game.waitFor(mc -> Library.snapshot().catalogue() != null, 1200);
        run.look(false);
        for (String way : new String[] {"keys", "contrast", "simple"}) {
            game.runOnClient(mc -> mc.options.highContrast().set(way.equals("contrast")));
            game.waitTicks(2);
            game.waitFor(mc -> !Client.loading(), 1200);
            game.waitTicks(16);
            if (way.equals("simple")) run.packs("file/broken-empty", true);
            pictures(way + "-settings", new SettingsView(() -> {}), new int[][] {{2, 2}, {370, 98}, {60, 137}, {410, 74}});
            pictures(way + "-lookup", new LookupView(""), new int[][] {{2, 2}, {25, 123}, {110, 105}, {262, 224}});
            pictures(way + "-map", new MapView(), new int[][] {{120, 100}, {40, 232}});
        }
        run.packs("file/broken-empty", false);
        Run.say("every key photographed");
    }

    private void pictures(String name, Ui.View view, int[][] spots) {
        game.runOnClient(mc -> {
            Stage.main().open(view);
            Stage.main().ui().tabs(tabs());
        });
        game.waitTicks(view instanceof MapView ? 40 : 12);
        for (int i = 0; i < spots.length; i++) {
            int[] spot = spots[i], to = game.computeOnClient(mc -> Run.place(spot[0], spot[1]));
            input.setCursorPos(to[0], to[1]);
            game.waitTicks(4);
            game.takeScreenshot(TestScreenshotOptions.of(name + "-" + i).disableCounterPrefix());
            if (i != 1) continue;
            input.holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
            game.waitTicks(3);
            game.takeScreenshot(TestScreenshotOptions.of(name + "-down").disableCounterPrefix());
            input.setCursorPos(2, 2);
            game.waitTicks(2);
            input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
        }
        run.shut();
    }

    private static Map<String, Supplier<Ui.View>> tabs() {
        Map<String, Supplier<Ui.View>> tabs = new LinkedHashMap<>();
        tabs.put("Lookup", () -> new LookupView(""));
        tabs.put("Map", MapView::new);
        tabs.put("Settings", () -> new SettingsView(() -> {}));
        return tabs;
    }
}
