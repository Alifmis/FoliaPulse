# Changelog

All notable changes to **FoliaPulse** are documented in this file.

## [v1.1.3]

### Changed
- **Real players prioritized ahead of bots**: Both the server `/status` payload (`Status.java`) and the iOS Scriptable client (`FoliaPulse.js`) now sort real players before Leaves `/bot` fake players, while preserving case-insensitive alphabetical order within each group.
- Large home screen widgets still show up to 6 entries; hidden bots continue to count toward total online count, minimum region TPS, and Bark alert evaluation.
- Added automated test assertions in `tests/BotSmoke.java` and `tests/widget.cjs` for real-player-first ordering.

## [v1.1.2]

### Added
- **Lophine / Leaves built-in bot support (`BotRoster.java`)**: Uses reflection against `Server#getBotManager().getBots()` to track `/bot` fake players without a compile-time fork dependency, polling every 100 ticks (~5 seconds) and sampling each bot's region TPS every 60 ticks.
- Extended `/status` JSON payload with `humans`, `bots`, and per-player `bot` boolean fields, prefixing bot display names with `[假人]` for backward compatibility with older scripts.
- **iOS Lock Screen widget**: Added `accessoryRectangular` support to `FoliaPulse.js` showing online count, lowest/global TPS, sample timestamp, and tap-to-open live details.
- Added `tests/BotSmoke.java` and lock screen widget test cases in `tests/widget.cjs`.

## [v1.1.1]

### Changed
- Lowered the default Bark low-TPS alert threshold (`low-tps` in `alerts.yml` and `FoliaPulse.java`) from `16.0` to `10.0`.
- Updated `tests/AlertSmoke.java` and alert documentation to match the `10.0` threshold (TPS equal to `10.0` does not trigger an alert).

## [v1.1.0]

### Added
- **Optional Bark iOS push alerts (`Alerts.java`, `BarkAlerts.java`, `alerts.yml`)**: Runs an independent watchdog thread checking cached global and per-player region TPS once per second.
- Sends push notifications via `https://api.day.app/push` (up to 3 retries) on sustained low TPS, 20-second heartbeat stalls, and recovery after sustained healthy TPS, while staying silent on an empty server.
- Supports a startup connectivity check (`test-on-start`) and configurable thresholds in `plugins/FoliaPulse/alerts.yml`.
- Added `tests/AlertSmoke.java` covering hysteresis, stall detection, recovery, idle silence, and mock Bark HTTP POST handling.

## [v1.0.0]

### Added
- Initial **FoliaPulse** plugin for Lophine / Folia 26.3 (Java 25+):
  - Loopback-only HTTP status server (`127.0.0.1:8791/status`) protected by a randomly generated Bearer token (`Endpoint.java`, `FoliaPulse.java`).
  - Region-aware 5-second / 1-minute player TPS sampling (every 60 ticks) and global scheduler TPS estimation (every 100 ticks) published as a JSON snapshot (`Status.java`).
- Initial **iOS / iPadOS Scriptable widget** (`FoliaPulse.js`) supporting small, medium, and large home screen widgets, Keychain credential storage, and a live detail WebView refreshing every 5 seconds.
- Added Gradle build configuration and local smoke tests (`tests/Smoke.java`, `tests/widget.cjs`).
