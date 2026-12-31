package odyssey.play;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.concurrent.atomic.AtomicInteger;

final class Reminder {
    private static final int EVERY = 50;

    private Reminder() {}

    static void start() {
        try {
            Class<?> type = Class.forName("net.fabricmc.fabric.impl.client.gametest.threading.NetworkSynchronizer");
            Field flying = type.getDeclaredField("inFlightPackets"), handlers = type.getDeclaredField("mainThreadPacketHandlers");
            Method signal = type.getDeclaredMethod("signalMorePackets");
            flying.setAccessible(true);
            handlers.setAccessible(true);
            signal.setAccessible(true);
            Object[] both = {type.getField("CLIENTBOUND").get(null), type.getField("SERVERBOUND").get(null)};
            Thread.ofPlatform().daemon().name("reminder").start(() -> {
                try {
                    while (true) {
                        Thread.sleep(EVERY);
                        for (Object one : both) if (((AtomicInteger) flying.get(one)).get() == 0 || !((Collection<?>) handlers.get(one)).isEmpty()) signal.invoke(one);
                    }
                } catch (InterruptedException | ReflectiveOperationException stopped) {
                    Run.say("the reminder stopped: " + stopped);
                }
            });
            Run.say("the reminder for the test tool's packets is running");
        } catch (ReflectiveOperationException changed) {
            Run.say("no reminder for the test tool's packets: " + changed);
        }
    }
}
