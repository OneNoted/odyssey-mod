package odyssey.net;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class StandingTest {
    @Test void accessAndRetryReasonsStayStable() {
        var lines = new ArrayList<String>();
        var state = new Standing.State(Standing.CONNECTING);
        state = state.change(Standing.UNREACHABLE, 503, "standby", lines::add);
        assertSame(state, state.change(Standing.UNREACHABLE, 503, "standby", lines::add));
        var retry = state.change(Standing.UNREACHABLE, 503, "roster_unavailable", lines::add);
        assertEquals(state.since(), retry.since());
        var expected = List.of(Standing.NOT_LINKED, Standing.NOT_INVITED, Standing.CONNECTED, Standing.CONNECTED);
        int i = 0;
        for (String access : List.of("unlinked", "none", "guest", "member")) {
            var next = Standing.access(new Model.Access(access, "private", null, false, null, null, null));
            retry = retry.change(next, 101, "access", lines::add);
            assertEquals(expected.get(i++), retry.standing());
        }
        assertEquals(5, lines.size());
        assertEquals(Standing.UNREACHABLE, Standing.failure(1012, "restart"));
        assertEquals(Standing.UNREACHABLE, Standing.failure(429, "rate_limited"));
        assertEquals(Standing.SESSION, Standing.failure(0, "minecraft_session"));
        assertEquals(Standing.REFUSED, Standing.failure(4401, "token_invalid"));
        assertEquals(Standing.OUTDATED, Standing.failure(4406, "protocol_invalid"));
    }

    @Test void onlyKnownErrorCodesReachTheLog() {
        for (var body : List.of("<html>not JSON</html>", "null", "[]", "{\"error\":null}",
            "{\"error\":\"secret\"}", "{\"error\":{\"token\":\"private\"}}")) {
            var failure = Server.Refusal.http(400, body);
            assertEquals(400, failure.status);
            assertEquals("http_error", failure.code);
        }
    }

    @Test void challengeSendsAnObjectAndLogsOneLinePerFailureChange() throws Exception {
        var http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var bodies = new LinkedBlockingQueue<String>();
        var lines = new LinkedBlockingQueue<String>();
        var attempts = new AtomicInteger();
        http.createContext(Server.CHALLENGE, exchange -> {
            try (exchange) {
                bodies.add(exchange.getRequestMethod() + " " + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                boolean retry = attempts.incrementAndGet() <= 2;
                byte[] body = (retry ? "{\"error\":\"invalid_request\",\"message\":\"private\"}" : "").getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(retry ? 400 : 426, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        http.start();
        var server = new Server("http://127.0.0.1:" + http.getAddress().getPort(), true);
        var player = new Server.Player(UUID.randomUUID(), "private", ignored -> fail());
        try (var bridge = new Bridge(server, player, "test", lines::add)) {
            assertFalse(bridge.connected());
            assertEquals("Guild connection REFUSED status=400 code=invalid_request", lines.poll(10, TimeUnit.SECONDS));
            assertEquals("Guild connection OUTDATED status=426 code=protocol_invalid", lines.poll(10, TimeUnit.SECONDS));
            assertEquals(List.of("POST {}", "POST {}", "POST {}"), List.copyOf(bodies));
        } finally { http.stop(0); }
    }
}
