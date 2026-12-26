package dev.erd.pulse;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.*;
import java.util.function.Supplier;
import java.util.logging.Logger;

final class BarkAlerts implements AutoCloseable {
    private static final URI BARK = URI.create("https://api.day.app/push");
    private static final Gson JSON = new Gson();
    private final String key;
    private final Logger log;
    private final Alerts rule;
    private final Supplier<Alerts.Frame> read;
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(
        Thread.ofPlatform().name("FoliaPulse-watchdog").daemon().factory());
    private final ExecutorService io = Executors.newSingleThreadExecutor(
        Thread.ofPlatform().name("FoliaPulse-notify").daemon().factory());
    private final HttpClient client;
    private volatile long generation;

    BarkAlerts(String key, Logger log, Alerts rule, Supplier<Alerts.Frame> read) {
        if (!key.matches("[A-Za-z0-9_-]{8,128}")) throw new IllegalArgumentException();
        this.key = key;
        this.log = log;
        this.rule = rule;
        this.read = read;
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    }
    void start(boolean test) {
        if (test) io.execute(() -> send(new Alerts.Message("FoliaPulse · 测试", "通知通道测试。此消息不是故障告警。"), 0, true));
        worker.scheduleWithFixedDelay(() -> {
            try {
                Alerts.Frame frame = read.get();
                Alerts.Message msg = rule.step(System.nanoTime(), frame);
                if (frame.players().isEmpty()) { generation++; return; }
                if (msg != null) {
                    long id = ++generation;
                    io.execute(() -> send(msg, id, false));
                }
            } catch (RuntimeException error) {
                if (!worker.isShutdown()) log.warning("FoliaPulse watchdog missed a check.");
            }
        }, 1, 1, TimeUnit.SECONDS);
    }
    static boolean post(HttpClient client, URI destination, String key, Alerts.Message msg)
            throws java.io.IOException, InterruptedException {
        String payload = JSON.toJson(Map.of("device_key", key, "title", msg.title(),
            "body", msg.body(), "group", "FoliaPulse"));
        HttpRequest request = HttpRequest.newBuilder(destination).timeout(Duration.ofSeconds(6))
            .header("Content-Type", "application/json; charset=utf-8")
            .POST(HttpRequest.BodyPublishers.ofString(payload)).build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        return response.statusCode() == 200 &&
            JsonParser.parseString(response.body()).getAsJsonObject().get("code").getAsInt() == 200;
    }
    private void send(Alerts.Message msg, long id, boolean test) {
        for (int attempt = 0; attempt < 3; attempt++) {
            if (io.isShutdown() || (!test && id != generation)) return;
            try {
                if (post(client, BARK, key, msg)) {
                    log.info("Bark accepted notification: " + msg.title());
                    return;
                }
            } catch (InterruptedException stop) { Thread.currentThread().interrupt(); return; }
              catch (java.io.IOException | RuntimeException error) { /* Never log keys or response bodies. */ }
            if (attempt < 2) {
                try { Thread.sleep(3000); }
                catch (InterruptedException stop) { Thread.currentThread().interrupt(); return; }
            }
        }
        log.warning("Bark notification failed. Check network and device-key in alerts.yml.");
    }
    @Override public void close() {
        worker.shutdownNow();
        io.shutdownNow();
        client.shutdownNow();
    }
}
