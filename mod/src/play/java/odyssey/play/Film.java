package odyssey.play;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import odyssey.platform.Client;

@SuppressWarnings("UnstableApiUsage")
final class Film {
    private static int frame;

    private Film() {}

    static void take(ClientGameTestContext game) {
        int now = frame++;
        if (now % 2 != 0) return;
        String pointer = game.computeOnClient(mc -> {
            if (Client.shown() == null) return "-";
            var window = mc.getWindow();
            int scale = window.getGuiScale();
            return Math.round(mc.mouseHandler.getScaledXPos(window) * scale) + " " + Math.round(mc.mouseHandler.getScaledYPos(window) * scale);
        });
        Run.say("film " + now / 2 + " " + pointer);
        game.takeScreenshot(TestScreenshotOptions.of("movie-%04d".formatted(now / 2)).disableCounterPrefix());
    }
}
