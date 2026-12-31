package odyssey.game;

import java.time.ZonedDateTime;
import java.util.Objects;
import java.util.function.Consumer;
import odyssey.level.QuestsView;
import odyssey.net.Asks;
import odyssey.net.Bridge;
import odyssey.net.Lists;
import odyssey.net.Model;
import odyssey.net.Wire;

final class Evening implements QuestsView.Source {
    private static final long AGAIN = 30_000_000_000L;
    private volatile Lists.Events events;
    private volatile String person;
    private volatile boolean used, wanted;
    private volatile long next;

    void start() { Model.events(this::heard); }

    @Override
    public void read() {
        used = true;
        want();
        tick();
    }

    private void want() {
        next = System.nanoTime();
        wanted = true;
    }

    void tick() {
        Bridge bridge = Chat.connection();
        Model.Access access = Model.current().access();
        if (!wanted || System.nanoTime() - next < 0 || bridge == null || !bridge.online() || access == null || !access.admitted()) return;
        next = System.nanoTime() + AGAIN;
        String asked = person;
        bridge.list(Lists.Page.EVENTS, null, value -> {
            if (!(value instanceof Lists.Events all) || !Objects.equals(asked, person)) return;
            if (!all.equals(events)) events = all;
            wanted = false;
        });
    }

    private void heard(Wire.News news) {
        if (news instanceof Model.Access access) {
            String now = access.state() + access.person();
            if (!now.equals(person)) events = null;
            person = now;
            if (used) want();
        }
        if (used && news instanceof Wire.Notice notice && notice.code() != null && notice.code().startsWith("event_")) want();
        if (used && news instanceof Model.Moment moment && ("progress".equals(moment.kind()) || "event".equals(moment.kind())) && !Boolean.TRUE.equals(moment.preview())) want();
    }

    @Override
    public Lists.Events events() { return events; }

    @Override
    public boolean guest() { return Model.current().access() != null && Model.current().access().guest(); }

    @Override
    public ZonedDateTime time() { return ZonedDateTime.now(); }

    @Override
    public void swap(String quest, Consumer<String> answer) { Home.ask(Asks.swap(quest), answer); }

    @Override
    public void join(String event, Consumer<String> answer) {
        Home.ask(Asks.join(event), refusal -> {
            if (refusal == null) read();
            answer.accept(refusal);
        });
    }
}
