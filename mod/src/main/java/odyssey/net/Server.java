package odyssey.net;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.Strictness;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import odyssey.Brand;

public final class Server {
    static final Gson JSON = new GsonBuilder().setObjectToNumberStrategy(com.google.gson.ToNumberPolicy.LONG_OR_DOUBLE).setStrictness(Strictness.STRICT).disableHtmlEscaping().create();
    private static final Duration TIMEOUT = Duration.ofSeconds(15);
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    static final String CHALLENGE = "/api/v1/auth/minecraft/challenge";
    static final String COMPLETE = "/api/v3/auth/minecraft/complete";
    private static class Web { static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(TIMEOUT).build(); }
    private final URI origin;
    private volatile String token;
    private Instant expiry;

    public interface Join { void authorize(String proof) throws Exception; }
    public record Player(UUID id, String name, Join join) {}
    record Challenge(String challenge_id, String server_id, int expires_in, int proof_version) {}
    static final class Refusal extends IOException {
        final int status;
        final String code;
        Refusal(String code) { this(0, code); }
        Refusal(int status, String code) { this.status = status; this.code = code; }

        static Refusal http(int status, String body) {
            try {
                var error = JSON.fromJson(body, JsonObject.class);
                if (error != null && error.has("error") && error.get("error").isJsonPrimitive()) {
                    String code = error.get("error").getAsString();
                    switch (code) {
                        case "invalid_request", "token_invalid", "identity_conflict", "identity_not_linked",
                            "roster_unavailable", "upstream_error", "discord_unavailable", "chat_unverified",
                            "standby", "rate_limited", "reports_off", "not_found", "protocol_invalid", "session_proof_required" -> {
                            return new Refusal(status, code);
                        }
                    }
                }
            } catch (com.google.gson.JsonParseException ignored) {}
            return new Refusal(status, status == 426 ? "protocol_invalid" : "http_error");
        }
    }

    public static IOException invalidSession() { return new Refusal("minecraft_session"); }

    public Server() { this(Brand.SERVER, false); }

    public Server(String address, boolean rehearsal) {
        URI url = URI.create(address.toLowerCase(Locale.ROOT));
        boolean tls = "https".equals(url.getScheme());
        if (url.getHost() == null || url.getRawUserInfo() != null || url.getRawQuery() != null || url.getRawFragment() != null
            || !url.getRawPath().matches("/?") || !tls && !(rehearsal && "http".equals(url.getScheme()) && "127.0.0.1".equals(url.getHost())))
            throw new IllegalArgumentException("Expected a server origin");
        int port = url.getPort();
        origin = URI.create(url.getScheme() + "://" + url.getHost() + (port == -1 || port == (tls ? 443 : 80) ? "" : ":" + port));
    }

    String proof(Challenge challenge, byte[] nonce) throws Exception {
        String id = challenge.challenge_id;
        if (challenge.proof_version != 2) throw new Refusal("session_proof_required");
        if (challenge.expires_in < 1 || challenge.expires_in > 60 || id == null || !id.matches("[A-Za-z0-9_-]{43}")
            || !B64.encodeToString(Base64.getUrlDecoder().decode(id)).equals(id) || challenge.server_id == null
            || !challenge.server_id.matches("[a-f0-9]{40}") || nonce.length != 32) throw new Refusal("invalid_challenge");
        MessageDigest hash = MessageDigest.getInstance("SHA-256");
        for (byte[] field : new byte[][] { Brand.DOMAIN.getBytes(UTF_8), "account".getBytes(UTF_8), origin.toString().getBytes(UTF_8),
            id.getBytes(UTF_8), HexFormat.of().parseHex(challenge.server_id), nonce }) {
            hash.update(ByteBuffer.allocate(4).putInt(field.length).array());
            hash.update(field);
        }
        return HexFormat.of().formatHex(hash.digest(), 0, 20);
    }

    private String request(String path, String post) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(origin.resolve(path)).timeout(TIMEOUT).header("User-Agent", "guild-mod/" + Brand.VERSION)
            .header(Brand.VERSION_HEADER, Brand.VERSION).header("Accept", "application/json");
        if (post == null) {
            String bearer = token;
            if (bearer == null) throw new Refusal("token_invalid");
            request.header("Authorization", "Bearer " + bearer);
        } else request.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(post));
        var answer = Web.HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
        if (answer.statusCode() / 100 == 2) return answer.body();
        throw Refusal.http(answer.statusCode(), answer.body());
    }

    private record Cached(String tag, Object data) {}
    private final Map<String, Cached> cache = new java.util.concurrent.ConcurrentHashMap<>();

    Object list(Lists.Page page, String before) throws Exception {
        String bearer = token;
        if (bearer == null) return null;
        String path = page.path;
        if (before != null && page == Lists.Page.HISTORY) path += "?before=" + java.net.URLEncoder.encode(before, UTF_8);
        var previous = cache.get(path);
        var request = HttpRequest.newBuilder(origin.resolve(path)).timeout(TIMEOUT)
            .header("User-Agent", "guild-mod/" + Brand.VERSION).header("Authorization", "Bearer " + bearer);
        if (previous != null) request.header("If-None-Match", previous.tag);
        var answer = Web.HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
        if (answer.statusCode() == 304 && previous != null) return previous.data;
        if (answer.statusCode() != 200) return null;
        var data = page.decode(answer.body());
        String tag = answer.headers().firstValue("ETag").orElse(null);
        if (page != Lists.Page.PINGS && tag != null && token == bearer && cache.size() < 24) cache.put(path, new Cached(tag, data));
        return data;
    }

    void upload(String id, byte[] png) throws IOException, InterruptedException {
        String bearer = token;
        if (bearer == null || !id.matches("[A-Za-z0-9_-]{1,100}") || png.length > 65536) return;
        var request = HttpRequest.newBuilder(origin.resolve("/api/v3/images/" + id)).timeout(TIMEOUT)
            .header("User-Agent", "guild-mod/" + Brand.VERSION).header("Authorization", "Bearer " + bearer)
            .header("Content-Type", "image/png").PUT(HttpRequest.BodyPublishers.ofByteArray(png)).build();
        Web.HTTP.send(request, HttpResponse.BodyHandlers.discarding());
    }

    boolean signed() { return token != null; }

    String report(Map<String, String> about, Map<String, byte[]> files) throws IOException, InterruptedException {
        String bearer = token, line = "report-" + java.util.UUID.randomUUID();
        if (bearer == null) return "token_invalid";
        var body = new java.io.ByteArrayOutputStream();
        part(body, line, "name=\"payload_json\"", JSON.toJson(about).getBytes(UTF_8));
        int count = 0;
        for (var file : files.entrySet()) if (file.getValue().length > 0) part(body, line, "name=\"files[" + count++ + "]\"; filename=\"" + file.getKey() + "\"", file.getValue());
        body.write(("--" + line + "--\r\n").getBytes(UTF_8));
        var request = HttpRequest.newBuilder(origin.resolve("/api/v3/reports")).timeout(Duration.ofSeconds(60))
            .header("User-Agent", "guild-mod/" + Brand.VERSION).header("Authorization", "Bearer " + bearer)
            .header("Content-Type", "multipart/form-data; boundary=" + line).POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build();
        var answer = Web.HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        return answer.statusCode() == 201 ? "" : Refusal.http(answer.statusCode(), answer.body()).code;
    }

    private static void part(java.io.ByteArrayOutputStream out, String line, String head, byte[] data) throws IOException {
        out.write(("--" + line + "\r\nContent-Disposition: form-data; " + head + "\r\n\r\n").getBytes(UTF_8));
        out.write(data);
        out.write("\r\n".getBytes(UTF_8));
    }

    void forget() { token = null; cache.clear(); }

    WebSocket connect(Player player, WebSocket.Listener listener) throws Exception {
        if (token == null || expiry.isBefore(Instant.now().plusSeconds(30))) {
            Challenge challenge = JSON.fromJson(request(CHALLENGE, "{}"), Challenge.class);
            byte[] nonce = new byte[32];
            new SecureRandom().nextBytes(nonce);
            player.join.authorize(proof(challenge, nonce));
            String body = JSON.toJson(Map.of("challenge_id", challenge.challenge_id, "username", player.name, "client_nonce", B64.encodeToString(nonce)));
            JsonObject session = JSON.fromJson(request(COMPLETE, body), JsonObject.class);
            if (!player.id.toString().equals(session.get("minecraft_uuid").getAsString())) throw new Refusal("identity_conflict");
            expiry = Instant.parse(session.get("expires_at").getAsString());
            token = session.get("token").getAsString();
        }
        URI socket = URI.create("ws" + origin.toString().substring(4) + "/api/v3/ws");
        var opening = Web.HTTP.newWebSocketBuilder().connectTimeout(TIMEOUT)
            .header("User-Agent", "guild-mod/" + Brand.VERSION).header("Authorization", "Bearer " + token)
            .subprotocols(Brand.ID + ".v3").buildAsync(socket, listener);
        try {
            return opening.get();
        } catch (InterruptedException stopped) {
            if (!opening.cancel(true)) opening.thenAccept(WebSocket::abort);
            throw stopped;
        }
    }
}
