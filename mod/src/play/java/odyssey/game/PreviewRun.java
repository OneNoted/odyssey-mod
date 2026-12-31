package odyssey.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import odyssey.net.Bridge;
import odyssey.net.Model;
import odyssey.net.Server;
import odyssey.net.Wire;

@SuppressWarnings("UnstableApiUsage")
public final class PreviewRun {
    private static final String MANAGER = "Brannoc";
    private final HttpClient http = HttpClient.newHttpClient();
    private final String lab = "http://127.0.0.1:" + Integer.getInteger("play.lab");
    private final ClientGameTestContext game;
    private final Consumer<String> shot;
    private final List<Model.Moment> heard = new CopyOnWriteArrayList<>();
    private String person;

    public PreviewRun(ClientGameTestContext game, Consumer<String> shot) {
        this.game = game;
        this.shot = shot;
    }

    private JsonElement ask(String path, JsonObject body) {
        try {
            var request = HttpRequest.newBuilder(URI.create(lab + path)).timeout(Duration.ofSeconds(15));
            if (body != null) request.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString()));
            var answer = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            if (answer.statusCode() / 100 != 2) throw new AssertionError(path + " returned " + answer.statusCode());
            return answer.body().isEmpty() ? null : JsonParser.parseString(answer.body());
        } catch (java.io.IOException | InterruptedException broken) {
            throw new AssertionError(path, broken);
        }
    }

    private JsonElement press(int type, JsonObject data) {
        int before = ask("/lab/interactions", null).getAsJsonArray().size();
        JsonObject body = new JsonObject(), message = new JsonObject();
        message.addProperty("id", "5555");
        body.addProperty("person", person);
        body.addProperty("type", type);
        body.add("message", message);
        body.add("data", data);
        ask("/lab/interactions", body);
        for (int i = 0; i < 100; i++) {
            JsonArray answers = ask("/lab/interactions", null).getAsJsonArray();
            if (answers.size() > before) return answers.get(answers.size() - 1);
            game.waitTicks(2);
        }
        throw new AssertionError("Discord got no answer");
    }

    private JsonElement choose(JsonElement page, String menu, String value) {
        JsonObject data = new JsonObject();
        JsonArray values = new JsonArray();
        values.add(value);
        data.addProperty("custom_id", find(page, menu));
        data.addProperty("component_type", 3);
        data.add("values", values);
        return press(3, data);
    }

    private static String find(JsonElement node, String menu) {
        String found = search(node, menu);
        if (found == null) throw new AssertionError("No menu " + menu);
        return found;
    }

    private static String search(JsonElement node, String menu) {
        if (node.isJsonArray()) for (JsonElement one : node.getAsJsonArray()) {
            String found = search(one, menu);
            if (found != null) return found;
        }
        if (!node.isJsonObject()) return null;
        JsonObject all = node.getAsJsonObject();
        if (all.has("placeholder") && all.get("placeholder").getAsString().equals(menu)) return all.get("custom_id").getAsString();
        for (var one : all.entrySet()) {
            String found = search(one.getValue(), menu);
            if (found != null) return found;
        }
        return null;
    }

    public void play() {
        JsonObject manager = ask("/lab", null).getAsJsonObject().getAsJsonArray("players").asList().stream().map(JsonElement::getAsJsonObject)
            .filter(one -> one.get("name").getAsString().equals(MANAGER)).findFirst().orElseThrow();
        person = manager.get("id").getAsString();
        UUID account = UUID.fromString(manager.get("uuid").getAsString());
        var user = new Server.Player(account, MANAGER, proof -> {
            JsonObject body = new JsonObject();
            body.addProperty("selectedProfile", account.toString());
            body.addProperty("serverId", proof);
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + Integer.getInteger("play.mojang") + "/session/minecraft/join")).header("Content-Type", "application/json");
            http.send(request.POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(), HttpResponse.BodyHandlers.discarding());
        });
        var watch = Model.events(news -> { if (news instanceof Model.Moment moment) heard.add(moment); });
        try {
            game.runOnClient(mc -> Chat.bridge = new Bridge(new Server(lab, true), user, net.minecraft.SharedConstants.getCurrentVersion().name()));
            game.waitFor(mc -> Model.current().access() != null && "member".equals(Model.current().access().state()), 600);
            JsonObject command = new JsonObject();
            command.addProperty("name", "settings");
            JsonElement page = choose(press(2, command), "Jump to…", "progression");
            for (String kind : List.of("progress", "card", "coins", "event", "gift", "level")) {
                heard.clear();
                page = choose(page, "Preview…", kind);
                if (!page.toString().contains("Preview sent to your game.")) throw new AssertionError(kind + ": " + page);
                game.waitFor(mc -> !heard.isEmpty(), 100);
                Model.Moment moment = heard.getFirst();
                if (!kind.equals(moment.kind()) || !Boolean.TRUE.equals(moment.preview())) throw new AssertionError(kind + " arrived as " + moment);
                game.waitFor(mc -> Rewards.showing() || Sky.playing(), 1200);
                boolean sky = game.computeOnClient(mc -> Sky.playing());
                System.out.println("[play] preview " + kind + " " + (sky ? "played in the sky" : "came into the corner") + ": " + moment);
                game.waitTicks(sky ? 80 : 26);
                shot.accept("preview-" + kind);
                game.waitFor(mc -> !Rewards.showing() && !Sky.playing(), 1200);
            }
        } finally {
            try {
                watch.close();
            } catch (Exception stuck) {
                throw new AssertionError(stuck);
            }
            game.runOnClient(mc -> {
                Chat.bridge.close();
                Chat.bridge = null;
            });
        }
    }
}
