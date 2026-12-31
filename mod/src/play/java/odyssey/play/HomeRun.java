package odyssey.play;

import com.mojang.blaze3d.platform.InputConstants;
import java.lang.management.BufferPoolMXBean;
import java.lang.management.ManagementFactory;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.IntStream;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import odyssey.Brand;
import odyssey.game.LocalChat;
import odyssey.game.Overhead;
import odyssey.game.Painter;
import odyssey.game.Stage;
import odyssey.game.Strangers;
import odyssey.hud.Goals;
import odyssey.hud.Tracked;
import odyssey.map.Pins;
import odyssey.map.Terrain;
import odyssey.map.WorldMap;
import odyssey.net.Model;
import odyssey.net.Standing;
import odyssey.net.Wire;
import odyssey.platform.Client;
import odyssey.settings.Settings;
import odyssey.shop.Looks;
import odyssey.ui.Told;

@SuppressWarnings("UnstableApiUsage")
public final class HomeRun extends Script {
    private static final List<String> QUESTS = List.of("Complete 2 guild raids", "Earn 950M guild XP", "Finish 8 world events", "Fight 100 wars together");
    private static final List<String> TABS = List.of("Home", "Level", "Quests", "Shop", "Lookup", "Map", "Settings");
    private static final String EVENT = "Boat race";

    HomeRun(Script from) { super(from); }

    private static String told() { return Told.of(ui()); }
    private static boolean filled(boolean event) { return QUESTS.stream().allMatch(told()::contains) && told().contains(EVENT) == event; }
    private static boolean bare() { return QUESTS.stream().noneMatch(told()::contains) && !told().contains(EVENT) && !told().contains("As of"); }
    private static long coins() { return Model.current().me().coins(); }

    private static boolean tabbed() {
        Looks looks = Looks.now();
        return List.copyOf(LocalChat.tabs()).equals(looks == null || looks.shelf.isEmpty() ? TABS.stream().filter(tab -> !tab.equals("Shop")).toList() : TABS);
    }

    private void crowd(int size) {
        tell("/crowd/" + size);
        game.waitFor(mc -> Model.current().people().size() == 2 + size + size / 12, 100);
    }

    private void until(Standing standing, int ticks) {
        game.waitFor(mc -> LocalChat.standing() == standing, ticks);
        game.waitTicks(4);
        check("it says " + standing, HomeRun::tabbed);
    }

    private void night(boolean on) {
        command(on ? "time set 18000" : "time set 1500");
        game.waitTicks(20);
    }

    private void meadow() {
        command("gamemode creative @a", "weather clear", "tp @a 600 200 600");
        game.waitTicks(100);
        command("execute as @a at @s positioned over motion_blocking_no_leaves run tp @s ~ ~3 ~ -35 2");
        game.waitTicks(160);
        join();
        game.waitFor(mc -> LocalChat.tabs().contains("Quests"), 200);
    }

    void over() {
        meadow();
        command("give @a minecraft:stick[custom_name=\"Amber Ingot\"] 7", "give @a minecraft:stick[custom_name=\"Kelp String\"] 5");
        game.runOnClient(mc -> {
            int x = mc.player.getBlockX(), z = mc.player.getBlockZ();
            Overhead.everywhere = true;
            Pins.add(new Pins.Pin("Old Mill", x + 190, 60, z + 200, Brand.ACCENT));
            Pins.add(new Pins.Pin("Camp", x + 160, 60, z + 420, 0xFF7CF58A));
            Goals.toggle(new Goals.Goal("Boots 60-65", List.of(new Goals.Need("Amber Ingot", 7), new Goals.Need("Kelp String", 14))));
            Tracked.keep("d41");
        });
        slash(" chat");
        for (boolean dark : new boolean[] {false, true}) {
            String time = dark ? "-night" : "-day";
            mode("creative");
            night(dark);
            game.waitTicks(100);
            still("hud" + time);
            game.runOnClient(mc -> LocalChat.popups());
            game.waitTicks(44);
            still("popups" + time);
            game.waitTicks(180);
            arrange();
            double[] quest = middle("Quest");
            aimAt(quest[0], quest[1]);
            tap();
            game.waitTicks(8);
            still("editor" + time);
            press(ESCAPE, 8);
            type("Meet at the dock @de");
            game.waitTicks(14);
            still("chat" + time);
            shut();
            mode("survival");
            inventory();
            input.setCursorPos(640, 900);
            game.waitTicks(40);
            still("sidebar" + time);
            input.setCursorPos(1560, 330);
            game.waitTicks(20);
            still("sidebar-item" + time);
            shut();
        }
    }

    void menu() {
        meadow();
        show("Home");
        game.waitTicks(320);
        for (boolean dark : new boolean[] {false, true}) {
            night(dark);
            for (String page : List.of("Home", "Level", "Quests", "Lookup", "Settings")) {
                show(page);
                game.waitTicks(40);
                if (page.equals("Quests")) press("Finish 8 world events");
                input.setCursorPos(4, 4);
                game.waitTicks(20);
                shot(page + (dark ? "-night" : "-day"));
            }
        }
        shut();
    }

    void choosing(String tab, String... rows) {
        wynncraft();
        input.resizeWindow(2560, 1440);
        join();
        game.waitFor(mc -> LocalChat.tabs().contains(tab), 200);
        for (int i = 0; i < rows.length; i++) {
            if (i % 2 == 0) {
                if (i > 0) thaw();
                scale(i == 0 ? 0 : 3);
                show(tab);
                game.waitTicks(tab.equals("Home") ? 600 : 60);
                aim(300, 120);
                freeze();
                roll(.7);
            }
            glide(rows[i], .5);
            roll(.2);
            tap();
            roll(1.1);
        }
        thaw();
        shut();
    }

    void play() {
        wynncraft();
        join();
        for (int size : new int[] {1, 12, 150}) {
            crowd(size);
            open("home");
            shot("home-" + size);
            shut();
        }
        look(false);
        open("home");
        shot("home-150-dark");
        input.typeChars("ostr");
        game.waitTicks(10);
        shot("home-find");
        press("Ostrea");
        game.waitTicks(10);
        shot("home-person");
        shut();
        look(true);
        shop();
        picture();
        tell("/visit");
        tell("/crowd/12");
        game.waitFor(mc -> Model.current().access().guest() && Model.current().people().size() > 5, 60);
        open("home");
        shot("home-guest");
        shut();
    }

    void faces() {
        join();
        crowd(150);
        game.waitTicks(40);
        int people = game.computeOnClient(mc -> Model.current().people().size());
        check("150 people are online, and nobody is looked up before a screen shows them", () -> people > 150 && Strangers.ASKED.isEmpty());
        Strangers.silent = true;
        open("home");
        game.waitTicks(20);
        shot("faces-silent");
        check("Home is there although nobody answers", () -> ui().title().equals("Home") && Strangers.known() == 0 && Strangers.ASKED.size() == 1);
        shut();
        Strangers.silent = false;
        game.waitTicks(620);
        open("home");
        game.waitTicks(40);
        check("after opening it again the faces come by themselves", () -> Strangers.known() > 0);
        shot("faces-first");
        quiet("after faces that came one by one");
        game.waitTicks(30);
        Strangers.stalled = true;
        int before = Strangers.HUNG.size(), looked = Strangers.LOOKUPS.size(), loaded = Strangers.DOWNLOADS.size();
        open("home");
        game.waitFor(mc -> Strangers.DOWNLOADS.size() > loaded, 100);
        input.typeChars("ostr");
        game.waitTicks(10);
        check("Home and its search stay usable while a skin hangs", () -> ui().title().equals("Home") && Strangers.BUSY.get() == 1);
        shot("faces-hanging");
        for (int i = 0; i < 4; i++) press(InputConstants.KEY_BACKSPACE, 1);
        game.waitFor(mc -> Strangers.HUNG.size() > before, 200);
        double hung = Strangers.HUNG.getLast() / 1e9;
        check("the hanging skin was given up after about 5 seconds, %.2f".formatted(hung), () -> hung > 4.9 && hung < 5.6);
        game.waitTicks(100);
        shut();
        Strangers.stalled = false;
        game.waitTicks(540);
        check("it counts as a failure: nobody else was asked in the next 5 seconds, nor once it is closed", () -> Strangers.LOOKUPS.size() == looked + 1 && Strangers.DOWNLOADS.size() == loaded + 1);
        open("home");
        game.waitTicks(900);
        shot("faces-then");
        quiet("after the last closing");
        int asked = Strangers.ASKED.size(), known = game.computeOnClient(mc -> Strangers.known());
        double gap = IntStream.range(1, Strangers.LOOKUPS.size()).mapToLong(i -> Strangers.LOOKUPS.get(i) - Strangers.LOOKUPS.get(i - 1)).min().orElse(0) / 1e6;
        check("the same people the whole time, so the connection held", () -> Model.current().people().size() == people);
        check("one person at a time, at least %.0f ms apart".formatted(gap), () -> Strangers.most == 1 && !Strangers.crossed && gap >= 499);
        check("everyone on screen has a face, and only the two failures were asked for twice: %d faces, %d lookups, %d downloads".formatted(known, asked, Strangers.DOWNLOADS.size()), () -> known == asked - 2 && known >= 8 && known <= 90 && Strangers.DOWNLOADS.size() == known + 1 && new HashSet<>(Strangers.ASKED).size() == known);
        game.runOnClient(mc -> LocalChat.kick());
        game.waitTicks(20);
    }

    private void quiet(String when) {
        shut();
        game.waitTicks(20);
        int looked = Strangers.LOOKUPS.size(), loaded = Strangers.DOWNLOADS.size();
        game.waitTicks(80);
        check("nothing starts in four seconds with Home closed, " + when, () -> Strangers.LOOKUPS.size() == looked && Strangers.DOWNLOADS.size() == loaded);
    }

    void everyPage() {
        Settings.MAP_PAINT.set(false);
        Painter.rehearsal = true;
        overhead();
        join();
        crowd(150);
        game.waitTicks(60);
        check("all seven pages are there, and none is left out", () -> List.copyOf(LocalChat.tabs()).equals(TABS));
        game.waitFor(mc -> Terrain.now() != null && Terrain.now().whole(), 1200);
        int rounds = Integer.getInteger("play.rounds", 24);
        long first = 0, last = 0;
        for (int round = 1; round <= rounds; round++) {
            boolean seen = round == 1 || round == rounds;
            int wait = seen ? 20 : 5;
            for (String tab : TABS) {
                game.runOnClient(mc -> LocalChat.show(tab));
                input.setCursorPos(700 + round * 7, 420 + round * 5);
                game.waitTicks(wait);
                if (seen && tab.equals("Map")) {
                    game.waitFor(mc -> WorldMap.get().settled(), 400);
                    check("the map shows the real land in round " + round, () -> WorldMap.get().tiles() != null && WorldMap.get().tiles().shown() > 0);
                }
                if (seen && tab.equals("Quests")) check("the quests are filled in round " + round, () -> filled(true));
                if (seen) shot("round-" + round + "-" + tab);
                shut();
            }
            game.runOnClient(mc -> Overhead.arrange());
            game.waitFor(mc -> Stage.hud().open(), 40);
            game.waitTicks(wait);
            shut();
            press(InputConstants.KEY_T, 2);
            game.runOnClient(mc -> LocalChat.picture());
            game.waitTicks(wait);
            check("the picture is open in round " + round, LocalChat::large);
            shut();
            if (round % 4 != 0) continue;
            game.waitTicks(20);
            last = heap();
            if (round == 4) first = last;
            long direct = ManagementFactory.getPlatformMXBeans(BufferPoolMXBean.class).stream().mapToLong(BufferPoolMXBean::getMemoryUsed).sum() / 1048576;
            say("memory after %d rounds: %d MiB heap, %d MiB direct buffers".formatted(round, last, direct));
        }
        long grown = last - first;
        check("the heap stays level, %d MiB more after %d rounds than after 4".formatted(grown, rounds), () -> grown <= 12);
        new Pages(this).leaks();
    }

    void outside() {
        wynncraft();
        check("nothing is known about this player yet", () -> Model.current().access() == null);
        game.runOnClient(mc -> Model.accept(new Wire.Notice("guest_ended", "Your guest pass ended. Ask for a new one in Discord.", null)));
        join();
        open("home");
        check("a notice before the first access leaves the normal page and the shop alone", () -> ui().title().equals("Home") && LocalChat.tabs().contains("Shop"));
        shut();
        tell("/as/unlinked");
        game.waitFor(mc -> "unlinked".equals(Model.current().access().state()), 60);
        open("");
        check("a new player lands on Home, with everything that needs no link beside it", () -> ui().title().equals("Home") && tabbed());
        shot("outside-unlinked");
        for (String state : new String[] {"none", "ended"}) {
            tell("/as/" + state);
            game.waitTicks(20);
            shot("outside-" + state);
        }
        arriving();
        tell("/as/unlinked");
        game.waitTicks(20);
        check("the shop leaves with the account and the other tabs stay", () -> !LocalChat.tabs().contains("Shop") && LocalChat.tabs().size() == 6);
        for (int i = 0; i < 10 && !game.computeOnClient(mc -> ui().spoken()[0].equals("Open Discord")); i++) press(InputConstants.KEY_TAB, 1);
        press(ENTER, 4);
        check("the button asks before it opens Discord", () -> Client.shown() instanceof ConfirmLinkScreen);
        press(ESCAPE, 4);
        quests();
        remembered();
    }

    private void arriving() {
        tell("/as/member");
        crowd(12);
        game.waitTicks(30);
        int looked = Strangers.LOOKUPS.size(), flying = 0;
        for (int i = 0; i < 80; i++) {
            flying += game.computeOnClient(mc -> {
                float now = Stage.main().now();
                return (int) IntStream.range(0, ui().quads.count()).filter(quad -> Math.abs(ui().quads.shift(quad, now, false)) + Math.abs(ui().quads.shift(quad, now, true)) > .5f).count();
            });
            game.waitTick();
        }
        int came = Strangers.LOOKUPS.size() - looked, moved = flying;
        check("%d faces came in and nothing flew, %d times".formatted(came, moved), () -> came > 2 && moved == 0);
        check("the normal page and the shop come by themselves", () -> ui().title().equals("Home") && LocalChat.tabs().contains("Shop"));
        shot("outside-member");
    }

    private void quests() {
        tell("/as/member");
        until(Standing.CONNECTED, 60);
        show("Quests");
        game.waitFor(mc -> told().contains(EVENT), 200);
        check("the Quests page opens and fills, the event included", () -> filled(true) && !told().contains("As of"));
        shot("quests-filled");
        tell("/down");
        game.waitTicks(60);
        check("three seconds without a connection show nothing", () -> LocalChat.standing() == Standing.CONNECTED);
        until(Standing.UNREACHABLE, 200);
        check("without a connection it says so, marks the quests as old and leaves out the event", () -> filled(false) && told().contains("Can't connect") && told().contains("As of"));
        shot("quests-old");
        tell("/up");
        until(Standing.CONNECTED, 1200);
        game.waitFor(mc -> told().contains(EVENT), 200);
        check("it fills itself when the server is back", () -> filled(true) && !told().contains("As of"));
        tell("/as/unlinked");
        until(Standing.NOT_LINKED, 60);
        check("nothing of it is left once the account is unlinked", () -> bare() && told().contains("Link your account"));
        shot("quests-unlinked");
        tell("/as/member");
        until(Standing.CONNECTED, 60);
        shut();
    }

    private void remembered() {
        game.runOnClient(mc -> LocalChat.kick());
        until(Standing.AWAY, 60);
        check("last time is kept for the next start", LocalChat::remembered);
        tell("/stranger");
        game.runOnClient(mc -> LocalChat.connect(PORT));
        until(Standing.NOT_LINKED, 200);
        game.waitTicks(20);
        check("a sign-in refused as not linked deletes it, without any access frame", () -> !LocalChat.remembered() && Model.current().access() == null);
        game.runOnClient(mc -> LocalChat.kick());
        until(Standing.AWAY, 60);
        show("Quests");
        check("and nothing old comes back", () -> bare() && told().contains("Join Wynncraft"));
        shot("quests-left");
        shut();
        tell("/friend");
    }

    private void shop() {
        open("shop");
        shot("shop");
        press("Ring");
        press("Buy");
        game.waitTicks(8);
        shot("shop-sure");
        press("Yes, buy");
        game.waitTicks(10);
        shot("shop-refused");
        check("the refusal took nothing", () -> coins() == 540);
        press("Buy");
        press("Yes, buy");
        game.waitTicks(16);
        check("the second try bought it", () -> coins() == 140);
        press("Wear");
        game.waitTicks(16);
        check("and it is worn", () -> "frame-ring".equals(Model.current().me().look().get("frame")));
        shot("shop-worn");
        aim(330, 120);
        for (int page = 1; page >= 0; page--) {
            int to = page;
            input.scroll(to == 1 ? -1 : 1);
            game.waitTicks(10);
            check("the wheel over a card turns to page " + (to + 1), () -> LocalChat.shopPage() == to);
            if (to == 1) shot("shop-more");
        }
        shut();
    }

    private void picture() {
        type("a draft");
        game.runOnClient(mc -> LocalChat.picture());
        game.waitTicks(20);
        still("picture");
        Set<Integer> frames = new TreeSet<>();
        for (int i = 0; i < 30; i++) {
            frames.add(game.computeOnClient(mc -> LocalChat.frame()));
            game.waitTick();
        }
        check("the GIF moves, it showed the frames " + frames, () -> frames.size() > 3);
        int[] middle = game.computeOnClient(mc -> new int[] {mc.getWindow().getWidth() / 2, mc.getWindow().getHeight() / 2});
        input.setCursorPos(middle[0], middle[1]);
        tap();
        check("a click on the picture keeps it", LocalChat::large);
        input.setCursorPos(8, 8);
        tap();
        kept("a click beside it");
        game.runOnClient(mc -> LocalChat.picture());
        game.waitTicks(4);
        press(ESCAPE, 2);
        kept("Esc");
        game.runOnClient(mc -> LocalChat.picture());
        game.waitTicks(4);
        tell("/gone");
        game.waitFor(mc -> !LocalChat.large(), 60);
        kept("deleting the message");
        shut();
    }

    private void kept(String how) { check(how + " closes only the picture and keeps the draft", () -> !LocalChat.large() && Client.shown() instanceof ChatScreen screen && LocalChat.draft(screen).equals("a draft")); }
}
