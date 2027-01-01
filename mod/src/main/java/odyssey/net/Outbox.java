package odyssey.net;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import odyssey.net.Model.Access;
import odyssey.net.Model.Relay;
import odyssey.net.Wire.*;

final class Outbox {
    private final LinkedHashMap<String, Request> pending = new LinkedHashMap<>();
    private final java.util.Set<String> sent = new java.util.HashSet<>();
    private String person;
    private volatile Relay grant;
    private Relay departed;
    private boolean admitted;

    synchronized List<Say> access(Access access) {
        List<Say> drafts = List.of();
        String owner = access.owner(person);
        if (!Objects.equals(person, owner)) pending.clear();
        else if (!access.admitted()) {
            drafts = pending.values().stream().filter(Say.class::isInstance).map(Say.class::cast).toList();
            pending.clear();
        }
        person = owner;
        admitted = access.admitted();
        Relay next = access.grant();
        if (next != null && departed != null && next.grant() == departed.grant() && next.guild().equals(departed.guild())) next = null;
        else if (next != null) departed = null;
        if (next == null || grant == null || grant.grant() != next.grant() || !grant.guild().equals(next.guild())) clearObserved();
        grant = next;
        pending.values().removeIf(item -> !allowed(item));
        sent.retainAll(pending.keySet());
        return drafts;
    }

    synchronized void leave() {
        if (grant != null) departed = grant;
        clearObserved();
    }

    private void clearObserved() {
        grant = null;
        pending.values().removeIf(item -> item instanceof Observed);
        sent.retainAll(pending.keySet());
    }

    Relay grant() { return grant; }

    private boolean allowed(Request item) {
        if (!(item instanceof Observed observation)) return admitted;
        return grant != null && grant.grant() == observation.grant()
            && (!(item instanceof Line line) || grant.roster().contains(line.author()));
    }

    synchronized boolean add(Request item) {
        return allowed(item) && pending.size() < 256 && pending.putIfAbsent(item.id(), item) == null;
    }

    synchronized void replay() {
        pending.values().removeIf(item -> item instanceof Action action && action.report());
        sent.clear();
    }

    synchronized Request next() {
        if (pending.size() == sent.size()) return null;
        for (Request item : pending.values()) if (sent.add(item.id())) return item;
        return null;
    }

    synchronized Request acknowledge(Ack ack) {
        sent.remove(ack.id());
        return pending.remove(ack.id());
    }
}
