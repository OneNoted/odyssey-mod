package odyssey.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

final class ClaimsTest {
    private static final String LIST = "{\"guilds\":[{\"id\":\"a\",\"name\":\"Flint\",\"prefix\":\"FL\",\"color\":1193046}],\"territories\":[{\"name\":\"Ridge\",\"guild\":0,\"since\":null,\"hq\":false}]}";
    private final List<String> asked = new ArrayList<>();
    private boolean there = true;
    private Claims.Answer next = new Claims.Answer(200, "W/\"one\"", LIST);
    private final Claims claims = new Claims(tag -> {
        asked.add(String.valueOf(tag));
        if (next == null) throw new IOException("offline");
        return next;
    }, Runnable::run, () -> there);

    private static long at(int seconds) { return 5_000_000_000_000L + seconds * 1_000_000_000L; }

    @Test
    void itAsksEveryThirtySecondsAndSendsTheTagBackAsItCame() {
        for (int second = 0; second <= 60; second++) claims.look(at(second));
        assertEquals(List.of("null", "W/\"one\"", "W/\"one\""), asked);
        assertEquals("Flint", claims.look(at(61)).owner("Ridge").name());
    }

    @Test
    void awayFromWynncraftItNeverAsks() {
        there = false;
        for (int second = 0; second <= 120; second += 10) assertSame(Owners.NONE, claims.look(at(second)));
        assertEquals(List.of(), asked);
        there = true;
        claims.look(at(121));
        assertEquals("Flint", claims.look(at(122)).owner("Ridge").name());
        there = false;
        for (int second = 130; second < 420; second += 10) claims.look(at(second));
        assertEquals(1, asked.size());
        assertEquals(1, claims.look(at(420)).guilds().size());
        assertSame(Owners.NONE, claims.look(at(422)));
    }

    @Test
    void nothingNewKeepsTheSameList() {
        claims.look(at(0));
        Owners first = claims.look(at(1));
        next = new Claims.Answer(304, null, "");
        for (int second = 30; second < 900; second += 30) assertSame(first, claims.look(at(second)));
    }

    @Test
    void anOldListIsDroppedAfterFiveMinutesWithoutAnAnswer() {
        claims.look(at(0));
        for (Claims.Answer bad : new Claims.Answer[] {null, new Claims.Answer(503, null, ""), new Claims.Answer(200, "x", "not a list")}) {
            next = bad;
            claims.look(at(100));
        }
        for (int second = 130; second < 300; second += 30) assertEquals(1, claims.look(at(second)).guilds().size());
        assertSame(Owners.NONE, claims.look(at(301)));
        next = new Claims.Answer(200, "new", LIST);
        claims.look(at(340));
        assertEquals("null", asked.getLast());
        assertEquals(1, claims.look(at(341)).guilds().size());
    }

    @Test
    void aServerWithoutTheListIsAskedAgainOnlyWhenTheMapIsOpened() {
        next = new Claims.Answer(404, null, "");
        for (int second = 0; second < 600; second += 30) claims.look(at(second));
        assertEquals(1, asked.size());
        claims.opened();
        claims.look(at(601));
        assertEquals(2, asked.size());
    }

    @Test
    void timesAreShort() {
        assertEquals(List.of("just now", "5 min", "3 h", "47 h", "2 days"), List.of(Owners.ago(100, 90), Owners.ago(0, 300), Owners.ago(0, 3 * 3600 + 5), Owners.ago(0, 47 * 3600), Owners.ago(0, 48 * 3600)));
    }

    @Test
    void aServerThatStallsOrSendsTooMuchIsGivenUp() throws Exception {
        CountDownLatch over = new CountDownLatch(1);
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", call -> {
            byte[] some = new byte[call.getRequestURI().getPath().equals("/long") ? 300_000 : 1000];
            call.getResponseHeaders().add("ETag", "W/\"one\"");
            call.sendResponseHeaders(200, call.getRequestURI().getPath().equals("/stalls") ? 5000 : 0);
            try (var out = call.getResponseBody()) {
                out.write(some);
                out.flush();
                if (call.getRequestURI().getPath().equals("/stalls")) over.await();
            } catch (InterruptedException | IOException gone) {}
        });
        server.start();
        try {
            URI at = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
            Claims.Answer good = Claims.fetch(at.resolve("/good"), "test", null, Duration.ofSeconds(10));
            assertEquals(1000, good.body().length());
            assertEquals("W/\"one\"", good.tag());
            assertTimeoutPreemptively(Duration.ofSeconds(8), () -> assertThrows(IOException.class, () -> Claims.fetch(at.resolve("/stalls"), "test", null, Duration.ofMillis(400))));
            assertTrue(assertThrows(IOException.class, () -> Claims.fetch(at.resolve("/long"), "test", null, Duration.ofSeconds(10))).getMessage().contains("too long"));
        } finally {
            over.countDown();
            server.stop(0);
        }
    }

    @Test
    void aServerThatIsAwayIsMentionedOnceUntilItWorksAgain() {
        List<String> said = new ArrayList<>();
        var before = Worker.problems;
        Worker.problems = said::add;
        try {
            next = null;
            for (int second = 0; second < 300; second += 30) claims.look(at(second));
            assertEquals(1, said.size());
            next = new Claims.Answer(200, "x", LIST);
            claims.look(at(300));
            next = null;
            for (int second = 330; second < 500; second += 30) claims.look(at(second));
            assertEquals(2, said.size());
        } finally {
            Worker.problems = before;
        }
    }
}
