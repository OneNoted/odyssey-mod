package odyssey.ui;

import java.util.ArrayList;
import java.util.List;

public final class Told {
    private Told() {}

    public static String of(Ui ui) {
        List<String> out = new ArrayList<>();
        if (ui.window() != null) walk(ui.window(), out);
        return String.join("|", out);
    }

    private static void walk(Node node, List<String> out) {
        for (String one : new String[] {node.text(), node.label, node.value, node.key}) if (one != null && !one.isEmpty()) out.add(one);
        for (Node kid : node.kids) walk(kid, out);
    }
}
