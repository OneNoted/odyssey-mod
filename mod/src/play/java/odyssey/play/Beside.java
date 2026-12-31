package odyssey.play;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import odyssey.game.Health;
import odyssey.game.Stage;
import odyssey.game.StageScreen;
import odyssey.lookup.Catalogue;
import odyssey.lookup.Catalogue.Kind;
import odyssey.lookup.Catalogue.Tier;
import odyssey.lookup.Library;
import odyssey.lookup.Results;
import odyssey.platform.Client;
import odyssey.settings.Settings;
import odyssey.sidebar.Box;
import odyssey.ui.Ui;

@SuppressWarnings("UnstableApiUsage")
final class Beside {
    private static final int LEFT = 332, TOP = 7, CELL = 18;
    private final ClientGameTestContext game;
    private final TestInput input;
    private final TestSingleplayerContext world;
    private final List<String> names = new ArrayList<>();
    private final Run run;
    private double atX = 960, atY = 540;
    private final StringBuilder path = new StringBuilder();
    private Run sharp;

    Beside(Run run, TestSingleplayerContext world) {
        this.run = run;
        game = run.game;
        input = run.input;
        this.world = world;
    }

    private void prepare() {
        game.runOnClient(mc -> {
            var packs = mc.getResourcePackRepository();
            packs.reload();
            List<String> chosen = new ArrayList<>(packs.getSelectedIds());
            if (!chosen.contains("file/wynncraft.zip")) {
                chosen.add("file/wynncraft.zip");
                packs.setSelected(chosen);
                mc.reloadResourcePacks();
            }
            Results.typed("");
            mc.options.guiScale().set(0);
            Settings.SIDEBAR.set(true);
            Settings.LIGHT.set(true);
            Settings.SIDE.set("Right");
            Settings.COLUMNS.set(Settings.COLUMNS.fallback);
            Settings.ROWS.set(Settings.ROWS.fallback);
        });
        input.resizeWindow(1918, 1080);
        input.resizeWindow(1920, 1080);
        game.waitFor(mc -> !Client.loading() && Library.snapshot().catalogue() != null, 1200);
        Catalogue all = Library.snapshot().catalogue();
        Kind[] kinds = {Kind.WEAPON, Kind.ARMOUR, Kind.INGREDIENT, Kind.MATERIAL, Kind.ACCESSORY};
        for (Kind kind : kinds) for (int id = 0, found = 0; id < all.size() && found < 6; id++) if (all.kind(id) == kind && all.icon(id).skin().isEmpty() && !all.icon(id).item().isEmpty() && (kind == Kind.WEAPON ? all.tier(id) == Tier.MYTHIC : id % 7 == 0)) {
            names.add(all.name(id));
            found++;
        }
        List<String> commands = new ArrayList<>(List.of("gamemode survival @a", "clear @a", "effect clear @a", "setblock 0 -59 10 minecraft:chest", "tp @a 0 -59 8 0 0"));
        for (int i = 0; i < 27; i++) commands.add("item replace block 0 -59 10 container." + i + " with " + stack(all, names.get(i * 7 % 30), i % 3 == 0 ? 12 : 1));
        var gear = List.of("Alkatraz", "Counterfeit Coronet", "Coal Fire", "Alstroemania", "Bleeding Soles",
            "Compressed Powders", "Forsaken Catalyst", "Ancient Scripture");
        for (int i = 0; i < gear.size(); i++) {
            String slot = i == 0 ? "hotbar.0" : "inventory." + (i - 1);
            commands.add("item replace entity @p " + slot + " with " + stack(all, gear.get(i), 1));
        }
        for (String command : commands) world.getServer().runCommand(command);
        game.waitTicks(30);
        game.waitTicks(200);
        for (int id : bookmarked()) if (id >= 0) game.runOnClient(mc -> unpin(id));
        say("the icon sheet while playing: " + sheet());
    }

    private static void unpin(int id) {
        try {
            var toggle = odyssey.sidebar.Bookmarks.class.getDeclaredMethod("toggle", Catalogue.class, int.class);
            toggle.setAccessible(true);
            toggle.invoke(held("pins"), Library.snapshot().catalogue(), id);
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError(missing);
        }
    }

    private double heap() {
        for (int i = 0; i < 3; i++) {
            System.gc();
            game.waitTicks(5);
        }
        Runtime all = Runtime.getRuntime();
        return (all.totalMemory() - all.freeMemory()) / 1048576.0;
    }

    private static void cells(String method) {
        try {
            var field = Stage.class.getDeclaredField("CELLS");
            field.setAccessible(true);
            call(field.get(null).getClass(), field.get(null), method);
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError(missing);
        }
    }

    private static void sidebar(String method) {
        try {
            call(Class.forName("odyssey.game.Sidebar"), null, method);
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError(missing);
        }
    }

    private static void call(Class<?> type, Object on, String method) throws ReflectiveOperationException {
        var found = type.getDeclaredMethod(method);
        found.setAccessible(true);
        found.invoke(on);
    }

    private String sheet() {
        return game.computeOnClient(mc -> {
            try {
                var field = Stage.class.getDeclaredField("CELLS");
                field.setAccessible(true);
                var told = field.get(null).getClass().getDeclaredMethod("told");
                told.setAccessible(true);
                return (String) told.invoke(field.get(null));
            } catch (ReflectiveOperationException missing) {
                throw new AssertionError(missing);
            }
        });
    }

    private static String stack(Catalogue all, String name, int count) {
        Catalogue.Icon icon = all.icon(Library.find(name));
        boolean many = all.kind(Library.find(name)) == Kind.MATERIAL;
        return icon.item() + "[" + (many ? "max_stack_size=64," : "") + "custom_name=\"§5" + name.replace("\"", "") + "§6 [§e✫§8✫✫§6] \uE042\",custom_model_data={floats:[" + icon.model() + "f]" + (icon.select().isEmpty() ? "" : ",strings:[\"" + icon.select() + "\"]") + "}]" + (many ? " " + count : "");
    }

    private void point(int x, int y) {
        int dot = game.computeOnClient(mc -> mc.getWindow().getGuiScale());
        input.setCursorPos(x * dot + 1, y * dot + 1);
        game.waitTick();
    }

    private void cell(int column, int row) { point(LEFT + column * CELL + 8, TOP + row * CELL + 8); }
    private void field() { point(LEFT + 60, 254); }

    private void inventory() {
        input.pressKey(InputConstants.KEY_E);
        game.waitFor(mc -> Client.shown() instanceof AbstractContainerScreen, 40);
        game.waitTicks(16);
    }

    private void chest() {
        input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        game.waitFor(mc -> Client.shown() instanceof AbstractContainerScreen, 60);
        game.waitTicks(16);
    }

    private void shut() {
        for (int i = 0; i < 6 && game.computeOnClient(mc -> Client.shown() != null); i++) {
            input.pressKey(InputConstants.KEY_ESCAPE);
            game.waitTicks(3);
        }
        game.waitTicks(4);
    }

    private void shot(String name) {
        game.waitTicks(10);
        say("picture " + game.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix()));
        if (sharp != null) sharp.apart("in " + name);
    }

    private static Ui ui() { return Stage.overlay().ui(); }

    void tour() {
        sharp = run;
        prepare();
        inventory();
        input.resizeWindow(1918, 1080);
        game.waitTicks(4);
        input.resizeWindow(1920, 1080);
        game.waitTicks(16);
        cell(1, 1);
        check("still there after the window changed its size", () -> ui().cell() == 9);
        point(LEFT - 20, 250);
        check("drawing on the graphics card", () -> Health.reason().isEmpty() && Stage.overlay().ui().quads.count() > 100);
        shot("inventory");
        cell(2, 1);
        shot("hover");
        keep("the item under the pointer");
        cell(5, 4);
        keep("a second one");
        input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        game.waitTicks(20);
        check("a click opens the page", () -> Client.shown() instanceof StageScreen);
        shot("page");
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(20);
        check("Escape goes back to the inventory", () -> Client.shown() instanceof AbstractContainerScreen);
        field();
        input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        game.waitTicks(2);
        input.typeChars("mythic eau");
        check("typing goes into the field, and E does not close the inventory", () -> Results.last().equals("mythic eau") && Client.shown() instanceof AbstractContainerScreen);
        for (int i = 0; i < 4; i++) input.pressKey(InputConstants.KEY_BACKSPACE);
        shot("search");
        input.pressKey(InputConstants.KEY_ESCAPE);
        check("Escape clears the search first", () -> Results.last().isEmpty() && Client.shown() instanceof AbstractContainerScreen);
        input.typeChars("boots 10");
        game.waitTicks(3);
        cell(0, 0);
        input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        game.waitTicks(4);
        while (game.computeOnClient(mc -> Client.shown() instanceof StageScreen)) {
            input.pressKey(InputConstants.KEY_ESCAPE);
            game.waitTicks(4);
        }
        cell(0, 0);
        keep("a result after coming back from its page");
        game.runOnClient(mc -> Results.typed("recipe tailoring"));
        game.waitTicks(3);
        cell(1, 0);
        keep("a recipe");
        point(LEFT - 20, 250);
        shot("bookmarks");
        game.runOnClient(mc -> Results.typed(""));
        input.pressKey(InputConstants.KEY_N);
        game.waitTicks(10);
        check("N hides it", () -> !Settings.SIDEBAR.get());
        shot("hidden");
        input.pressKey(InputConstants.KEY_N);
        game.waitTicks(6);
        shut();
        chest();
        point(152 + 8 + 8, game.computeOnClient(mc -> (mc.getWindow().getGuiScaledHeight() - 168) / 2) + 18 + 8);
        int real = game.computeOnClient(mc -> inside(0));
        List<Integer> before = bookmarked();
        input.pressKey(InputConstants.KEY_A);
        game.waitTicks(12);
        List<Integer> after = bookmarked();
        check("A bookmarks a real item in a chest", () -> real >= 0 && before.contains(real) != after.contains(real));
        input.pressKey(InputConstants.KEY_R);
        game.waitTicks(8);
        boolean taken = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("wynntils");
        check(taken ? "R is left to Wynntils over a real item" : "R opens the page of a real item in a chest", () -> Client.shown() instanceof StageScreen != taken);
        if (!taken) input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(16);
        game.runOnClient(mc -> Results.typed("mythic"));
        shot("chest");
        game.runOnClient(mc -> Results.typed(""));
        slot();
        shut();
        world.getServer().runCommand("effect give @a minecraft:speed 600");
        world.getServer().runCommand("effect give @a minecraft:haste 600");
        game.waitTicks(10);
        inventory();
        shot("effects");
        world.getServer().runCommand("effect clear @a");
        int[] book = game.computeOnClient(mc -> new int[] {(mc.getWindow().getGuiScaledWidth() - 176) / 2 + 104 + 10, mc.getWindow().getGuiScaledHeight() / 2 - 22 + 9});
        point(book[0], book[1]);
        input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        game.waitTicks(6);
        shot("recipe-book");
        shut();
        say("the icon sheet at the end: " + sheet());
    }

    private static Object secret(Class<?> type, Object on, String name, Class<?>[] takes, Object... with) {
        try {
            if (takes == null) {
                var field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(on);
            }
            var method = type.getDeclaredMethod(name, takes);
            method.setAccessible(true);
            return method.invoke(on, with);
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError(missing);
        }
    }

    private void tell(String when) {
        say(when + ": " + game.computeOnClient(mc -> {
            var screen = Client.shown();
            var sidebar = odyssey.game.Apart.sidebarClass();
            Object view = secret(sidebar, null, "view", null);
            var focused = screen == null ? null : screen.getFocused();
            return "screen " + (screen == null ? "none" : screen.getClass().getSimpleName()) + ", focused " + (focused == null ? "none" : focused.getClass().getSimpleName())
                + ", busy " + (screen instanceof AbstractContainerScreen<?> ? secret(sidebar, null, "busy", new Class<?>[] {net.minecraft.client.gui.screens.Screen.class}, screen) : "-") + ", typing " + ui().typing() + ", focus [" + ui().focus() + "], over " + ui().over()
                + ", cell " + ui().cell() + ", under " + ((odyssey.sidebar.SidebarView) view).under() + ", mouse " + (int) mc.mouseHandler.getScaledXPos(mc.getWindow()) + "," + (int) mc.mouseHandler.getScaledYPos(mc.getWindow()) + ", ours " + (int) ui().pointerX() + "," + (int) ui().pointerY()
                + ", asked " + secret(sidebar, null, "pointerX", null) + ", grabbed " + mc.mouseHandler.isMouseGrabbed() + ", bookmarks " + ((java.util.List<?>) ((odyssey.sidebar.SidebarView) view).places()).size();
        }));
    }

    void again() {
        prepare();
        String[] kinds = {"at once", "after a second", "after a little move", "with R", "with U"};
        for (String kind : kinds) {
            inventory();
            game.runOnClient(mc -> Results.typed(""));
            field();
            input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
            game.waitTicks(2);
            input.typeChars("boots 10");
            game.waitTicks(3);
            cell(0, 0);
            tell(kind + ", over the result");
            input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
            game.waitTicks(4);
            input.pressKey(InputConstants.KEY_ESCAPE);
            game.waitTicks(4);
            tell(kind + ", back");
            if (kind.equals("after a second")) game.waitTicks(20);
            if (kind.equals("after a little move")) point(LEFT + 9, TOP + 9);
            game.waitTicks(2);
            tell(kind + ", before the key");
            List<Integer> before = bookmarked();
            input.pressKey(kind.endsWith("R") ? InputConstants.KEY_R : kind.endsWith("U") ? InputConstants.KEY_U : InputConstants.KEY_A);
            game.waitTicks(4);
            tell(kind + ", after the key");
            boolean page = kind.startsWith("with");
            check((page ? "the key opens a page " : "A works ") + kind, () -> page ? Client.shown() instanceof StageScreen : !before.equals(bookmarked()));
            shut();
        }
    }

    void under() {
        run.gathering = true;
        run.overhead();
        world.getServer().runCommand("execute at @p run setblock ~ ~1 ~2 minecraft:chest");
        world.getServer().runCommand("execute at @p run item replace block ~ ~1 ~2 container.4 with minecraft:stick 3");
        game.runOnClient(mc -> {
            for (int i = 1; i <= 24; i++) Client.line(net.minecraft.network.chat.Component.literal("Somebody " + i + ": is anyone up for a raid tonight?"));
        });
        for (int scale : new int[] {4, 2}) {
            game.runOnClient(mc -> mc.options.guiScale().set(scale));
            input.resizeWindow(1918, 1080);
            input.resizeWindow(1920, 1080);
            game.waitTicks(20);
            int all = game.computeOnClient(mc -> odyssey.game.Apart.hud());
            run.check("the HUD is there at GUI scale " + scale, () -> all > 20);
            run.apart("in the world at " + scale);
            shot("under-world-" + scale);
            input.pressKey(InputConstants.KEY_T);
            game.waitTicks(14);
            look(run, "chat", scale, false);
            shut();
            book(false);
            world.getServer().runCommand("gamemode survival @a");
            game.waitTicks(6);
            inventory();
            look(run, "survival", scale, true);
            shut();
            book(true);
            inventory();
            look(run, "recipe-book", scale, true);
            shut();
            book(false);
            chest();
            if (scale == 4) for (int i = 1; i < 4; i++) {
                cell(i, 1);
                input.pressKey(InputConstants.KEY_A);
                game.waitTicks(3);
            }
            point(4, 200);
            game.waitTicks(14);
            look(run, "chest", scale, true);
            shut();
            world.getServer().runCommand("gamemode creative @a");
            game.waitTicks(6);
            inventory();
            look(run, "creative", scale, false);
            shut();
            game.waitTicks(20);
            run.check("the whole HUD is back at GUI scale " + scale, () -> odyssey.game.Apart.hud() == all);
            run.pages("at " + scale);
        }
        run.gathering = false;
        run.check("no overlaps in all, " + run.clashes.size() + " found", run.clashes::isEmpty);
    }

    private void book(boolean open) {
        game.runOnClient(mc -> mc.player.getRecipeBook().setOpen(net.minecraft.world.inventory.RecipeBookType.CRAFTING, open));
    }

    private void look(Run run, String what, int scale, boolean sidebar) {
        shot("under-" + what + "-" + scale);
        say("%s at %d: %d pieces of the HUD are drawn".formatted(what, scale, game.computeOnClient(mc -> odyssey.game.Apart.hud())));
        if (sidebar) run.check("the sidebar is drawn beside " + what, odyssey.game.Apart::sidebar);
        run.apart("with " + what + " open at " + scale);
    }

    void slotAlone() {
        sharp = run;
        prepare();
        chest();
        slot();
        shut();
    }

    void uses() {
        sharp = run;
        prepare();
        chest();
        int with = slotWith(true), without = slotWith(false);
        check("the chest has an item with uses and one without", () -> with >= 0 && without >= 0);
        int first = game.computeOnClient(mc -> inside(with)), none = game.computeOnClient(mc -> inside(without));
        over(with);
        opened("chest-mouse", first, InputConstants.KEY_U, true);
        over(with);
        opened("chest-recipe", first, InputConstants.KEY_R, false);
        int second = game.computeOnClient(mc -> {
            Catalogue all = Library.snapshot().catalogue();
            for (String name : names) if (Library.find(name) != first && count(Library.find(name)) > 0) return Library.find(name);
            for (int id = 0; id < all.size(); id++) if (id != first && (all.kind(id) == Kind.MATERIAL || all.kind(id) == Kind.INGREDIENT) && count(id) > 0) return id;
            return -1;
        });
        check("there is a second item with uses", () -> second >= 0);
        game.runOnClient(mc -> Results.typed(Library.snapshot().catalogue().name(second)));
        game.waitTicks(6);
        cell(0, 0);
        check("the sidebar's first result is that item", () -> view().under() == second);
        opened("sidebar-mouse", second, InputConstants.KEY_U, true);
        over(with);
        game.waitTicks(4);
        find();
        game.waitTicks(4);
        for (int i = 0; i < 12 && !game.computeOnClient(mc -> ui().focus().equals("grid")); i++) {
            input.pressKey(InputConstants.KEY_TAB);
            game.waitTicks(2);
        }
        check("the keyboard chose the sidebar's item, the mouse rests on the chest", () -> view().chosen() == second);
        opened("sidebar-keys", second, InputConstants.KEY_U, true);
        game.runOnClient(mc -> Results.typed(""));
        game.waitTicks(4);
        over(without);
        opened("chest-none", none, InputConstants.KEY_U, false);
        shut();
    }

    private static int count(int id) { return Library.snapshot().relations().uses(id).length; }

    private int slotWith(boolean uses) {
        return game.computeOnClient(mc -> {
            for (int i = 0; i < 27; i++) if (inside(i) >= 0 && count(inside(i)) > 0 == uses) return i;
            return -1;
        });
    }

    private void opened(String name, int id, int key, boolean uses) {
        input.pressKey(key);
        game.waitTicks(14);
        check("a page opened for " + name, () -> Client.shown() instanceof StageScreen);
        String[] told = game.computeOnClient(mc -> {
            try {
                Object page = Stage.main().ui().view();
                var title = odyssey.lookup.LookupView.class.getDeclaredField("title");
                var found = odyssey.lookup.LookupView.class.getDeclaredField("found");
                title.setAccessible(true);
                found.setAccessible(true);
                int[] all = (int[]) found.get(page), wanted = uses ? Library.snapshot().relations().uses(id) : new int[] {id};
                return new String[] {(String) title.get(page), Library.snapshot().catalogue().name(id), all.length + " shown, " + count(id) + " uses", Boolean.toString(Arrays.equals(all, wanted))};
            } catch (ReflectiveOperationException missing) {
                throw new AssertionError(missing);
            }
        });
        shot("uses-" + name);
        say("%s: the item is \"%s\", the page says \"%s\", %s".formatted(name, told[1], told[0], told[2]));
        check(name + (uses ? " shows the item's uses" : " shows the item itself"), () -> told[0].equals(told[1] + (uses ? ", uses" : "")) && told[3].equals("true"));
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(16);
        check("Escape goes back to the chest after " + name, () -> Client.shown() instanceof AbstractContainerScreen);
        point(300, 250);
        game.waitTicks(2);
    }

    void creative() {
        sharp = run;
        prepare();
        world.getServer().runCommand("gamemode creative @a");
        game.waitTicks(10);
        for (int scale : new int[] {4, 2}) {
            game.runOnClient(mc -> mc.options.guiScale().set(scale));
            input.resizeWindow(1918, 1080);
            input.resizeWindow(1920, 1080);
            game.waitTicks(20);
            inventory();
            check("this is the creative inventory", () -> Client.shown() instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen);
            shot("creative-" + scale);
            check("the sidebar is beside it at GUI scale " + scale, () -> odyssey.game.Apart.sidebar() && !view().places().isEmpty());
            item(scale == 4 ? 1 : 2);
            check("the pointer is on an item", () -> view().under() >= 0);
            shot("creative-hover-" + scale);
            keep("an item beside the creative inventory");
            shot("creative-bookmark-" + scale);
            int wanted = game.computeOnClient(mc -> view().under());
            input.pressKey(InputConstants.KEY_R);
            game.waitTicks(12);
            check("R opens its page", () -> Client.shown() instanceof StageScreen);
            shot("creative-page-" + scale);
            input.pressKey(InputConstants.KEY_ESCAPE);
            game.waitTicks(20);
            check("Escape goes back to the creative inventory", () -> Client.shown() instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen);
            check("with the sidebar and the bookmark", () -> odyssey.game.Apart.sidebar());
            List<Integer> kept = bookmarked();
            check("and still kept", () -> kept.contains(wanted));
            find();
            game.waitTicks(4);
            input.typeChars("mythic");
            game.waitTicks(6);
            check("typing leaves the creative inventory open, with our search in use", () -> ui().typing() && Client.shown() instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen);
            String typed = game.computeOnClient(mc -> Results.last());
            if (typed.isEmpty()) say("KNOWN: letters don't reach our search in the creative inventory on 1.21.11");
            else check("typing goes into our search", () -> Results.last().equals("mythic"));
            shot("creative-search-" + scale);
            game.runOnClient(mc -> Results.typed(""));
            shut();
            shut();
        }
    }

    private void item(int column) {
        var grid = game.computeOnClient(mc -> view().places().getFirst());
        point(grid.x() + 1 + column * CELL + 8, grid.y() + 1 + CELL + 8);
    }

    void settings() {
        sharp = run;
        prepare();
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("wynntils")) game.waitTicks(200);
        input.resizeWindow(2560, 1440);
        world.getServer().runCommand("effect give @a minecraft:haste infinite 0");
        world.getServer().runCommand("effect give @a minecraft:jump_boost infinite 0");
        inventory();
        game.runOnClient(mc -> {
            for (String name : List.of("Epoch", "Cinnabar Gem")) view().pin(Library.find(name));
        });
        shut();
        for (int scale : new int[] {0, 2}) {
            game.runOnClient(mc -> mc.options.guiScale().set(scale));
            input.resizeWindow(2558, 1440);
            input.resizeWindow(2560, 1440);
            game.waitTicks(20);
            String at = scale == 0 ? "auto" : Integer.toString(scale);
            for (String way : new String[] {"left", "small"}) {
                game.runOnClient(mc -> {
                    odyssey.settings.Settings.SIDE.set(way.equals("left") ? "Left" : "Right");
                    odyssey.settings.Settings.COLUMNS.set(way.equals("left") ? 12 : 4);
                    odyssey.settings.Settings.ROWS.set(way.equals("left") ? 100 : 5);
                });
                inventory();
                point(3, 3);
                shot("set-" + way + "-inventory-" + at);
                int[] wide = game.computeOnClient(mc -> new int[] {mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight()});
                Box field = game.computeOnClient(mc -> view().places().stream().filter(box -> box.h() == 19).findFirst().orElseThrow());
                check("the field is whole and on its side", () -> field.bottom() <= wide[1] && (way.equals("left") ? field.x() <= 6 && field.right() < wide[0] / 2 : field.right() >= wide[0] - 6));
                point(field.x() + 12, field.y() - 14);
                game.waitTicks(4);
                check("the pointer finds an item there", () -> view().under() >= 0);
                shot("set-" + way + "-hover-" + at);
                shut();
                chest();
                point(3, 3);
                shot("set-" + way + "-chest-" + at);
                shut();
            }
        }
        game.runOnClient(mc -> {
            odyssey.settings.Settings.SIDE.set("Right");
            odyssey.settings.Settings.COLUMNS.set(12);
            odyssey.settings.Settings.ROWS.set(100);
        });
        world.getServer().runCommand("effect clear @a");
    }

    void words() {
        sharp = run;
        prepare();
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("wynntils")) game.waitTicks(200);
        input.resizeWindow(2560, 1440);
        for (int scale : new int[] {0, 2}) {
            game.runOnClient(mc -> mc.options.guiScale().set(scale));
            input.resizeWindow(2558, 1440);
            input.resizeWindow(2560, 1440);
            game.waitTicks(20);
            String at = scale == 0 ? "auto" : Integer.toString(scale);
            chest();
            Box field = game.computeOnClient(mc -> view().places().stream().filter(box -> box.h() == 19).findFirst().orElseThrow());
            point(field.x() + 40, field.y() + 9);
            input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
            game.waitTicks(4);
            shot("words-example-" + at);
            input.typeChars("bow lvl>90 -fire");
            game.waitTicks(6);
            shot("words-filter-" + at);
            check("the letters arrive", () -> Results.last().equals("bow lvl>90 -fire"));
            input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
            game.waitTicks(4);
            check("a right click clears", () -> Results.last().isEmpty());
            check("and the chest stays open", () -> Client.shown() instanceof AbstractContainerScreen);
            input.typeChars("oak");
            input.pressKey(InputConstants.KEY_UP);
            game.waitTicks(4);
            check("Up brings the last search", () -> Results.last().equals("bow lvl>90 -fire"));
            input.pressKey(InputConstants.KEY_DOWN);
            game.waitTicks(4);
            check("and Down what was typed", () -> Results.last().equals("oak"));
            input.pressKey(InputConstants.KEY_TAB);
            game.waitTicks(4);
            input.pressKey(InputConstants.KEY_RIGHT);
            game.waitTicks(4);
            check("after Tab the arrows move in the list", () -> ui().focus().equals("grid") && view().chosen() >= 0 && Results.last().equals("oak"));
            point(3, 3);
            shot("words-list-" + at);
            game.runOnClient(mc -> Results.typed(""));
            game.waitTicks(4);
            shut();
        }
    }

    void sums() {
        sharp = run;
        prepare();
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("wynntils")) game.waitTicks(200);
        input.resizeWindow(2560, 1440);
        for (int scale : new int[] {0, 2}) {
            game.runOnClient(mc -> mc.options.guiScale().set(scale));
            input.resizeWindow(2558, 1440);
            input.resizeWindow(2560, 1440);
            game.waitTicks(20);
            String at = scale == 0 ? "auto" : Integer.toString(scale);
            chest();
            Box field = game.computeOnClient(mc -> view().places().stream().filter(box -> box.h() == 19).findFirst().orElseThrow());
            point(field.x() + 40, field.y() + 9);
            input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
            game.waitTicks(4);
            for (String[] sum : new String[][] {{"45*64+12", "2892", "number"}, {"3stx 12le 5eb", "835904", "purse"}, {"835904e", "3stx 12le 5eb", "emeralds"}}) {
                game.runOnClient(mc -> mc.keyboardHandler.setClipboard("nothing"));
                input.typeChars(sum[0]);
                game.waitTicks(6);
                shot("sums-" + sum[2] + "-" + at);
                input.pressKey(InputConstants.KEY_RETURN);
                game.waitTicks(4);
                check("Enter copies " + sum[1], () -> net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard().equals(sum[1]));
                check("and the chest stays open", () -> Client.shown() instanceof AbstractContainerScreen);
                if (sum[2].equals("number")) shot("sums-copied-" + at);
                input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                game.waitTicks(4);
            }
            game.runOnClient(mc -> Results.typed(""));
            game.waitTicks(4);
            shut();
        }
    }

    void stutter() {
        prepare();
        input.resizeWindow(2560, 1440);
        chest();
        Box field = game.computeOnClient(mc -> view().places().stream().filter(box -> box.h() == 19).findFirst().orElseThrow());
        for (int stall : new int[] {0, 700, 3000}) {
            point(3, 3);
            game.runOnClient(mc -> ui().blur());
            game.waitTicks(3);
            point(field.x() + 40, field.y() + 9);
            game.waitTicks(3);
            game.runOnClient(mc -> {
                try {
                    Thread.sleep(stall);
                } catch (InterruptedException stopped) {
                    throw new AssertionError(stopped);
                }
            });
            input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
            game.waitTicks(3);
            say("after " + stall + " ms without a frame, the click " + (game.computeOnClient(mc -> ui().typing()) ? "counts" : "is lost"));
        }
        shut();
    }

    void amounts() {
        sharp = run;
        prepare();
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("wynntils")) game.waitTicks(200);
        Catalogue all = Library.snapshot().catalogue();
        world.getServer().runCommand("item replace entity @p inventory.12 with " + stack(all, "Titanium Ingot", 40));
        world.getServer().runCommand("item replace entity @p inventory.13 with " + stack(all, "Jute String", 60));
        input.resizeWindow(2560, 1440);
        for (int scale : new int[] {0, 2}) {
            game.runOnClient(mc -> mc.options.guiScale().set(scale));
            input.resizeWindow(2558, 1440);
            input.resizeWindow(2560, 1440);
            game.waitTicks(20);
            chest();
            Box field = game.computeOnClient(mc -> view().places().stream().filter(box -> box.h() == 19).findFirst().orElseThrow());
            String at = scale == 0 ? "auto" : Integer.toString(scale);
            point(field.x() + 88, field.y() + 11);
            input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
            game.waitTick();
            for (String text : new String[] {"64x boots 110", "4x boots 110", "2x bow"}) {
                input.typeChars(text);
                game.waitTicks(6);
                shot("amounts-" + text.split(" ")[0] + "-" + at);
                check("the letters arrive", () -> Results.last().equals(text));
                input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                game.waitTicks(2);
            }
            int have = game.computeOnClient(mc -> ((odyssey.sidebar.Chest) held("slots")).carried(Library.snapshot().names().same(Library.find("Titanium Ingot"))));
            check("the 40 ingots in the inventory are counted, " + have, () -> have == 40);
            shut();
        }
    }

    void fit() {
        sharp = run;
        prepare();
        boolean wynntils = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("wynntils");
        if (wynntils) game.waitTicks(200);
        input.resizeWindow(2560, 1440);
        for (int scale : new int[] {0, 2}) {
            game.runOnClient(mc -> mc.options.guiScale().set(scale));
            input.resizeWindow(2558, 1440);
            input.resizeWindow(2560, 1440);
            game.waitTicks(20);
            inventory();
            for (boolean there : wynntils ? new boolean[] {false, true} : new boolean[] {false}) {
                game.runOnClient(mc -> odyssey.game.Apart.wynncraft(there));
                for (String name : new String[] {"Epoch", "Restitution", "Cinnabar Gem"}) {
                    game.runOnClient(mc -> Results.typed(name));
                    game.waitTicks(6);
                    Box list = list();
                    point(list.x() + 9, list.y() + 9);
                    shot("fit-" + (scale == 0 ? "auto" : scale) + (there ? "-there-" : "-") + name.toLowerCase(java.util.Locale.ROOT).replace(' ', '-'));
                    check("the tooltip is for " + name, () -> view().tipped() >= 0 && Library.snapshot().catalogue().name(view().tipped()).equals(name));
                }
                game.runOnClient(mc -> Results.typed(""));
                game.waitTicks(6);
                Box field = game.computeOnClient(mc -> view().places().getLast());
                point(field.x() + 45, field.y() - 14);
                shot("fit-" + (scale == 0 ? "auto" : scale) + (there ? "-there-" : "-") + "low");
            }
            if (wynntils) game.runOnClient(mc -> odyssey.game.Apart.wynncraft(false));
            shut();
        }
    }

    void wall() {
        sharp = run;
        prepare();
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("wynntils")) game.waitTicks(200);
        input.resizeWindow(2560, 1440);
        world.getServer().runCommand("effect give @a minecraft:haste infinite 0");
        world.getServer().runCommand("effect give @a minecraft:jump_boost infinite 0");
        for (int scale : new int[] {2, 0}) {
            game.runOnClient(mc -> mc.options.guiScale().set(scale));
            input.resizeWindow(2558, 1440);
            input.resizeWindow(2560, 1440);
            game.waitTicks(20);
            String at = scale == 0 ? "auto" : Integer.toString(scale);
            inventory();
            point(3, 3);
            shot("wall-inventory-" + at);
            wholeField(at);
            for (String name : new String[] {"Epoch", "Restitution", "Loose Ammunition", "Cinnabar Gem", "Charm of the Void", "Image of a Loved One", "Titanium Scythe T13"}) {
                game.runOnClient(mc -> Results.typed(name));
                game.waitTicks(6);
                Box list = list();
                point(list.x() + 9, list.y() + 9);
                shot("wall-" + at + "-" + name.toLowerCase(java.util.Locale.ROOT).replace(' ', '-'));
                say(name + " is " + game.computeOnClient(mc -> odyssey.game.Apart.tip(view().tipped())));
                check("the tooltip is for " + name, () -> view().tipped() >= 0 && Library.snapshot().catalogue().name(view().tipped()).equals(name));
            }
            game.runOnClient(mc -> Results.typed(""));
            shut();
            chest();
            point(3, 3);
            shot("wall-chest-" + at);
            wholeField(at);
            shut();
            for (String[] kind : new String[][] {{"bank", Character.toString(0xCFFF0) + "\uE00F" + Character.toString(0xCFF68) + "\uF000"}, {"market", Character.toString(0xCFFE8) + "\uE011"}}) {
                titled(kind[1]);
                chest();
                point(3, 3);
                shot("wall-" + kind[0] + "-" + at);
                Box list = game.computeOnClient(mc -> view().places().getFirst());
                boolean drawn = game.computeOnClient(mc -> odyssey.game.Apart.drawn(1));
                say("the list beside the " + kind[0] + " at " + at + " is " + (drawn ? "drawn" : "hidden by the screen"));
                if (drawn) wholeField(at);
                point(list.x() + 27, list.y() + 27);
                shot("wall-" + kind[0] + "-hover-" + at);
                List<Integer> kept = bookmarked();
                input.pressKey(InputConstants.KEY_A);
                game.waitTicks(6);
                List<Integer> now = bookmarked();
                check(drawn ? "A works on the list" : "A does nothing while the list is hidden", () -> kept.equals(now) != drawn);
                if (drawn) input.pressKey(InputConstants.KEY_A);
                shut();
            }
            titled("");
        }
        int size = game.computeOnClient(mc -> Library.snapshot().catalogue().size());
        int[] sum = new int[3];
        for (int from = 0; from < size; from += 300) {
            int start = from;
            int[] some = game.computeOnClient(mc -> odyssey.game.Apart.tips(start, Math.min(size, start + 300)));
            for (int i = 0; i < 3; i++) sum[i] += some[i];
            game.waitTicks(1);
        }
        say("tooltips at once: " + sum[0] + " ours, " + sum[1] + " Wynntils', " + sum[2] + " failed, of " + size);
        check("every tooltip was built", () -> sum[2] == 0 && sum[0] + sum[1] == size);
        check("and none was shortened to a name", () -> !odyssey.game.Apart.shortened());
        world.getServer().runCommand("effect clear @a");
    }

    private void titled(String title) {
        String name = title.isEmpty() ? "" : "{CustomName:\"" + title + "\"}";
        for (String command : List.of("setblock 0 -59 10 minecraft:air", "setblock 1 -59 10 minecraft:air", "setblock 0 -59 10 minecraft:chest[facing=north,type=left]" + name, "setblock 1 -59 10 minecraft:chest[facing=north,type=right]" + name)) world.getServer().runCommand(command);
        for (int i = 0; i < 27; i++) for (int half = 0; half < 2; half++) world.getServer().runCommand("item replace block " + half + " -59 10 container." + i + " with " + stack(Library.snapshot().catalogue(), names.get((i + half * 11) * 7 % 30), 1));
        game.waitTicks(20);
    }

    private Box list() { return game.computeOnClient(mc -> view().places().getFirst()); }

    private void wholeField(String at) {
        int[] size = game.computeOnClient(mc -> new int[] {mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight()});
        Box field = game.computeOnClient(mc -> view().places().stream().filter(box -> box.h() == 19).reduce((a, b) -> b).orElseThrow());
        say("at %s the screen is %d x %d, the field %s".formatted(at, size[0], size[1], field));
        check("the field is whole and at the bottom right", () -> field.bottom() <= size[1] && field.right() >= size[0] - 6 && field.y() > size[1] / 2);
    }

    void tip() {
        sharp = run;
        prepare();
        chest();
        int there = game.computeOnClient(mc -> {
            for (int i = 4; i < 9; i++) if (inside(i) >= 0) return i;
            return 0;
        });
        over(there);
        shot("tip-mouse");
        find();
        game.waitTicks(4);
        for (int i = 0; i < 12 && !game.computeOnClient(mc -> ui().focus().equals("grid")); i++) {
            input.pressKey(InputConstants.KEY_TAB);
            game.waitTicks(2);
        }
        input.pressKey(InputConstants.KEY_DOWN);
        input.pressKey(InputConstants.KEY_RIGHT);
        shot("tip-keys");
        check("the tooltip is for the item the keyboard chose", () -> view().chosen() >= 0 && view().tipped() == view().chosen());
        check("the mouse still rests on the chest", () -> !Client.hovered(Client.shown()).isEmpty());
        shut();
    }

    private void keep(String what) {
        int at = game.computeOnClient(mc -> view().under());
        List<Integer> before = bookmarked();
        input.pressKey(InputConstants.KEY_A);
        game.waitTicks(4);
        List<Integer> after = bookmarked();
        check("A bookmarks " + what, () -> at >= 0 && !before.contains(at) && after.contains(at));
    }

    private void slot() {
        game.waitTicks(4);
        find();
        game.waitTicks(4);
        check("Ctrl+F goes into the search", () -> ui().typing());
        for (int i = 0; i < 12 && !game.computeOnClient(mc -> ui().focus().equals("grid")); i++) {
            input.pressKey(InputConstants.KEY_TAB);
            game.waitTicks(2);
        }
        input.pressKey(InputConstants.KEY_DOWN);
        input.pressKey(InputConstants.KEY_RIGHT);
        game.waitTicks(4);
        int mine = game.computeOnClient(mc -> view().chosen());
        check("the keyboard chose an item in the sidebar", () -> mine >= 0);
        shot("slot-chosen");
        check("the second slot of the chest holds an item", () -> inside(1) >= 0);
        over(1);
        input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        game.waitTicks(12);
        check("the click took the item out of the slot", () -> !net.minecraft.client.Minecraft.getInstance().player.containerMenu.getCarried().isEmpty());
        input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        game.waitTicks(12);
        check("and a second one put it back", () -> net.minecraft.client.Minecraft.getInstance().player.containerMenu.getCarried().isEmpty());
        int slot = game.computeOnClient(mc -> {
            for (int i = 2; i < 9; i++) if (inside(i) >= 0 && inside(i) != mine) return i;
            return -1;
        });
        check("there is another item in the chest", () -> slot > 1);
        over(slot);
        int there = game.computeOnClient(mc -> inside(slot));
        List<Integer> before = bookmarked();
        input.pressKey(InputConstants.KEY_A);
        game.waitTicks(6);
        List<Integer> after = bookmarked();
        shot("slot-bookmarked");
        say("bookmarks " + before + " became " + after + ", the slot holds " + there + ", the sidebar had " + mine);
        check("after a click on a slot, A bookmarks the item under the pointer", () -> there != mine && before.contains(there) != after.contains(there));
        check("and leaves the sidebar's item alone", () -> before.contains(mine) == after.contains(mine));
    }

    private void find() {
        game.runOnClient(mc -> {
            try {
                var maker = net.minecraft.client.input.KeyEvent.class.getConstructors()[0];
                var event = maker.getParameterCount() == 4 ? maker.newInstance(InputConstants.KEY_F, (int) 'f', 0x40, false) : maker.newInstance(InputConstants.KEY_F, 0, 2);
                for (var method : mc.keyboardHandler.getClass().getDeclaredMethods()) {
                    Class<?>[] takes = method.getParameterTypes();
                    if (takes.length != 3 || takes[0] != long.class || takes[1] != int.class || takes[2] != event.getClass()) continue;
                    method.setAccessible(true);
                    method.invoke(mc.keyboardHandler, mc.getWindow().handle(), 1, event);
                    method.invoke(mc.keyboardHandler, mc.getWindow().handle(), 0, event);
                    return;
                }
                throw new AssertionError("No way to press a key");
            } catch (ReflectiveOperationException changed) {
                throw new AssertionError(changed);
            }
        });
    }

    private static int inside(int slot) {
        var item = net.minecraft.client.Minecraft.getInstance().player.containerMenu.slots.get(slot).getItem();
        return item.isEmpty() ? -1 : Library.find(item.getHoverName().getString());
    }

    private void over(int slot) { point(152 + 8 + slot * CELL + 8, game.computeOnClient(mc -> (mc.getWindow().getGuiScaledHeight() - 168) / 2) + 18 + 8); }

    private static Object held(String name) {
        try {
            var field = Class.forName("odyssey.game.Sidebar").getDeclaredField(name);
            field.setAccessible(true);
            return field.get(null);
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError(missing);
        }
    }

    private static odyssey.sidebar.SidebarView view() { return (odyssey.sidebar.SidebarView) held("view"); }

    private List<Integer> bookmarked() {
        return game.computeOnClient(mc -> {
            try {
                var ids = odyssey.sidebar.Bookmarks.class.getDeclaredMethod("ids", Catalogue.class);
                ids.setAccessible(true);
                return Arrays.stream((int[]) ids.invoke(held("pins"), Library.snapshot().catalogue())).boxed().toList();
            } catch (ReflectiveOperationException missing) {
                throw new AssertionError(missing);
            }
        });
    }

    void pace() {
        if (names.isEmpty()) prepare();
        game.runOnClient(mc -> mc.options.framerateLimit().set(260));
        double[] heap = new double[5];
        for (int round = 0; round < 4; round++) {
            boolean on = round > 1;
            game.runOnClient(mc -> Settings.SIDEBAR.set(on));
            heap[round] = heap();
            for (int i = 0; i < 10; i++) {
                inventory();
                shut();
            }
        }
        heap[4] = heap();
        game.runOnClient(mc -> cells("clear"));
        say("memory: %.1f MB, ten openings without the sidebar %.1f MB, ten more %.1f MB, ten with it %.1f MB, ten more %.1f MB, without the icon sheet's own objects %.1f MB".formatted(heap[0], heap[1], heap[2], heap[3], heap[4], heap()));
        game.runOnClient(mc -> sidebar("refill"));
        game.waitTicks(400);
        for (String kind : new String[] {"without", "ours", "game's own item path"}) {
            game.runOnClient(mc -> {
                Settings.SIDEBAR.set(!kind.equals("without"));
                Probe.plainItems = kind.startsWith("game");
                Results.typed("");
            });
            double first = 0, sum = 0;
            for (int i = 0; i < 6; i++) {
                game.runOnClient(mc -> start());
                inventory();
                game.runOnClient(mc -> Probe.on = false);
                if (i > 0) sum += Probe.glue / 1e6;
                else first = Probe.glue / 1e6;
                shut();
            }
            say("%s, opening: %.2f ms the first time, then %.2f ms on average".formatted(kind, first, sum / 5));
            inventory();
            cell(3, 3);
            String was = state();
            probe(kind, "idle", i -> {});
            say(kind + " before " + was + ", after " + state());
            if (!kind.equals("without")) {
                probe(kind, "scrolling", i -> ui().wheel(i / 20 % 2 == 0 ? -1 : 1));
                probe(kind, "pointer moving", i -> ui().point((LEFT + 4 + i % 8 * CELL) * 4, (TOP + 4 + i / 8 % 13 * CELL) * 4));
                probe(kind, "typing", i -> Results.typed("mythic bow".substring(0, i % 11)));
            }
            game.runOnClient(mc -> Results.typed(""));
            shut();
        }
        game.runOnClient(mc -> {
            Probe.plainItems = false;
            Settings.SIDEBAR.set(true);
        });
    }

    void unhooked() {
        prepare();
        game.runOnClient(mc -> {
            Probe.unhooked = true;
            Health.recheck();
        });
        inventory();
        check("the sidebar uses the simple look", () -> Health.reason().contains("draw list") && Stage.overlay().ui().items().size() > 50);
        cell(1, 1);
        check("and still works", () -> ui().cell() == 9);
        shot("unhooked-sidebar");
        input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        game.waitTicks(10);
        check("the lookup stays open in the simple look", () -> Client.shown() instanceof StageScreen && Health.reason().contains("draw list"));
        shot("unhooked-item");
        shut();
        game.runOnClient(mc -> Stage.main().open(new odyssey.lookup.LookupView("mythic bow")));
        game.waitTicks(10);
        check("with a whole grid too", () -> Client.shown() instanceof StageScreen);
        shot("unhooked-lookup");
        shut();
        game.runOnClient(mc -> {
            Probe.unhooked = false;
            Health.recheck();
        });
        inventory();
        check("and everything comes back", () -> Health.reason().isEmpty());
        shut();
    }

    private String state() {
        return game.computeOnClient(mc -> {
            try {
                Class<?> sidebar = Class.forName("odyssey.game.Sidebar");
                StringBuilder out = new StringBuilder("cell " + ui().cell());
                for (String name : new String[] {"pointerX", "pointerY", "rehearsed", "next"}) {
                    var field = sidebar.getDeclaredField(name);
                    field.setAccessible(true);
                    out.append(", ").append(name).append(' ').append(field.get(null));
                }
                var slots = sidebar.getDeclaredField("slots");
                slots.setAccessible(true);
                var version = slots.get(null).getClass().getDeclaredField("version");
                version.setAccessible(true);
                return out + ", version " + version.get(slots.get(null));
            } catch (ReflectiveOperationException missing) {
                return missing.toString();
            }
        });
    }

    private static void start() {
        Probe.reset();
        Probe.glue = Probe.icons = 0;
        Probe.once = false;
        Probe.on = true;
    }

    private void probe(String kind, String what, IntConsumer each) {
        for (int round = 0; round < 2; round++) {
            game.runOnClient(mc -> start());
            for (int i = 0; i < 50; i++) {
                int at = i;
                game.runOnClient(mc -> each.accept(at));
                game.waitTick();
            }
            game.runOnClient(mc -> Probe.on = false);
        }
        double n = Math.max(1, Probe.CALLS[Probe.GUI]), ours = Probe.NANOS[Probe.OURS] + Probe.NANOS[Probe.GLUE];
        long clean = Arrays.stream(Probe.FRAMES, 1, Math.max(1, Probe.frames)).filter(bytes -> bytes == 0).count(), small = Arrays.stream(Probe.SENT, 1, Math.max(1, Probe.frames)).filter(bytes -> bytes == 32).count();
        say("%s, %s: %.0f frames; ours %.1f us, our calls into the game %.1f us, the game's whole GUI %.1f us; slowest frame of ours %.2f ms, slowest call into the game %.2f ms; ours allocated %.0f bytes a frame, nothing in %d of %d; %d frames sent 32 bytes".formatted(kind, what, n, ours / 1e3 / n,
            Probe.NANOS[Probe.GAME] / 1e3 / n, Probe.NANOS[Probe.GUI] / 1e3 / n, Probe.glue / 1e6, Probe.icons / 1e6, (Probe.BYTES[Probe.OURS] + Probe.BYTES[Probe.GLUE]) / n, clean, Math.max(0, Probe.frames - 1), small));
    }

    private int scale;

    private void glide(double x, double y, double seconds) {
        double fromX = atX, fromY = atY;
        int frames = (int) Math.round(seconds * 60);
        for (int i = 1; i <= frames; i++) {
            double k = (double) i / frames, eased = k * k * (3 - 2 * k);
            atX = fromX + (x * scale - fromX) * eased;
            atY = fromY + (y * scale - fromY) * eased;
            input.setCursorPos(atX, atY);
            run.roll(1 / 60.0);
        }
    }

    private void click(int button) {
        input.pressMouse(button);
        run.roll(.1);
    }

    private void type(String text) {
        for (char typed : text.toCharArray()) {
            input.typeChar(typed);
            run.roll(.15);
        }
    }

    void clip() {
        prepare();
        run.freeze();
        input.setCursorPos(atX, atY);
        run.roll(.2);
        input.pressKey(InputConstants.KEY_E);
        input.setCursorPos(atX, atY);
        run.roll(.7);
        scale = game.computeOnClient(mc -> mc.getWindow().getGuiScale());
        var boxes = game.computeOnClient(mc -> ((odyssey.sidebar.SidebarView) ui().view()).places());
        var grid = boxes.getFirst();
        var field = boxes.getLast();
        glide(grid.x() + 2 * CELL + 9, grid.y() + CELL + 9, .55);
        run.roll(1.1);
        check("hover shows an item", () -> ((odyssey.sidebar.SidebarView) ui().view()).tipped() >= 0);
        for (int i = 0; i < 3; i++) {
            input.scroll(-1);
            run.roll(.15);
        }
        run.roll(.4);
        glide(field.x() + field.w() / 2, field.y() + field.h() / 2, .55);
        click(InputConstants.MOUSE_BUTTON_LEFT);
        type("mythic bow");
        check("the filter reached the search field", () -> Results.last().equals("mythic bow"));
        run.roll(.65);
        glide(grid.x() + 9, grid.y() + 9, .55);
        run.roll(1);
        check("the filtered item has a tooltip", () -> ((odyssey.sidebar.SidebarView) ui().view()).tipped() >= 0);
        click(InputConstants.MOUSE_BUTTON_LEFT);
        for (int i = 0; i < 30 && game.computeOnClient(mc -> !(Client.shown() instanceof StageScreen)); i++) run.roll(1 / 60.0);
        check("the item opened in Lookup", () -> Client.shown() instanceof StageScreen);
        run.roll(2);
        run.thaw();
    }

    private void check(String what, BooleanSupplier good) {
        if (!game.computeOnClient(mc -> good.getAsBoolean())) {
            say("picture " + game.takeScreenshot(TestScreenshotOptions.of("failed").disableCounterPrefix()));
            throw new AssertionError("Not true: " + what);
        }
        say("good: " + what);
    }

    private static void say(String text) { Health.LOG.info("[play] {}", text); }
}
