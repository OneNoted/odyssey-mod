package odyssey.game;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.material.MapColor;
import odyssey.Brand;
import odyssey.map.Claims;
import odyssey.map.Footing;
import odyssey.map.Held;
import odyssey.map.Painted;
import odyssey.map.Places;
import odyssey.map.Terrain;
import odyssey.map.Worker;
import odyssey.map.WorldMap;
import odyssey.net.Bridge;
import odyssey.net.Model;
import odyssey.settings.Folders;
import odyssey.settings.Settings;

public final class Painter {
    private static final int MOST = 2048, RETRY = 20 * 60 * 30, EACH = 2, PAUSE = 40;
    private static final UUID WORLD = UUID.fromString("16ff7452-714f-2752-b3cd-c3cb2068f6af");
    private static final Minecraft MC = Minecraft.getInstance();
    private static final Deque<Loaded> LOADED = new ArrayDeque<>();
    private static final Held HELD = new Held();
    private static final Footing footing = new Footing();
    public static BooleanSupplier wanted = Painter::wynncraft;
    public static boolean rehearsal;
    private static ClientLevel level;
    private static ServerData seen;
    private static boolean home;
    private static volatile Places places;
    private static String name = "";
    private static java.nio.file.Path pictures, theirs;
    private static volatile boolean on;
    private static boolean painting, idle;
    private static int ticks, asked, last, gather;

    private record Loaded(LevelChunk chunk, int tick) {}

    private Painter() {}

    static void start(Folders folders) {
        Claims.start(Brand.SERVER, "guild-mod/" + Brand.VERSION, Painter::there);
        pictures = folders.land();
        theirs = FabricLoader.getInstance().getGameDir().resolve("wynntils/cache/maps");
        WorldMap.start(folders.painted(), folders.land(), folders.pins(), Painter::palette, new WorldMap.Player() {
            @Override
            public boolean here() { return MC.player != null && on && (rehearsal || !name.isEmpty()); }
            @Override
            public double x() { return MC.player.getX(); }
            @Override
            public double z() { return MC.player.getZ(); }
            @Override
            public float yaw() { return MC.player.getYRot(); }
        }, Health.LOG::warn);
        ClientChunkEvents.CHUNK_LOAD.register((world, chunk) -> {
            if (world != level) {
                level = world;
                LOADED.clear();
                on = wanted.getAsBoolean();
                footing.lost();
                name = "";
            }
            if (on && Settings.MAP.get() && Settings.MAP_PAINT.get() && LOADED.size() < MOST && Painted.inside(chunk.getPos().getMinBlockX() >> 4, chunk.getPos().getMinBlockZ() >> 4)) LOADED.add(new Loaded(chunk, ticks));
        });
        ClientTickEvents.END_CLIENT_TICK.register(Painter::tick);
    }

    private static void tick(Minecraft client) {
        ticks++;
        if (ticks % 10 == 0 && WorldMap.wantsLand(on)) Terrain.start(pictures, theirs, "guild-mod/" + Brand.VERSION, () -> WorldMap.wantsLand(on), Health.LOG::info);
        if (on && Settings.MAP.get() && ticks % 10 == 0) name = Footing.numbered(entry());
        if (ticks % 10 == 0) WorldMap.own(Model.current().access() == null ? null : Model.current().access().guild());
        if (!on || client.player == null || client.level != level || !Settings.MAP.get() || !Settings.MAP_PAINT.get()) {
            if (!idle) footing.lost();
            idle = true;
            LOADED.clear();
            return;
        }
        idle = false;
        if (ticks % 10 == 0) {
            if (places == null && !name.isEmpty() && ticks >= asked) {
                asked = ticks + RETRY;
                Thread.ofPlatform().daemon().name("places").start(() -> places = Places.load(Mod.FOLDERS.places(), Mod.FOLDERS.lookup(), "guild-mod/" + Brand.VERSION, Health.LOG::warn));
            }
        }
        footing.step(name, places, client.player.getX(), client.player.getY(), client.player.getZ());
        int walk = footing.walk();
        if (walk != last) {
            last = walk;
            LOADED.clear();
            gather = ticks + PAUSE;
            painting = false;
            Worker.run(() -> HELD.turn(walk));
        }
        if (!painting && footing.proven()) {
            painting = true;
            Worker.run(() -> {
                Painted painted = WorldMap.painted();
                if (painted != null) HELD.trust(walk, painted);
            });
        }
        if (!footing.settled() && !rehearsal) return;
        int x = client.player.getBlockX() >> 4, z = client.player.getBlockZ() >> 4, far = client.options.getEffectiveRenderDistance() + 3;
        if (gather > 0 && ticks >= gather) {
            gather = 0;
            gather(client.level, x, z, far);
        }
        for (int i = 0; i < EACH && !LOADED.isEmpty() && ticks - LOADED.peek().tick >= PAUSE; i++) {
            LevelChunk chunk = LOADED.poll().chunk;
            if (Math.abs((chunk.getPos().getMinBlockX() >> 4) - x) <= far && Math.abs((chunk.getPos().getMinBlockZ() >> 4) - z) <= far) copy(chunk);
        }
    }

    private static void gather(ClientLevel level, int x, int z, int far) {
        List<LevelChunk> near = new ArrayList<>();
        for (int dz = -far; dz <= far; dz++) for (int dx = -far; dx <= far; dx++) {
            LevelChunk chunk = Painted.inside(x + dx, z + dz) ? level.getChunkSource().getChunk(x + dx, z + dz, ChunkStatus.FULL, false) : null;
            if (chunk != null) near.add(chunk);
        }
        near.sort(Comparator.comparingInt(chunk -> Math.max(Math.abs((chunk.getPos().getMinBlockX() >> 4) - x), Math.abs((chunk.getPos().getMinBlockZ() >> 4) - z))));
        LOADED.clear();
        for (LevelChunk chunk : near) if (LOADED.size() < MOST) LOADED.add(new Loaded(chunk, ticks - PAUSE));
    }

    private static String entry() {
        PlayerInfo info = MC.getConnection() == null ? null : MC.getConnection().getPlayerInfo(WORLD);
        return info == null || info.getTabListDisplayName() == null ? "" : info.getTabListDisplayName().getString().replaceAll("§.", "");
    }

    static boolean there() { return on; }

    static boolean wynncraft() {
        ServerData server = MC.getCurrentServer();
        if (server != seen) {
            seen = server;
            home = server != null && Bridge.eligible(server.ip);
        }
        return home;
    }

    private static int[] palette() {
        int[] colors = new int[256];
        for (int i = 4; i < 256; i++) {
            int argb = MapColor.getColorFromPackedId(i);
            int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255, gray = (r * 3 + g * 6 + b) / 10;
            colors[i] = 0xFF000000 | calm(b, gray, 34) << 16 | calm(g, gray, 24) << 8 | calm(r, gray, 20);
        }
        return colors;
    }

    private static int calm(int value, int gray, int ink) { return Math.round((value * .62f + gray * .38f) * .8f + ink * .2f); }

    public static void copy(LevelChunk chunk) {
        LevelChunkSection[] sections = chunk.getSections();
        List<PalettedContainer<BlockState>> copies = new ArrayList<>(sections.length);
        for (LevelChunkSection section : sections) copies.add(section.hasOnlyAir() ? null : section.getStates().copy());
        int x = chunk.getPos().getMinBlockX() >> 4, z = chunk.getPos().getMinBlockZ() >> 4, low = chunk.getMinY();
        int walk = last;
        boolean sure = painting || rehearsal;
        Worker.run(() -> {
            Painted painted = WorldMap.painted();
            if (painted != null) HELD.see(look(copies, x, z, low), walk, sure, painted);
        });
    }

    private static Held.Seen look(List<PalettedContainer<BlockState>> sections, int chunkX, int chunkZ, int low) {
        byte[] colors = new byte[256], depths = new byte[256];
        short[] tops = new short[256];
        for (int i = 0; i < 256; i++) {
            int x = i & 15, z = i >> 4, y = sections.size() * 16 - 1;
            BlockState top = null;
            for (; y >= 0 && top == null; y--) {
                if (sections.get(y >> 4) == null) {
                    y &= ~15;
                    continue;
                }
                BlockState state = sections.get(y >> 4).get(x, y & 15, z);
                if (state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) != MapColor.NONE) top = state;
            }
            if (top == null) continue;
            colors[i] = (byte) top.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).id;
            tops[i] = (short) (low + y + 1);
            int deep = 0;
            if (!top.getFluidState().isEmpty()) for (deep = 1; deep < 32 && y >= 0 && sections.get(y >> 4) != null && !sections.get(y >> 4).get(x, y & 15, z).getFluidState().isEmpty(); y--) deep++;
            depths[i] = (byte) deep;
        }
        return new Held.Seen(chunkX, chunkZ, colors, tops, depths);
    }
}
