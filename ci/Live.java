package odyssey.net;

import com.google.gson.JsonObject;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.*;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import odyssey.Brand;

public final class Live implements WebSocket.Listener {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private final BlockingQueue<String> frames = new LinkedBlockingQueue<>();
    private final StringBuilder text = new StringBuilder();

    @Override public CompletionStage<?> onText(WebSocket ws, CharSequence part, boolean last) {
        text.append(part);
        if (last) {
            frames.add(text.toString());
            text.setLength(0);
        }
        ws.request(1);
        return null;
    }

    private <T> T receive(Class<T> expected) throws Exception {
        while (true) {
            var raw = frames.poll(5, TimeUnit.SECONDS);
            if (raw == null) throw new AssertionError("Missing " + expected.getSimpleName());
            var value = Wire.read(raw, true);
            if (expected.isInstance(value)) return expected.cast(value);
        }
    }

    private static JsonObject legacy(String path, String json) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(Brand.SERVER + "/api/v1/auth/minecraft/" + path))
            .header("Accept", "application/json").header(Brand.VERSION_HEADER, "0.3.21");
        if (json == null) request.POST(HttpRequest.BodyPublishers.noBody());
        else request.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(json));
        var answer = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
        if (answer.statusCode() != 200) throw new AssertionError("0.3.21 " + path + " HTTP " + answer.statusCode());
        return Server.JSON.fromJson(answer.body(), JsonObject.class);
    }

    private static void signIn(Server server, Server.Player user) throws Exception {
        var challenge = Server.JSON.fromJson(legacy("challenge", null), Server.Challenge.class);
        var nonce = new byte[32];
        new java.security.SecureRandom().nextBytes(nonce);
        user.join().authorize(server.proof(challenge, nonce));
        var form = new JsonObject();
        form.addProperty("challenge_id", challenge.challenge_id());
        form.addProperty("username", user.name());
        form.addProperty("client_nonce", Base64.getUrlEncoder().withoutPadding().encodeToString(nonce));
        var session = legacy("complete", form.toString());
        if (!user.id().toString().equals(session.get("minecraft_uuid").getAsString())
            || session.get("token").getAsString().isBlank()) throw new AssertionError("0.3.21 session");
    }

    public static void main(String[] args) throws Exception {
        var server = new Server();
        var user = new Server.Player(UUID.fromString(args[0]), args[1], proof -> {
            String body = Server.JSON.toJson(Map.of("selectedProfile", args[0].replace("-", ""), "serverId", proof));
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:55483/session/minecraft/join"))
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            if (HTTP.send(request, HttpResponse.BodyHandlers.discarding()).statusCode() != 204) throw new AssertionError("join");
        });
        signIn(server, user);
        long after = 0;
        for (int attempt = 0; attempt < 2; attempt++) {
            var listener = new Live();
            var socket = server.connect(user, listener);
            try {
                socket.sendText(new Wire.Hello(Brand.VERSION, "26.4.1", after).write(), true).join();
                var access = listener.receive(Model.Access.class);
                if (access.grant() == null) throw new AssertionError("Missing member grant");
                if (args[2].equals("login")) return;
                var say = new Wire.Say("say-" + attempt, "test " + attempt, null);
                socket.sendText(say.write(), true).join();
                var ack = listener.receive(Wire.Ack.class);
                if (!ack.ok() || !say.id().equals(ack.id()) || ack.seq() <= after) throw new AssertionError("chat");
                after = ack.seq();
                if (attempt == 0) {
                    var png = new ByteArrayOutputStream();
                    ImageIO.write(new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB), "png", png);
                    var item = new Wire.Item("wynntils", "\udbc0\udc01", "Blade", 42);
                    var line = new Wire.Line("item", access.grant().grant(), user.name(), "trade " + item.encoded(), List.of(item));
                    socket.sendText(line.write(), true).join();
                    var receipt = listener.receive(Wire.Ack.class);
                    if (!receipt.ok() || receipt.image() == null) throw new AssertionError("image grant");
                    server.upload(receipt.image(), png.toByteArray());
                    after = receipt.seq();
                }
                for (var page : Lists.Page.values()) {
                    if ((server.list(page, null) == null) != (page == Lists.Page.EVENTS)) throw new AssertionError(page);
                }
            } finally { socket.abort(); }
        }
    }
}
