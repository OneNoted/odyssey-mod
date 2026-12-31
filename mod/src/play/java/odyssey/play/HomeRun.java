package odyssey.play;

import com.mojang.blaze3d.platform.InputConstants;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntConsumer;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.ChatScreen;
import odyssey.Brand;
import odyssey.game.LocalChat;
import odyssey.game.Stage;
import odyssey.game.StageScreen;
import odyssey.game.Strangers;
import odyssey.hud.Tracked;
import odyssey.level.Progress;
import odyssey.net.Model;
import odyssey.platform.Client;
import odyssey.ui.Key;
import odyssey.ui.Ui;

@SuppressWarnings("UnstableApiUsage")
public final class HomeRun {
    public static long started;
    private static final java.lang.management.ThreadMXBean THREADS = java.lang.management.ManagementFactory.getThreadMXBean();
    private static final int PORT = Integer.getInteger("play.port", 58483), REPAINT = 8192;
    private final Run run;

    HomeRun(Run run) { this.run = run; }

    static void tell(String path) {
        try {
            HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + PORT + path)).build(), HttpResponse.BodyHandlers.discarding());
        } catch (java.io.IOException | InterruptedException failed) {
            throw new AssertionError(failed);
        }
    }

    private void crowd(int size) {
        tell("/crowd/" + size);
        run.game.waitFor(mc -> Model.current().people().size() == 2 + size + size / 12, 100);
    }

    private void open(String what) {
        run.input.pressKey(InputConstants.KEY_T);
        run.game.waitTick();
        run.input.typeChars("/" + Brand.COMMAND + " " + what);
        run.input.pressKey(InputConstants.KEY_RETURN);
        run.game.waitFor(mc -> Client.shown() instanceof StageScreen, 40);
        run.game.waitTicks(20);
    }

    private void shot(String name) { Run.say("picture " + run.game.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix())); }

    private static Ui ui() { return Stage.main().ui(); }

    void quests() {
        run.packs("file/wynncraft.zip", true);
        join();
        run.game.waitFor(mc -> LocalChat.tabs().contains("Quests"), 200);
        run.game.runOnClient(mc -> LocalChat.show("Quests"));
        run.game.waitFor(mc -> Client.shown() instanceof StageScreen && ui().title().equals("Quests"), 100);
        run.game.waitTicks(60);
        shot("quests");
        run.press("Fight 100 wars together");
        shot("quests-chosen");
        run.press("Show on HUD");
        run.check("the HUD keeps the chosen quest", () -> !Tracked.id().isEmpty() && Tracked.id().equals(Tracked.kept()));
        run.press("Hide from HUD");
        tell("/quest/d42/640000000/open");
        run.game.waitTicks(16);
        tell("/quest/d41/2/paid");
        run.game.waitTicks(44);
        shot("quests-earned");
        run.press("Boat race");
        run.press("Join");
        run.game.waitTicks(40);
        shot("quests-joined");
        tell("/quest/w12/8/finished");
        run.game.waitTicks(40);
        shot("quests-done");
        tell("/quest/d41/0/open");
        run.game.waitTicks(20);
        run.press("Complete 2 guild raids");
        run.press("Swap");
        run.game.waitTicks(20);
        run.check("another quest took its place", () -> Model.current().me().quests().getFirst().id().equals("d52"));
        shot("quests-swapped");
        tell("/as/visitor");
        run.game.waitTicks(60);
        shot("quests-visitor");
        run.game.runOnClient(mc -> LocalChat.show("Level"));
        run.game.waitTicks(60);
        shot("level");
        run.game.runOnClient(mc -> {
            Progress me = Progress.current();
            Progress.show(new Progress(54, me.xp(), me.from(), me.to(), me.coins(), me.pay(), me.waiting(), me.cards(), me.look()));
        });
        run.game.waitTicks(60);
        shot("level-54");
        run.shut();
    }

    void choosing(String tab, String... rows) {
        run.packs("file/wynncraft.zip", true);
        run.input.resizeWindow(2560, 1440);
        join();
        run.game.waitFor(mc -> LocalChat.tabs().contains(tab), 200);
        for (int scale : new int[] {0, 3}) {
            run.game.runOnClient(mc -> {
                mc.options.guiScale().set(scale);
                LocalChat.show(tab);
            });
            run.game.waitTicks(tab.equals("Home") ? 600 : 60);
            run.aim(300, 120);
            run.freeze();
            run.roll(.7);
            for (int i = 0; i < 2; i++) {
                run.glide(rows[scale == 0 ? i : i + 2], .5);
                run.roll(.2);
                run.tap();
                run.roll(1.1);
            }
            run.thaw();
        }
        timed(tab + " with a new choice", () -> { for (String row : rows) run.press(row); });
        timed(tab + " at rest", () -> run.game.waitTicks(40));
        run.shut();
    }

    private void timed(String what, Runnable play) {
        run.game.runOnClient(mc -> Probe.reset());
        Probe.once = false;
        Probe.on = true;
        play.run();
        Probe.on = false;
        Run.say("%s: %d frames, %.0f us each and %.2f ms at worst".formatted(what, Probe.frames, Probe.NANOS[Probe.OURS] / 1e3 / Math.max(1, Probe.frames), Probe.worst / 1e6));
        run.check("no step took 4 ms", () -> Probe.worst < 4_000_000);
    }

    void join() {
        run.game.runOnClient(mc -> LocalChat.connect(PORT));
        run.game.waitFor(mc -> Model.current().after() >= 4124, 200);
    }

    void play() {
        Run.say("our part of the start took %.2f ms".formatted(started / 1e6));
        run.packs("file/wynncraft.zip", true);
        long before = settled("at the start");
        join();
        crowd(150);
        run.game.waitTicks(100);
        run.input.pressKey(InputConstants.KEY_T);
        run.game.waitTicks(4);
        run.input.pressKey(InputConstants.KEY_ESCAPE);
        run.game.waitTicks(4);
        opening("home", 1, LocalChat::home);
        for (int size : new int[] {1, 12, 150}) {
            crowd(size);
            open("home");
            shot("home-" + size);
            run.shut();
        }
        run.look(false);
        open("find");
        shot("lookup-beside-home");
        run.shut();
        open("home");
        shot("home-150-dark");
        run.input.typeChars("ostr");
        run.game.waitTicks(10);
        shot("home-find");
        run.press("Ostrea");
        run.game.waitTicks(10);
        shot("home-person");
        run.shut();
        measure();
        run.look(true);
        shop();
        picture();
        tell("/visit");
        tell("/crowd/12");
        run.game.waitFor(mc -> Model.current().access().guest() && Model.current().people().size() > 5, 60);
        open("home");
        shot("home-guest");
        run.shut();
        Run.say("game heap in MiB before %d, after everything was closed %d".formatted(before, settled("at the end")));
        own();
    }

    void faces() {
        join();
        crowd(150);
        run.game.waitTicks(40);
        int people = run.game.computeOnClient(mc -> Model.current().people().size());
        run.check("150 people are online", () -> people > 150);
        run.check("nobody is looked up before a screen shows them", Strangers.ASKED::isEmpty);
        run.game.runOnClient(mc -> Strangers.silent = true);
        open("home");
        run.game.waitTicks(20);
        shot("faces-silent");
        run.check("Home is there although nobody answers", () -> ui().title().equals("Home") && Strangers.known() == 0 && Strangers.ASKED.size() == 1);
        run.shut();
        run.game.runOnClient(mc -> Strangers.silent = false);
        run.game.waitTicks(620);
        open("home");
        run.game.waitTicks(40);
        run.check("after opening it again the faces come by themselves", () -> Strangers.known() > 0);
        shot("faces-first");
        still("after faces that came one by one");
        run.shut();
        run.game.waitTicks(30);
        run.game.runOnClient(mc -> Strangers.stalled = true);
        int before = Strangers.HUNG.size(), looked = Strangers.LOOKUPS.size(), loaded = Strangers.DOWNLOADS.size();
        open("home");
        run.game.waitFor(mc -> Strangers.DOWNLOADS.size() > loaded, 100);
        shot("faces-hanging");
        run.check("Home stays usable while a skin hangs", () -> ui().title().equals("Home") && Strangers.BUSY.get() == 1);
        run.input.typeChars("ostr");
        run.game.waitTicks(10);
        run.check("search works meanwhile", () -> Strangers.BUSY.get() == 1);
        shot("faces-hanging-search");
        for (int i = 0; i < 4; i++) {
            run.input.pressKey(InputConstants.KEY_BACKSPACE);
            run.game.waitTick();
        }
        run.game.waitFor(mc -> Strangers.HUNG.size() > before, 200);
        double hung = Strangers.HUNG.getLast() / 1e9;
        Run.say("the hanging skin was given up after %.2f s".formatted(hung));
        run.check("that is about 5 seconds", () -> hung > 4.9 && hung < 5.6);
        run.game.waitTicks(100);
        run.check("it counts as a failure: nobody else is asked in the next 5 seconds", () -> Strangers.LOOKUPS.size() == looked + 1 && Strangers.DOWNLOADS.size() == loaded + 1);
        run.shut();
        run.game.runOnClient(mc -> Strangers.stalled = false);
        run.game.waitTicks(540);
        run.check("nobody is looked up once it is closed", () -> Strangers.LOOKUPS.size() == looked + 1 && Strangers.DOWNLOADS.size() == loaded + 1);
        open("home");
        run.game.waitTicks(900);
        shot("faces-then");
        run.shut();
        run.game.waitTicks(30);
        still("after the last closing");
        int asked = Strangers.ASKED.size(), known = run.game.computeOnClient(mc -> Strangers.known());
        long least = Long.MAX_VALUE;
        for (int i = 1; i < Strangers.LOOKUPS.size(); i++) least = Math.min(least, Strangers.LOOKUPS.get(i) - Strangers.LOOKUPS.get(i - 1));
        double gap = least / 1e6;
        Run.say("%d lookups and %d downloads for %d faces, at most %d download at once, at least %.0f ms between lookups".formatted(asked, Strangers.DOWNLOADS.size(), known, Strangers.most, gap));
        run.check("the same people the whole time, so the connection held", () -> Model.current().people().size() == people);
        run.check("one person at a time", () -> Strangers.most == 1 && !Strangers.crossed && gap >= 499);
        run.check("everyone on screen has a face, and only the two failures were asked for twice", () -> known == asked - 2 && known >= 30 && known <= 90 && Strangers.DOWNLOADS.size() == known + 1 && new java.util.HashSet<>(Strangers.ASKED).size() == known);
        own();
    }

    private void still(String when) {
        run.shut();
        run.game.waitTicks(20);
        int looked = Strangers.LOOKUPS.size(), loaded = Strangers.DOWNLOADS.size();
        run.game.waitTicks(80);
        run.check("nothing starts in four seconds with Home closed, " + when, () -> Strangers.LOOKUPS.size() == looked && Strangers.DOWNLOADS.size() == loaded);
    }

    private long settled(String when) {
        long[] all = new long[4];
        for (int i = 0; i < all.length; i++) {
            all[i] = run.heap();
            run.game.waitTicks(10);
        }
        Run.say("heap after each of four collections %s: %s MiB, whole process %d MiB".formatted(when, Arrays.toString(all), resident()));
        return Arrays.stream(all).min().orElse(0);
    }

    private static long resident() {
        try (var lines = java.nio.file.Files.lines(java.nio.file.Path.of("/proc/self/status"))) {
            return lines.filter(line -> line.startsWith("VmRSS")).mapToLong(line -> Long.parseLong(line.replaceAll("\\D", ""))).findFirst().orElse(0) / 1024;
        } catch (java.io.IOException missing) {
            throw new AssertionError(missing);
        }
    }

    void everyPage() {
        odyssey.settings.Settings.MAP_PAINT.set(false);
        odyssey.game.Painter.rehearsal = true;
        run.overhead();
        join();
        crowd(150);
        run.game.waitTicks(60);
        List<String> tabs = List.of("Home", "Level", "Quests", "Shop", "Lookup", "Map", "Settings");
        run.check("all seven pages are there, and none is left out", () -> List.copyOf(LocalChat.tabs()).equals(tabs));
        run.game.waitFor(mc -> odyssey.map.Terrain.now() != null && odyssey.map.Terrain.now().whole(), 1200);
        int rounds = Integer.getInteger("play.rounds", 24);
        long first = 0, last = 0;
        for (int round = 1; round <= rounds; round++) {
            boolean seen = round == 1 || round == rounds;
            for (String tab : tabs) {
                run.game.runOnClient(mc -> LocalChat.show(tab));
                run.input.setCursorPos(700 + round * 7, 420 + round * 5);
                run.game.waitTicks(seen ? 20 : 5);
                sure(tab + " is open in round " + round, () -> Client.shown() instanceof StageScreen && ui().title().equals(tab));
                if (seen && tab.equals("Map")) {
                    run.game.waitFor(mc -> odyssey.map.WorldMap.get().settled(), 400);
                    run.check("the map shows the real land in round " + round, () -> odyssey.map.WorldMap.get().tiles() != null && odyssey.map.WorldMap.get().tiles().shown() > 0);
                }
                if (seen && tab.equals("Quests")) run.check("the quests are filled in round " + round, () -> filled(true));
                if (seen) shot("round-" + round + "-" + tab.toLowerCase(java.util.Locale.ROOT));
                leave();
            }
            run.game.runOnClient(mc -> odyssey.game.Overhead.arrange());
            run.game.waitFor(mc -> Stage.hud().open(), 40);
            run.game.waitTicks(seen ? 20 : 5);
            if (seen) shot("round-" + round + "-hud-editor");
            leave();
            run.input.pressKey(InputConstants.KEY_T);
            run.game.waitFor(mc -> Client.shown() instanceof ChatScreen, 20);
            run.game.runOnClient(mc -> LocalChat.picture());
            run.game.waitTicks(seen ? 20 : 5);
            sure("the picture is open in round " + round, LocalChat::large);
            if (seen) shot("round-" + round + "-picture");
            leave();
            if (round % 4 != 0) continue;
            run.game.waitTicks(20);
            last = run.heap();
            if (round == 4) first = last;
            long direct = java.lang.management.ManagementFactory.getPlatformMXBeans(java.lang.management.BufferPoolMXBean.class).stream().mapToLong(java.lang.management.BufferPoolMXBean::getMemoryUsed).sum() / 1048576;
            Run.say("after %d rounds: %d MiB heap, %d MiB direct buffers, %d MiB resident".formatted(round, last, direct, resident()));
        }
        long grown = last - first;
        Run.say("memory: heap %d MiB after 4 rounds and %d MiB after %d rounds, whole process %d MiB".formatted(first, last, rounds, resident()));
        run.check("the heap stays level, %d MiB more after %d rounds than after 4".formatted(grown, rounds), () -> grown <= 12);
        new Pages(run).leaks();
        own();
    }

    private void leave() {
        for (int i = 0; i < 6 && run.game.computeOnClient(mc -> Client.shown() != null); i++) {
            run.input.pressKey(InputConstants.KEY_ESCAPE);
            run.game.waitTicks(2);
        }
        sure("closed again", () -> Client.shown() == null);
    }

    private void sure(String what, java.util.function.BooleanSupplier good) { if (!run.game.computeOnClient(mc -> good.getAsBoolean())) run.check(what, good); }

    private static final List<String> QUESTS = List.of("Complete 2 guild raids", "Earn 950M guild XP", "Finish 8 lootruns", "Fight 100 wars together");
    private static final String EVENT = "Boat race";

    private static String told() { return odyssey.ui.Told.of(ui()); }
    private static boolean filled(boolean event) { return QUESTS.stream().allMatch(told()::contains) && told().contains(EVENT) == event; }
    private static boolean bare() { return QUESTS.stream().noneMatch(told()::contains) && !told().contains(EVENT) && !told().contains("As of"); }

    private void questsLeft() {
        tell("/as/member");
        until(odyssey.net.Standing.CONNECTED, 60);
        run.game.runOnClient(mc -> LocalChat.show("Quests"));
        run.game.waitFor(mc -> told().contains(EVENT), 200);
        run.check("the Quests page opens and fills, the event included", () -> ui().title().equals("Quests") && filled(true) && !told().contains("As of"));
        shot("quests-filled");
        tell("/down");
        until(odyssey.net.Standing.UNREACHABLE, 200);
        run.check("without a connection it says so, marks the quests as old and leaves out the event", () -> filled(false) && told().contains("Can't connect") && told().contains("As of"));
        shot("quests-old");
        tell("/up");
        until(odyssey.net.Standing.CONNECTED, 1200);
        run.game.waitFor(mc -> told().contains(EVENT), 200);
        run.check("it fills itself when the server is back", () -> filled(true) && !told().contains("As of"));
        tell("/as/unlinked");
        until(odyssey.net.Standing.NOT_LINKED, 60);
        run.check("nothing of it is left once the account is unlinked", () -> bare() && told().contains("Link your account"));
        shot("quests-unlinked");
        run.game.runOnClient(mc -> LocalChat.kick());
        until(odyssey.net.Standing.AWAY, 60);
        run.check("nor after leaving the server", () -> bare() && told().contains("Join Wynncraft"));
        shot("quests-left");
        run.shut();
    }

    private void own() {
        run.check("our own look is on", () -> odyssey.game.Health.reason().isEmpty() && odyssey.platform.Gpu.missing() == null);
        try (var lines = java.nio.file.Files.lines(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("logs/latest.log"), java.nio.charset.StandardCharsets.ISO_8859_1)) {
            long lost = lines.filter(line -> line.contains("Using the simple look")).count();
            run.check("and it was never lost", () -> lost == 0);
        } catch (java.io.IOException missing) {
            throw new AssertionError(missing);
        }
    }

    private void pages(String name) {
        for (String tab : List.of("Home", "Level", "Quests", "Shop")) {
            if (tab.equals("Shop") && !run.game.computeOnClient(mc -> LocalChat.tabs().contains(tab))) continue;
            run.game.runOnClient(mc -> LocalChat.show(tab));
            run.game.waitTicks(16);
            run.check(tab + " opens, " + name, () -> ui().title().equals(tab));
            shot("standing-" + name + "-" + tab.toLowerCase(java.util.Locale.ROOT));
        }
        run.shut();
    }

    private static List<String> expectedTabs() {
        var looks = odyssey.shop.Looks.now();
        return looks == null || looks.shelf.isEmpty()
            ? List.of("Home", "Level", "Quests", "Lookup", "Map", "Settings")
            : List.of("Home", "Level", "Quests", "Shop", "Lookup", "Map", "Settings");
    }

    private void until(odyssey.net.Standing standing, int ticks) {
        run.game.waitFor(mc -> LocalChat.standing() == standing, ticks);
        run.game.waitTicks(4);
        run.check("it says " + standing, () -> List.copyOf(LocalChat.tabs()).equals(expectedTabs()));
    }

    void visitor() {
        run.packs("file/wynncraft.zip", true);
        join();
        pages("member");
        run.game.runOnClient(mc -> LocalChat.home());
        tell("/as/visitor");
        run.game.waitFor(mc -> Model.current().access().guest() && Model.current().people().size() == 49, 100);
        run.game.waitTicks(20);
        run.check("somebody let in by a role keeps every page", () -> ui().title().equals("Home") && LocalChat.standing() == odyssey.net.Standing.CONNECTED && Model.current().access().until() == null);
        run.check("they learn who is online, but no world", () -> odyssey.home.People.told(Model.current()) && odyssey.home.People.around(Model.current()).stream().limit(40).allMatch(one -> one.online() && one.world() == null));
        run.press("Alder");
        run.game.waitTicks(10);
        shot("visitor-person");
        run.shut();
        pages("visitor");
        open("shop");
        run.click(370, 60);
        run.click(82, 184);
        run.click(60, 184);
        run.game.waitTicks(10);
        run.click(82, 184);
        run.click(60, 184);
        run.game.waitTicks(16);
        run.check("and can buy like everybody else", () -> Model.current().me().coins() == 140);
        shot("visitor-bought");
        run.shut();
        run.input.pressKey(InputConstants.KEY_T);
        run.game.waitTick();
        run.input.typeChars("/" + Brand.COMMAND + " chat");
        run.input.pressKey(InputConstants.KEY_RETURN);
        run.game.waitTicks(4);
        run.input.pressKey(InputConstants.KEY_T);
        run.game.waitTicks(10);
        shot("visitor-chat");
        run.input.pressKey(InputConstants.KEY_ESCAPE);
    }

    void standing() {
        run.packs("file/wynncraft.zip", true);
        until(odyssey.net.Standing.AWAY, 40);
        run.input.pressKey(InputConstants.KEY_T);
        run.game.waitTick();
        run.input.typeChars("/" + Brand.COMMAND);
        run.input.pressKey(InputConstants.KEY_RETURN);
        run.game.waitFor(mc -> Client.shown() instanceof StageScreen, 40);
        run.check("the command alone opens Home without a connection", () -> ui().title().equals("Home"));
        run.shut();
        pages("away");
        tell("/down");
        run.game.runOnClient(mc -> LocalChat.connect(PORT));
        until(odyssey.net.Standing.UNREACHABLE, 200);
        pages("refused");
        run.game.runOnClient(mc -> LocalChat.home());
        tell("/up");
        until(odyssey.net.Standing.CONNECTED, 1200);
        run.game.waitTicks(40);
        run.check("Home fills itself when the server is back", () -> ui().title().equals("Home") && Model.current().people().size() > 20);
        shot("standing-back");
        run.shut();
        pages("connected");
        run.game.runOnClient(mc -> LocalChat.home());
        tell("/down");
        run.game.waitTicks(60);
        run.check("three seconds without a connection show nothing", () -> LocalChat.standing() == odyssey.net.Standing.CONNECTED);
        until(odyssey.net.Standing.UNREACHABLE, 100);
        run.shut();
        pages("old");
        tell("/up");
        until(odyssey.net.Standing.CONNECTED, 1200);
        run.game.runOnClient(mc -> LocalChat.kick());
        run.game.waitTicks(20);
        until(odyssey.net.Standing.AWAY, 40);
        run.check("last time is kept for the next start", LocalChat::remembered);
        pages("left");
        tell("/stranger");
        run.game.runOnClient(mc -> LocalChat.connect(PORT));
        until(odyssey.net.Standing.NOT_LINKED, 200);
        run.game.waitTicks(20);
        run.check("a sign-in refused as not linked deletes it, without any access frame", () -> !LocalChat.remembered() && Model.current().access() == null);
        run.game.runOnClient(mc -> LocalChat.kick());
        until(odyssey.net.Standing.AWAY, 40);
        pages("stranger");
        run.check("and nothing old comes back", () -> !LocalChat.remembered());
        tell("/friend");
        run.game.runOnClient(mc -> LocalChat.connect(PORT));
        until(odyssey.net.Standing.CONNECTED, 1200);
        tell("/as/unlinked");
        until(odyssey.net.Standing.NOT_LINKED, 60);
        run.game.waitTicks(20);
        run.check("and gone with the access", () -> !LocalChat.remembered());
        pages("unlinked");
        tell("/as/none");
        until(odyssey.net.Standing.NOT_INVITED, 60);
        pages("uninvited");
    }

    void outside() {
        run.packs("file/wynncraft.zip", true);
        run.check("nothing is known about this player yet", () -> Model.current().access() == null);
        run.game.runOnClient(mc -> Model.accept(new odyssey.net.Wire.Notice("guest_ended", "Your guest pass ended. Ask for a new one in Discord.", null)));
        join();
        open("home");
        run.check("a notice before the first access leaves the normal page and the shop alone", () -> ui().title().equals("Home") && LocalChat.tabs().contains("Shop"));
        shot("outside-early");
        run.shut();
        tell("/as/unlinked");
        run.game.waitFor(mc -> "unlinked".equals(Model.current().access().state()), 60);
        run.input.pressKey(InputConstants.KEY_T);
        run.game.waitTick();
        run.input.typeChars("/" + Brand.COMMAND);
        run.input.pressKey(InputConstants.KEY_RETURN);
        run.game.waitFor(mc -> Client.shown() instanceof StageScreen, 40);
        run.game.waitTicks(20);
        run.check("a new player lands on Home, with everything that needs no link beside it", () -> ui().title().equals("Home") && List.copyOf(LocalChat.tabs()).equals(expectedTabs()));
        shot("outside-unlinked");
        for (String state : new String[] {"none", "ended"}) {
            tell("/as/" + state);
            run.game.waitTicks(20);
            shot("outside-" + state);
        }
        tell("/as/member");
        crowd(12);
        run.game.waitTicks(30);
        int looked = Strangers.LOOKUPS.size(), flying = 0;
        for (int i = 0; i < 80; i++) {
            flying += run.game.computeOnClient(mc -> {
                int moves = 0;
                for (int quad = 0; quad < ui().quads.count(); quad++) if (Math.abs(ui().quads.shift(quad, Stage.main().now(), false)) + Math.abs(ui().quads.shift(quad, Stage.main().now(), true)) > .5f) moves++;
                return moves;
            });
            if (i % 10 == 5) shot("outside-arriving-" + i / 10);
            run.game.waitTick();
        }
        int came = Strangers.LOOKUPS.size() - looked, moved = flying;
        run.check("%d faces came in and nothing flew, %d times".formatted(came, moved), () -> came > 2 && moved == 0);
        run.check("the normal page and the shop come by themselves", () -> Client.shown() instanceof StageScreen && LocalChat.tabs().contains("Shop"));
        shot("outside-member");
        tell("/as/unlinked");
        run.game.waitTicks(20);
        run.check("the shop leaves with the account and the other tabs stay", () -> List.copyOf(LocalChat.tabs()).equals(List.of("Home", "Level", "Quests", "Lookup", "Map", "Settings")));
        for (int i = 0; i < 10 && !run.game.computeOnClient(mc -> ui().spoken()[0].equals("Open Discord")); i++) {
            run.input.pressKey(InputConstants.KEY_TAB);
            run.game.waitTick();
        }
        run.input.pressKey(InputConstants.KEY_RETURN);
        run.game.waitTicks(4);
        run.check("the button asks before it opens Discord", () -> Client.shown() instanceof net.minecraft.client.gui.screens.ConfirmLinkScreen);
        run.input.pressKey(InputConstants.KEY_ESCAPE);
        run.game.waitTicks(4);
        questsLeft();
        own();
    }

    private void shop() {
        open("shop");
        shot("shop");
        run.click(370, 60);
        run.click(82, 184);
        run.game.waitTicks(8);
        shot("shop-sure");
        run.click(60, 184);
        run.game.waitTicks(10);
        shot("shop-refused");
        run.check("the refusal took nothing", () -> Model.current().me().coins() == 540);
        run.click(82, 184);
        run.click(60, 184);
        run.game.waitTicks(16);
        run.check("the second try bought it", () -> Model.current().me().coins() == 140);
        run.click(82, 184);
        run.game.waitTicks(16);
        run.check("and it is worn", () -> "frame-ring".equals(Model.current().me().look().get("frame")));
        shot("shop-worn");
        run.aim(330, 120);
        run.game.runOnClient(mc -> ui().wheel(-1));
        run.game.waitTicks(10);
        shot("shop-more");
        run.check("the wheel over a card turns to page 2", () -> LocalChat.shopPage() == 1);
        run.game.runOnClient(mc -> ui().wheel(1));
        run.game.waitTicks(10);
        run.check("and back", () -> LocalChat.shopPage() == 0);
        run.shut();
    }

    private void picture() {
        run.input.pressKey(InputConstants.KEY_T);
        run.game.waitTick();
        run.input.typeChars("a draft");
        run.game.runOnClient(mc -> LocalChat.picture());
        run.game.waitTicks(20);
        shot("picture");
        java.util.Set<Integer> frames = new java.util.TreeSet<>();
        for (int i = 0; i < 30; i++) {
            frames.add(run.game.computeOnClient(mc -> LocalChat.frame()));
            run.game.waitTick();
        }
        run.check("the GIF moves, it showed the frames " + frames, () -> frames.size() > 3);
        int[] at = run.game.computeOnClient(mc -> new int[] {mc.getWindow().getWidth() / 2, mc.getWindow().getHeight() / 2});
        run.input.setCursorPos(at[0], at[1]);
        run.input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        run.game.waitTicks(2);
        run.check("a click on the picture keeps it", LocalChat::large);
        run.input.setCursorPos(8, 8);
        run.input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        run.game.waitTicks(2);
        run.check("a click beside it closes only the picture", () -> !LocalChat.large() && Client.shown() instanceof ChatScreen);
        run.game.runOnClient(mc -> LocalChat.picture());
        run.game.waitTicks(4);
        run.input.pressKey(InputConstants.KEY_ESCAPE);
        run.game.waitTicks(2);
        run.check("so does Esc", () -> !LocalChat.large() && Client.shown() instanceof ChatScreen screen && LocalChat.draft(screen).equals("a draft"));
        run.game.runOnClient(mc -> LocalChat.picture());
        run.game.waitTicks(4);
        tell("/gone");
        run.game.waitFor(mc -> !LocalChat.large(), 60);
        run.check("deleting the message closes its picture and keeps the chat", () -> Client.shown() instanceof ChatScreen screen && LocalChat.draft(screen).equals("a draft"));
        run.input.pressKey(InputConstants.KEY_ESCAPE);
        run.game.waitTicks(4);
    }

    private void measure() {
        for (int i = 0; i < 12; i++) {
            opening("home", i + 2, LocalChat::home);
            opening("settings", i + 1, LocalChat::settings);
        }
        run.game.runOnClient(mc -> LocalChat.home());
        run.game.waitTicks(20);
        everyFace();
        for (int round = 0; round < 2; round++) {
            probe(round, "150 people, nothing moves", i -> {});
            probe(round, "the pointer crosses the list", i -> ui().point(Run.place(300, 64 + i % 11 * 16)[0], Run.place(300, 64 + i % 11 * 16)[1]));
            probe(round, "scrolling", i -> ui().wheel(i % 40 < 20 ? -2 : 2));
            probe(round, "typing", i -> {
                if (i % 8 == 0 && i > 0) ui().key(Key.ESCAPE, false, false);
                else if (i % 8 > 0 && i % 8 < 5) ui().type("ostr".substring(i % 8 - 1, i % 8));
            });
            run.game.runOnClient(mc -> ui().key(Key.BACKSPACE, false, true));
        }
        run.shut();
    }

    private void opening(String name, int number, Runnable open) {
        run.game.runOnClient(mc -> {
            Probe.reset();
            Probe.on = Probe.once = true;
        });
        long[] spent = new long[1];
        double opened = run.game.computeOnClient(mc -> {
            spent[0] = -THREADS.getCurrentThreadCpuTime();
            long from = System.nanoTime();
            open.run();
            double took = (System.nanoTime() - from) / 1e6;
            spent[0] += THREADS.getCurrentThreadCpuTime();
            return took;
        });
        run.game.waitFor(mc -> !Probe.on, 40);
        double[] painted = run.game.computeOnClient(mc -> new double[] {Probe.NANOS[Probe.OURS] / 1e6, Probe.NANOS[Probe.GAME] / 1e6, Probe.busy / 1e6});
        Run.say("opening %s %d took %.2f ms: %.2f to open, first frame %.2f ours and %.2f in the game's calls; %.2f ms of processor time in all".formatted(name, number, opened + painted[0] + painted[1], opened, painted[0], painted[1], spent[0] / 1e6 + painted[2]));
        run.game.waitTicks(10);
        run.shut();
    }

    private void everyFace() {
        for (int last = -1, i = 0; last != Strangers.ASKED.size() && i < 40; i++) {
            last = Strangers.ASKED.size();
            run.game.waitTicks(30);
        }
    }

    private void still() {
        long most = Arrays.stream(Probe.FRAMES, 2, Probe.frames).max().orElse(0);
        run.game.runOnClient(mc -> Probe.why = new java.util.TreeMap<>());
        run.game.waitTicks(60);
        String why = run.game.computeOnClient(mc -> Probe.why.toString());
        run.game.runOnClient(mc -> Probe.why = null);
        run.check("a still screen repaints nothing: at most %d bytes in a frame, then %s".formatted(most, why), () -> most <= REPAINT && !why.contains("marked") && !why.contains("stale"));
    }

    private void probe(int round, String what, IntConsumer each) {
        run.game.runOnClient(mc -> {
            Probe.reset();
            Probe.once = false;
            Probe.on = true;
        });
        for (int i = 0; i < 60; i++) {
            int at = i;
            run.game.runOnClient(mc -> each.accept(at));
            run.game.waitTick();
        }
        run.game.runOnClient(mc -> Probe.on = false);
        if (round == 0) return;
        if (what.startsWith("150")) still();
        double n = Probe.frames;
        long busy = Arrays.stream(Probe.FRAMES, 2, Probe.frames).filter(bytes -> bytes > 0).count(), light = Arrays.stream(Probe.SENT, 2, Probe.frames).filter(bytes -> bytes == 32).count();
        Run.say("%s: %.0f frames, ours %.0f us, the game's calls %.0f us each; %d allocated, %d sent exactly 32 bytes".formatted(what, n, Probe.NANOS[Probe.OURS] / 1e3 / n, Probe.NANOS[Probe.GAME] / 1e3 / n, busy, light));
    }
}
