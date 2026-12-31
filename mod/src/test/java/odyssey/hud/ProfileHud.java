package odyssey.hud;

import java.util.List;

public final class ProfileHud {
    private ProfileHud() {}

    public static void edit(Hud hud, int index) {
        hud.slot(index);
        hud.set(hud.layout().with(1, new Place(0, 0, index + 10, 5, 100, true)));
        hud.save();
        if (index == 0) Goals.toggle(new Goals.Goal("Boots", List.of(new Goals.Need("Oak", 10))));
        hud.flush();
    }

    public static void verify(Hud hud) {
        if (hud.slot() != 1 || !Goals.has("Boots")) throw new AssertionError("Lost slot or goal");
        for (int i = 0; i < 2; i++) {
            hud.slot(i);
            if (hud.layout().get(1).x() != i + 10) throw new AssertionError("Lost layout " + i);
        }
        hud.flush();
    }
}
