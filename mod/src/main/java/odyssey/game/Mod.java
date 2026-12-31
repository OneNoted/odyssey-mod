package odyssey.game;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import odyssey.Brand;
import odyssey.lookup.Library;
import odyssey.platform.Canvas;
import odyssey.platform.Gpu;
import odyssey.settings.Folders;
import odyssey.settings.Settings;

public final class Mod implements ClientModInitializer {
    static final Folders FOLDERS = new Folders(FabricLoader.getInstance().getGameDir(), FabricLoader.getInstance().getConfigDir());

    @Override
    public void onInitializeClient() {
        Settings.load(FOLDERS.settings(), FabricLoader.getInstance()::isModLoaded, Health.LOG::warn);
        Thread.startVirtualThread(() -> FOLDERS.sweep(Health.LOG::warn));
        Commands.register();
        Sounds.start();
        Home.start();
        Updates.start();
        Library.at(FOLDERS.lookup(), "guild-mod/" + Brand.VERSION, Health.LOG::warn);
        Wynncraft.start(FOLDERS);
        Keys.start();
        Pictures.start();
        Overhead.start();
        Sidebar.start(FOLDERS.bookmarks());
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (Keys.SETTINGS.consumeClick()) Commands.open();
            while (Keys.HOME.consumeClick()) Commands.show("Home");
            while (Keys.FIND.consumeClick()) if (Settings.LOOKUP.get()) Commands.find("");
            while (Keys.MAP.consumeClick()) Commands.map();
            while (Keys.HUD.consumeClick()) Overhead.arrange();
            while (Keys.LAYOUT.consumeClick()) Overhead.next();
            Overhead.tick();
            Chat.tick(client);
            Home.tick();
            if (client.player != null && Updates.active()) Updates.tick();
            Stage.warm(Commands::settings);
            Sidebar.ahead();
        });
        Sky.start();
        Fireworks.start();
        Rewards.start();
        Canvas leaving = new Canvas();
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Brand.ID, "leaving"), Canvas.hud(leaving, Stage::leaving));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            Chat.close();
            Home.stop();
            Updates.stop();
            Settings.flush();
            Overhead.flush();
            Sidebar.stop();
            Stage.CELLS.close();
            Gpu.close();
            Sky.quit();
        });
    }
}
