package odyssey.game;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import odyssey.lookup.Catalogue.Icon;
import odyssey.platform.Sheet;
import odyssey.ui.Tray;

final class Cells implements Tray {
    private record Head(Object icon, CompletableFuture<?> skin) {}

    private static final int ACROSS = 40, WIDEST = 2560, RECENT = 2048, TURN = 2;
    private static final long LIVELY = 16_000_000;
    private final Map<Object, Integer> places = new HashMap<>();
    private final Deque<Object> asked = new ArrayDeque<>();
    private final Map<Object, Picture> moving = new HashMap<>();
    private final List<Head> heads = new ArrayList<>();
    private final ItemStackRenderState[] batch = new ItemStackRenderState[Sheet.BATCH];
    private final int[] targets = new int[Sheet.BATCH];
    private Object[] owners = {};
    private boolean[] ready = {}, missed = {};
    private long[] used = {};
    private Sheet sheet;
    private int across, cell, taken;
    private final List<Object> order = new ArrayList<>();
    private long clock, moved;
    private int turn;

    void size(int wanted) {
        if (wanted == cell) return;
        clear();
        if (sheet != null) sheet.close();
        sheet = null;
        cell = wanted;
        across = Math.min(ACROSS, WIDEST / cell);
        owners = new Object[across * across];
        ready = new boolean[owners.length];
        missed = new boolean[owners.length];
        used = new long[owners.length];
    }

    void clear() {
        places.clear();
        asked.clear();
        moving.clear();
        order.clear();
        heads.clear();
        taken = 0;
    }

    void close() {
        clear();
        if (sheet != null) sheet.close();
        sheet = null;
        cell = 0;
    }

    @Override
    public int find(Object icon) {
        if (cell == 0) return NOT_YET;
        Integer place = places.get(icon);
        if (place == null) asked.addFirst(icon);
        if (place == null) place = take(icon);
        used[place] = ++clock;
        missed[place] = !ready[place];
        return ready[place] ? place % across * cell | place / across * cell << 16 : NOT_YET;
    }

    @Override
    public int size() { return cell; }

    boolean room() { return cell > 0 && taken < owners.length; }

    boolean ahead(Object icon) {
        if (places.containsKey(icon) || !room() || icon instanceof Icon one && !one.skin().isEmpty()) return false;
        asked.addLast(icon);
        take(icon);
        return true;
    }

    private int take(Object icon) {
        int place = taken;
        if (taken < owners.length) taken++;
        else {
            place = 0;
            for (int i = 1; i < used.length; i++) if (used[i] < used[place]) place = i;
            places.remove(owners[place]);
            if (moving.remove(owners[place]) != null) order.remove(owners[place]);
        }
        owners[place] = icon;
        ready[place] = missed[place] = false;
        used[place] = 0;
        places.put(icon, place);
        return place;
    }

    boolean idle() { return asked.isEmpty(); }

    boolean work(long now, boolean seen) {
        int count = 0;
        boolean fresh = false;
        for (int i = heads.size() - 1; i >= 0; i--) if (heads.get(i).skin.isDone()) asked.addFirst(heads.remove(i).icon);
        while (count < batch.length && !asked.isEmpty()) {
            Object icon = asked.pollFirst();
            Integer place = places.get(icon);
            if (place == null) continue;
            fresh |= missed[place];
            missed[place] = false;
            batch[count] = picture(icon);
            targets[count++] = place;
            ready[place] = true;
        }
        if (seen && now - moved > LIVELY && !moving.isEmpty()) {
            for (int tried = 0, drawn = 0; tried < order.size() && drawn < TURN && count < batch.length; tried++) {
                Object icon = order.get(turn = (turn + 1) % order.size());
                Picture picture = moving.get(icon);
                Integer place = places.get(icon);
                if (picture == null || place == null || clock - used[place] > RECENT) continue;
                batch[count] = picture;
                targets[count++] = place;
                drawn++;
            }
            moved = now;
        }
        if (count == 0) return false;
        if (sheet == null) sheet = new Sheet(across, cell);
        sheet.draw(batch, targets, count);
        return fresh;
    }

    private Picture picture(Object icon) {
        ItemStack stack = Icons.stack(icon);
        Picture picture = Icons.picture(stack, false);
        if (picture.isAnimated() && moving.put(icon, picture) == null) order.add(icon);
        var owner = stack.get(DataComponents.PROFILE);
        if (owner == null) return picture;
        CompletableFuture<?> skin = Minecraft.getInstance().playerSkinRenderCache().lookup(owner);
        if (!skin.isDone()) heads.add(new Head(icon, skin));
        return picture;
    }

    String told() { return "%d of %d cells, %d moving, %d waiting, %d heads".formatted(taken, owners.length, moving.size(), asked.size(), heads.size()); }
}
