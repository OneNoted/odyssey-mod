package odyssey.play;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import odyssey.Brand;
import odyssey.game.Health;
import odyssey.game.LocalChat;
import odyssey.game.Rewards;
import odyssey.game.Sky;
import odyssey.game.Stage;
import odyssey.level.Progress;
import odyssey.map.MapView;
import odyssey.net.Model;
import odyssey.net.Wire;
import odyssey.platform.Client;
import odyssey.platform.SkyGpu;
import odyssey.play.mixin.SkyCount;
import odyssey.settings.Settings;
import odyssey.settings.SettingsView;
import odyssey.ui.Ui;

@SuppressWarnings("UnstableApiUsage")
final class SkyRun extends Script {
    SkyRun(Script from) { super(from); }

    private void place(String where) {
        switch (where) {
            case "day" -> command("weather clear", "time set 6000", "fill -30 -61 20 30 -61 80 minecraft:grass_block", "tp @a 0 -59 -45 180 -12");
            case "snow" -> command("time set 3000", "tp @a 0 -59 8 0 -12");
            case "night" -> command("time set 18000", "tp @a 0 -59 8 0 -12");
            case "indoors" -> command("weather clear", "time set 6000", "fill 40 -60 0 56 -52 16 minecraft:oak_planks hollow", "setblock 48 -59 10 minecraft:lantern", "tp @a 48 -59 4 0 -4");
            default -> throw new IllegalArgumentException(where);
        }
        game.waitTicks(20);
    }

    private static boolean aside() { return SkyGpu.aside(); }

    private void accept(Wire.News news) { game.runOnClient(mc -> Model.accept(news)); }

    private static Model.Moment moment(String kind, String text, Integer coins) { return new Model.Moment(kind, null, text, coins, null, null, null, null); }
    private static Model.Moment level(int level) { return new Model.Moment("level", level, null, null, null, null, null, null); }
    private static Model.Moment event() { return new Model.Moment("event", null, "Boat race", null, "e1", Instant.now().plusSeconds(86_400).toString(), null, null); }

    private void begin(String show) {
        if (show.equals("shards")) game.runOnClient(mc -> Sky.shards(20));
        else accept(level(Integer.parseInt(show)));
        game.waitFor(mc -> Sky.playing(), 1200);
    }

    private void over() { game.waitFor(mc -> !Sky.playing(), 1200); }

    private void open(Ui.View view, int ticks) {
        game.runOnClient(mc -> Stage.main().open(view));
        game.waitTicks(ticks);
    }

    private void shown(Progress progress) { game.runOnClient(mc -> Progress.show(progress)); }

    void stills() {
        for (String each : System.getProperty("play.sky", "day:20:1.0+1.5+5.0,snow:shards:0.9+1.5+1.75+2.6,night:30:5.0,indoors:50:5.0").split(",")) {
            String[] parts = each.split(":");
            place(parts[0]);
            freeze();
            if (parts.length > 3) still("sky-%s-before".formatted(parts[0]));
            begin(parts[1]);
            game.waitTicks(2);
            double at = 0;
            for (String moment : parts[2].split("\\+")) {
                ahead(Double.parseDouble(moment) - at);
                at = Double.parseDouble(moment);
                game.waitTicks(1);
                still("sky-%s-%s-%s".formatted(parts[0], parts[1], moment));
            }
            ahead(20);
            over();
        }
        thaw();
    }

    void screen() {
        Progress me = me();
        shown(null);
        check("no level is known yet", () -> Progress.current() == null);
        place("snow");
        shown(new Progress(null, 0, 0, 0, me.coins(), me.pay(), me.waiting(), null, me.look()));
        open(new SettingsView(() -> {}), 20);
        shot("level-switched-off");
        shown(me);
        game.waitFor(mc -> Sky.ready(), 400);
        open(new MapView(), 40);
        open(LocalChat.level(), 30);
        shot("level");
        Health.recheck();
        for (int level : new int[] {4, 14, 34, 44, 54}) {
            shown(new Progress(level, me.xp(), me.from(), me.to(), me.coins(), me.pay(), me.waiting(), me.cards(), me.look()));
            game.waitTicks(12);
            shot("level-" + level);
        }
        shut();
    }

    private static Progress me() { return Progress.of(said()); }

    private static Model.Me said() {
        try {
            for (var frame : JsonParser.parseString(Files.readString(Path.of(System.getProperty("play.frames")))).getAsJsonObject().getAsJsonArray("server"))
                if (frame.getAsJsonObject().get("type").getAsString().equals("me")) return new Gson().fromJson(frame, Model.Me.class);
        } catch (IOException missing) {
            throw new AssertionError(missing);
        }
        throw new AssertionError("No example of me");
    }

    void first() {
        place("day");
        boolean aside = game.computeOnClient(mc -> aside());
        boolean[] seen = {false, false};
        accept(level(20));
        for (int i = 0; i < 200; i++) {
            game.waitTick();
            seen[0] |= Sky.playing();
            seen[1] |= Rewards.showing();
        }
        check(aside ? "it compiled beside the game and played" : "it showed a box instead of compiling", () -> seen[0] == aside && seen[1] != aside && Sky.ready() == aside);
        game.waitFor(mc -> !Sky.playing() && !Rewards.showing(), 400);
        accept(level(20));
        game.waitFor(mc -> Sky.playing() || Rewards.showing(), 200);
        game.waitTicks(aside ? 80 : 20);
        check((aside ? "the sky" : "the box") + " is there in the picture", () -> aside ? Sky.playing() : Rewards.showing());
        still("first");
        check("it is remembered", SkyRun::remembered);
        unforced();
    }

    private static boolean remembered() { return Files.exists(FabricLoader.getInstance().getGameDir().resolve("." + Brand.ID + "-cache").resolve("level")); }

    private void unforced() {
        check("nothing was forced", () -> !Sky.forced);
        if (game.computeOnClient(mc -> aside())) check("no step of compiling held up the game for 4 ms, at most %.2f".formatted(Probe.open / 1e6), () -> Probe.open < 4_000_000);
        else check("nothing was compiled or practised in the open game", () -> Probe.exposed == 0);
    }

    void real() {
        check("the last game left the mark of a level, and nobody has told us one yet", () -> remembered() && Progress.current() == null);
        if (game.computeOnClient(mc -> aside())) game.waitFor(mc -> Sky.ready(), 1200);
        else check("it was compiled and drawn once behind the loading screen", () -> Sky.ready() && SkyCount.play$drawn() == SkyCount.play$compiled());
        unforced();
        place("day");
        accept(said());
        check("nothing plays without news", () -> Progress.current() != null && !Sky.playing());
        game.runOnClient(mc -> {
            Probe.reset();
            Probe.once = false;
            Probe.on = true;
        });
        begin("20");
        over();
        game.runOnClient(mc -> Probe.on = false);
        say("longest step of a level %.2f ms".formatted(Probe.longest / 1e6));
        check("no step took 4 ms", () -> Probe.longest < 4_000_000);
        unforced();
    }

    private void untouched(String when) {
        check("only the mountains were prepared " + when, () -> SkyCount.play$compiled() <= 1 && SkyCount.play$drawn() <= 1 && !Sky.ready());
        check("and nothing of it in the open game " + when, () -> (aside() || Probe.exposed == 0) && !remembered() && !Sky.forced);
    }

    void none() {
        untouched("on arrival");
        place("snow");
        accept(new Model.Me(null, null, null, null, null, null, null, null, null));
        open(new SettingsView(() -> {}), 40);
        shut();
        untouched("for someone whose guild has no levels");
        accept(event());
        game.waitFor(mc -> Rewards.showing(), 100);
        game.waitTicks(120);
        untouched("after an event was told");
    }

    void vulkanMod() {
        place("day");
        accept(level(20));
        game.waitTicks(20);
        check("a level is told without the sky", () -> !Sky.playing() && !Sky.ready());
        still("notice-vulkanmod");
        game.waitTicks(90);
        shown(me());
        var account = new Model.Account("00000000-0000-0000-0000-000000000007", "Player", true, "WC1");
        accept(new Model.Access("member", "7", List.of(account), true, null, null, null));
        accept(new Model.People(true, List.of(new Model.Person("7", "Tansy", List.of(account), null, 21, Map.of(), false)), List.of()));
        for (String page : List.of("Level", "Map", "Home", "Settings")) {
            show(page);
            still(page + "-vulkanmod");
        }
        boolean before = Settings.ROLE_PING.get();
        press(Settings.ROLE_PING.key);
        check("the simple look because of VulkanMod, and it works", () -> Health.reason().contains("VulkanMod") && Settings.ROLE_PING.get() != before);
        shut();
        check("still nothing was compiled", () -> !Sky.ready() && !Sky.playing());
    }

    void slow() {
        place("day");
        begin("20");
        game.waitTicks(120);
        check("it chose the light version by itself", Sky::isLight);
        over();
        for (String show : List.of("20", "50")) {
            freeze();
            begin(show);
            game.waitTicks(3);
            ahead(5);
            game.waitTicks(2);
            check("and stays with it", Sky::isLight);
            still("sky-slow-" + show);
            ahead(20);
            over();
            thaw();
        }
    }

    void reload() {
        place("day");
        game.runOnClient(mc -> mc.reloadResourcePacks());
        game.waitFor(mc -> !Client.loading(), 1200);
        game.waitTicks(4);
        check("the sky is ready after a reload in the world", Sky::ready);
        unforced();
        shown(me());
        open(LocalChat.level(), 30);
        shot("level-after-reload");
        shut();
        begin("20");
        game.waitTicks(80);
        check("the sky is there in the picture", Sky::playing);
        still("sky-after-reload");
        over();
        unforced();
    }

    void rules() {
        check("the shaders were ready on arrival, or compile beside the game", () -> Sky.ready() || aside());
        place("day");
        open(new SettingsView(() -> {}), 0);
        game.runOnClient(mc -> {
            Sky.level(20);
            Sky.shards(20);
        });
        game.waitTicks(40);
        check("it waits while a screen is open", () -> !Sky.playing());
        command("gamemode survival @a", "damage @a[limit=1] 1");
        game.waitTicks(20);
        shut();
        check("it waits after a hit", () -> !Sky.playing());
        mode("creative");
        game.waitFor(mc -> Sky.playing(), 160);
        over();
        game.waitFor(mc -> Sky.playing(), 40);
        say("the second came after the first");
        over();
        told("level", level(21));
        told("event", event());
        told("gift", new Model.Moment("gift", null, null, null, null, null, "7", "frame"));
        told("card", moment("card", "One cave", null));
        Settings.SKY.set(false);
        told("shards", moment("coins", null, 20));
        Settings.SKY.set(true);
        Settings.MOTION.set(false);
        for (String show : List.of("50", "shards")) {
            begin(show);
            game.waitTicks(20);
            still("reduced-" + show);
            over();
        }
        Settings.MOTION.set(true);
    }

    private void told(String what, Model.Moment moment) {
        accept(moment);
        game.waitTicks(20);
        check(what + " is told in the corner", () -> Rewards.showing() && !Sky.playing());
        still("notice-" + what);
        game.waitTicks(90);
    }

    private static Model.Moment progress(String id, String icon, String text, long by, long done, long goal, boolean guild) {
        return new Model.Moment("progress", null, text, null, null, null, null, null, id, icon, by, done, goal, guild, null);
    }

    private void film(String name, int frames, int from, Model.Moment... moments) {
        IntConsumer turn = at -> game.runOnClient(mc -> {
            mc.player.setYRot(mc.player.getYRot() + (float) Math.cos(at / 70.0) * .16f);
            if (at == from) for (Model.Moment moment : moments) Model.accept(moment);
        });
        freeze();
        for (int i = 0; i < frames; i++) {
            turn.accept(i);
            roll(1 / 60.0);
            if (i == frames / 2) check(name + " is visible", Rewards::showing);
        }
        thaw();
        game.waitFor(mc -> !Rewards.showing(), 400);
    }

    void levels() {
        game.runOnClient(mc -> mc.options.renderDistance().set(16));
        command("weather clear", "gamerule doDaylightCycle false", "gamemode creative @a", "setblock -33 82 14 minecraft:barrier", "fill -44 74 -8 -21 95 13 minecraft:air", "tp @a -32.5 83 14.5 180 -5",
            "item replace entity @a weapon.mainhand with minecraft:stick[minecraft:item_model=\"minecraft:air\"]");
        for (String each : System.getProperty("play.levels", "day:1,night:10,day:20,night:30,day:40,night:50,day:shards").split(",")) {
            String[] parts = each.split(":");
            command("time set " + (parts[0].equals("day") ? 6000 : 18000));
            game.waitTicks(400);
            freeze();
            still("before-" + parts[0] + "-" + parts[1]);
            begin(parts[1]);
            int frames = parts[1].equals("shards") ? 264 : 396;
            for (int i = 0; i < frames; i++) {
                float yaw = 180 + (float) Math.sin(i / (double) frames * Math.PI * 2) * 6;
                game.runOnClient(mc -> mc.player.setYRot(yaw));
                ahead(1 / 60.0);
                game.takeScreenshot(TestScreenshotOptions.of("%s-%s-%04d".formatted(parts[0], parts[1], i)).disableCounterPrefix());
            }
            ahead(20);
            over();
            thaw();
        }
    }

    void rewards() {
        wynncraft();
        scale(0);
        Progress me = me();
        shown(new Progress(4, me.xp(), me.from(), me.to(), me.coins(), me.pay(), me.waiting(), me.cards(), me.look()));
        place("day");
        game.waitTicks(200);
        film("comet", 92, 8, progress("d41", "raid", "Two guild raids", 1, 1, 2, false));
        film("reward", 118, 8, progress("d41", "raid", "Two guild raids", 1, 2, 2, false), progress("e10", "guild", "A hundred boat races", 1, 79, 100, true),
            new Model.Moment("card", null, "Two guild raids", 20, null, null, null, null, "d41", null, null, null, null, null, null));
        film("level", 84, 4, level(19));
        game.waitTicks(200);
        freeze();
        begin("20");
        roll(426 / 60.0);
        ahead(20);
        over();
        thaw();
    }
}
