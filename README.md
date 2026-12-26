# FoliaPulse

A lightweight, read-only Minecraft server monitoring plugin for **Lophine 26.3 (Folia fork)** with a companion **iOS / iPadOS Scriptable home & lock screen widget** and optional **Bark TPS push alerts**.

- **Target platform**: Lophine 26.3 (Folia 26.3 API) + Java 25 or higher
- **Latest version**: `v1.1.3`
- **Transport & security**: Binds exclusively to `127.0.0.1:8791/status` with Bearer token authentication—no RCON required and no public Minecraft game port exposure needed.

## Features

- **Read-only JSON status endpoint**: Publishes estimated global TPS and per-player region TPS (5-second and 1-minute) snapshots at `/status`.
- **iOS Home Screen & Lock Screen widgets**: Powered by [Scriptable](https://apps.apple.com/app/scriptable/id1405459188) ([FoliaPulse.js](./FoliaPulse.js)), supporting small, medium, large home screen widgets, rectangular lock screen widgets, and an interactive live detail view polling every 5 seconds.
- **Optional Bark TPS alerts**: Independent background watchdog pushes iOS notifications via Bark when TPS stays below threshold or sampling stalls while players/bots are online, plus recovery notifications once TPS stabilizes.
- **Lophine / Leaves `/bot` compatibility**: Detects `Server#getBotManager().getBots()` via reflection with zero compile-time fork dependency, tracking bot regions and sorting real players ahead of bots.

## Quick Start

Download the pre-built `FoliaPulse.jar` and `FoliaPulse.js` from the [latest Release](https://github.com/Alifmis/FoliaPulse/releases/latest).

### 1. Install the Server Plugin

1. Stop your server cleanly, copy `FoliaPulse.jar` into `plugins/`, and start the server (keep only one version installed).
2. Confirm the startup log shows:
   ```text
   Listening on 127.0.0.1:8791/status. Private token in FoliaPulse/config.yml
   ```
   On first startup, the plugin generates `plugins/FoliaPulse/config.yml` containing `port` and a random `token`. Change `port` if `8791` is already in use.
3. On the server host, open `http://127.0.0.1:8791/status` in a browser. Receiving **HTTP 401** without credentials confirms the endpoint is live and protected.

### 2. Expose a Private HTTPS Proxy for Mobile Access

[Tailscale Serve](https://tailscale.com/docs/reference/tailscale-cli/serve) is recommended (do **not** enable public Funnel). Alternatively, use any private HTTPS reverse proxy that forwards `/status` to `http://127.0.0.1:8791/status` while preserving the `Authorization` header.

```sh
tailscale serve --bg --https=8443 http://127.0.0.1:8791
```

Note the printed `https://<machine>.<tailnet>.ts.net:8443` URL. Opening `<url>/status` from Safari on your phone should also return **HTTP 401**.

### 3. Add the iOS Widget

1. Install [Scriptable](https://apps.apple.com/app/scriptable/id1405459188) on iPhone or iPad and open it once.
2. Save [FoliaPulse.js](./FoliaPulse.js) into the `Scriptable` folder in iCloud Drive, or create a new script named `FoliaPulse` inside Scriptable and paste its contents.
3. Run the script inside Scriptable and enter a display name, your private HTTPS URL, and the `token` from `config.yml` (without YAML quotes). Once verified, settings are stored in the iOS Keychain.
4. Add a **Scriptable** widget to your Home Screen or Lock Screen, edit the widget, set **Script** to `FoliaPulse`, and set **When Interacting** to **Run Script**.

### 4. Enable Bark TPS Push Alerts (Optional)

If you only want TPS push notifications, you do not need Scriptable or Tailscale.

1. Install [Bark](https://apps.apple.com/app/id1403753865) on iPhone and copy your device key from its sample URL (`https://api.day.app/<device-key>/...`).
2. Edit `plugins/FoliaPulse/alerts.yml` (auto-generated on first run):
   ```yaml
   enabled: true
   device-key: 'your-bark-device-key'
   test-on-start: true
   low-tps: 10.0
   low-seconds: 15
   recover-tps: 19.0
   recover-seconds: 30
   ```
3. Restart the server. Once you receive the startup test push, set `test-on-start: false`.

| Condition | Notification |
| --- | --- |
| Players/bots online & lowest monitored TPS < `10.0` for 15s | Low TPS alert |
| Players/bots online & global or any tracked region heartbeat stalls for 20s | Sampling stall alert |
| After alert, all monitored values ≥ `19.0` for 30s | Recovery notification |
| Server empty (no players or tracked bots) | Silent (clears incident without recovery push) |

## Metrics & Privacy Notes

- **Minimum Region TPS**: Lowest 5-second TPS among all sampled online players and tracked Leaves bots (each sampled every 60 ticks on its entity scheduler). Regions without tracked entities are not included.
- **Global Estimated TPS**: Derived from the global region scheduler's actual elapsed time per 100 ticks; displayed when the server is empty.
- **Player Ordering (`v1.1.3`)**: Real players appear before Leaves bots (`[假人]` prefix), sorted case-insensitively within each group. Large widgets display up to 6 rows, while hidden bots still count toward total online count, minimum TPS, and alerts.
- **Privacy**: The HTTP server listens only on `127.0.0.1`. Bark alerts transmit only the device key, group, title, and status summary—never player names, coordinates, server names, or the widget token.

## Project Structure & Testing

```text
├── src/                  # Java plugin source, plugin.yml, and default alerts.yml
├── tests/                # Java HTTP/alert/bot smoke tests and Node.js widget tests
├── docs/                 # Detailed installation and Bark alert configuration guides
├── FoliaPulse.js         # iOS Scriptable widget script
├── CHANGELOG.md          # Version history (v1.0.0 → v1.1.3)
├── LICENSE               # MIT License
├── build.gradle          # Gradle build configuration (JDK 25)
└── settings.gradle
```

Build and test commands:

```sh
# Build plugin JAR (requires JDK 25 and a compatible Gradle version)
gradle jar

# Run Java smoke tests (Endpoint, BarkAlerts, BotRoster)
gradle smoke

# Run mocked iOS Scriptable widget tests (requires Node.js)
node tests/widget.cjs
```

## Documentation & Changelog

- [Detailed Installation & Troubleshooting Guide](docs/installation.md)
- [Bark Push Alert Configuration & Privacy Guide](docs/bark-alerts.md)
- [Changelog (v1.0.0 → v1.1.3)](CHANGELOG.md)

## License

This project is licensed under the [MIT License](LICENSE).
