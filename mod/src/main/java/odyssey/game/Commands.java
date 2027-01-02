package odyssey.game;

import static com.mojang.brigadier.arguments.IntegerArgumentType.getInteger;
import static com.mojang.brigadier.arguments.IntegerArgumentType.integer;
import static com.mojang.brigadier.arguments.StringArgumentType.greedyString;
import static com.mojang.brigadier.arguments.StringArgumentType.getString;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import odyssey.Brand;
import odyssey.hud.Hud;
import odyssey.lookup.Library;
import odyssey.lookup.LookupView;
import odyssey.lookup.Results;
import odyssey.map.MapView;
import odyssey.settings.Setting;
import odyssey.settings.Settings;
import odyssey.settings.SettingsView;
import odyssey.shop.Looks;
import odyssey.ui.Ui;

final class Commands {
    private Commands() {}

    static void register() {
        ClientCommandRegistrationCallback.EVENT.register((commands, registries) -> {
            LiteralArgumentBuilder<FabricClientCommandSource> set = LiteralArgumentBuilder.literal("set");
            for (Setting<?> setting : Settings.all()) set.then(one(setting));
            commands.register(LiteralArgumentBuilder.<FabricClientCommandSource>literal(Brand.COMMAND).executes(context -> first())
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("chat").executes(context -> ChatBar.toggle()))
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("reply")
                    .then(RequiredArgumentBuilder.<FabricClientCommandSource, String>argument("id", com.mojang.brigadier.arguments.StringArgumentType.word())
                        .then(RequiredArgumentBuilder.<FabricClientCommandSource, String>argument("text", greedyString())
                            .executes(context -> Chat.reply(getString(context, "id"), getString(context, "text"))))))
                .then(tab("home", "Home")).then(tab("level", "Level")).then(tab("shop", "Shop"))
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("settings").executes(context -> open())).then(set).then(hud())
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("report").executes(context -> report(""))
                    .then(RequiredArgumentBuilder.<FabricClientCommandSource, String>argument("what", greedyString()).executes(context -> report(getString(context, "what")))))
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("map").executes(context -> map()))
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("find").requires(source -> Settings.LOOKUP.get()).executes(context -> find(""))
                    .then(RequiredArgumentBuilder.<FabricClientCommandSource, String>argument("what", greedyString()).executes(context -> find(getString(context, "what"))))));
        });
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> tab(String word, String name) {
        return LiteralArgumentBuilder.<FabricClientCommandSource>literal(word).executes(context -> show(name));
    }

    private static int report(String text) {
        Reports.open(text);
        return 1;
    }

    private static int first() {
        Minecraft.getInstance().schedule(() -> Stage.main().open(tabs().values().iterator().next().get()));
        return 1;
    }

    static int show(String name) {
        Minecraft.getInstance().schedule(() -> {
            Supplier<Ui.View> view = tabs().get(name);
            if (view != null) Stage.main().open(view.get());
            else Note.SYSTEM.say(!name.equals("Shop") || !Settings.SHOP.get() ? name + " is turned off in Settings" : Looks.now() == null ? "The shop's still loading" : "Nothing in the shop yet");
        });
        return 1;
    }

    static Map<String, Supplier<Ui.View>> tabs() {
        Map<String, Supplier<Ui.View>> tabs = new LinkedHashMap<>();
        Home.tabs(tabs);
        if (Settings.LOOKUP.get()) tabs.put("Lookup", () -> new LookupView(Results.last(), Sidebar.bookmarks()));
        if (Settings.MAP.get()) tabs.put("Map", MapView::new);
        tabs.put("Settings", Commands::settings);
        return tabs;
    }

    static Ui.View settings() { return new SettingsView(Sounds::ping, Overhead::arrange, () -> Reports.open(""), ""); }

    static void explain(Screen back, String item, boolean uses) {
        int id = Library.find(item);
        if (id < 0) Minecraft.getInstance().schedule(() -> Stage.main().open(new LookupView(Library.name(item), Sidebar.bookmarks()), back));
        else explain(back, id, uses);
    }

    static void explain(Screen back, int id, boolean uses) { Minecraft.getInstance().schedule(() -> Stage.main().open(new LookupView(id, uses, Sidebar.bookmarks()), back)); }

    static int find(String text) {
        Minecraft.getInstance().schedule(() -> Stage.main().open(new LookupView(text.isEmpty() ? Results.last() : text, Sidebar.bookmarks())));
        return 1;
    }

    static int map() {
        if (!Settings.MAP.get()) return 1;
        Minecraft.getInstance().schedule(() -> Stage.main().open(new MapView()));
        return 1;
    }

    static int open() {
        Minecraft.getInstance().schedule(() -> Stage.main().open(settings()));
        return 1;
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> hud() {
        return LiteralArgumentBuilder.<FabricClientCommandSource>literal("hud").executes(context -> {
            Overhead.arrange();
            return 1;
        }).then(RequiredArgumentBuilder.<FabricClientCommandSource, Integer>argument("layout", integer(1, Hud.SLOTS)).executes(context -> {
            Overhead.slot(getInteger(context, "layout") - 1);
            return 1;
        }));
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> one(Setting<?> setting) {
        return LiteralArgumentBuilder.<FabricClientCommandSource>literal(setting.key).executes(context -> {
            Note.SYSTEM.say("%s: %s".formatted(setting.label, setting.shown()));
            return 1;
        }).then(RequiredArgumentBuilder.<FabricClientCommandSource, String>argument("value", greedyString()).suggests((context, suggestions) -> {
            for (String option : setting.kind.options()) if (option.toLowerCase().startsWith(suggestions.getRemainingLowerCase())) suggestions.suggest(option);
            return suggestions.buildFuture();
        }).executes(context -> {
            try {
                setting.write(getString(context, "value"));
            } catch (IllegalArgumentException wrong) {
                Note.TROUBLE.say(Chat.PATIENCE.remind("value", wrong.getMessage()));
                return 0;
            }
            if (setting.locked() != null) Note.TROUBLE.say(setting.locked());
            else Note.SYSTEM.say("%s: %s".formatted(setting.label, setting.shown()));
            return 1;
        }));
    }
}
