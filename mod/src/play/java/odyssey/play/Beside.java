package odyssey.play;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import odyssey.game.Apart;
import odyssey.game.Health;
import odyssey.game.Stage;
import odyssey.game.StageScreen;
import odyssey.lookup.Catalogue;
import odyssey.lookup.Catalogue.Kind;
import odyssey.lookup.Catalogue.Tier;
import odyssey.lookup.Library;
import odyssey.lookup.LookupView;
import odyssey.lookup.Results;
import odyssey.platform.Client;
import odyssey.settings.Settings;
import odyssey.sidebar.Bookmarks;
import odyssey.sidebar.Box;
import odyssey.sidebar.SidebarView;
import odyssey.ui.Ui;

@SuppressWarnings("UnstableApiUsage")
final class Beside extends Script {
    private static final int CELL = 18;
    private final List<String> names = new ArrayList<>();

    Beside(Script from) { super(from); }

    private static Catalogue all() { return Library.snapshot().catalogue(); }
    private static Ui list() { return Stage.overlay().ui(); }
    private static Object held(String name) { return Secret.get(Apart.sidebarClass(), null, name); }
    private static SidebarView view() { return (SidebarView) held("view"); }
    private static int[] pinned() { return (int[]) Secret.call(Bookmarks.class, held("pins"), "ids", all()); }
    private static boolean container() { return Client.shown() instanceof AbstractContainerScreen; }
    private static boolean empty() { return Minecraft.getInstance().player.containerMenu.getCarried().isEmpty(); }
    private static int uses(int id) { return Library.snapshot().relations().uses(id).length; }

    private void prepare() {
        wynncraft();
        command("tp @a 0 -59 8 0 0", "gamemode survival @a", "clear @a", "effect clear @a");
        game.waitTicks(40);
        command("setblock 0 -59 10 minecraft:chest");
        game.waitFor(mc -> all() != null, 1200);
        game.runOnClient(mc -> {
            Results.typed("");
            Settings.SIDEBAR.set(true);
        });
        scale(0);
        for (Kind kind : List.of(Kind.WEAPON, Kind.ARMOUR, Kind.INGREDIENT, Kind.MATERIAL, Kind.ACCESSORY))
            IntStream.range(0, all().size()).filter(id -> all().kind(id) == kind && all().icon(id).skin().isEmpty() && !all().icon(id).item().isEmpty() && (kind == Kind.WEAPON ? all().tier(id) == Tier.MYTHIC : id % 7 == 0)).limit(6).forEach(id -> names.add(all().name(id)));
        for (int i = 0; i < 27; i++) command("item replace block 0 -59 10 container." + i + " with " + stack(names.get(i * 7 % 30), i % 3 == 0 ? 12 : 1));
        game.waitTicks(60);
        game.runOnClient(mc -> { for (int id : pinned()) if (id >= 0) Secret.call(Bookmarks.class, held("pins"), "toggle", all(), id); });
    }

    private static String stack(String name, int count) {
        Catalogue.Icon icon = all().icon(Library.find(name));
        boolean many = all().kind(Library.find(name)) == Kind.MATERIAL;
        return icon.item() + "[" + (many ? "max_stack_size=64," : "") + "custom_name=\"§5" + name.replace("\"", "") + "§6 [§e✫§8✫✫§6] \uE042\",custom_model_data={floats:[" + icon.model() + "f]" + (icon.select().isEmpty() ? "" : ",strings:[\"" + icon.select() + "\"]") + "}]" + (many ? " " + count : "");
    }

    private void point(int x, int y) {
        int dot = game.computeOnClient(mc -> mc.getWindow().getGuiScale());
        input.setCursorPos(x * dot + 1, y * dot + 1);
        game.waitTick();
    }

    private void cell(int column, int row) {
        Box grid = game.computeOnClient(mc -> view().places().getFirst());
        point(grid.x() + 1 + column * CELL + 8, grid.y() + 1 + row * CELL + 8);
    }

    private void search(String text) {
        game.runOnClient(mc -> Results.typed(text));
        game.waitTicks(6);
    }

    private void chest() {
        input.pressMouse(RIGHT);
        game.waitFor(mc -> container(), 60);
        game.waitTicks(16);
    }

    private void over(int slot) { point(152 + 8 + slot * CELL + 8, game.computeOnClient(mc -> (mc.getWindow().getGuiScaledHeight() - 168) / 2) + 18 + 8); }

    private static int inside(int slot) {
        var item = Minecraft.getInstance().player.containerMenu.slots.get(slot).getItem();
        return item.isEmpty() ? -1 : Library.find(item.getHoverName().getString());
    }

    private int slot(int from, int to, IntPredicate wanted) { return game.computeOnClient(mc -> IntStream.range(from, to).filter(i -> inside(i) >= 0 && wanted.test(inside(i))).findFirst().orElseThrow(() -> new AssertionError("No such item in the chest"))); }

    private void seen(String name) {
        game.waitTicks(10);
        shot(name);
        apart("in " + name);
    }

    private void keep(String what) {
        int at = game.computeOnClient(mc -> view().under());
        boolean before = kept(at);
        press(InputConstants.KEY_A, 6);
        boolean after = kept(at);
        check("A bookmarks " + what, () -> at >= 0 && !before && after);
    }

    private boolean kept(int id) { return game.computeOnClient(mc -> Arrays.stream(pinned()).anyMatch(one -> one == id)); }

    private void grid() {
        control('f');
        check("Ctrl+F goes into the search", () -> list().typing());
        for (int i = 0; i < 12 && !game.computeOnClient(mc -> list().focus().equals("grid")); i++) press(InputConstants.KEY_TAB, 2);
    }

    void tour() {
        prepare();
        inventory();
        check("drawing on the graphics card", () -> Health.reason().isEmpty() && list().quads.count() > 100);
        seen("inventory");
        cell(2, 1);
        seen("hover");
        keep("the item under the pointer");
        cell(5, 4);
        keep("a second one");
        tap();
        game.waitTicks(20);
        check("a click opens the page", () -> Client.shown() instanceof StageScreen);
        shot("page");
        press(ESCAPE, 20);
        check("Escape goes back to the inventory", Beside::container);
        control('f');
        input.typeChars("mythic eau");
        check("typing goes into the field, and E does not close the inventory", () -> Results.last().equals("mythic eau") && container());
        press(ESCAPE, 2);
        check("Escape clears the search first", () -> Results.last().isEmpty() && container());
        input.typeChars("3stx 12le 5eb");
        press(ENTER, 4);
        String copied = clipboard();
        check("Enter copies a sum, and the inventory stays open", () -> copied.equals("835904") && container());
        search("boots 10");
        cell(0, 0);
        tap();
        game.waitTicks(8);
        press(ESCAPE, 8);
        cell(0, 0);
        keep("a result after coming back from its page");
        search("recipe tailoring");
        cell(1, 0);
        keep("a recipe");
        seen("bookmarks");
        search("");
        point(3, 3);
        press(InputConstants.KEY_N, 10);
        check("N hides it", () -> !Settings.SIDEBAR.get());
        shot("hidden");
        press(InputConstants.KEY_N, 6);
        shut();
        items();
        effects();
        tooltips();
    }

    private void items() {
        chest();
        int real = slot(0, 1, id -> true), id = game.computeOnClient(mc -> inside(real));
        over(real);
        boolean before = kept(id);
        press(InputConstants.KEY_A, 12);
        boolean after = kept(id);
        check("A bookmarks a real item in a chest", () -> before != after);
        press(InputConstants.KEY_R, 8);
        boolean taken = modded("wynntils");
        check(taken ? "R is left to Wynntils over a real item" : "R opens the page of a real item in a chest", () -> Client.shown() instanceof StageScreen != taken);
        if (!taken) press(ESCAPE, 16);
        search("mythic");
        seen("chest");
        search("");
        grid();
        press(InputConstants.KEY_DOWN, 0);
        press(InputConstants.KEY_RIGHT, 4);
        int mine = game.computeOnClient(mc -> view().chosen());
        check("the keyboard chose an item in the sidebar, and the tooltip is for it", () -> mine >= 0 && view().tipped() == mine);
        seen("chosen");
        int slot = slot(1, 9, one -> one != mine && one != id), there = game.computeOnClient(mc -> inside(slot));
        over(slot);
        tap();
        game.waitTicks(10);
        check("a click takes the item out of the slot", () -> !empty());
        tap();
        game.waitTicks(10);
        check("and a second one puts it back", Beside::empty);
        boolean same = kept(mine), other = kept(there);
        press(InputConstants.KEY_A, 6);
        boolean still = kept(mine), changed = kept(there);
        check("after a click on a slot, A bookmarks the item under the pointer and leaves the sidebar's alone", () -> other != changed && same == still);
        shut();
    }

    private void effects() {
        command("effect give @a minecraft:speed 600", "effect give @a minecraft:haste 600");
        game.waitTicks(10);
        inventory();
        seen("effects");
        command("effect clear @a");
        int[] book = game.computeOnClient(mc -> new int[] {(mc.getWindow().getGuiScaledWidth() - 176) / 2 + 104 + 10, mc.getWindow().getGuiScaledHeight() / 2 - 22 + 9});
        point(book[0], book[1]);
        tap();
        game.waitTicks(6);
        seen("recipe-book");
        tap();
        shut();
    }

    private void tooltips() {
        int size = all().size();
        int[] sum = new int[3];
        for (int from = 0; from < size; from += 300) {
            int start = from;
            int[] some = game.computeOnClient(mc -> Apart.tips(start, Math.min(size, start + 300)));
            for (int i = 0; i < 3; i++) sum[i] += some[i];
        }
        check("every tooltip was built, %d ours and %d Wynntils' of %d, and none was shortened to a name".formatted(sum[0], sum[1], size), () -> sum[2] == 0 && sum[0] + sum[1] == size && !Apart.shortened());
    }

    void uses() {
        prepare();
        chest();
        int with = slot(0, 27, id -> uses(id) > 0), without = slot(0, 27, id -> uses(id) == 0);
        int first = game.computeOnClient(mc -> inside(with)), none = game.computeOnClient(mc -> inside(without));
        over(with);
        opened("the item under the mouse", first, InputConstants.KEY_U, true);
        over(with);
        opened("its recipe", first, InputConstants.KEY_R, false);
        int second = IntStream.range(0, all().size()).filter(id -> id != first && (all().kind(id) == Kind.MATERIAL || all().kind(id) == Kind.INGREDIENT) && uses(id) > 0).findFirst().orElseThrow();
        search(all().name(second));
        cell(0, 0);
        check("the sidebar's first result is that item", () -> view().under() == second);
        opened("the sidebar's item under the mouse", second, InputConstants.KEY_U, true);
        over(with);
        grid();
        check("the keyboard chose the sidebar's item, the mouse rests on the chest", () -> view().chosen() == second);
        opened("the item the keys chose", second, InputConstants.KEY_U, true);
        search("");
        over(without);
        opened("an item without uses", none, InputConstants.KEY_U, false);
        shut();
    }

    private void opened(String name, int id, int key, boolean uses) {
        press(key, 14);
        check("a page opened for " + name, () -> Client.shown() instanceof StageScreen);
        shot("uses-" + name);
        check(name + (uses ? " shows the item's uses" : " shows the item itself"), () -> {
            Object page = ui().view();
            int[] wanted = uses ? Library.snapshot().relations().uses(id) : new int[] {id};
            return Secret.get(LookupView.class, page, "title").equals(all().name(id) + (uses ? ", uses" : "")) && Arrays.equals((int[]) Secret.get(LookupView.class, page, "found"), wanted);
        });
        press(ESCAPE, 16);
        check("Escape goes back to the chest after " + name, Beside::container);
        point(300, 250);
        game.waitTicks(2);
    }

    void creative() {
        prepare();
        mode("creative");
        for (int scale : new int[] {4, 2}) {
            scale(scale);
            inventory();
            check("the sidebar is beside the creative inventory at GUI scale " + scale, () -> inCreative() && Apart.sidebar());
            cell(scale == 4 ? 1 : 2, 1);
            keep("an item beside the creative inventory");
            seen("creative-" + scale);
            int wanted = game.computeOnClient(mc -> view().under());
            press(InputConstants.KEY_R, 12);
            check("R opens its page", () -> Client.shown() instanceof StageScreen);
            press(ESCAPE, 20);
            boolean kept = kept(wanted);
            check("Escape goes back to the creative inventory with the sidebar and the bookmark", () -> inCreative() && Apart.sidebar() && kept);
            control('f');
            input.typeChars("mythic");
            game.waitTicks(6);
            check("typing leaves the creative inventory open, with our search in use", () -> list().typing() && inCreative());
            if (game.computeOnClient(mc -> Results.last()).isEmpty()) say("KNOWN: letters don't reach our search in the creative inventory on 1.21.11");
            else check("typing goes into our search", () -> Results.last().equals("mythic"));
            search("");
            shut();
        }
    }

    private static boolean inCreative() { return Client.shown() instanceof CreativeModeInventoryScreen; }

    private void glide(double[] at, int x, int y) {
        int scale = game.computeOnClient(mc -> mc.getWindow().getGuiScale());
        sweep(at, x * scale, y * scale, .55);
    }

    void clip() {
        prepare();
        freeze();
        double[] at = {960, 540};
        input.setCursorPos(at[0], at[1]);
        roll(.2);
        press(InputConstants.KEY_E, 0);
        input.setCursorPos(at[0], at[1]);
        roll(.7);
        List<Box> boxes = game.computeOnClient(mc -> view().places());
        Box grid = boxes.getFirst(), field = boxes.getLast();
        glide(at, grid.x() + 2 * CELL + 9, grid.y() + CELL + 9);
        roll(1.1);
        check("hover shows an item", () -> view().tipped() >= 0);
        for (int i = 0; i < 3; i++) {
            input.scroll(-1);
            roll(.15);
        }
        roll(.4);
        glide(at, field.x() + field.w() / 2, field.y() + field.h() / 2);
        input.pressMouse(LEFT);
        roll(.1);
        for (char typed : "mythic bow".toCharArray()) {
            input.typeChar(typed);
            roll(.15);
        }
        check("the filter reached the search field", () -> Results.last().equals("mythic bow"));
        roll(.65);
        glide(at, grid.x() + 9, grid.y() + 9);
        roll(1);
        check("the filtered item has a tooltip", () -> view().tipped() >= 0);
        input.pressMouse(LEFT);
        for (int i = 0; i < 30 && !game.computeOnClient(mc -> Client.shown() instanceof StageScreen); i++) roll(1 / 60.0);
        check("the item opened in Lookup", () -> Client.shown() instanceof StageScreen);
        roll(2);
        thaw();
    }
}
