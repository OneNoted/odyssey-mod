package odyssey.game;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvents;
import odyssey.level.Corner;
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
        int clink = show.clink(before, t);
        if (clink > 0) hear(show.last(clink) ? Corner.Sound.LAST : Corner.Sound.CLINK, clink / 7.0);
        if (show.bursts(before, t)) Client.sound(Holder.direct(SoundEvents.FIREWORK_ROCKET_BLAST), .8f + (float) Math.random() * .4f, .22f);
        if (!show.ignites(before, t)) return;
        Client.sound(Client.FANFARE, 1, .5f);
        for (float pitch : CHORD) Client.sound(SoundEvents.NOTE_BLOCK_CHIME, pitch, .45f);
    }

    static void hear(Corner.Sound sound, double share) {
        if (!Settings.POPUP_SOUND.get()) return;
        switch (sound) {
            case RISE -> chime(.55 + .35 * share, .1f + .06f * (float) share);
            case HIT -> {
                chime(.9 + .6 * share, .4f);
                drum(.6f, .7f);
            }
            case DONE -> {
                for (double pitch : new double[] {.749, 1, 1.26, 1.498}) chime(pitch, .34f);
                drum(.5f, 1);
            }
            case CLINK -> chime(1 + .6 * share, .24f);
            case LAST -> {
                for (double pitch : new double[] {1, 1.26, 2}) chime(pitch, .32f);
                drum(.55f, .75f);
            }
            case POP -> chime(1.498, .22f);
        }
    }

    private static void chime(double pitch, float volume) { Client.sound(SoundEvents.NOTE_BLOCK_CHIME, (float) pitch, volume); }
    private static void drum(float pitch, float volume) { Client.sound(SoundEvents.NOTE_BLOCK_BASEDRUM, pitch, volume); }
    private static void bell(float pitch) { Client.sound(SoundEvents.NOTE_BLOCK_BELL, pitch, Settings.PING_VOLUME.get() / 100f); }
}
