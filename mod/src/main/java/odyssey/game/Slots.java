package odyssey.game;

import com.google.common.collect.Ordering;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import odyssey.lookup.Library;
import odyssey.lookup.Names;
import odyssey.platform.Client;
import odyssey.settings.Settings;
import odyssey.sidebar.Box;
import odyssey.sidebar.Chest;

final class Slots implements Chest {
    private static final boolean WYNNTILS = FabricLoader.getInstance().isModLoaded("wynntils");
    private static final int COUNTS = 30, SQUARE = 32, CLOCK = 36, TABS = 28, BOOK = 181, PAGE = 166;
    private final AbstractContainerScreen<?> screen;
    private final int[] frame = new int[4], before = new int[4];
    private final List<Box> taken = new ArrayList<>();
    private ItemStack[] stacks = {};
    private int[] items = {}, counts = {};
    private String[] texts = {};
    private Library.Snapshot known;
    private int version, spread;

    Slots(AbstractContainerScreen<?> screen) { this.screen = screen; }

    boolean look(boolean contents) {
        if (!Client.frame(screen, frame)) return false;
        int now = spread();
        if (now != spread || !Arrays.equals(frame, before)) {
            spread = now;
            System.arraycopy(frame, 0, before, 0, 4);
            measure();
            version++;
        }
        if (contents) read();
        return true;
    }

    static List<Box> body(AbstractContainerScreen<?> screen) {
        int[] at = new int[4];
        if (!Client.frame(screen, at)) return List.of();
        int tabs = screen instanceof CreativeModeInventoryScreen ? TABS : 0;
        Box box = new Box(at[0], at[1] - tabs, at[2], at[3] + 2 * tabs);
        boolean book = screen instanceof AbstractRecipeBookScreen<?> && at[0] != (screen.width - at[2]) / 2;
        return book ? List.of(box, new Box(at[0] - BOOK, (screen.height - PAGE) / 2, BOOK, PAGE)) : List.of(box);
    }

    private int spread() {
        int sum = Minecraft.getInstance().player == null || !screen.showsActiveEffects() ? 0 : Minecraft.getInstance().player.getActiveEffects().stream().mapToInt(effect -> effect.getEffect().hashCode() * 31 + effect.getAmplifier() + 1).sum();
        List<AbstractWidget> widgets = Client.widgets(screen);
        for (int i = 0; i < widgets.size(); i++) {
            AbstractWidget widget = widgets.get(i);
            sum = sum * 31 + (Client.visible(widget) ? widget.getX() * 7 + widget.getY() * 13 + widget.getWidth() * 17 + widget.getHeight() : 1);
        }
        return sum;
    }

    private void measure() {
        taken.clear();
        Box container = container();
        for (AbstractWidget widget : Client.widgets(screen)) {
            if (!Client.visible(widget) || widget.getWidth() * widget.getHeight() > screen.width * screen.height / 2) continue;
            taken.add(new Box(widget.getX() - 2, widget.getY() - 2, widget.getWidth() + 4, widget.getHeight() + 4));
        }
        if (frame[0] != (screen.width - frame[2]) / 2) taken.add(new Box(0, 0, container.x(), screen.height));
        if (WYNNTILS) taken.add(new Box(container.x() - COUNTS, 0, COUNTS, screen.height));
        effects(container);
    }

    private void effects(Box container) {
        int x = container.right() + 2, room = screen.width - x, y = container.y();
        if (Minecraft.getInstance().player == null || !screen.showsActiveEffects() || room < SQUARE) return;
        List<MobEffectInstance> all = Ordering.natural().sortedCopy(Minecraft.getInstance().player.getActiveEffects());
        int step = all.size() > 5 ? 132 / (all.size() - 1) : SQUARE + 1;
        for (MobEffectInstance effect : all) {
            String level = effect.getAmplifier() > 0 && effect.getAmplifier() < 10 ? " " + Component.translatable("enchantment.level." + (effect.getAmplifier() + 1)).getString() : "";
            int text = Math.max(Minecraft.getInstance().font.width(effect.getEffect().value().getDisplayName().getString() + level), CLOCK);
            taken.add(new Box(x, y, room < 120 ? SQUARE : Math.min(room - 7, SQUARE + text + 7), SQUARE));
            y += step;
        }
    }

    private void read() {
        List<Slot> slots = screen.getMenu().slots;
        boolean all = stacks.length != slots.size() || known != Library.snapshot(), changed = all;
        if (all) {
            known = Library.snapshot();
            stacks = new ItemStack[slots.size()];
            items = new int[slots.size()];
            counts = new int[slots.size()];
            texts = new String[slots.size()];
        }
        for (int i = 0; i < stacks.length; i++) {
            Slot slot = slots.get(i);
            ItemStack stack = slot.isActive() ? slot.getItem() : ItemStack.EMPTY;
            if (stack == stacks[i] && stack.getCount() == counts[i]) continue;
            changed = true;
            if (stack != stacks[i]) {
                texts[i] = stack.isEmpty() ? "" : stack.getHoverName().getString();
                items[i] = stack.isEmpty() ? EMPTY : Library.find(texts[i]);
            }
            stacks[i] = stack;
            counts[i] = stack.getCount();
        }
        if (changed) version++;
    }

    @Override
    public Box container() { return new Box(frame[0], frame[1], frame[2], frame[3]); }

    @Override
    public List<Box> taken() { return taken; }

    @Override
    public void copy(String text) { Minecraft.getInstance().keyboardHandler.setClipboard(text); }

    @Override
    public int version() { return version; }

    @Override
    public int slots() { return stacks.length; }

    @Override
    public int x(int slot) { return frame[0] + screen.getMenu().slots.get(slot).x; }

    @Override
    public int y(int slot) { return frame[1] + screen.getMenu().slots.get(slot).y; }

    @Override
    public int item(int slot) { return items[slot]; }

    @Override
    public String text(int slot) { return texts[slot]; }

    @Override
    public int carried(int id) {
        int sum = 0;
        for (int i = 0; i < stacks.length; i++) if (items[i] == id && items[i] != Names.UNKNOWN && screen.getMenu().slots.get(i).container instanceof Inventory) sum += counts[i];
        return sum;
    }

    @Override
    public void open(int id, boolean uses) {
        if (Settings.LOOKUP.get()) Commands.explain(screen, id, uses);
    }
}
