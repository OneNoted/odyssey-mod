package odyssey.game;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import odyssey.Brand;
import odyssey.chat.Lines;
import odyssey.home.Calm;
import odyssey.home.Door;
import odyssey.home.HomeView;
import odyssey.home.Memory;
import odyssey.home.Rehearsal;
import odyssey.level.LevelView;
import odyssey.level.Progress;
import odyssey.level.QuestsView;
import odyssey.net.Asks;
import odyssey.net.Bridge;
import odyssey.net.Lists;
import odyssey.net.Model;
import odyssey.net.Standing;
import odyssey.net.Wire;
import odyssey.platform.Client;
import odyssey.settings.Settings;
import odyssey.shop.Faces;
import odyssey.shop.Looks;
import odyssey.shop.ShopView;
import odyssey.ui.Ui;

final class Home {
    static final Door DOOR = new Door() {
        @Override
        public Now now() { return now; }

        @Override
        public Model.Account player() { return player; }

        @Override
        public boolean invited() { return Lines.discord(Model.current().access()) != null; }

        @Override
        public void open() { Chat.discord(null); }

        @Override
        public void join() { Settings.BRIDGE.set(true); }
    };
    private static final Evening EVENING = new Evening();
    private static final Calm CALM = new Calm();
    private static final int KEEP = 6000;
    private static final Model.Snapshot NOTHING = new Model.Snapshot(null, Map.of(), null, 0);
    private static Model.Account player;
    private static Memory memory;
    private static volatile Door.Now now = new Door.Now(Standing.AWAY, Model.current(), null, null);
    private static Model.Me levelled;
    private static Progress progress;
    private static String ended;
    private static final Map<String, Consumer<String>> WAITING = new HashMap<>();
    private static String person, answered;
    private static final ConcurrentLinkedQueue<String> WORDS = new ConcurrentLinkedQueue<>();
    private static final int PER_TICK = 2, PAUSE = 40;
    private static boolean used, rehearsed, moved, asking;
    private static int ticks;

    private Home() {}

    static void start() {
        whose();
        Model.events(Home::news);
        EVENING.start();
        Model.listen(data -> {
            if (data.access() == null) return;
            memory.see(data, Instant.now());
        });
    }

    private static void whose() {
        var user = Minecraft.getInstance().getUser();
        String id = user.getProfileId().toString();
        if (player != null && player.uuid().equals(id)) return;
        if (player != null) Looks.forget();
        player = new Model.Account(id, user.getName(), true, null);
        Memory mine = memory = new Memory(Mod.FOLDERS.home(), id);
        Thread.startVirtualThread(() -> mine.load(Instant.now()));
    }

    static Standing shown() { return now.standing(); }

    static void stop() { save(memory); }

    private static void keep() {
        Memory mine = memory;
        Thread.startVirtualThread(() -> save(mine));
    }

    private static void save(Memory mine) {
        try {
            mine.save(Instant.now());
        } catch (java.io.IOException full) {
            Health.LOG.warn("Could not keep what Home knew: {}", full.getMessage());
        }
    }

    private static void stand() {
        whose();
        Standing real = Chat.standing(), standing = CALM.show(real, System.nanoTime());
        if (memory.told(real, Model.current().access())) {
            Looks.forget();
            keep();
        }
        Model.Snapshot data = Model.current();
        if (standing == Standing.CONNECTED && data.access() == null) standing = Standing.CONNECTING;
        String since = null;
        if (standing != Standing.CONNECTED && standing != Standing.NOT_LINKED && standing != Standing.NOT_INVITED) {
            Memory.Past past = memory.past(Instant.now());
            if (past != null) {
                data = past.data();
                since = since(past.at());
            } else data = NOTHING;
        } else if (standing != Standing.CONNECTED && data.access() != null && data.access().admitted()) data = NOTHING;
        now = now.next(standing, data, since, ended);
    }

    private static String since(Instant at) {
        var then = at.atZone(ZoneId.systemDefault());
        boolean today = then.toLocalDate().equals(LocalDate.now());
        return "As of " + then.format(DateTimeFormatter.ofPattern(today ? "HH:mm" : "d MMM", Locale.ENGLISH));
    }

    private static Progress progress() {
        Model.Me me = now.data().me();
        if (now.live()) return Progress.current();
        if (me != levelled) progress = Progress.of(levelled = me);
        return progress;
    }

    static void tabs(Map<String, Supplier<Ui.View>> tabs) {
        if (Settings.HOME.get()) tabs.put("Home", Home::home);
        tabs.put("Level", Home::level);
        tabs.put("Quests", Home::quests);
        if (!Settings.SHOP.get()) return;
        if (!used) fetch();
        if (!Looks.empty()) tabs.put("Shop", Home::shop);
    }

    private static Ui.View home() {
        fetch();
        return new HomeView(Heads.ALL, Clock.systemDefaultZone(), DOOR);
    }

    private static Ui.View level() {
        return new LevelView(Home::progress, DOOR);
    }

    private static Ui.View quests() {
        EVENING.read();
        return new QuestsView(EVENING, DOOR);
    }

    private static Ui.View shop() {
        fetch();
        return new ShopView(Heads.ALL, Home::ask, Home::fetch, DOOR);
    }

    static void tick() {
        stand();
        if (ticks % KEEP == KEEP - 1 && now.live()) keep();
        for (int i = 0; i < PER_TICK && !WORDS.isEmpty(); i++) Stage.main().learn(WORDS.poll());
        if (++ticks % PAUSE != 0) return;
        EVENING.tick();
        if (asking) {
            asking = false;
            fetch();
        }
        if (!moved || !WORDS.isEmpty() || !Settings.HOME.get()) return;
        moved = false;
        Model.Snapshot data = Model.current();
        Thread.startVirtualThread(() -> WORDS.addAll(HomeView.words(data)));
    }

    static void fetch() {
        used = true;
        Bridge bridge = Chat.connection();
        if (bridge != null) bridge.list(Lists.Page.SHOP, null, value -> {
            if (!(value instanceof Lists.Shop shop)) return;
            Looks.show(shop);
            if (Client.shown() instanceof StageScreen) Stage.main().retab();
        });
    }

    static void ask(Wire.Action action, Consumer<String> answer) {
        WAITING.put(action.id(), answer);
        Bridge bridge = Chat.connection();
        if (bridge != null && bridge.submit(action)) return;
        WAITING.remove(action.id());
        answer.accept(Asks.OFFLINE);
    }

    static boolean answered(Wire.Ack ack) { return ack.id().equals(answered); }

    private static void news(Wire.News news) {
        if (news instanceof Wire.Ack ack) {
            Consumer<String> answer = WAITING.remove(ack.id());
            if (answer == null) return;
            answered = ack.id();
            answer.accept(ack.ok() ? null : ack.reason() == null ? "" : ack.reason());
        }
        if (news instanceof Model.Access access && (!access.admitted() || !java.util.Objects.equals(person, access.person()))) refuse();
        if (news instanceof Model.Access access && !java.util.Objects.equals(person, access.person())) {
            person = access.person();
            Looks.forget();
        }
        if (news instanceof Model.Access) ended = null;
        if (news instanceof Wire.Notice notice && "guest_ended".equals(notice.code()) && Model.current().access() != null && !Model.current().access().admitted()) ended = Lines.clean(notice.text());
        if (news instanceof Model.Access && Client.shown() instanceof StageScreen) Stage.main().retab();
        moved |= news instanceof Model.People;
        if (!rehearsed && news instanceof Model.People && Settings.HOME.get()) {
            rehearsed = true;
            Clock clock = Clock.systemDefaultZone();
            Rehearsal.of(Brand.MAIN, Brand.ACCENT, List.of(() -> {
                Heads.ALL.prepare();
                return new HomeView(Faces.NONE, clock, DOOR);
            }, () -> new ShopView(Faces.NONE, (action, answer) -> {}, () -> {}, DOOR)));
        }
        if (news instanceof Model.People people && Boolean.TRUE.equals(people.full())) asking = Settings.HOME.get() || Settings.SHOP.get();
        if (used && wanted() && (news instanceof Model.Access || news instanceof Model.Me)) fetch();
    }

    private static boolean wanted() { return Client.shown() instanceof StageScreen || Looks.now() == null; }

    static void dropped() {
        ended = null;
        refuse();
        keep();
    }

    private static void refuse() {
        List<Consumer<String>> all = List.copyOf(WAITING.values());
        WAITING.clear();
        all.forEach(answer -> answer.accept(Asks.OFFLINE));
    }
}
