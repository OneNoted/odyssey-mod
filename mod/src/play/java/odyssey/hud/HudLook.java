package odyssey.hud;

import java.util.Arrays;
import java.util.List;
import odyssey.game.Stage;

public final class HudLook {
    private HudLook() {}

    private static HudView view() { return (HudView) Stage.hud().ui().view(); }

    public static int[] spot(String name) {
        for (Element element : view().hud().elements) if (element.name.equals(name) && view().hud().layout().get(element.code).shown()) {
            Box box = view().spot(element);
            return new int[] {box.x(), box.y(), box.w(), box.h()};
        }
        throw new AssertionError(name + " is not shown");
    }

    public static boolean snapping() { return view().dragging() && !view().guides().isEmpty(); }

    public static int percent(String name) {
        for (Element element : view().hud().elements) if (element.name.equals(name)) return view().place(element).percent();
        throw new AssertionError(name);
    }

    public static List<String> seen(int[]... places) {
        List<Box> taken = Arrays.stream(places).map(at -> new Box(at[0], at[1], at[2], at[3])).toList();
        return view().seen().stream().filter(box -> !box.hits(taken)).map(Box::toString).toList();
    }

    public static boolean shows(String name) { return view().hud().elements.stream().anyMatch(element -> element.name.equals(name) && !element.empty() && view().hud().layout().get(element.code).shown()); }
}
