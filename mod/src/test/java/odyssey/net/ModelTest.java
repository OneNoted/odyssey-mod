package odyssey.net;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;

class ModelTest {
    @Test void guestPresenceEndsWithGuildChat() throws Exception {
        String examples = Files.readString(Path.of(System.getProperty("frames")));
        var frames = JsonParser.parseString(examples).getAsJsonObject().getAsJsonArray("guest_presence");
        try {
            for (var frame : frames) {
                var news = (Wire.News) Wire.read(frame.toString(), true);
                assertEquals(frame, JsonParser.parseString(news.write()));
                Model.accept(news);
                if (news instanceof Model.Access) {
                    assertTrue(Model.current().people().isEmpty());
                } else {
                    var accounts = Model.current().named("Brannoc").accounts();
                    boolean shared = Model.current().access().guild_chat();
                    assertEquals(shared ? Boolean.TRUE : null, accounts.getFirst().online());
                    assertEquals(shared ? Boolean.FALSE : null, accounts.getLast().online());
                    assertTrue(accounts.stream().allMatch(a -> a.world() == null));
                }
            }
        } finally { Model.reset(); }
    }

    @Test void contract() throws Exception {
        String examples = Files.readString(Path.of(System.getProperty("frames")));
        var frames = JsonParser.parseString(examples).getAsJsonObject();
        for (String side : new String[] {"client", "server"}) for (var frame : frames.getAsJsonArray(side)) {
            var parsed = Wire.read(frame.toString(), side.equals("server"));
            var row = frame.getAsJsonObject();
            if (parsed instanceof Model.Me && row.has("cards") && row.get("cards").isJsonNull()) row.add("quests", row.remove("cards"));
            assertEquals(frame, JsonParser.parseString(parsed.write()));
        }
        for (Lists.Page page : Lists.Page.values()) if (page != Lists.Page.PINGS) {
            var sample = frames.getAsJsonObject("https").get("GET " + page.path);
            Object result = page.decode(sample.toString());
            assertEquals(result, page.decode(Server.JSON.toJson(result)));
        }
        assertNull(Wire.read("{\"type\":\"later\"}", true));
        assertEquals(new Wire.Gone("x"), Wire.read("{\"type\":\"gone\",\"id\":\"x\",\"extra\":1}", true));
        var seen = new ArrayList<Model.Snapshot>();
        var listener = Model.listen(seen::add);
        try {
            Wire.preview(examples);
            var view = Model.current();
            assertEquals(4126, view.after());
            assertEquals(21, view.me().level());
            assertEquals(2, view.named("Scout").level());
            java.util.List<?> tasks = view.me().quests() == null ? view.me().cards() : view.me().quests();
            assertTrue(tasks.size() >= 3);
            assertThrows(UnsupportedOperationException.class, tasks::clear);
            assertThrows(UnsupportedOperationException.class, () -> view.people().clear());
            assertFalse(Model.accept((Wire.News) Wire.read(frames.getAsJsonArray("server").get(6).toString(), true)));
            assertSame(view, seen.getLast());
        } finally { listener.close(); Model.reset(); }
    }
}
