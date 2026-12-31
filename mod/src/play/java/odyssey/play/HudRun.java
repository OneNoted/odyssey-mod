package odyssey.play;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import odyssey.Brand;
import odyssey.game.Health;
import odyssey.game.Overhead;
import odyssey.game.Rewards;
import odyssey.game.Sky;
import odyssey.game.Stage;
import odyssey.hud.HudLook;
import odyssey.hud.Layout;
import odyssey.platform.Client;
import odyssey.settings.Settings;
import odyssey.ui.Quads;

@SuppressWarnings("UnstableApiUsage")
final class HudRun extends Script {
    private static final String LIST = "Shopping list";

    HudRun(Script from) { super(from); }

    private static Layout layout() { return Overhead.hud().layout(); }

    private static long visible() {
        Quads all = Stage.hud().ui().quads;
        return IntStream.range(0, all.count()).filter(all::visible).count();
    }

    private void pull(double fromX, double fromY, double toX, double toY) {
        aimAt(fromX - 1, fromY);
        aimAt(fromX, fromY);
        input.holdMouse(LEFT);
        for (int i = 1; i <= 8; i++) aimAt(fromX + (toX - fromX) * i / 8, fromY + (toY - fromY) * i / 8);
        game.waitTicks(10);
    }

    private void drop() {
        input.releaseMouse(LEFT);
        game.waitTicks(12);
    }

    void play() {
        overhead();
        still("hud-rest");
        check("the HUD draws without the simple look", () -> Health.reason().isEmpty() && visible() > 0);
        arrange();
        Layout before = game.computeOnClient(mc -> layout());
        pull(60, 20, 243, 114);
        still("hud-magnet");
        aimAt(400, 34);
        game.waitTicks(12);
        still("hud-room");
        drop();
        check("dragging moved it", () -> !layout().equals(before));
        control('z');
        game.waitTicks(10);
        check("Ctrl+Z brought it back", () -> layout().equals(before));
        Run.HEARD.clear();
        press(InputConstants.KEY_TAB, 0);
        press(InputConstants.KEY_RIGHT, 14);
        check("the narrator read the position", () -> Run.HEARD.stream().anyMatch(text -> text.contains("dots from the")));
        control('c');
        String copied = clipboard();
        check("copying gives one short line, " + copied, () -> copied.startsWith("hud1:") && copied.length() < 80);
        for (int scale : new int[] {2, 3, 4}) {
            scale(scale);
            still("hud-scale-" + scale);
        }
        Settings.MOTION.set(false);
        Layout still = game.computeOnClient(mc -> layout());
        pull(60, 20, 60, 120);
        drop();
        check("everything works without motion", () -> !layout().equals(still));
        Settings.MOTION.set(true);
        shut();
        game.waitTicks(10);
        String kept = game.computeOnClient(mc -> layout().text());
        check("the file holds the layout", () -> saved(Path.of(Brand.ID, "hud.txt"), kept));
        chat();
        notices();
    }

    private void chat() {
        game.runOnClient(mc -> IntStream.rangeClosed(1, 24).forEach(i -> Client.line(Component.literal("Somebody " + i + ": is anyone up for a raid tonight?"))));
        game.waitTicks(10);
        Layout quiet = game.computeOnClient(mc -> layout());
        long free = game.computeOnClient(mc -> visible());
        int[][] chat = game.computeOnClient(mc -> {
            int dots = mc.getWindow().getGuiScale(), w = mc.getWindow().getWidth(), h = mc.getWindow().getHeight();
            double size = mc.options.chatScale().get();
            int tall = (int) (ChatComponent.getHeight(mc.options.chatHeightFocused().get()) * size) * dots;
            return new int[][] {{0, h - 40 * dots - tall, (int) (ChatComponent.getWidth(mc.options.chatWidth().get()) * size + 12) * dots, tall}, {0, h - 14 * dots, w, 14 * dots}};
        });
        List<String> all = game.computeOnClient(mc -> HudLook.seen()), beside = game.computeOnClient(mc -> HudLook.seen(chat));
        press(InputConstants.KEY_T, 14);
        still("hud-chat-open");
        check("what lies under the open chat stepped aside, and nothing else", () -> beside.size() < all.size() && HudLook.seen().equals(beside) && (visible() > 0) == !beside.isEmpty());
        press(ESCAPE, 14);
        check("and is back in the same place", () -> visible() == free && layout().equals(quiet));
    }

    private void notices() {
        game.runOnClient(mc -> Rewards.finished("Boots 60-65"));
        game.waitTicks(14);
        still("hud-notice");
        check("a finished list is told in the corner", Rewards::showing);
        game.waitFor(mc -> !Rewards.showing(), 200);
        game.runOnClient(mc -> {
            Settings.SKY.set(false);
            Sky.level(20, 0);
        });
        game.waitFor(mc -> Rewards.showing(), 200);
        game.waitTicks(10);
        still("hud-level");
        check("a new level is told in the corner", () -> Rewards.showing() && !Sky.playing());
        game.waitFor(mc -> !Rewards.showing(), 400);
        Settings.SKY.set(true);
    }

    private void tab(String to) {
        for (int i = 0; i < 24 && !game.computeOnClient(mc -> Stage.hud().ui().focus()).equals(to); i++) press(InputConstants.KEY_TAB, 2);
        check("Tab reaches " + to, () -> Stage.hud().ui().focus().equals(to));
    }

    void keys() {
        overhead();
        arrange();
        input.setCursorPos(2, 2);
        Layout first = game.computeOnClient(mc -> layout());
        tab("element 2");
        int[] from = game.computeOnClient(mc -> HudLook.spot(LIST));
        for (int i = 0; i < 5; i++) press(InputConstants.KEY_RIGHT, 0);
        press(InputConstants.KEY_DOWN, 4);
        int dot = game.computeOnClient(mc -> Stage.hud().ui().dot());
        check("the arrows move it by one dot each", () -> HudLook.spot(LIST)[0] == from[0] + 5 * dot && HudLook.spot(LIST)[1] == from[1] + dot);
        input.typeChars("+");
        game.waitTicks(4);
        check("+ makes it larger", () -> HudLook.percent(LIST) > 100);
        press(Client.MENU, 4);
        still("keys-menu");
        press(ENTER, 4);
        check("Hide in its menu hides it", () -> !HudLook.shows(LIST));
        for (int i = 0; i < 8; i++) control('z');
        game.waitTicks(14);
        check("Ctrl+Z takes everything back", () -> layout().equals(first));
        for (String layout : List.of("2", "3", "1")) {
            input.typeChars(layout);
            game.waitTicks(14);
            still("keys-layout-" + layout);
        }
        tab("tool Done");
        press(ENTER, 10);
        check("Done closes it", () -> Client.shown() == null);
    }
}
