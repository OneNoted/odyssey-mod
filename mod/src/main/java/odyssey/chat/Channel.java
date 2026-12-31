package odyssey.chat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import odyssey.Brand;
import odyssey.net.Model;
import odyssey.net.Wire;

public final class Channel {
    private static final String REPLY = "/" + Brand.COMMAND + " reply ";
    public enum Status { OFFLINE, MEMBER, GUEST, ENDED, DENIED }
    private Status status = Status.DENIED;
    private boolean selected;
    private String draft, person;
    private final java.util.ArrayDeque<Wire.Say> refused = new java.util.ArrayDeque<>();

    public void refused(Wire.Say say) { refused.add(say); }

    public String opened(String value) {
        if (!value.isEmpty() || refused.isEmpty()) return null;
        Wire.Say say = refused.remove();
        if (say.reply_to() == null) select(true);
        draft = Lines.draft(say);
        return draft;
    }

    public void update(Wire.News news) {
        if (news == null) { status = Status.DENIED; person = null; refused.clear(); }
        else if (news instanceof Model.Access access) {
            String owner = access.owner(person);
            if (!java.util.Objects.equals(person, owner)) refused.clear();
            person = owner;
            status = access.guest() ? Status.GUEST : access.admitted() ? Status.MEMBER : Status.DENIED;
        } else if (news instanceof Wire.Ack ack && ack.ok() && !refused.isEmpty())
            refused.removeIf(say -> say.id().equals(ack.id()));
        else if (status == Status.DENIED && news instanceof Wire.Notice notice && "guest_ended".equals(notice.code()))
            status = Status.ENDED;
    }

    public Status status(boolean connected) { return connected ? status : Status.OFFLINE; }

    static String label(Status status, String until, Clock clock) {
        return Brand.NAME + switch (status) {
            case MEMBER -> "";
            case OFFLINE -> " · Offline";
            case DENIED -> " · No access right now";
            case ENDED -> " · Guest pass ended";
            case GUEST -> {
                if (until == null) yield " · Guest";
                try {
                    var end = Instant.parse(until).atZone(clock.getZone());
                    boolean today = end.toLocalDate().equals(LocalDate.now(clock));
                    yield " · Guest until " + end.format(DateTimeFormatter.ofPattern(today ? "HH:mm" : "d MMM HH:mm", java.util.Locale.ENGLISH));
                } catch (java.time.DateTimeException invalid) { yield " · Guest"; }
            }
        };
    }

    public boolean selected() { return selected; }
    public void select(boolean on) { selected = on; draft = null; }
    public boolean left(boolean enabled, boolean otherServer) {
        if (!selected || enabled && !otherServer) return false;
        select(false);
        return true;
    }

    public void edited(String text) { draft = own(text) ? text : null; }

    public boolean own(String text) {
        return selected && !text.stripLeading().startsWith("/") || text.startsWith(REPLY);
    }

    public boolean send(String text, java.util.function.BiPredicate<String, String> submit) {
        if (!own(text)) return false;
        if (!text.startsWith(REPLY)) return submit.test(text, null);
        int start = text.indexOf(' ', REPLY.length());
        if (start < 0) return false;
        String id = text.substring(REPLY.length(), start);
        return Lines.reply(id) != null && submit.test(text.substring(start + 1), id);
    }

    public boolean guard(String text) {
        if (draft == null || draft.isBlank()) return false;
        String normalized = draft.strip().replaceAll("\\s+", " ");
        return text.equals(normalized) || text.endsWith(" " + normalized) || ("/" + text).equals(normalized);
    }
}
