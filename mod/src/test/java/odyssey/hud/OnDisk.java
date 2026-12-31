package odyssey.hud;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

final class OnDisk {
    private static final List<Hud> OPEN = new ArrayList<>();

    private OnDisk() {}

    static Hud open(Path file) {
        Hud hud = new Hud(new Keeper(file, problem -> { throw new AssertionError(problem); }));
        OPEN.add(hud);
        return hud;
    }

    static void close() {
        Goals.listen(() -> {});
        Tracked.listen(on -> {});
        List<Hud> all = List.copyOf(OPEN);
        OPEN.clear();
        all.forEach(Hud::flush);
    }
}
