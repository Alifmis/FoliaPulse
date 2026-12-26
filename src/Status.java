package dev.erd.pulse;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.util.Comparator;
import java.util.List;

final class Status {
    record Sample(Double tps, Double minute, long nanos) {}
    record Row(String name, Sample sample) {}
    record PlayerRate(String name, Double tps, Double minute) {}
    record Snapshot(long timestamp, Double global, int max, List<Row> rows) {}
    record Report(int schema, long timestamp, boolean stale, Double global, Double minimum,
                  int sampled, int online, int max, List<PlayerRate> players) {}
    private static final Gson JSON = new GsonBuilder().serializeNulls().create();
    private volatile Snapshot snapshot;

    static Double rate(double v) {
        return Double.isFinite(v) && v >= 0 ? Math.round(Math.min(v, 20.0) * 100) / 100.0 : null;
    }
    void publish(Double global, int max, List<Row> rows) {
        snapshot = new Snapshot(System.currentTimeMillis(), global, max, List.copyOf(rows));
    }
    String json() {
        Snapshot s = snapshot;
        if (s == null) return null;
        long now = System.nanoTime();
        boolean stale = System.currentTimeMillis() - s.timestamp > 15000;
        List<PlayerRate> players = s.rows.stream().map(row -> {
            Sample v = row.sample;
            if (stale || v == null || now - v.nanos > 15000000000L)
                return new PlayerRate(row.name, null, null);
            return new PlayerRate(row.name, v.tps, v.minute);
        }).sorted(Comparator.comparing(PlayerRate::name, String.CASE_INSENSITIVE_ORDER)).toList();
        var stats = players.stream().filter(p -> p.tps != null).mapToDouble(PlayerRate::tps).summaryStatistics();
        return JSON.toJson(new Report(1, s.timestamp, stale, stale ? null : s.global,
            stats.getCount() == 0 ? null : stats.getMin(), (int) stats.getCount(), players.size(), s.max, players));
    }
}
