package odyssey.preview;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import odyssey.home.HomeView;
import odyssey.home.PictureView;
import odyssey.level.LevelView;
import odyssey.level.Progress;
import odyssey.net.Asks;
import odyssey.net.Standing;
import odyssey.preview.Preview.Stage;
import odyssey.shop.ShopView;
import odyssey.ui.Key;
import odyssey.ui.Ui;

public final class HomeScenes {
    public static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-28T20:00:00Z"), ZoneOffset.UTC);
    static final Map<String, Consumer<Stage>> ALL = new LinkedHashMap<>();

    static {
        ALL.put("home", stage -> home(stage, () -> Folk.gather(12, 4)));
        ALL.put("home-early", stage -> {
            stage.living = false;
            home(stage, () -> Folk.gather(12, 4));
        });
        ALL.put("home-shared", stage -> home(stage, Folk::shared));
        ALL.put("home-levelless", stage -> home(stage, () -> Folk.without(false, true, true, true)));
        ALL.put("home-unlinked", stage -> home(stage, () -> Folk.outside("unlinked", "https://discord.gg/example", null)));
        ALL.put("home-unlinked-bare", stage -> home(stage, () -> Folk.outside("unlinked", null, null)));
        ALL.put("home-none", stage -> home(stage, () -> Folk.outside("none", null, null)));
        ALL.put("home-ended", stage -> home(stage, () -> Folk.outside("none", null, "Your guest pass ended. Ask for a new one in Discord.")));
        for (Standing where : Standing.values()) if (where != Standing.CONNECTED && where != Standing.NOT_LINKED && where != Standing.NOT_INVITED)
            ALL.put("home-" + where.name().toLowerCase(java.util.Locale.ROOT), stage -> home(stage, () -> Folk.nowhere(where)));
        ALL.put("home-uninvited", stage -> home(stage, () -> Folk.outside("none", Folk.ME, null, null)));
        ALL.put("home-old", stage -> home(stage, () -> Folk.before(Standing.UNREACHABLE, () -> Folk.gather(12, 4))));
        ALL.put("level-unreachable", stage -> page(stage, "Level", () -> Folk.nowhere(Standing.UNREACHABLE)));
        ALL.put("level-later", stage -> page(stage, "Level", () -> Folk.without(false, true, true, true)));
        ALL.put("level-old", stage -> page(stage, "Level", () -> Folk.before(Standing.UNREACHABLE, () -> Folk.gather(12, 4))));
        ALL.put("shop-unreachable", stage -> page(stage, "Shop", () -> Folk.nowhere(Standing.UNREACHABLE)));
        ALL.put("shop-later", stage -> page(stage, "Shop", () -> Folk.without(true, false, true, false)));
        ALL.put("shop-old", stage -> page(stage, "Shop", () -> Folk.before(Standing.UNREACHABLE, () -> Folk.gather(12, 4))));
        ALL.put("home-one", stage -> home(stage, () -> Folk.gather(0, 0)));
        ALL.put("home-many", stage -> home(stage, () -> Folk.gather(60, 10)));
        ALL.put("home-person", stage -> person(home(stage, () -> Folk.gather(12, 4))));
        ALL.put("home-find", stage -> {
            home(stage, () -> Folk.gather(150, 10));
            stage.ui.type("ostr");
            stage.frame(.4f);
        });
        ALL.put("home-guest", stage -> home(stage, Folk::guest));
        ALL.put("home-visitor-many", stage -> home(stage, () -> Folk.visitor(true, 40)));
        ALL.put("home-visitor-person", stage -> person(home(stage, () -> Folk.visitor(true))));
        for (boolean levels : new boolean[] {true, false}) for (String page : new String[] {"Home", "Level", "Shop"})
            ALL.put(page.toLowerCase(java.util.Locale.ROOT) + (levels ? "-visitor" : "-visitor-launch"), stage -> page(stage, page, () -> Folk.visitor(levels)));
        ALL.put("home-guest-leak", stage -> home(stage, Folk::leak));
        ALL.put("home-bare", stage -> home(stage, Folk::bare));
        ALL.put("home-elsewhere", stage -> home(stage, Folk::elsewhere));
        ALL.put("shop", stage -> shop(stage, new Folk.Desk()).click(370, 60));
        ALL.put("shop-sure", stage -> {
            shop(stage, new Folk.Desk()).click(370, 60);
            stage.click(82, 184);
        });
        ALL.put("shop-refused", stage -> refused(stage));
        ALL.put("shop-dear", stage -> shop(stage, new Folk.Desk()).click(370, 130));
        ALL.put("shop-stubborn", stage -> {
            shop(stage, new Folk.Desk()).click(370, 130);
            for (int i = 0; i < 6; i++) stage.press("Buy");
        });
        ALL.put("shop-more", stage -> {
            shop(stage, new Folk.Desk()).point(300, 100);
            stage.ui.wheel(-1);
            stage.frame(.4f);
        });
        ALL.put("picture", stage -> picture(stage, PictureView.State.READY));
        ALL.put("picture-narrow", stage -> picture(stage, PictureView.State.READY, 40, 400));
        ALL.put("picture-wide", stage -> picture(stage, PictureView.State.READY, 640, 60));
        ALL.put("picture-tiny", stage -> picture(stage, PictureView.State.READY, 9, 7));
        ALL.put("picture-huge", stage -> picture(stage, PictureView.State.READY, 3000, 2600));
        ALL.put("picture-lost", stage -> {
            lost = true;
            picture(stage, PictureView.State.READY, 640, 400);
            stage.keys(Key.TAB, Key.TAB, Key.TAB, Key.TAB, Key.ENTER);
            lost = false;
        });
        ALL.put("picture-loading", stage -> picture(stage, PictureView.State.LOADING));
        ALL.put("picture-failed", stage -> picture(stage, PictureView.State.FAILED));
    }

    private HomeScenes() {}

    private static boolean lost;

    public static void play(String scene, Stage stage) { ALL.get(scene).accept(stage); }

    private static void person(Stage stage) { if (stage.ui.wide() >= 432) stage.press("Bartholomew of the Seventeen Quiet Lanterns"); }

    private static void tabs(Stage stage, Asks asks) {
        Map<String, Supplier<Ui.View>> tabs = new LinkedHashMap<>();
        tabs.put("Home", () -> new HomeView(Folk.FACES, CLOCK, Folk.DOOR));
        tabs.put("Level", () -> new LevelView(() -> Progress.of(Folk.DOOR.now().data().me()), Folk.DOOR));
        tabs.put("Shop", () -> new ShopView(Folk.FACES, asks, () -> {}, Folk.DOOR));
        for (String name : new String[] {"Lookup", "Map", "Settings"}) tabs.put(name, tabs.get("Home"));
        stage.ui.tabs(tabs);
    }

    public static Stage home(Stage stage, Runnable data) {
        data.run();
        tabs(stage, new Folk.Desk());
        stage.ui.open(new HomeView(Folk.FACES, CLOCK, Folk.DOOR), 0);
        stage.frame(0);
        return stage;
    }

    public static Stage page(Stage stage, String name, Runnable data) {
        data.run();
        tabs(stage, new Folk.Desk());
        stage.ui.open(stage.ui.tabs().get(name).get(), 0);
        stage.frame(0);
        return stage;
    }

    public static Stage shop(Stage stage, Asks asks) {
        Folk.gather(12, 4);
        tabs(stage, asks);
        stage.ui.open(new ShopView(Folk.FACES, asks, () -> {}, Folk.DOOR), 0);
        stage.frame(0);
        return stage;
    }

    public static Folk.Desk refused(Stage stage) {
        Folk.Desk desk = new Folk.Desk();
        shop(stage, desk).click(370, 60);
        stage.click(82, 184);
        stage.click(60, 184);
        desk.answer("too_expensive");
        stage.frame(.5f);
        return desk;
    }

    private static void picture(Stage stage, PictureView.State state) { picture(stage, state, 640, 400); }

    public static void picture(Stage stage, PictureView.State state, int wide, int tall) {
        Folk.gather(12, 4);
        stage.ui.calm();
        stage.ui.open(new PictureView(new PictureView.Source() {
            @Override
            public PictureView.State state() { return state; }
            @Override
            public int[] size() { return new int[] {wide, tall}; }
            @Override
            public void open() {}
            @Override
            public int frame() { return 0; }
            @Override
            public int[] corner(int frame) { return new int[2]; }
            @Override
            public void save(java.util.function.Consumer<Boolean> saved) { saved.accept(!lost); }
            @Override
            public void again() {}
            @Override
            public void close() { stage.closed = true; }
            @Override
            public String link() { return "https://cdn.discordapp.com/attachments/1/2/cat.png"; }
        }, Folk.FACES, "900000000000000211", null, null), 0);
        stage.frame(0);
    }
}
