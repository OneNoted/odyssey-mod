package odyssey.ui;

public final class Spans {
    private Spans() {}

    public static int[] of(Ui ui) {
        int[] out = {-1, -1, -1};
        walk(ui.window(), out);
        return out;
    }

    public static int[] of(Ui ui, String name) {
        Node node = find(ui.window(), name);
        if (node == null) throw new AssertionError("Nothing is called " + name);
        return new int[] {node.at[0], node.at[1], node.size[0], node.size[1]};
    }

    private static Node find(Node node, String name) {
        if (name.equals(node.key) || name.equals(node.label)) return node;
        for (Node kid : node.kids) if (find(kid, name) instanceof Node found) return found;
        return null;
    }

    private static void walk(Node node, int[] out) {
        if (node.role.equals("Tab")) out[0] = Math.max(out[0], node.at[0] + node.size[0]);
        if ("query".equals(node.key)) {
            out[1] = node.at[0];
            out[2] = node.size[0];
        }
        for (Node kid : node.kids) walk(kid, out);
    }
}
