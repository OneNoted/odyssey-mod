package odyssey.net;

import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;
import odyssey.Brand;
import odyssey.net.Wire.*;

public final class Bridge implements AutoCloseable {
    private final Server.Player player;
    private final String minecraft;
    private final Server server;
    private final Consumer<String> log;
    private volatile Standing.State state = new Standing.State(Standing.CONNECTING);

    public Standing.State state() { return state; }
    private final Outbox out = new Outbox();
    public record Delivery(News news, Request request, List<Say> drafts) {}
    private final ArrayBlockingQueue<Delivery> display = new ArrayBlockingQueue<>(512);
    private final Thread worker;
    private volatile boolean closed, active, online, connected;
    private final Inbox inbox = new Inbox();
    private final Backoff backoff = new Backoff();

    static final class Backoff {
        private int attempts;
        private long restart;
        private boolean restarting;

        void stable() { attempts = 0; restarting = false; }

        int limit(boolean planned, long now) {
            if (planned && !restarting) { restart = now; attempts = 0; restarting = true; }
            if (restarting && now - restart < 10_000_000_000L) return 1000;
            return Math.min(60000, 1000 << Math.min(6, attempts++));
        }
    }

    public Bridge(Server server, Server.Player player, String minecraft) {
        this(server, player, minecraft, text -> System.getLogger(Bridge.class.getName()).log(System.Logger.Level.INFO, text));
    }

    public Bridge(Server server, Server.Player player, String minecraft, Consumer<String> log) {
        this.log = log;
        this.server = server;
        this.player = player;
        this.minecraft = minecraft;
        worker = Thread.startVirtualThread(this::run);
    }

    public static boolean eligible(String address) {
        if (address == null) return false;
        String[] parts = address.strip().toLowerCase(Locale.ROOT).split(":", -1);
        if (parts.length > 2 || parts.length == 2 && (!parts[1].matches("[0-9]{1,5}") || Integer.parseInt(parts[1]) < 1 || Integer.parseInt(parts[1]) > 65535)) return false;
        String host = parts[0].replaceFirst("\\.$", "");
        return host.length() <= 253 && host.matches("(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)*wynncraft\\.(?:com|net)");
    }

    public void tick(boolean playable, Consumer<Delivery> draw) {
        if (active != playable) {
            active = playable;
            if (playable) LockSupport.unpark(worker);
        }
        if (playable) for (Runnable ready; (ready = replies.poll()) != null;) ready.run();
        if (playable) for (Delivery item; (item = display.poll()) != null;) if (Model.accept(item.news)) draw.accept(item);
    }

    private final java.util.concurrent.ConcurrentLinkedQueue<Runnable> replies = new java.util.concurrent.ConcurrentLinkedQueue<>();
    private volatile long generation;

    public void list(Lists.Page page, String before, Consumer<Object> done) {
        long version = generation;
        if (!online()) return;
        Thread.startVirtualThread(() -> {
            Object value;
            try { value = server.list(page, before); }
            catch (Exception failed) { value = null; }
            Object result = value;
            replies.add(() -> { if (online() && generation == version) done.accept(result); });
        });
    }

    public boolean signed() { return server.signed() && active && !closed; }

    public void report(java.util.Map<String, String> about, java.util.concurrent.Callable<java.util.Map<String, byte[]>> files, Consumer<String> done) {
        Thread.startVirtualThread(() -> {
            String code;
            try { code = server.report(about, files.call()); }
            catch (Exception failed) { code = "failed"; }
            String result = code;
            replies.add(() -> done.accept(result));
        });
    }

    public boolean connected() { return connected && active && !closed; }
    public boolean online() { return online && active && !closed; }
    public Model.Relay grant() { return online() ? out.grant() : null; }
    public void leave() { out.leave(); previews.clear(); }
    public boolean submit(Request request) {
        if (!online() || !out.add(request)) return false;
        LockSupport.unpark(worker);
        return true;
    }

    private final java.util.concurrent.ConcurrentMap<String, java.util.concurrent.Callable<byte[]>> previews = new java.util.concurrent.ConcurrentHashMap<>();

    public void line(Line line, java.util.concurrent.Callable<byte[]> picture) {
        if (picture != null && previews.size() < 16) previews.put(line.id(), picture);
        if (!submit(line)) previews.remove(line.id());
    }

    private Request acknowledged(Ack ack) {
        var item = out.acknowledge(ack);
        var picture = previews.remove(ack.id());
        if (picture == null || !ack.ok() || ack.image() == null || !(item instanceof Line line)) return item;
        Thread.startVirtualThread(() -> {
            try {
                byte[] png = picture.call();
                var relay = grant();
                if (relay != null && relay.grant() == line.grant()) server.upload(ack.image(), png);
            } catch (Exception ignored) {}
        });
        return item;
    }

    @Override public void close() {
        closed = true;
        worker.interrupt();
    }

    private void run() {
        while (!closed) {
            String cause = "timeout";
            int status = 0;
            try {
                Socket listener = new Socket();
                WebSocket socket = server.connect(player, listener);
                try { receive(socket, listener); }
                finally { socket.abort(); }
            } catch (Server.Refusal refused) {
                status = refused.status;
                cause = refused.code;
            } catch (ExecutionException failed) {
                if (failed.getCause() instanceof WebSocketHandshakeException handshake) {
                    status = handshake.getResponse().statusCode();
                    cause = reason(status);
                } else cause = transport(failed.getCause());
            } catch (InterruptedException stopped) {
                return;
            } catch (Exception failed) {
                cause = transport(failed);
            } finally { online = connected = false; generation++; }
            if (closed) return;
            state = state.change(Standing.failure(status, cause), status, cause, log);
            if (state.standing() == Standing.OUTDATED) {
                out.leave();
                display.offer(new Delivery(new Notice("protocol_invalid", "Update the mod to reconnect.", null), null, List.of()));
                return;
            }
            if (cause.equals("token_invalid") || cause.equals("identity_conflict")) server.forget();
            int cap = backoff.limit(cause.equals("restart"), System.nanoTime());
            try { Thread.sleep(ThreadLocalRandom.current().nextInt(250, cap)); }
            catch (InterruptedException stopped) { return; }
        }
    }

    private static String transport(Throwable failure) {
        return switch (failure) {
            case java.net.http.HttpTimeoutException ignored -> "timeout";
            case java.util.concurrent.TimeoutException ignored -> "timeout";
            case javax.net.ssl.SSLException ignored -> "tls_failed";
            case java.net.ConnectException ignored -> "connect_failed";
            case com.google.gson.JsonParseException ignored -> "invalid_response";
            default -> "transport_failed";
        };
    }

    private static String reason(int status) {
        return switch (status) {
            case 1012 -> "restart";
            case 401, 4401 -> "token_invalid";
            case 403, 4403 -> "identity_conflict";
            case 426, 4406 -> "protocol_invalid";
            default -> "closed";
        };
    }

    private void receive(WebSocket socket, Socket listener) throws Exception {
        if (!(Brand.ID + ".v3").equals(socket.getSubprotocol())) throw new Server.Refusal("protocol_invalid");
        send(socket, new Hello(Brand.VERSION, minecraft, inbox.after()));
        boolean authorized = false;
        while (!closed) {
            long wait = 60_000_000_000L - (System.nanoTime() - listener.last);
            if (wait <= 0) return;
            if (listener.stable) backoff.stable();
            Object event = listener.events.poll();
            if (event instanceof Integer status) throw new Server.Refusal(status, reason(status));
            if (event instanceof String raw) {
                News news = inbox.read(raw);
                if (news == null) continue;
                List<Say> drafts = List.of();
                if (news instanceof Model.Access access) {
                    if (!java.util.Objects.equals(access.grant(), grant())) previews.clear();
                    generation++;
                    drafts = out.access(access);
                    if (!authorized) out.replay();
                    authorized = true;
                    online = access.admitted();
                    connected = true;
                    state = state.change(Standing.access(access), 101, "access", log);
                } else if (!authorized) continue;
                display.put(new Delivery(news, news instanceof Ack ack ? acknowledged(ack) : null, drafts));
            }
            if (online && active && !closed && listener.events.isEmpty()) {
                Request item = out.next();
                if (item != null) {
                    try { send(socket, item); }
                    catch (IllegalArgumentException invalid) {
                        previews.remove(item.id());
                        if (item instanceof Line line && line.items() != null)
                            send(socket, new Line(line.id(), line.grant(), line.author(), line.text(), null));
                        else out.acknowledge(new Ack(item.id(), false, null, null, null));
                    }
                    continue;
                }
            }
            if (event == null) LockSupport.parkNanos(wait);
        }
    }

    private static void send(WebSocket socket, Wire frame) throws Exception {
        socket.sendText(frame.write(), true).get(10, TimeUnit.SECONDS);
    }

    private static final class Socket implements WebSocket.Listener {
        final Thread waiter = Thread.currentThread();
        final ArrayBlockingQueue<Object> events = new ArrayBlockingQueue<>(512);
        final StringBuilder text = new StringBuilder();
        volatile long last = System.nanoTime();
        volatile boolean stable;

        private void offer(WebSocket socket, Object event) {
            if (!events.offer(event)) socket.abort();
            LockSupport.unpark(waiter);
        }
        @Override public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean end) {
            last = System.nanoTime();
            if (text.length() + data.length() > 65536) return onClose(socket, 4406, "");
            text.append(data);
            if (end) {
                offer(socket, text.toString());
                text.setLength(0);
            }
            socket.request(1);
            return null;
        }
        @Override public CompletionStage<?> onPing(WebSocket socket, ByteBuffer bytes) {
            last = System.nanoTime();
            stable = true;
            socket.request(1);
            return null;
        }
        @Override public CompletionStage<?> onBinary(WebSocket socket, ByteBuffer bytes, boolean end) { return onClose(socket, 4406, ""); }
        @Override public CompletionStage<?> onClose(WebSocket socket, int code, String message) { offer(socket, code); return null; }
        @Override public void onError(WebSocket socket, Throwable error) { offer(socket, 1006); }
    }
}
