package odyssey.game;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;
import odyssey.lookup.Catalogue;
import odyssey.lookup.Library;
import odyssey.lookup.Tooltip;
import odyssey.lookup.Tooltip.Cell;
import odyssey.lookup.Tooltip.Line;
import odyssey.lookup.Tooltip.Part;
import odyssey.platform.Canvas;

final class Tips {
    private static final Minecraft MC = Minecraft.getInstance();
    private static final int BETWEEN = 8, NARROW = 150;
    private static final long AGAIN = 3_000_000_000L;
    private static final Map<Integer, ItemStack> MADE = new HashMap<>();
    private static boolean theirs = FabricLoader.getInstance().isModLoaded("wynntils");
    private static Library.Snapshot data;
    private static int level = -1;
    private static long asked;
    private static boolean waiting, told;

    private Tips() {}

    static void forget() {
        MADE.clear();
        waiting = false;
    }

    static void draw(Canvas canvas, int id, int x, int y) {
        try {
            canvas.tooltip(of(id), x, y);
        } catch (RuntimeException broken) {
            tell(data.catalogue(), id, broken);
            MADE.put(id, make(data.catalogue(), id, Tooltip.name(data.catalogue(), id)));
            canvas.tooltip(MADE.get(id), x, y);
        }
    }

    private static void tell(Catalogue all, int id, Throwable broken) {
        if (!told) Health.LOG.warn("The tooltip of {} can't be built, so it shows less. Others may do the same, but only this one is logged: {}", all.name(id), broken.toString());
        told = true;
    }

    static ItemStack of(int id) {
        int now = MC.player == null ? 0 : MC.player.experienceLevel;
        if (data != Library.snapshot() || level != now || waiting && System.nanoTime() - asked > AGAIN) forget();
        data = Library.snapshot();
        level = now;
        return MADE.computeIfAbsent(id, key -> {
            ItemStack stack = wynntils(data.catalogue(), key);
            return stack == null ? make(data.catalogue(), key, Tooltip.of(data.catalogue(), key, level, broken -> tell(data.catalogue(), key, broken))) : stack;
        });
    }

    private static ItemStack wynntils(Catalogue all, int id) {
        if (!theirs) return null;
        String[] way = switch (all.kind(id)) {
            case WEAPON, ARMOUR, ACCESSORY -> new String[] {"Gear", "getGearInfoFromApiName", "gear.GuideGearItemStack"};
            case TOME -> new String[] {"Rewards", "getTomeInfoFromDisplayName", "tome.GuideTomeItemStack"};
            case CHARM -> new String[] {"Rewards", "getCharmInfoFromDisplayName", "charm.GuideCharmItemStack"};
            case INGREDIENT -> new String[] {"Ingredient", "getIngredientInfoFromApiName", "ingredient.GuideIngredientItemStack"};
            default -> null;
        };
        if (way == null) return null;
        try {
            Object model = Class.forName("com.wynntils.core.components.Models").getField(way[0]).get(null);
            Object info = model.getClass().getMethod(way[1], String.class).invoke(model, way[1].endsWith("DisplayName") ? all.name(id) : all.api(id));
            if (info == null && !waiting) {
                waiting = true;
                asked = System.nanoTime();
            }
            return info == null ? null : (ItemStack) Class.forName("com.wynntils.screens.guides." + way[2]).getConstructors()[0].newInstance(info);
        } catch (InvocationTargetException | RuntimeException broken) {
            tell(all, id, broken instanceof InvocationTargetException inside ? inside.getCause() : broken);
            return null;
        } catch (ReflectiveOperationException | LinkageError changed) {
            theirs = false;
            Health.LOG.warn("Wynntils has changed, so the sidebar builds its tooltips itself: {}", changed.toString());
            return null;
        }
    }

    private static ItemStack make(Catalogue all, int id, List<Line> text) {
        ItemStack stack = Icons.stack(all.icon(id).item().isEmpty() && all.icon(id).skin().isEmpty() ? "minecraft:paper" : all.icon(id)).copy();
        List<Component> lines = lines(text);
        stack.set(DataComponents.CUSTOM_NAME, lines.getFirst());
        stack.set(DataComponents.LORE, new ItemLore(lines.subList(1, Math.min(lines.size(), ItemLore.MAX_LINES))));
        TooltipDisplay display = TooltipDisplay.DEFAULT;
        for (var part : List.of(DataComponents.POTION_CONTENTS, DataComponents.ATTRIBUTE_MODIFIERS, DataComponents.PROFILE)) display = display.withHidden(part, true);
        stack.set(DataComponents.TOOLTIP_DISPLAY, display);
        String style = Tooltip.style(all, id);
        if (!style.isEmpty()) stack.set(DataComponents.TOOLTIP_STYLE, Identifier.withDefaultNamespace(style));
        return stack;
    }

    private static List<Component> lines(List<Line> lines) {
        int wide = NARROW;
        for (Line line : lines) if (line.wrap() <= 0) wide = Math.max(wide, wide(line.left()) + (line.right().isEmpty() ? 0 : BETWEEN + wide(line.right())));
        List<Component> out = new ArrayList<>();
        for (Line line : lines) {
            if (line.wrap() > 0) {
                wrap(line, wide, out);
                continue;
            }
            MutableComponent text = Component.empty().withStyle(Style.EMPTY.withItalic(false));
            int left = wide(line.left()), at = line.centre() ? Math.max(0, (wide - (line.wrap() < 0 ? -line.wrap() : left)) / 2) : 0;
            move(text, at);
            for (Cell cell : line.left()) at += put(text, cell);
            if (!line.right().isEmpty()) {
                move(text, wide - wide(line.right()) - at);
                for (Cell cell : line.right()) put(text, cell);
            }
            out.add(text);
        }
        return out;
    }

    private static void wrap(Line line, int wide, List<Component> out) {
        Font font = MC.font;
        MutableComponent row = null;
        int at = 0;
        List<MutableComponent> rows = new ArrayList<>();
        List<Integer> widths = new ArrayList<>();
        for (Part part : line.left().getFirst().parts()) for (String word : part.font().equals("language/wynncraft") ? part.text().split("(?<= )") : new String[] {part.text()}) {
            Component next = text(part, word);
            int needs = font.width(next);
            if (row == null || at + font.width(text(part, word.stripTrailing())) > wide) {
                if (row != null) widths.add(at);
                rows.add(row = Component.empty().withStyle(Style.EMPTY.withItalic(false)));
                at = 0;
            }
            row.append(next);
            at += needs;
        }
        widths.add(at);
        for (int i = 0; i < rows.size(); i++) {
            MutableComponent text = Component.empty().withStyle(Style.EMPTY.withItalic(false));
            if (line.centre()) move(text, Math.max(0, (wide - widths.get(i)) / 2));
            out.add(text.append(rows.get(i)));
        }
    }

    private static int wide(List<Cell> cells) { return cells.stream().mapToInt(cell -> Math.max(bare(cell), cell.wide())).sum(); }

    private static int bare(Cell cell) {
        int sum = 0;
        for (Part part : cell.parts()) sum += part.back() == Tooltip.ON ? MC.font.width(text(part, part.text())) : part.back();
        return sum;
    }

    private static int put(MutableComponent out, Cell cell) {
        int bare = bare(cell), spare = Math.max(0, cell.wide() - bare), before = cell.middle() ? spare / 2 : 0;
        move(out, before);
        for (Part part : cell.parts()) {
            Component text = text(part, part.text());
            out.append(text);
            if (part.back() != Tooltip.ON) move(out, part.back() - MC.font.width(text));
        }
        move(out, spare - before);
        return bare + spare;
    }

    private static void move(MutableComponent out, int by) { if (by != 0) out.append(Component.literal(Character.toString(0xD0000 + by)).withStyle(Style.EMPTY.withFont(font("space")).withItalic(false))); }
    private static FontDescription font(String path) { return new FontDescription.Resource(Identifier.withDefaultNamespace(path)); }

    private static Component text(Part part, String text) {
        Style style = Style.EMPTY.withItalic(false).withColor(part.color());
        if (!part.shadow()) style = style.withoutShadow();
        if (!part.font().equals("language/wynncraft") || text.chars().allMatch(c -> c < 127)) return Component.literal(text).withStyle(style.withFont(font(part.font())));
        MutableComponent out = Component.empty().withStyle(style);
        for (int code : text.codePoints().toArray()) out.append(Component.literal(Character.toString(code)).withStyle(code < 127 ? style.withFont(font(part.font())) : style));
        return out;
    }
}
