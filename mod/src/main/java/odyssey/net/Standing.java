package odyssey.net;

import java.util.function.Consumer;

public enum Standing {
    OFF, AWAY, CONNECTING, UNREACHABLE, REFUSED, SESSION, OUTDATED, NOT_LINKED, NOT_INVITED, CONNECTED;

    static Standing access(Model.Access access) {
        if (access.admitted()) return CONNECTED;
        return "unlinked".equals(access.state()) ? NOT_LINKED : NOT_INVITED;
    }

    static Standing failure(int status, String code) {
        return switch (code) {
            case "protocol_invalid", "session_proof_required" -> OUTDATED;
            case "minecraft_session" -> SESSION;
            case "identity_not_linked" -> NOT_LINKED;
            case "token_invalid", "identity_conflict", "invalid_challenge" -> REFUSED;
            default -> status >= 400 && status < 500 && status != 408 && status != 429 ? REFUSED : UNREACHABLE;
        };
    }

    public record State(Standing standing, long since, int status, String code) {
        public State(Standing standing) { this(standing, System.currentTimeMillis(), 0, ""); }

        State change(Standing next, int number, String reason, Consumer<String> log) {
            if (standing == next && status == number && code.equals(reason)) return this;
            var state = new State(next, standing == next ? since : System.currentTimeMillis(), number, reason);
            log.accept("Guild connection " + next + " status=" + number + " code=" + reason);
            return state;
        }
    }
}
