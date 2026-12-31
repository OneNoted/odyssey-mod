package odyssey.game;

import java.nio.file.Path;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import odyssey.Brand;
import odyssey.map.Claims;
import odyssey.map.Terrain;
import odyssey.map.WorldMap;
import odyssey.net.Bridge;
import odyssey.net.Model;
import odyssey.settings.Folders;

public final class Wynncraft {
    private static final UUID WORLD = UUID.fromString("16ff7452-714f-2752-b3cd-c3cb2068f6af");
    private static final Pattern NUMBERED = Pattern.compile("\\s*Global \\[[A-Z]{2,3}[0-9]{1,3}]\\s*");
    private static final String AGENT = "guild-mod/" + Brand.VERSION;
    private static final int OFTEN = 10;
    private static final Minecraft MC = Minecraft.getInstance();
    public static BooleanSupplier wanted = Wynncraft::address;
    public static boolean rehearsal;
    private static ClientLevel level;
    private static ServerData seen;
    private static boolean home, named;
    private static volatile boolean on;
    private static int ticks;

    private Wynncraft() {}

    static void start(Folders folders) {
        Claims.start(Brand.SERVER, AGENT, Wynncraft::there);
        WorldMap.start(folders.land(), folders.pins(), new WorldMap.Player() {
            @Override
            public boolean here() { return MC.player != null && on && (rehearsal || named); }
            @Override
            public double x() { return MC.player.getX(); }
            @Override
            public double z() { return MC.player.getZ(); }
            @Override
            public float yaw() { return MC.player.getYRot(); }
        }, Health.LOG::warn);
        Path land = folders.land(), theirs = FabricLoader.getInstance().getGameDir().resolve("wynntils/cache/maps");
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick(client, land, theirs));
    }

    private static void tick(Minecraft client, Path land, Path theirs) {
        if (client.level != level) {
            level = client.level;
            on = level != null && wanted.getAsBoolean();
            named = false;
        }
        if (ticks++ % OFTEN != 0) return;
        named = on && named();
        WorldMap.own(Model.current().access() == null ? null : Model.current().access().guild());
        if (WorldMap.wantsLand(on)) Terrain.start(land, theirs, AGENT, () -> WorldMap.wantsLand(on), Health.LOG::info);
    }

    private static boolean named() {
        PlayerInfo info = MC.getConnection() == null ? null : MC.getConnection().getPlayerInfo(WORLD);
        return info != null && info.getTabListDisplayName() != null && NUMBERED.matcher(info.getTabListDisplayName().getString().replaceAll("§.", "")).matches();
    }

    static boolean there() { return on; }

    static boolean address() {
        ServerData server = MC.getCurrentServer();
        if (server != seen) {
            seen = server;
            home = server != null && Bridge.eligible(server.ip);
        }
        return home;
    }
}
