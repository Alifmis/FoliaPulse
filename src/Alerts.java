package dev.erd.pulse;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

// One incident per server. All state is confined to the independent watchdog.
final class Alerts {
    record Pulse(Double tps, long nanos) {}
    record Frame(Pulse global, List<Pulse> players, boolean globalOnly) {}
    record Message(String title, String body) {}
    private final double low, clear;
    private final long badDelay, goodDelay;
    private Long badSince, goodSince, occupiedSince;
    private boolean open;

    Alerts(double low, double clear, int badSeconds, int goodSeconds) {
        if (!(low > 0 && low < clear && clear <= 20 && badSeconds >= 1 && goodSeconds >= 1))
            throw new IllegalArgumentException();
        this.low = low;
        this.clear = clear;
        this.badDelay = TimeUnit.SECONDS.toNanos(badSeconds);
        this.goodDelay = TimeUnit.SECONDS.toNanos(goodSeconds);
    }

    Message step(long now, Frame f) {
        if (f.players.isEmpty()) {
            badSince = goodSince = occupiedSince = null;
            open = false;
            return null;
        }
        if (occupiedSince == null) occupiedSince = now;
        long timeout = TimeUnit.SECONDS.toNanos(20);
        boolean stalled = now - occupiedSince >= timeout && now - f.global.nanos >= timeout;
        Double lowest = f.global.tps;
        boolean complete = lowest != null;
        String scope = "全局估算";
        if (!f.globalOnly) for (Pulse p : f.players) {
            if (now - p.nanos >= timeout) stalled = true;
            if (p.tps == null) complete = false;
            else if (lowest == null || p.tps < lowest) { lowest = p.tps; scope = "玩家所在区域最低"; }
        }
        boolean bad = lowest != null && lowest < low;
        if (!open) {
            if (!bad) badSince = null;
            else if (badSince == null) badSince = now;
            if (!stalled && (!bad || now - badSince < badDelay)) return null;
            open = true;
            badSince = null;
            if (stalled) return new Message("FoliaPulse · 采样停滞", "有玩家在线时，超过 20 秒未收到全局或区域心跳。请检查服务器。");
            return new Message("FoliaPulse · TPS 告警", String.format(Locale.ROOT,
                "%s TPS 为 %.2f，监测值低于 %.2f 已持续 %d 秒。", scope, lowest, low, TimeUnit.NANOSECONDS.toSeconds(badDelay)));
        }
        if (stalled || !complete || lowest < clear) { goodSince = null; return null; }
        if (goodSince == null) goodSince = now;
        if (now - goodSince < goodDelay) return null;
        open = false;
        goodSince = null;
        return new Message("FoliaPulse · TPS 已恢复", String.format(Locale.ROOT,
            "当前监测最低 TPS 为 %.2f，已稳定 %d 秒。", lowest, TimeUnit.NANOSECONDS.toSeconds(goodDelay)));
    }
}
