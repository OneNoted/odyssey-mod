package odyssey.net;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Ahead {
    private static final Map<String, Long> seen = new HashMap<>(), ours = new HashMap<>(), told = new HashMap<>();
    private static Model.Me sent;
    private static boolean joining;

    private Ahead() {}

    static synchronized void join() {
        joining = true;
        told.clear();
    }

    static synchronized Wire.News heard(Wire.News news) {
        if (news instanceof Model.Moment moment && "progress".equals(moment.kind()) && moment.by() != null) {
            long already = Math.min(moment.by(), told.getOrDefault(moment.id(), 0L));
            if (already == 0) return news;
            told.merge(moment.id(), -already, Long::sum);
            return already == moment.by() ? null : new Model.Moment("progress", null, moment.text(), null, null, null, null, null, moment.id(), moment.icon(), moment.by() - already, moment.done(), moment.goal(), moment.guild(), moment.preview());
        }
        if (!(news instanceof Model.Me me)) return news;
        sent = me;
        if (me.quests() != null) for (Model.Quest quest : me.quests()) {
            Long before = seen.put(quest.id(), quest.done());
            long known = before == null ? 0 : Math.clamp(quest.done() - before, 0, ours.getOrDefault(quest.id(), 0L));
            if (known == 0) continue;
            ours.merge(quest.id(), -known, Long::sum);
            if (!joining) told.merge(quest.id(), known, Long::sum);
        }
        joining = false;
        return shown();
    }

    private static Model.Me shown() {
        if (sent.quests() == null) return sent;
        List<Model.Quest> quests = new ArrayList<>();
        for (Model.Quest quest : sent.quests()) {
            long more = ours.getOrDefault(quest.id(), 0L);
            quests.add(more == 0 ? quest : new Model.Quest(quest.id(), quest.kind(), quest.icon(), quest.text(), quest.done() + more, quest.goal(), quest.other(), quest.people(), quest.ends_at(), quest.state(), quest.coins(), quest.note(), null));
        }
        return new Model.Me(sent.level(), sent.xp(), sent.from(), sent.to(), sent.coins(), sent.pay(), sent.waiting(), sent.cards(), quests, sent.look());
    }

    public static synchronized void did(String what) {
        if (Model.current().me() == null || sent == null || sent.quests() == null) return;
        List<Model.Moment> steps = new ArrayList<>();
        for (Model.Quest quest : shown().quests()) {
            if (!what.equals(quest.icon()) || "guild".equals(quest.kind()) || !quest.open() || quest.done() >= quest.goal()) continue;
            ours.merge(quest.id(), 1L, Long::sum);
            steps.add(new Model.Moment("progress", null, quest.text(), null, null, null, null, null, quest.id(), quest.icon(), 1L, quest.done() + 1, quest.goal(), false, null));
        }
        if (steps.isEmpty()) return;
        Model.accept(shown());
        steps.forEach(Model::accept);
    }
}
