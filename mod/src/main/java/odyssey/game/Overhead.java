package odyssey.game;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.Scoreboard;
import odyssey.Brand;
import odyssey.hud.Around;
import odyssey.hud.Box;
import odyssey.hud.Goals;
import odyssey.hud.Hud;
import odyssey.hud.HudView;
import odyssey.hud.Keeper;
import odyssey.hud.Other;
import odyssey.platform.Canvas;
import odyssey.platform.Client;
import odyssey.settings.Settings;
import odyssey.settings.SettingsView;

public final class Overhead implements HudView.Outside {
    private static final Minecraft MC = Minecraft.getInstance();
    public static boolean everywhere;
    private static final int CROSS = 16;
    private static Overhead live;
    private final Hud hud;
    private final HudView view;
    private final Around around = new Around();
    private List<int[]> seen = List.of();
    private int ticks, bag, world;

    private Overhead(Hud hud) {
        this.hud = hud;
        view = new HudView(hud, this);
    }

    static void start() {
        Canvas canvas = new Canvas();
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Brand.ID, "hud"), Canvas.hud(canvas, shown -> { if (live != null) live.draw(shown); }));
    }

    public static Hud hud() { return live().hud; }

    public static void arrange() {
        MC.schedule(() -> {
            if (MC.player == null) return;
            live().ready();
            Stage.hud().show();
        });
    }

    private static Overhead live() {
        return live != null ? live : (live = new Overhead(new Hud(new Keeper(Mod.FOLDERS.hud(), Health.LOG::warn))));
    }

    static void slot(int slot) { live().hud.slot(slot); }
    static void next() { slot((live().hud.slot() + 1) % Hud.SLOTS); }
    static void flush() { if (live != null) live.view.stop(); }

    private void ready() {
        int now = System.identityHashCode(MC.level);
        if (Stage.hud().ui().view() == view && (Stage.hud().alive() || world == now)) return;
        world = now;
        Stage.hud().put(view);
    }

    private static boolean here() { return everywhere || Wynncraft.address(); }

    private static boolean editing() { return Stage.hud().open(); }

    static void tick() {
        if (!Client.loading()) live().hud.load();
        if (MC.player == null || !editing() && (!Settings.HUD.get() || !here())) return;
        live().look();
    }

    static List<Box> around() {
        List<Box> out = live().taken(Client.bosses().size());
        for (Other other : live().wynntils()) out.add(other.box());
        if (Settings.HUD.get() && here()) out.addAll(live().view.seen());
        return out;
    }

    private void look() {
        around.calm = Client.shown() == null && Sky.calm() && !Sky.playing();
        around.x = MC.player.getX();
        around.y = MC.player.getY();
        around.z = MC.player.getZ();
        around.yaw = MC.player.getYRot();
        around.seconds = Stage.clock.getAsLong() * 1e-9;
        if (ticks++ % 5 == 0 && !Goals.all().isEmpty()) carry(MC.player.getInventory());
        hud.cover(Client.shown() instanceof ChatScreen ? talking() : beside());
        hud.dark(Stream.concat(Sky.night().stream(), Rewards.under().stream()).toList());
        hud.tick(around);
    }

    private void carry(Inventory inventory) {
        int now = 1;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            now = now * 31 + (stack.isEmpty() ? 0 : System.identityHashCode(stack) * 31 + stack.getCount());
        }
        if (now == bag) return;
        bag = now;
        Map<String, Integer> carried = new HashMap<>();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty()) carried.merge(Goals.plain(stack.getHoverName().getString()), stack.getCount(), Integer::sum);
        }
        if (!carried.equals(around.carried)) around.carried = Map.copyOf(carried);
    }

    static void see(Canvas canvas) {
        int wide = MC.getWindow().getGuiScaledWidth(), high = MC.getWindow().getGuiScaledHeight();
        List<int[]> now = canvas.seen();
        now.removeIf(at -> at[2] - at[0] <= CROSS && at[3] - at[1] <= CROSS && Math.abs(at[0] + at[2] - wide) <= 2 && Math.abs(at[1] + at[3] - high) <= 2);
        live().seen = now;
    }

    private void draw(Canvas canvas) {
        if (editing() || !Settings.HUD.get() || !here()) return;
        hud.over(over());
        if (view.asleep(Stage.hud().now())) return;
        ready();
        Stage.hud().draw(canvas);
    }

    private static Hud.Over over() {
        Screen shown = Client.shown();
        if (shown == null || shown instanceof ChatScreen) return Hud.Over.WORLD;
        return shown instanceof AbstractContainerScreen<?> && !(shown instanceof InventoryScreen) && !(shown instanceof CreativeModeInventoryScreen) ? Hud.Over.CONTAINER : Hud.Over.SCREEN;
    }

    @Override
    public int scale() { return MC.getWindow().getGuiScale(); }

    @Override
    public void done() { MC.schedule(() -> Client.show(null)); }

    @Override
    public List<Other> others() {
        List<Other> out = wynntils();
        Sequoia.pieces(out, MC.getWindow().getWidth(), MC.getWindow().getHeight());
        return Other.drawn(out, seen, scale());
    }

    @Override
    public void settings(String about) { MC.schedule(() -> Stage.main().open(new SettingsView(Sounds::ping, Overhead::arrange, () -> Reports.open(""), about), Client.shown())); }

    private List<Box> talking() {
        int line = (ChatBar.selected() ? 29 : 14) * scale(), w = MC.getWindow().getWidth(), h = MC.getWindow().getHeight();
        return List.of(chat(MC.options.chatHeightFocused().get()), new Box(0, h - line, w, line));
    }

    private List<Box> beside() {
        if (!(Client.shown() instanceof AbstractContainerScreen<?> screen)) return List.of();
        int s = scale();
        return Stream.concat(Slots.body(screen).stream(), Sidebar.places().stream()).map(place -> new Box(place.x() * s, place.y() * s, place.w() * s, place.h() * s)).toList();
    }

    private Box chat(double height) {
        int s = scale();
        double size = MC.options.chatScale().get();
        int tall = (int) (ChatComponent.getHeight(height) * size) * s;
        return new Box(0, MC.getWindow().getHeight() - 40 * s - tall, (int) (ChatComponent.getWidth(MC.options.chatWidth().get()) * size + 12) * s, tall);
    }

    @Override
    public List<Box> taken() {
        List<Box> out = taken(2);
        for (Other other : editing() ? others() : wynntils()) out.add(other.box());
        return Box.outer(out);
    }

    private List<Other> wynntils() {
        List<Other> out = new ArrayList<>();
        Wynntils.overlays(out, scale(), MC.getWindow().getWidth() * MC.getWindow().getHeight());
        return out;
    }

    private List<Box> taken(int bosses) {
        int s = scale(), w = MC.getWindow().getWidth(), h = MC.getWindow().getHeight();
        List<Box> out = new ArrayList<>();
        out.add(new Box(w / 2 - 91 * s, h - 68 * s, 182 * s, 68 * s));
        if (bosses > 0) out.add(new Box(w / 2 - 91 * s, 2 * s, 182 * s, (8 + 19 * bosses) * s));
        out.add(chat(MC.options.chatHeightUnfocused().get()));
        scoreboard(out, s, w, h);
        return out;
    }

    private static void scoreboard(List<Box> out, int s, int w, int h) {
        if (MC.level == null) return;
        Scoreboard board = MC.level.getScoreboard();
        Objective side = board.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (side == null) return;
        int lines = 0, wide = MC.font.width(side.getDisplayName());
        for (PlayerScoreEntry entry : board.listPlayerScores(side)) {
            if (entry.isHidden() || ++lines > 15) continue;
            wide = Math.max(wide, MC.font.width(entry.ownerName()) + 12);
        }
        int tall = Math.min(lines, 15) * 9, bottom = h / 2 / s + tall / 3;
        out.add(new Box(w - (wide + 5) * s, (bottom - tall - 10) * s, (wide + 5) * s, (tall + 10) * s));
    }
}
