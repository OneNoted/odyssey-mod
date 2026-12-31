package odyssey.ui;

public final class Spans {
    private Spans() {}

    public static int[] of(Ui ui) {
        int[] out = {-1, -1, -1};
        walk(ui.window(), out);
        return out;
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
