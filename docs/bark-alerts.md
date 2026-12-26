# FoliaPulse · Bark TPS Push Alert Setup

FoliaPulse can push iOS notifications directly from the server via HTTPS to [Bark](https://github.com/Finb/Bark) whenever TPS degrades or sampling stalls. The Scriptable widget and Tailscale proxy are optional—alerts run completely independently on the server.

## 1. Enable Push Alerts

1. Install [Bark](https://apps.apple.com/app/id1403753865) on your iPhone and allow notifications. Open the app and inspect the default sample URL (for example, `https://api.day.app/<your-device-key>/SampleText`). Copy only `<your-device-key>`. Never share this key publicly.
2. Stop the server cleanly, install or update `FoliaPulse.jar` in `plugins/`, and start the server once to generate `plugins/FoliaPulse/alerts.yml` (upgrading the JAR never overwrites existing config files).
3. Edit **`plugins/FoliaPulse/alerts.yml`** (note: the Bark device key is separate from the widget `token` in `config.yml`):
   ```yaml
   enabled: true
   device-key: 'your-bark-device-key'
   test-on-start: true
   low-tps: 10.0
   low-seconds: 15
   recover-tps: 19.0
   recover-seconds: 30
   ```
4. Start the server. You should receive a test notification (`FoliaPulse · 测试`). Once confirmed, change `test-on-start` back to `false` and save. Configuration changes take effect on the next full server restart.
5. Check the server logs if no notification arrives:
   - `Bark accepted notification`: Bark accepted the request (verify iOS notification permissions, Focus mode, and network if not shown).
   - `Bark notification failed`: Ensure the server can reach `https://api.day.app` on port 443 and that `device-key` is valid.
   - `Bark disabled`: Check YAML syntax, key format, and threshold constraints.
   - To disable alerts, set `enabled: false` and restart.

## 2. Default Alert Rules

| Condition | Notification |
| --- | --- |
| Players or tracked bots online, lowest monitored TPS < `10.0` for 15 consecutive seconds | Send one low-TPS alert |
| Players or tracked bots online, global or any tracked region heartbeat stalls for 20 seconds | Send one stall alert (if no incident is open) |
| After an alert, all monitored values ≥ `19.0` for 30 consecutive seconds | Send one recovery notification |
| Server empty (no players and no tracked bots) | Silent; clears any open incident without sending recovery |

### Details & Constraints

- The watchdog checks cached metrics once per second. Region samples update every 60 ticks per player/bot (5-second region TPS); global TPS updates every 100 ticks. The alert logic monitors the minimum of both.
- TPS equal to `low-tps` (e.g., exactly `10.0`) does **not** trigger an alert.
- Recovery requires valid readings across all tracked players/bots and the global scheduler.
- Custom thresholds in `alerts.yml` must satisfy `0 < low-tps < recover-tps <= 20`, with positive integer durations (`low-seconds >= 1`, `recover-seconds >= 1`).
- Alert state is kept in memory only and resets on server restart.

## 3. Privacy & Operational Boundaries

- Disabled by default (`enabled: false`).
- When enabled, the plugin sends HTTPS `POST` requests to `https://api.day.app/push` containing only `device_key`, `group` (`FoliaPulse`), `title`, and `body`. It never transmits player names, coordinates, server names, or the widget token.
- Anyone with read access to `plugins/FoliaPulse/alerts.yml` can read the Bark device key.
- Alerts are dispatched on a dedicated daemon thread with up to 3 attempts on failure (network timeouts may occasionally cause duplicate delivery). If the JVM crashes, power fails, or the host loses internet connectivity, the plugin cannot push alerts—use external uptime monitoring for host downtime.
