package dev.erd.pulse;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.Base64;
import org.bukkit.Server;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;

public final class FoliaPulse extends JavaPlugin implements Listener {
    private final ConcurrentHashMap<BotRoster.Ref<Player>, Entry> online = new ConcurrentHashMap<>();
    private BotRoster<Player> roster;
    private boolean rosterFailed;
    private final Status status = new Status();
    private Endpoint endpoint;
    private BarkAlerts alerts;
    private volatile Alerts.Pulse heartbeat = new Alerts.Pulse(null, System.nanoTime());
    private long lastTick;

    static final class Entry {
        volatile boolean bot;
        volatile String name;
        volatile Status.Sample sample;
        volatile long lastCheck = System.nanoTime();
        Entry(boolean bot) { this.bot = bot; name = bot ? "Bot" : "Player"; }
    }

    @Override public void onEnable() {
        var cfg = getConfig();
        var key = cfg.getString("token", "");
        if (key.isBlank()) {
            byte[] random = new byte[32];
            new SecureRandom().nextBytes(random);
            key = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
            cfg.set("token", key);
            cfg.set("port", cfg.getInt("port", 8791));
            saveConfig();
        }
        if (!key.matches("[A-Za-z0-9_-]{32,128}"))
            throw new IllegalStateException("Invalid token in config.yml. Clear the token to regenerate.");
        int port = cfg.getInt("port", 8791);
        if (port < 1 || port > 65535) throw new IllegalArgumentException("Invalid port");
        try {
            endpoint = new Endpoint(port, key, status);
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot listen on 127.0.0.1:" + port, ex);
        }
        getServer().getPluginManager().registerEvents(this, this);
        try {
            roster = new BotRoster<>(Server.class, getServer(), Player.class);
            getLogger().info("Leaves BotManager detected. Tracking /bot players.");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            getLogger().warning("Leaves BotManager unavailable. Monitoring regular players only.");
        }
        for (Player p : getServer().getOnlinePlayers()) track(p, false);
        getServer().getGlobalRegionScheduler().runAtFixedRate(this, task -> {
            long now = System.nanoTime();
            Double global = lastTick == 0 ? null : Status.rate(100_000_000_000.0 / (now - lastTick));
            lastTick = now;
            heartbeat = new Alerts.Pulse(global, now);
            reconcileBots();
            status.publish(global, getServer().getMaxPlayers(), online.values().stream()
                .map(e -> new Status.Row(e.name, e.sample, e.bot)).toList());
        }, 1, 100);
        try {
            var file = new java.io.File(getDataFolder(), "alerts.yml");
            if (!file.exists()) saveResource("alerts.yml", false);
            var settings = new org.bukkit.configuration.file.YamlConfiguration();
            settings.load(file);
            if (settings.getBoolean("enabled", false)) {
                var rule = new Alerts(settings.getDouble("low-tps", 10), settings.getDouble("recover-tps", 19),
                    settings.getInt("low-seconds", 15), settings.getInt("recover-seconds", 30));
                alerts = new BarkAlerts(settings.getString("device-key", "").trim(), getLogger(), rule, () -> {
                    var regions = online.values().stream().map(e -> {
                        long checked = e.lastCheck;
                        var v = e.sample;
                        return new Alerts.Pulse(v == null ? null : v.tps(), checked);
                    }).toList();
                    return new Alerts.Frame(heartbeat, regions, warned.get());
                });
                alerts.start(settings.getBoolean("test-on-start", false));
                getLogger().info("FoliaPulse Bark monitoring enabled.");
            }
        } catch (Exception invalid) {
            getLogger().warning("Bark disabled. Check alerts.yml syntax, device-key and thresholds.");
        }
        getLogger().info("Listening on 127.0.0.1:" + port + "/status. Private token in FoliaPulse/config.yml");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void join(PlayerJoinEvent event) { track(event.getPlayer(), false); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void quit(PlayerQuitEvent event) {
        online.remove(new BotRoster.Ref<>(event.getPlayer()));
    }

    private void reconcileBots() {
        if (roster == null) return;
        try {
            var live = roster.snapshot();
            online.forEach((id, entry) -> {
                if (entry.bot && !live.contains(id)) online.remove(id, entry);
            });
            for (var id : live) track(id.player(), true);
            if (rosterFailed) getLogger().info("Leaves bot tracking recovered.");
            rosterFailed = false;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            if (!rosterFailed) getLogger().warning("Cannot update Leaves bots; retrying: " + unavailable.getClass().getSimpleName());
            rosterFailed = true;
        }
    }

    private void track(Player p, boolean bot) {
        var id = new BotRoster.Ref<>(p);
        Entry entry = new Entry(bot);
        Entry existing = online.putIfAbsent(id, entry);
        if (existing != null) {
            if (bot) existing.bot = true;
            return;
        }
        Runnable retire = () -> online.remove(id, entry);
        try {
            var scheduled = p.getScheduler().runAtFixedRate(this, task -> {
                if (online.get(id) != entry) { task.cancel(); return; }
                try {
                    entry.name = p.getName();
                    double[] values = getServer().getRegionTPS(p.getLocation());
                    entry.sample = values == null || values.length < 3 ? null :
                        new Status.Sample(Status.rate(values[0]), Status.rate(values[2]), System.nanoTime());
                    entry.lastCheck = System.nanoTime();
                } catch (NoSuchMethodError | UnsupportedOperationException unavailable) {
                    task.cancel();
                    if (warned.compareAndSet(false, true))
                        getLogger().warning("Region TPS API unavailable on this build. Player TPS will be blank.");
                }
            }, retire, 1, 60);
            if (scheduled == null) retire.run();
        } catch (RuntimeException | LinkageError ex) {
            retire.run();
            throw ex;
        }
    }
    private final java.util.concurrent.atomic.AtomicBoolean warned = new java.util.concurrent.atomic.AtomicBoolean();

    @Override public void onDisable() {
        if (alerts != null) alerts.close();
        if (endpoint != null) endpoint.close();
        online.clear();
    }
}
