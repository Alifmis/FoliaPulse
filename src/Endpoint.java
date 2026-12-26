package dev.erd.pulse;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.*;

final class Endpoint implements AutoCloseable {
    private final HttpServer http;
    private final ExecutorService threads = new ThreadPoolExecutor(1, 2, 30, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(16), Thread.ofPlatform().daemon().name("FoliaPulse-", 1).factory());

    Endpoint(int port, String key, Status status) throws IOException {
        byte[] expected = ("Bearer " + key).getBytes(StandardCharsets.UTF_8);
        http = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 16);
        http.setExecutor(threads);
        http.createContext("/", exchange -> {
            try (exchange) {
                exchange.getResponseHeaders().set("Cache-Control", "no-store");
                if (!"/status".equals(exchange.getRequestURI().toString())) {
                    exchange.sendResponseHeaders(404, -1); return;
                }
                if (!"GET".equals(exchange.getRequestMethod())) {
                    exchange.getResponseHeaders().set("Allow", "GET");
                    exchange.sendResponseHeaders(405, -1); return;
                }
                String auth = exchange.getRequestHeaders().getFirst("Authorization");
                if (auth == null || !MessageDigest.isEqual(expected, auth.getBytes(StandardCharsets.UTF_8))) {
                    exchange.sendResponseHeaders(401, -1); return;
                }
                String json = status.json();
                if (json == null) { exchange.sendResponseHeaders(503, -1); return; }
                byte[] body = json.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        http.start();
    }
    int port() { return http.getAddress().getPort(); }
    @Override public void close() { http.stop(0); threads.shutdownNow(); }
}
