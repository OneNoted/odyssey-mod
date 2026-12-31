package odyssey.game;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.blaze3d.platform.NativeImage;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.resources.Identifier;
import odyssey.Brand;
import odyssey.net.Lists;
import odyssey.platform.Client;
import odyssey.platform.Gpu;
import odyssey.settings.Settings;
import odyssey.shop.Faces;
import odyssey.shop.Portraits;
import odyssey.ui.Thing;

final class Heads implements Faces {
    static final Heads ALL = new Heads();
    private static final Identifier ID = Identifier.fromNamespaceAndPath(Brand.ID, "heads");
    private static final int PER_FRAME = 8;
    private static final long PAUSE = 100_000_000;
    private final Portraits portraits = new Portraits(Mod.FOLDERS.heads(), skins(), "guild-mod/" + Brand.VERSION, Heads::lookup);
    private final Map<String, Integer> slots = new HashMap<>();
    private final int[] dots = new int[Thing.WIDE * Thing.TALL];
    private Runnable release;
    private int version;
    private long sent;
    private boolean fresh, more;
    private int asked;

    private Heads() { Thing.draw(dots); }

    void ready() { if (release == null) send(); }

    private static Path skins() {
        String[] given = FabricLoader.getInstance().getLaunchArguments(true);
        for (int i = 0; i + 1 < given.length; i++) if (given[i].equals("--assetsDir")) return Path.of(given[i + 1]).resolve("skins");
        return null;
    }

    void prepare() {
        portraits.prepare();
        Lists.Page.values();
    }

    @Override
    public int slot(String account) {
        if (!Settings.HEADS.get()) return -1;
        portraits.show(account);
        Integer slot = slots.get(account);
        long now = System.nanoTime();
        if (slot == null && portraits.due(account, now)) {
            if (asked++ < PER_FRAME) portraits.ask(account, textures(account), now);
            else more = true;
        }
        return slot == null || release == null ? -1 : slot;
    }

    private static String lookup(String account) {
        var answer = Minecraft.getInstance().services().sessionService().fetchProfile(UUID.fromString(account), true);
        if (answer == null) return null;
        String textures = textures(answer.profile());
        return textures == null ? "" : textures;
    }

    private static String textures(GameProfile profile) {
        for (Property property : profile.properties().get("textures")) return property.value();
        return null;
    }

    private static String textures(String account) {
        var connection = Minecraft.getInstance().getConnection();
        try {
            PlayerInfo info = connection == null ? null : connection.getPlayerInfo(UUID.fromString(account));
            if (info != null) return textures(info.getProfile());
        } catch (IllegalArgumentException odd) {
            return null;
        }
        return null;
    }

    @Override
    public int version() {
        portraits.seen();
        asked = 0;
        if (more) version++;
        more = false;
        for (Portraits.Face face; (face = portraits.next()) != null;) {
            Integer had = slots.get(face.account());
            int slot = had != null ? had : slots.size();
            if (slot == MOST) {
                slots.clear();
                slot = 0;
            }
            slots.put(face.account(), slot);
            for (int y = 0; y < PIXELS; y++) System.arraycopy(face.dots(), y * PIXELS, dots, (slot / COLUMNS * PIXELS + y) * Thing.WIDE + slot % COLUMNS * PIXELS, PIXELS);
            fresh = true;
        }
        if (fresh && System.nanoTime() - sent > PAUSE) send();
        return version;
    }

    @Override
    public void paint() { portraits.paint(); }

    private void send() {
        fresh = false;
        sent = System.nanoTime();
        NativeImage image = new NativeImage(Thing.WIDE, Thing.TALL, false);
        for (int i = 0; i < dots.length; i++) image.setPixel(i % Thing.WIDE, i / Thing.WIDE, dots[i]);
        if (release != null) release.run();
        release = Client.texture(ID, image);
        Gpu.faces(Client.textureView(ID));
        version++;
    }
}
