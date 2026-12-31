package odyssey.level;

import java.util.List;
import java.util.Map;
import odyssey.net.Model;

public record Progress(Integer level, long xp, long from, long to, Integer coins, int pay, int waiting, List<Card> cards, Map<String, String> look) {
    public record Card(String id, String icon, String text, long done, long goal, boolean paid) {}

    private static volatile Progress current;

    public static Progress current() { return current; }
    public static void show(Progress progress) { current = progress; }

    public long left() { return Math.max(0, to - xp); }
    public double share() { return to <= from ? 1 : Math.clamp((xp - from) / (double) (to - from), 0, 1); }

    public static Progress of(Model.Me me) {
        if (me == null) return null;
        if (me.quests() != null) return quests(me);
        List<Card> cards = me.cards() == null ? null : me.cards().stream().map(card -> new Card(card.id(), card.icon(), card.text(), card.done(), card.goal(), card.complete())).toList();
        return new Progress(me.level(), some(me.xp()), some(me.from()), some(me.to()), me.coins() == null ? null : Math.toIntExact(me.coins()), (int) some(me.pay()), (int) some(me.waiting()), cards, me.look());
    }

    private static Progress quests(Model.Me me) {
        List<Model.Quest> today = me.quests().stream().filter(quest -> "daily".equals(quest.kind())).toList();
        List<Card> cards = today.stream().map(quest -> new Card(quest.id(), quest.icon(), quest.text(), quest.done(), quest.goal(), quest.complete())).toList();
        int pay = today.stream().mapToInt(quest -> quest.coins() == null ? 0 : quest.coins()).max().orElse(0);
        return new Progress(me.level(), some(me.xp()), some(me.from()), some(me.to()), me.coins() == null ? null : Math.toIntExact(me.coins()), pay, (int) today.stream().filter(Model.Quest::open).count(), cards, me.look());
    }

    private static long some(Number number) { return number == null ? 0 : number.longValue(); }
}
