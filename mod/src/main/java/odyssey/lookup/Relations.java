package odyssey.lookup;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import odyssey.lookup.Catalogue.*;

public final class Relations {
    private static final int[] EMPTY = {};
    private final int[][] from, uses, together, rivals;
    private final Map<Kind, Map<String, Integer>> best = new EnumMap<>(Kind.class);

    public int[] from(int id) { return from[id]; }
    public int[] uses(int id) { return uses[id]; }
    public int[] together(int id) { return together[id]; }
    public int[] rivals(int id) { return rivals[id]; }
    public int best(Kind kind, Stat stat) { return best.getOrDefault(kind, Map.of()).getOrDefault(scale(stat), 1); }
    private static String scale(Stat stat) { return stat.percent() ? stat.name() + "%" : stat.name(); }

    public Relations(Catalogue c) {
        from = table(c.size());
        uses = table(c.size());
        together = table(c.size());
        rivals = table(c.size());
        var locations = new HashMap<String, Integer>();
        var equipment = new HashMap<String, Integer>();
        var recipes = new HashMap<String, List<Integer>>();
        var sets = new HashMap<String, List<Integer>>();
        var slots = new HashMap<String, List<Integer>>();
        for (int id = 0; id < c.size(); id++) {
            Entry e = c.entry(id);
            for (Stat s : e.details().stats()) best.computeIfAbsent(e.kind(), k -> new HashMap<>()).merge(scale(s), Math.max(Math.abs(s.min()), Math.abs(s.max())), Math::max);
            if (!e.details().set().isEmpty()) group(sets, e.details().set(), id);
            switch (e.kind()) {
                case PLACE, EVENT -> locations.put(e.name() + "/" + e.sub(), id);
                case TERRITORY -> locations.put(e.name() + "/Territory", id);
                case MATERIAL -> {
                    locations.put(e.key() + "/Material", id);
                    locations.put(e.name() + "/Material", id);
                }
                case RECIPE -> group(recipes, e.key(), id);
                default -> {
                    equipment.put(e.name(), id);
                    if (e.kind() != Kind.INGREDIENT) group(slots, e.kind() + "/" + e.sub(), id);
                }
            }
        }
        int[] compatible = new int[c.size()];
        for (int id = 0; id < c.size(); id++) {
            Entry e = c.entry(id);
            if (e.kind() == Kind.EVENT) {
                for (String reward : e.details().notes()) link(equipment.get(reward), id);
            } else if (e.kind() != Kind.PLACE && e.kind() != Kind.TERRITORY) {
                for (Source s : e.details().sources())
                    link(id, locations.get(s.name() + "/" + s.type()));
            }
            if (e.kind() == Kind.INGREDIENT) {
                int count = 0;
                for (String skill : new LinkedHashSet<>(e.details().needs())) {
                    for (int recipe : recipes.getOrDefault(skill, List.of()))
                        if (c.entry(recipe).maximum() >= e.level()) compatible[count++] = recipe;
                }
                uses[id] = Arrays.copyOf(compatible, count);
            }
        }
        for (var set : sets.values()) for (int id : set)
            together[id] = set.stream().mapToInt(Integer::intValue).filter(other -> other != id).toArray();
        for (var slot : slots.values()) {
            slot.sort(Comparator.comparingInt(c::level));
            for (int i = 0; i < slot.size(); i++) {
                int id = slot.get(i), low = i - 1, high = i + 1;
                int[] best = new int[12];
                int n = 0;
                while (n < best.length) {
                    int left = low < 0 ? Integer.MAX_VALUE : c.level(id) - c.level(slot.get(low));
                    int right = high == slot.size() ? Integer.MAX_VALUE : c.level(slot.get(high)) - c.level(id);
                    if (Math.min(left, right) > 10) break;
                    best[n++] = slot.get(left < right ? low-- : high++);
                }
                rivals[id] = Arrays.copyOf(best, n);
            }
        }
    }

    private static int[][] table(int size) {
        int[][] table = new int[size][];
        Arrays.fill(table, EMPTY);
        return table;
    }

    private static void group(Map<String, List<Integer>> groups, String key, int id) {
        groups.computeIfAbsent(key, k -> new ArrayList<>()).add(id);
    }

    private void link(Integer id, Integer source) {
        if (id == null || source == null) return;
        for (int existing : from[id]) if (existing == source) return;
        from[id] = append(from[id], source);
        uses[source] = append(uses[source], id);
    }

    private static int[] append(int[] ids, int value) {
        int[] next = Arrays.copyOf(ids, ids.length + 1);
        next[ids.length] = value;
        return next;
    }
}
