package odyssey.play;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.RecipeBookType;
import odyssey.Brand;
import odyssey.game.Apart;
import odyssey.game.Health;
import odyssey.game.LocalChat;
import odyssey.game.Overhead;
import odyssey.game.Rewards;
import odyssey.game.Sky;
import odyssey.game.Stage;
import odyssey.hud.Goals;
import odyssey.map.Pins;
import odyssey.map.WorldMap;
import odyssey.net.Model;
import odyssey.platform.Client;
import odyssey.platform.Gpu;
import odyssey.settings.Settings;

@SuppressWarnings("UnstableApiUsage")
final class Together extends Script {
    private static final int ROUNDS = 2;

    Together(Script from) { super(from); }

    private void healthy(String where) {
        check("our own look is on " + where, () -> Health.reason().isEmpty() && Gpu.missing() == null);
        float before = game.computeOnClient(mc -> Stage.hud().ui().now());
        game.waitTicks(4);
        check("the HUD is drawn " + where, () -> Stage.hud().ui().now() > before && Stage.hud().ui().quads.count() > 20);
        apart(where);
    }

    void play() {
        join();
        overhead();
        command("execute at @p run setblock ~ ~1 ~2 minecraft:chest");
        others();
        healthy("in the world");
        still("together-world");
        long before = 0;
        for (int round = 0; round < ROUNDS; round++) {
            boolean first = round == 0;
            scale(first ? 4 : 2);
            pages(first);
            map(round);
            list(first ? "mythic bow" : "mythic spear");
            inventory(first);
            arrange(first);
            talk(first);
            level(20 + round * 10, first);
            long held = heap();
            if (first) before = held;
            else say("memory %d MB after the first round, %d MB after the last".formatted(before, held));
        }
        healthy("at the end");
        check("still connected at the end", () -> Model.current().people().size() > 0);
        still("together-end");
    }

    private void others() {
        if (modded("wynntils")) {
            check("Wynntils plays the sound for my name, so ours stays off", () -> Settings.NAME_PING.locked() != null && !Settings.NAME_PING.get());
        }
        if (!modded("seq")) return;
        check("our keys are unbound, so none is taken from Sequoia", () -> {
            var ours = java.util.Arrays.stream(Minecraft.getInstance().options.keyMappings).filter(key -> key.getName().startsWith("key." + Brand.ID + ".")).toList();
            return !ours.isEmpty() && ours.stream().allMatch(net.minecraft.client.KeyMapping::isUnbound);
        });
        game.runOnClient(mc -> mc.getConnection().sendCommand("seq hud"));
        game.waitTicks(8);
        check("Sequoia's HUD editor opens", () -> Client.shown() != null && Client.shown().getClass().getSimpleName().equals("HudEditorScreen"));
        still("together-sequoia-hud");
        game.runOnClient(mc -> Client.show(null));
        game.waitTicks(8);
    }

    private void pages(boolean picture) {
        for (String tab : game.computeOnClient(mc -> List.copyOf(LocalChat.tabs()))) {
            show(tab);
            game.waitTicks(10);
            if (picture) shot("together-page-" + tab);
            apart("on " + tab);
        }
        shut();
        healthy("after every page");
    }

    private void map(int round) {
        int pins = game.computeOnClient(mc -> Pins.all().size());
        for (int again = 0; again < 2; again++) {
            open("map");
            game.waitFor(mc -> WorldMap.get().settled(), 200);
            double far = game.computeOnClient(mc -> WorldMap.get().view.far());
            aim(250, 130);
            input.scroll(2);
            game.waitTicks(16);
            check("the map zoomed", () -> WorldMap.get().view.far() > far + .3);
            input.typeChars("mine");
            game.waitTicks(8);
            shut();
        }
        game.runOnClient(mc -> Pins.add(new Pins.Pin("Mine " + round, (int) mc.player.getX() - 40, 60, (int) mc.player.getZ() + 60, Brand.ACCENT)));
        game.waitTicks(16);
        check("the pin was kept", () -> Pins.all().size() == pins + 1);
    }

    private void list(String item) {
        int goals = game.computeOnClient(mc -> Goals.all().size());
        open("find " + item);
        press("button Shopping list");
        game.waitTicks(10);
        check("the lookup added to the shopping list", () -> Goals.all().size() == goals + 1);
        shut();
    }

    private void inventory(boolean picture) {
        for (String kind : List.of("survival", "recipe book", "chest", "creative")) {
            boolean creative = kind.equals("creative");
            mode(creative ? "creative" : "survival");
            game.runOnClient(mc -> mc.player.getRecipeBook().setOpen(RecipeBookType.CRAFTING, kind.equals("recipe book")));
            if (kind.equals("chest")) {
                game.waitTicks(4);
                input.pressMouse(RIGHT);
                game.waitTicks(20);
            } else inventory();
            check("the " + kind + " inventory is open with the sidebar beside it", () -> Client.shown() instanceof CreativeModeInventoryScreen == creative && Apart.sidebar());
            if (picture) still("together-" + kind);
            apart("beside the " + kind + " inventory");
            shut();
        }
        healthy("after the inventory");
    }

    private void arrange(boolean picture) {
        game.runOnClient(mc -> Overhead.arrange());
        game.waitFor(mc -> Stage.hud().open(), 40);
        for (String layout : List.of("2", "3", "1")) {
            input.typeChars(layout);
            game.waitTicks(12);
            if (picture) still("together-layout-" + layout);
        }
        shut();
        game.waitTicks(8);
        healthy("after the editor");
    }

    private void talk(boolean picture) {
        press(InputConstants.KEY_T, 14);
        check("chat is open", () -> Client.shown() instanceof ChatScreen);
        if (picture) still("together-chat");
        apart("while the chat is open");
        shut();
    }

    private void level(int level, boolean picture) {
        game.waitFor(mc -> !Rewards.showing(), 300);
        game.runOnClient(mc -> {
            Sky.forced = true;
            Sky.level(level, level * 25);
        });
        game.waitFor(mc -> Sky.playing(), 1200);
        game.waitTicks(60);
        if (picture) still("together-sky");
        game.waitFor(mc -> !Sky.playing(), 400);
        game.runOnClient(mc -> {
            Settings.SKY.set(false);
            Sky.level(level + 1, 0);
        });
        game.waitFor(mc -> Rewards.showing(), 200);
        game.waitTicks(10);
        if (picture) still("together-reward");
        apart("while a reward shows");
        Settings.SKY.set(true);
        game.waitFor(mc -> !Rewards.showing(), 300);
    }
}
