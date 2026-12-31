package odyssey.game;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvents;
import odyssey.level.Show;
import odyssey.platform.Client;
import odyssey.settings.Settings;

public final class Sounds {
    private static final float[] CHORD = {.749f, 1, 1.26f, 1.498f, 2};
    private static int echo;

    private Sounds() {}

    static void start() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (echo > 0 && --echo == 0) bell(1.5f);
        });
    }

    static void mention(String text, boolean role) {
        String name = net.minecraft.client.Minecraft.getInstance().getUser().getName();
        switch (odyssey.chat.Pings.sound(text, name, role, java.time.LocalTime.now().getHour())) {
            case NAME -> bell(1.2f);
            case ROLE -> ping();
            case QUIET -> {}
        }
    }

    public static void ping() {
        String sound = Settings.PING_SOUND.get();
        if (sound.equals("Chime")) Client.sound(SoundEvents.NOTE_BLOCK_CHIME, 1.2f, Settings.PING_VOLUME.get() / 100f);
        else bell(1.2f);
        echo = sound.equals("Two bells") ? 4 : 0;
    }

    static void sky(Show show, float before, float t) {
        if (show.gathers(before, t)) Client.sound(Holder.direct(SoundEvents.BEACON_ACTIVATE), .5f, .5f);
        for (int landed = show.landed(before); !show.still() && landed < show.landed(t); landed++) Client.sound(SoundEvents.NOTE_BLOCK_CHIME, .8f + landed * .035f, .25f);
        if (!show.ignites(before, t)) return;
        if (show.body()) for (float pitch : CHORD) Client.sound(SoundEvents.NOTE_BLOCK_CHIME, pitch, .45f);
        else Client.sound(SoundEvents.NOTE_BLOCK_CHIME, 2, .6f);
    }

    static void hit(double share, boolean done) {
        if (!Settings.POPUP_SOUND.get()) return;
        Client.sound(SoundEvents.NOTE_BLOCK_CHIME, (float) (.9 + .6 * share), .4f);
        if (done) for (float pitch : new float[] {1.26f, 1.888f}) Client.sound(SoundEvents.NOTE_BLOCK_CHIME, pitch, .35f);
        else Client.sound(SoundEvents.NOTE_BLOCK_BASEDRUM, 1.7f, .3f);
    }

    static void pop() { if (Settings.POPUP_SOUND.get()) Client.sound(SoundEvents.NOTE_BLOCK_CHIME, 1.498f, .22f); }

    private static void bell(float pitch) { Client.sound(SoundEvents.NOTE_BLOCK_BELL, pitch, Settings.PING_VOLUME.get() / 100f); }
}
