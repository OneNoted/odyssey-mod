package odyssey.ui;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

public final class Edit {
    public record Span(int from, int to) {}

    private final int limit;
    private final Consumer<String> changed;
    private String text = "", draft = "";
    private int caret, anchor, draftCaret;
    private boolean lines;
    private int[] rows = {0};
    private Function<String, List<Span>> known = text -> List.of();

    public Edit(int limit, Consumer<String> changed) {
        this.limit = limit;
        this.changed = changed;
    }

    public Edit lines() { lines = true; return this; }
    void rows(int[] starts) { rows = starts; }

    int row(int at) {
        int row = 0;
        while (row + 1 < rows.length && rows[row + 1] <= at) row++;
        return row;
    }

    public Edit known(Function<String, List<Span>> known) { this.known = known; return this; }
    List<Span> known() { return known.apply(shown()); }
    public String text() { return text; }
    public String shown() { return draft.isEmpty() ? text : text.substring(0, from()) + draft + text.substring(to()); }
    public int from() { return Math.min(caret, anchor); }
    public int to() { return Math.max(caret, anchor); }
    public int caret() { return draft.isEmpty() ? caret : from() + draftCaret; }
    public int draft() { return draft.length(); }

    public void set(String value) {
        text = value;
        rows = new int[] {0};
        caret = anchor = value.length();
        draft = "";
    }

    void draft(String value, int caret) {
        draft = value;
        draftCaret = Math.clamp(caret, 0, value.length());
    }

    void insert(String typed) {
        draft = "";
        String clean = typed.replace("\r\n", "\n").replace('\t', ' ').codePoints().filter(c -> c >= ' ' && c != 127 && c != 167 || lines && c == '\n').collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();
        int room = limit - text.length() + to() - from();
        if (clean.length() > room) clean = clean.substring(0, room > 0 && Character.isHighSurrogate(clean.charAt(room - 1)) ? room - 1 : Math.max(0, room));
        String next = text.substring(0, from()) + clean + text.substring(to());
        caret = anchor = from() + clean.length();
        apply(next);
    }

    boolean key(Key key, boolean shift, boolean word, Host host) {
        if (!draft.isEmpty()) return true;
        switch (key) {
            case LEFT -> move(!shift && caret != anchor ? from() : step(-1, word), shift);
            case RIGHT -> move(!shift && caret != anchor ? to() : step(1, word), shift);
            case HOME -> move(rows[row(caret)], shift);
            case END -> move(end(row(caret)), shift);
            case ENTER -> {
                if (!lines) return false;
                insert("\n");
            }
            case UP, DOWN -> {
                if (!lines) return false;
                int row = row(caret), next = row + (key == Key.UP ? -1 : 1);
                move(next < 0 ? 0 : next >= rows.length ? text.length() : Math.min(rows[next] + caret - rows[row], end(next)), shift);
            }
            case ALL -> {
                anchor = 0;
                caret = text.length();
            }
            case COPY, CUT -> {
                if (caret == anchor) return true;
                host.clipboard(text.substring(from(), to()));
                if (key == Key.CUT) insert("");
            }
            case PASTE -> insert(host.clipboard());
            case BACKSPACE, DELETE -> {
                if (caret == anchor) caret = step(key == Key.DELETE ? 1 : -1, word);
                if (caret != anchor) insert("");
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private int end(int row) { return row + 1 < rows.length ? rows[row + 1] - 1 : text.length(); }

    private void move(int to, boolean select) {
        to = Math.clamp(to, 0, text.length());
        caret = to > 0 && to < text.length() && Character.isSurrogatePair(text.charAt(to - 1), text.charAt(to)) ? to - 1 : to;
        if (!select) anchor = caret;
    }

    private int step(int way, boolean word) {
        int at = caret;
        do {
            if (way < 0 ? at == 0 : at == text.length()) return at;
            at = text.offsetByCodePoints(at, way);
        } while (word && at > 0 && at < text.length() && !(text.charAt(at - 1) == ' ' && text.charAt(at) != ' '));
        return at;
    }

    private void apply(String next) {
        if (next.equals(text)) return;
        text = next;
        rows = new int[] {0};
        changed.accept(next);
    }
}
