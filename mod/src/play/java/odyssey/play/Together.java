package odyssey.play;

import com.mojang.blaze3d.platform.InputConstants;
import odyssey.game.Health;
import odyssey.game.LocalChat;
import odyssey.game.Overhead;
import odyssey.game.Rewards;
import odyssey.game.Sky;
import odyssey.game.Stage;
import odyssey.game.StageScreen;
import odyssey.hud.Goals;
import odyssey.map.Pins;
import odyssey.map.WorldMap;
import odyssey.net.Model;
import odyssey.platform.Client;
import odyssey.platform.Gpu;
import odyssey.settings.Settings;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

@SuppressWarnings("UnstableApiUsage")
final class Together {
    private static final int ROUNDS = 2;
    private final Run run;

    Together(Run run) { this.run = run; }

    private void shot(String name) { Run.say("picture " + run.game.takeScreenshot(TestScreenshotOptions.of("together-" + name).disableCounterPrefix())); }

    private void healthy(String where) {
        run.check("our own look is on " + where, () -> Health.reason().isEmpty() && Gpu.missing() == null);
        float before = run.game.computeOnClient(mc -> Stage.hud().ui().now());
        run.game.waitTicks(4);
        run.check("the HUD is drawn " + where, () -> Stage.hud().ui().now() > before && Stage.hud().ui().quads.count() > 20);
        run.apart(where);
    }

    private void open(String what) {
        run.input.pressKey(InputConstants.KEY_T);
        run.game.waitTick();
        run.input.typeChars("/" + odyssey.Brand.COMMAND + " " + what);
        run.input.pressKey(InputConstants.KEY_RETURN);
        run.game.waitFor(mc -> Client.shown() instanceof StageScreen, 60);
        run.game.waitTicks(20);
    }

    void play() {
        new HomeRun(run).join();
        run.overhead();
        run.check("people are online", () -> Model.current().people().size() > 0);
        healthy("in the world");
        shot("world");
        long before = 0;
        for (int round = 0; round < ROUNDS; round++) {
            pages(round);
            map(round);
            list(round);
            inventory(round);
            arrange(round);
            talk(round);
            level(round);
            long held = run.heap();
            if (round == 0) before = held;
            else Run.say("memory %d MB after the first round, %d MB after the last".formatted(before, held));
        }
        healthy("at the end");
        run.check("still connected at the end", () -> Model.current().people().size() > 0);
        shot("end");
    }

    private void pages(int round) {
        for (String tab : run.game.computeOnClient(mc -> LocalChat.tabs())) {
            run.game.runOnClient(mc -> LocalChat.show(tab));
            run.game.waitTicks(30);
            run.check(tab + " opened", () -> Client.shown() instanceof StageScreen && Stage.main().ui().title().equals(tab));
            if (round == 0) shot("page-" + tab.toLowerCase(java.util.Locale.ROOT));
            run.apart("on " + tab);
        }
        run.shut();
        healthy("after every page");
    }

    private void map(int round) {
        int pins = run.game.computeOnClient(mc -> Pins.all().size());
        for (int again = 0; again < 2; again++) {
            open("map");
            run.game.waitFor(mc -> WorldMap.get().settled(), 200);
            double far = run.game.computeOnClient(mc -> WorldMap.get().view.far());
            run.aim(250, 130);
            run.input.scroll(2);
            run.game.waitTicks(16);
            run.check("the map zoomed", () -> WorldMap.get().view.far() > far + .3);
            run.input.typeChars("mine");
            run.game.waitTicks(8);
            if (round + again == 0) shot("map-search");
            run.shut();
        }
        run.game.runOnClient(mc -> Pins.add(new Pins.Pin("Mine " + round, (int) mc.player.getX() - 40, 60, (int) mc.player.getZ() + 60, odyssey.Brand.ACCENT)));
        run.game.waitTicks(16);
        run.check("the pin was kept", () -> Pins.all().size() == pins + 1);
        if (round == 0) shot("compass");
    }

    private void list(int round) {
        int goals = run.game.computeOnClient(mc -> Goals.all().size());
        open("find " + (round == 0 ? "mythic bow" : "mythic spear"));
        run.press("button Shopping list");
        run.game.waitTicks(10);
        if (round == 0) shot("lookup-list");
        run.check("the lookup added to the shopping list", () -> Goals.all().size() == goals + 1);
        run.shut();
        healthy("after the lookup");
    }

    private void inventory(int round) {
        for (String mode : new String[] {"survival", "creative"}) {
            run.mode(mode);
            run.input.pressKey(InputConstants.KEY_E);
            run.game.waitFor(mc -> Client.shown() instanceof AbstractContainerScreen, 60);
            run.game.waitTicks(20);
            run.check("the inventory is the " + mode + " one", () -> Client.shown() instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen == mode.equals("creative"));
            if (round == 0) shot("inventory-" + mode);
            run.check("the sidebar is beside the " + mode + " inventory", odyssey.game.Apart::sidebar);
            run.apart("beside the " + mode + " inventory");
            run.input.pressKey(InputConstants.KEY_ESCAPE);
            run.game.waitTicks(10);
            run.check("the " + mode + " inventory closed", () -> Client.shown() == null);
        }
        healthy("after the inventory");
    }

    private void arrange(int round) {
        run.game.runOnClient(mc -> Overhead.arrange());
        run.game.waitFor(mc -> Stage.hud().open(), 40);
        for (String layout : new String[] {"2", "3", "1"}) {
            run.input.typeChars(layout);
            run.game.waitTicks(12);
            if (round == 0) shot("layout-" + layout);
        }
        run.input.pressKey(InputConstants.KEY_ESCAPE);
        run.game.waitTicks(10);
        healthy("after the editor");
    }

    private void talk(int round) {
        run.input.pressKey(InputConstants.KEY_T);
        run.game.waitTicks(6);
        run.check("chat is open", () -> Client.shown() instanceof ChatScreen);
        if (round == 0) shot("chat");
        run.apart("while the chat is open");
        run.input.pressKey(InputConstants.KEY_ESCAPE);
        run.game.waitTicks(4);
    }

    private void level(int round) {
        run.game.waitFor(mc -> !Rewards.showing(), 300);
        run.game.runOnClient(mc -> {
            Sky.forced = true;
            Settings.SKY.set(true);
            Sky.level(20 + round * 10);
        });
        run.game.waitFor(mc -> Sky.playing(), 1200);
        run.game.waitTicks(60);
        if (round == 0) shot("sky");
        run.game.waitFor(mc -> !Sky.playing(), 400);
        run.game.runOnClient(mc -> {
            Settings.SKY.set(false);
            Sky.level(21 + round * 10);
        });
        run.game.waitFor(mc -> Rewards.showing(), 200);
        run.game.waitTicks(10);
        if (round == 0) shot("reward");
        run.apart("while a reward shows");
        run.game.runOnClient(mc -> Settings.SKY.set(true));
        run.game.waitFor(mc -> !Rewards.showing(), 300);
    }
}
