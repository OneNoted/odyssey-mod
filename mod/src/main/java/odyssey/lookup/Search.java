package odyssey.lookup;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;
import odyssey.lookup.Catalogue.*;

public final class Search {
    private static final byte EXACT = 5, START = 4, WORD = 3, INSIDE = 2, OTHER = 1;
    private static final class Term {
        final String text;
        int[] postings = new int[4];
        int size;

        Term(String text) { this.text = text; }

        void add(int value) {
            if (size == postings.length) postings = Arrays.copyOf(postings, size * 2);
            postings[size++] = value;
        }
    }

    private final Catalogue catalogue;
    private final int[] order, candidates;
    private final byte[] rank, hits, best;
    private final boolean[] both;
    private final int[] counts = new int[EXACT + 1];
    private final Term[] words, filters, stats, sources, sets;
    private final Term[][] letters = new Term[128][];
    private final byte[][] singles = new byte[128][];
    private final Map<Set<Kind>, int[]> shelves = new ConcurrentHashMap<>();
    private String query = "";
    private int[] marks;
    private int start, end, stop, marked, lower, upper;

    public Search(Catalogue c) {
        catalogue = c;
        order = IntStream.range(0, c.size()).boxed().sorted(Comparator.comparing(c::tier)
            .thenComparingInt(c::level).reversed()).mapToInt(Integer::intValue).toArray();
        candidates = new int[c.size()];
        rank = new byte[c.size()];
        hits = new byte[c.size()];
        best = new byte[c.size()];
        both = new boolean[c.size()];
        var names = new HashMap<String, Term>();
        var types = new HashMap<String, Term>();
        var ids = new HashMap<String, Term>();
        var places = new HashMap<String, Term>();
        var groups = new HashMap<String, Term>();
        for (int id = 0; id < c.size(); id++) {
            Entry e = c.entry(id);
            index(names, e.name(), id, START);
            term(types, e.kind().name()).add(id);
            if (e.tier() != Tier.NONE) term(types, e.tier().name()).add(id);
            if (!e.sub().isEmpty()) term(types, e.sub()).add(id);
            Details d = e.details();
            if (!d.set().isEmpty()) term(groups, d.set()).add(id);
            Source last = null;
            for (Source s : d.sources()) {
                if (s.name().equals(e.name())) continue;
                if (last == null || !last.name().equals(s.name())) term(places, s.name()).add(id);
                last = s;
            }
            if (e.kind() == Kind.INGREDIENT || e.kind() == Kind.RECIPE) {
                for (String skill : d.needs()) if (!skill.isEmpty() && Character.isLetter(skill.charAt(0)) && !skill.startsWith("Level "))
                    index(names, skill, id, OTHER);
            }
            for (Stat s : d.stats()) stat(ids, id, s);
            for (Stat s : d.base()) stat(ids, id, s);
        }
        filters = types.values().toArray(Term[]::new);
        stats = ids.values().toArray(Term[]::new);
        sources = places.values().toArray(Term[]::new);
        sets = groups.values().toArray(Term[]::new);
        for (Term[] terms : List.of(filters, stats, sources, sets)) {
            for (Term t : terms) for (int i = 0; i < t.size; i += terms == stats ? 3 : 1)
                index(names, t.text, t.postings[i], OTHER);
        }
        words = names.values().toArray(Term[]::new);
        var buckets = new ArrayList<List<Term>>();
        for (int i = 0; i < letters.length; i++) buckets.add(new ArrayList<>());
        for (Term word : words) {
            for (int i = 0; i < word.text.length(); i++) {
                char ch = word.text.charAt(i);
                if (ch >= letters.length || word.text.indexOf(ch) != i) continue;
                buckets.get(ch).add(word);
                if (singles[ch] == null) singles[ch] = new byte[c.size()];
                score(word, i, singles[ch]);
            }
        }
        for (int i = 0; i < letters.length; i++) letters[i] = buckets.get(i).toArray(Term[]::new);
    }

    private static Term term(Map<String, Term> map, String value) {
        return map.computeIfAbsent(value.toLowerCase(Locale.ROOT), Term::new);
    }

    private static void stat(Map<String, Term> ids, int id, Stat s) {
        Term t = term(ids, s.name());
        t.add(id);
        t.add(s.min());
        t.add(s.max());
    }

    private static void index(Map<String, Term> words, String text, int id, int weight) {
        for (int i = 0; i < text.length();) {
            int begin = i;
            while (i < text.length() && Character.isLetterOrDigit(text.charAt(i))) i++;
            if (i > begin) term(words, text.substring(begin, i)).add(id * 8 + weight);
            if (weight == START) weight = WORD;
            i++;
        }
    }

    int[] browse(Set<Kind> kinds) { return shelves.computeIfAbsent(kinds, this::shelf); }

    private int[] shelf(Set<Kind> kinds) {
        int[] next = new int[Kind.values().length + 1];
        for (int id : order) if (kinds.contains(catalogue.kind(id))) next[catalogue.kind(id).ordinal() + 1]++;
        for (int kind = 1; kind < next.length; kind++) next[kind] += next[kind - 1];
        int[] out = new int[next[next.length - 1]];
        for (int id : order) if (kinds.contains(catalogue.kind(id))) out[next[catalogue.kind(id).ordinal()]++] = id;
        return out;
    }

    public int run(String query, int[] out) {
        this.query = query;
        int n = find(false, null);
        if (n == 0 && query.length() >= 5) n = find(true, null);
        Arrays.fill(counts, 0);
        for (int i = 0; i < n; i++) {
            int id = candidates[i];
            if (!query.isEmpty() && rank[id] >= WORD && catalogue.name(id).regionMatches(true, 0, query, 0, query.length()))
                rank[id] = catalogue.name(id).length() == query.length() ? EXACT : START;
            counts[rank[id]]++;
        }
        int total = 0;
        for (int r = EXACT; r > 0; r--) {
            int count = counts[r];
            counts[r] = total;
            total += count;
        }
        for (int i = 0; i < n; i++) {
            int id = candidates[i], at = counts[rank[id]]++;
            if (at < out.length) out[at] = id;
        }
        return Math.min(n, out.length);
    }

    public List<String> understood() {
        var labels = new ArrayList<String>();
        find(false, labels);
        return labels;
    }

    public int[] known(String text) {
        String before = query;
        query = text;
        marks = new int[text.length() * 2 + 2];
        marked = 0;
        find(false, new ArrayList<>());
        int[] out = Arrays.copyOf(marks, marked);
        marks = null;
        query = before;
        return out;
    }

    private void mark(int from, int to) {
        if (marks == null) return;
        marks[marked++] = from;
        marks[marked++] = to;
    }

    private int find(boolean fuzzy, List<String> labels) {
        stop = bar(0);
        if (stop == query.length()) return all(0, fuzzy, labels);
        boolean any = false;
        Arrays.fill(best, (byte) 0);
        for (int from = 0; from <= query.length(); from = stop + 1) {
            stop = bar(from);
            if (!blank(from)) {
                int before = labels == null ? 0 : labels.size(), n = all(from, fuzzy, labels);
                any = true;
                if (labels != null && before > 0 && labels.size() > before) labels.set(before, "or " + labels.get(before));
                for (int i = 0; i < n && labels == null; i++) best[candidates[i]] = (byte) Math.max(best[candidates[i]], rank[candidates[i]]);
            }
            if (stop < query.length()) mark(stop, stop + 1);
        }
        int n = 0;
        for (int id : order) if (!any || best[id] > 0) {
            rank[id] = any ? best[id] : START;
            candidates[n++] = id;
        }
        return n;
    }

    private int bar(int from) {
        boolean quoted = false;
        for (int at = from; at < query.length(); at++) {
            char ch = query.charAt(at);
            if (ch == '"') quoted = !quoted && (at == from || " -|".indexOf(query.charAt(at - 1)) >= 0);
            else if (ch == '|' && !quoted) return at;
        }
        return query.length();
    }

    private boolean blank(int from) {
        while (from < stop && Character.isWhitespace(query.charAt(from))) from++;
        return from == stop;
    }

    private int all(int from, boolean fuzzy, List<String> labels) {
        int n = order.length;
        System.arraycopy(order, 0, candidates, 0, n);
        Arrays.fill(rank, START);
        for (start = from; start < stop; start = end) {
            while (start < stop && Character.isWhitespace(query.charAt(start))) start++;
            if (start == stop) break;
            int begin = start;
            boolean without = query.charAt(start) == '-';
            if (without) start++;
            end = start;
            if (start < stop && query.charAt(start) == '"') {
                int close = query.indexOf('"', start + 1);
                boolean open = close < 0 || close >= stop;
                if (open) close = stop;
                end = open ? stop : close + 1;
                if (close == start + 1) continue;
                mark(begin, end);
                if (labels != null) {
                    if (without) labels.add("Without " + query.substring(start + 1, close).strip());
                    continue;
                }
                Arrays.fill(hits, (byte) 0);
                phrase(n, start + 1, close, open);
                n = keep(n, without);
                continue;
            }
            while (end < stop && !Character.isWhitespace(query.charAt(end))) end++;
            if (end == start) continue;
            Arrays.fill(hits, (byte) 0);
            if (filter(labels)) {
                mark(begin, end);
                if (labels == null) n = keep(n, without);
                else if (without) labels.set(labels.size() - 1, "Without " + labels.getLast().toLowerCase(Locale.ROOT));
            } else if (labels != null) {
                if (!without) continue;
                mark(begin, end);
                labels.add("Without " + query.substring(start, end));
            } else n = words(n, fuzzy, without);
            if (n == 0 && labels == null) break;
        }
        return n;
    }

    private int words(int n, boolean fuzzy, boolean without) {
        boolean any = false;
        if (without) Arrays.fill(both, true);
        while (start < end) {
            int first = start;
            while (start < end && Character.isLetterOrDigit(query.charAt(start))) start++;
            if (start > first) {
                word(first, start, fuzzy && !without);
                any = true;
                if (without) for (int i = 0; i < n; i++) both[candidates[i]] &= hits[candidates[i]] != 0;
                else n = keep(n, false);
                Arrays.fill(hits, (byte) 0);
            }
            start++;
        }
        if (!without || !any) return n;
        for (int i = 0; i < n; i++) hits[candidates[i]] = (byte) (both[candidates[i]] ? 1 : 0);
        return keep(n, true);
    }

    private void phrase(int n, int first, int limit, boolean open) {
        while (first < limit && Character.isWhitespace(query.charAt(first))) first++;
        while (limit > first && Character.isWhitespace(query.charAt(limit - 1))) limit--;
        for (int i = 0; i < n; i++) {
            String name = catalogue.name(candidates[i]);
            for (int at = 0; at + limit - first <= name.length(); at++) {
                if (at > 0 && Character.isLetterOrDigit(name.charAt(at - 1)) || !name.regionMatches(true, at, query, first, limit - first)) continue;
                int after = at + limit - first;
                if (!open && after < name.length() && Character.isLetterOrDigit(name.charAt(after))) continue;
                hits[candidates[i]] = at == 0 ? START : WORD;
                break;
            }
        }
    }

    private int keep(int n, boolean without) {
        int kept = 0;
        for (int i = 0; i < n; i++) {
            int id = candidates[i];
            if (hits[id] == 0 != without) continue;
            if (!without && hits[id] < rank[id]) rank[id] = hits[id];
            candidates[kept++] = id;
        }
        return kept;
    }

    private boolean matches(String s, int at) {
        return at + s.length() <= end && query.regionMatches(true, at, s, 0, s.length());
    }

    private boolean filter(List<String> labels) {
        int length = end - start;
        if (matches("level", start) || matches("lvl", start)) {
            int at = start + (matches("lvl", start) ? 3 : 5);
            int oldEnd = end;
            if (at == end) {
                while (at < stop && Character.isWhitespace(query.charAt(at))) at++;
                end = at;
                while (end < stop && !Character.isWhitespace(query.charAt(end))) end++;
            }
            if (range(at)) {
                if (labels != null) labels.add("Level " + description());
                else for (int id = 0; id < hits.length; id++)
                    if (catalogue.level(id) >= lower && catalogue.level(id) <= upper) hits[id] = START;
                return true;
            }
            end = oldEnd;
        }
        if (query.charAt(start) == '#') {
            for (Term t : stats) {
                int at = start + 1;
                for (int i = 0; i < t.text.length(); i++) {
                    char ch = t.text.charAt(i);
                    if (ch == ' ') continue;
                    if (at == end || Character.toLowerCase(query.charAt(at)) != ch) { at = -1; break; }
                    at++;
                }
                if (at < 0 || (at < end && !range(at))) continue;
                if (labels != null) labels.add(title(t.text) + (at == end ? "" : " " + description()));
                else for (int i = 0; i < t.size; i += 3)
                    if (at == end || (t.postings[i + 1] <= upper && t.postings[i + 2] >= lower)) hits[t.postings[i]] = START;
                return true;
            }
        }
        boolean source = query.charAt(start) == '@', set = matches("set:", start);
        int prefix = source ? 1 : set ? 4 : 0;
        if (length <= prefix) return false;
        boolean found = false;
        for (Term t : source ? sources : set ? sets : filters) {
            if (prefix == 0 ? t.text.length() != length || !matches(t.text, start)
                    : position(t.text, start + prefix, end) < 0) continue;
            if (!found && labels != null) labels.add(prefix == 0 ? title(t.text)
                : (source ? "From " : "Set ") + title(query.substring(start + prefix, end)));
            found = true;
            for (int i = 0; i < t.size; i++) hits[t.postings[i]] = START;
        }
        return found;
    }

    private static String title(String s) { return Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    private String description() {
        if (lower == Integer.MIN_VALUE) return "under " + (upper + 1);
        if (upper == Integer.MAX_VALUE) return "over " + (lower - 1);
        return lower == upper ? String.valueOf(lower) : lower + "-" + upper;
    }

    private boolean range(int at) {
        if (at >= end) return false;
        char op = query.charAt(at);
        if (op == '<' || op == '>' || op == '=' || op == ':') at++;
        boolean inclusive = at < end && query.charAt(at) == '=';
        if (inclusive) at++;
        int dash = query.indexOf('-', at + 1);
        if (dash < 0 || dash >= end) dash = end;
        int a = number(at, dash), b = dash == end ? a : number(dash + 1, end);
        if (a == Integer.MIN_VALUE || b == Integer.MIN_VALUE) return false;
        lower = op == '<' ? Integer.MIN_VALUE : a + (op == '>' && !inclusive ? 1 : 0);
        upper = op == '>' ? Integer.MAX_VALUE : b - (op == '<' && !inclusive ? 1 : 0);
        return true;
    }

    private int number(int at, int limit) {
        boolean negative = at < limit && query.charAt(at) == '-';
        if (negative) at++;
        if (at >= limit || limit - at > 9) return Integer.MIN_VALUE;
        int value = 0;
        while (at < limit) {
            int digit = query.charAt(at++) - '0';
            if (digit < 0 || digit > 9) return Integer.MIN_VALUE;
            value = value * 10 + digit;
        }
        return negative ? -value : value;
    }

    private int position(String text, int first, int limit) {
        int length = limit - first;
        char ch = Character.toLowerCase(query.charAt(first));
        for (int at = text.indexOf(ch); at >= 0 && at + length <= text.length(); at = text.indexOf(ch, at + 1))
            if (length == 1 || query.regionMatches(true, first, text, at, length)) return at;
        return -1;
    }

    private void word(int first, int limit, boolean fuzzy) {
        char ch = Character.toLowerCase(query.charAt(first));
        if (limit == first + 1 && ch < letters.length) {
            if (singles[ch] != null) System.arraycopy(singles[ch], 0, hits, 0, hits.length);
            return;
        }
        Term[] possible = words;
        if (!fuzzy || limit - first < 5) {
            for (int i = first; i < limit; i++) {
                char c = Character.toLowerCase(query.charAt(i));
                if (c < letters.length && letters[c].length < possible.length) possible = letters[c];
            }
        }
        for (Term t : possible) {
            int pos = position(t.text, first, limit);
            if (pos < 0 && !(fuzzy && limit - first >= 5 && typo(t.text, first, limit))) continue;
            score(t, pos, hits);
        }
    }

    private static void score(Term t, int pos, byte[] hits) {
        for (int i = 0; i < t.size; i++) {
            int p = t.postings[i], id = p >>> 3, score = p & 7;
            if (pos != 0 && score > OTHER) score = INSIDE;
            if (score > hits[id]) hits[id] = (byte) score;
        }
    }

    private boolean typo(String s, int first, int limit) {
        int delta = s.length() - (limit - first);
        if (Math.abs(delta) > 1) return false;
        int i = 0;
        while (i < s.length() && first + i < limit && s.charAt(i) == Character.toLowerCase(query.charAt(first + i))) i++;
        int q = first + i + (delta > 0 ? 0 : 1);
        return q >= limit || query.regionMatches(true, q, s, i + (delta < 0 ? 0 : 1), limit - q)
            || delta == 0 && q < limit && s.charAt(i) == Character.toLowerCase(query.charAt(q))
                && s.charAt(i + 1) == Character.toLowerCase(query.charAt(q - 1))
                && query.regionMatches(true, q + 1, s, i + 2, limit - q - 1);
    }
}
