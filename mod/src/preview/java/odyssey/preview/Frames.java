package odyssey.preview;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import odyssey.level.Progress;
import odyssey.net.Model;

public final class Frames {
    private Frames() {}

    public static JsonObject find(String type) {
        for (JsonObject frame : all()) if (frame.get("type").getAsString().equals(type)) return frame;
        throw new IllegalArgumentException("No example of " + type);
    }

    public static Progress me() { return Progress.of(new Gson().fromJson(find("me"), Model.Me.class)); }

    public static List<Model.Moment> moments() { return all().stream().filter(frame -> frame.get("type").getAsString().equals("moment")).map(frame -> new Gson().fromJson(frame, Model.Moment.class)).toList(); }

    private static List<JsonObject> all() {
        try {
            return JsonParser.parseString(Files.readString(Path.of(System.getProperty("frames", "../protocol/v3/frames.json")))).getAsJsonObject().getAsJsonArray("server").asList().stream().map(JsonElement::getAsJsonObject).toList();
        } catch (IOException missing) {
            throw new UncheckedIOException(missing);
        }
    }
}
