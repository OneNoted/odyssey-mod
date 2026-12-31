package odyssey.sidebar;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.ConcurrentLinkedQueue;
import odyssey.hud.Hud;
import odyssey.hud.Keeper;
import odyssey.hud.ProfileHud;
import odyssey.preview.Invented;
import odyssey.settings.Settings;

public final class ProfileGame {
    private ProfileGame() {}

    public static void main(String[] args) throws Exception {
        Path folder = Path.of(args[0]);
        int index = Integer.parseInt(args[1]);
        var errors = new ConcurrentLinkedQueue<String>();
        Settings.load(folder.resolve("prefs.json"), mod -> false, errors::add);
        var pins = new Bookmarks(folder.resolve("list.txt"), errors::add);
        var hud = new Hud(new Keeper(folder.resolve("hud.txt"), errors::add));
        hud.flush();
        var all = Invented.catalogue();
        while (!pins.arrived() && errors.isEmpty()) Thread.sleep(10);
        int[] loaded = pins.ids(all);
        if (index == 2) {
            if (Settings.SIDEBAR.get() || Settings.PING_VOLUME.get() != 30) throw new AssertionError("Lost settings");
            if (!Arrays.equals(loaded, new int[]{2, 1})) throw new AssertionError(Arrays.toString(loaded));
            ProfileHud.verify(hud);
        } else {
            if (!Arrays.equals(loaded, new int[]{0, 2})) throw new AssertionError(Arrays.toString(loaded));
            System.out.println("ready");
            if (System.in.read() < 0) throw new AssertionError();
            if (index == 0) {
                Settings.SIDEBAR.set(false);
                pins.toggle(all, 0);
                pins.toggle(all, 1);
            } else {
                Settings.PING_VOLUME.set(30);
                pins.move(1, 0);
                pins.changed();
            }
            ProfileHud.edit(hud, index);
        }
        Settings.flush();
        pins.flush();
        if (!errors.isEmpty()) throw new AssertionError(errors);
    }
}
