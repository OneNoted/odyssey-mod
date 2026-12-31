package odyssey.game;

import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import odyssey.Brand;
import odyssey.net.Update;
import odyssey.platform.Client;
import odyssey.settings.Settings;

final class Updates {
    private static java.nio.channels.FileChannel playing;
    private static volatile Update.Prepared install;
    private static volatile String notice;
    private static volatile Update.Release offer;
    private static ClickEvent button;
    private static String prompted, promised;
    private static final Update.Switch updates = new Update.Switch();

    private static final boolean CONFIGURED = !Brand.RELEASES.isBlank() && !Brand.UPDATE_KEY.isBlank();

    static boolean active() { return CONFIGURED || notice != null; }

    static void start() {
        var work = updates.plan(CONFIGURED, Settings.UPDATES.get());
        if (!work.receipt() && !work.check()) return;
        Thread.startVirtualThread(() -> {
            try {
                var loader = FabricLoader.getInstance();
                var paths = loader.getModContainer(Brand.ID).orElseThrow().getOrigin().getPaths();
                if (paths.size() != 1) return;
                Path jar = paths.getFirst().toAbsolutePath().normalize();
                if (!jar.getParent().equals(loader.getGameDir().resolve("mods").toAbsolutePath().normalize()) || !Files.isRegularFile(jar)) return;
                Update updater = new Update(jar, Brand.BUILT_FOR, Brand.RELEASES, Brand.UPDATE_KEY, Updates::compatible);
                synchronized (Updates.class) {
                    if (CONFIGURED && playing == null) playing = updater.playing();
                    if (work.receipt()) notice = updater.notice(Brand.VERSION);
                }
                if (work.check()) run(updater);
            } catch (Exception unavailable) { Health.LOG.warn("Could not check for a release"); }
        });
    }

    static void run(Update updater) throws Exception {
        int pause = 0;
        while (install == null) {
            if (!updates.enabled()) { Thread.sleep(1000); continue; }
            try {
                if (offer == null) offer = updater.check(version -> {
                    try { return Version.parse(version).compareTo(Version.parse(Brand.VERSION)) > 0; }
                    catch (Exception invalid) { return false; }
                });
                if (offer != null) {
                    if (!updates.allowed(Settings.UPDATES.get(), offer.version())) { Thread.sleep(500); continue; }
                    install = updater.prepare(offer);
                }
                pause = 0;
            } catch (Exception unavailable) {
                offer = null;
                Thread.sleep(1000L * (pause = Update.retry(pause)));
                continue;
            }
            if (install == null) Thread.sleep(3600000);
        }
    }

    private static boolean compatible(String id, String requirement) {
        try {
            var installed = FabricLoader.getInstance().getModContainer(id).orElseThrow().getMetadata().getVersion();
            return VersionPredicate.parse(requirement).test(installed);
        } catch (Exception invalid) { return false; }
    }

    static void tick() {
        if (notice != null) {
            Client.line(Component.literal(notice).withColor(Brand.ACCENT));
            notice = null;
        }
        String mode = Settings.UPDATES.get();
        if (CONFIGURED && updates.enabled() != !"Off".equals(mode)) start();
        var pending = offer;
        if ("Ask first".equals(mode) && pending != null && !pending.version().equals(prompted) && !updates.allowed(mode, pending.version())) {
            prompted = pending.version();
            button = new ClickEvent.Custom(Identifier.fromNamespaceAndPath(Brand.ID, "update"), java.util.Optional.empty());
            Client.line(Component.literal(Brand.NAME + " " + prompted + " is available. ").append(Component.literal("[Install on quit]")
                .withColor(Brand.ACCENT).withStyle(style -> style.withClickEvent(button))));
        }
        if ("Ask first".equals(mode) && install != null && pending != null && updates.allowed(mode, pending.version()) && !pending.version().equals(promised)) {
            promised = pending.version();
            Client.line(Component.literal(Brand.NAME + " " + promised + " installs when you quit.").withColor(Brand.ACCENT));
        }
    }

    static boolean click(ClickEvent event) {
        if (button == null || event != button) return false;
        if ("Ask first".equals(Settings.UPDATES.get())) updates.accept(prompted);
        return true;
    }

    static void stop() {
        if (install == null || !updates.allowed(Settings.UPDATES.get(), offer.version())) return;
        try { install.start(); }
        catch (Exception unavailable) { Health.LOG.warn("The update will retry next time"); }
    }

    private Updates() {}
}
