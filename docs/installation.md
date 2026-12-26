# FoliaPulse · Installation & Troubleshooting Guide

Built for **Lophine 26.3 (Folia fork)** and **Java 25+**, compiled against `dev.folia:folia-api:26.3.build.14-stable`.

If you only need Bark TPS push notifications, see [Bark Alert Setup](bark-alerts.md)—you do not need Scriptable, Tailscale, or an external HTTPS proxy.

## 1. Install the Plugin on Your Server

1. Stop the Minecraft server cleanly, place **`FoliaPulse.jar`** into `plugins/`, and start the server again. Keep only one version of the JAR installed. RCON is not required.
2. Check the startup logs for:
   ```text
   Listening on 127.0.0.1:8791/status. Private token in FoliaPulse/config.yml
   ```
   On first launch, `plugins/FoliaPulse/config.yml` is created with `port` and a randomly generated `token`. If port `8791` conflicts with another service, stop the server, update `port`, and match the port in the proxy step below.
3. On the server machine, open `http://127.0.0.1:8791/status` in a browser. Without an `Authorization` header, you should receive **HTTP 401**. This address is loopback-only and cannot be entered directly on your phone.

## 2. Create a Private HTTPS Tunnel

Using [Tailscale](https://tailscale.com/download) [Serve](https://tailscale.com/docs/reference/tailscale-cli/serve) is recommended. If you already run a private HTTPS reverse proxy, forward `/status` to `http://127.0.0.1:8791/status` while preserving the `Authorization` request header.

1. Install Tailscale on both the server host and your phone, join the same private tailnet, and enable the connection on your phone. If the server runs inside a container, ensure Tailscale and the plugin share access to the same loopback interface.
2. Run `tailscale serve status` on the server host to verify port `8443` is unused (or pick another free HTTPS port).
3. Start the background HTTPS proxy (you may need to enable HTTPS certificates in the Tailscale admin console on first use):
   ```sh
   tailscale serve --bg --https=8443 http://127.0.0.1:8791
   ```
4. Record the printed **`https://<machine>.<tailnet>.ts.net:8443`** address. Visit `<url>/status` in Safari on your phone and confirm it returns **HTTP 401**. No router port forwarding is needed. **Do not enable public Funnel.**
5. To stop the proxy later, run `tailscale serve --https=8443 off`.

## 3. Configure the iOS / iPadOS Widget

1. Install [Scriptable](https://apps.apple.com/app/scriptable/id1405459188) and launch it once.
2. Copy **`FoliaPulse.js`** into the `Scriptable` folder in iCloud Drive, or create a new script named `FoliaPulse` inside Scriptable and paste its full contents.
3. Run the script inside Scriptable and enter:
   - Display title
   - Private HTTPS base URL (without `/status`)
   - The `token` from `plugins/FoliaPulse/config.yml` (without YAML quotes)
   
   Settings are saved to the iOS Keychain only after a successful connection test.
4. Long-press the Home Screen (or customize the Lock Screen), add a **Scriptable** widget (medium, large, or rectangular lock screen recommended), edit the widget, and set **Script** to `FoliaPulse`. Set **When Interacting** to **Run Script** if available.
5. Tap the widget to open the live detail view. Run the script directly inside Scriptable to preview the medium widget, update connection settings, or clear stored credentials.

## 4. Leaves `/bot` Compatibility (v1.1.2+)

- On startup, check server logs for:
  - `Leaves BotManager detected. Tracking /bot players.` — Leaves bot tracking is active.
  - `Leaves BotManager unavailable. Monitoring regular players only.` — Fallback to regular players only.
- The plugin polls `Server#getBotManager().getBots()` every 100 ticks (~5 seconds) without forcing chunk loads. Each human player and tracked bot samples its own region TPS every 60 ticks.
- Since `v1.1.3`, real players are always sorted before `[假人]` bots in both `/status` and the Scriptable widget.

## 5. How Metrics Work

- **Widget layouts**: Small shows player count and TPS; medium adds a compact player summary; large lists up to 6 players with 5-second TPS; lock screen rectangular shows online count and TPS; tapping opens the full player list with 5-second and 1-minute TPS.
- **Region Minimum TPS**: Calculated as the minimum 5-second TPS across sampled online players and tracked bots. It reflects occupied regions rather than all loaded chunks, and does not equal `/tps`. Values are capped at `20.00`.
- **Global Estimated TPS**: Computed from the global region scheduler's actual elapsed time per 100 ticks and displayed when the server is empty.
- **Refresh cadence**: Snapshots publish roughly every 100 ticks. The live detail page polls every 5 seconds in the foreground. Home screen widgets request refreshes after 5 minutes, though iOS WidgetKit controls the actual schedule (typically every 15–60 minutes for frequently viewed widgets).

## 6. Troubleshooting & Privacy

- **Connection failures**: Verify HTTP 401 locally on `127.0.0.1:8791/status` first, then verify HTTP 401 from Safari via your Tailscale HTTPS URL.
- **HTTP status codes**:
  - `401`: Token mismatch.
  - `404`: Incorrect URL or proxy path.
  - `503`: Plugin has not published its first snapshot yet.
  - Missing player TPS while names appear: Check server logs for `Region TPS API unavailable`.
- **Token rotation**: Stop the server, set `token: ''` in `plugins/FoliaPulse/config.yml`, restart to generate a new token, and reconfigure Scriptable. Never embed the token in a URL.
- **Uninstall**: Remove the widget, clear settings from the Scriptable script menu, run `tailscale serve --https=8443 off`, stop the server, and remove `FoliaPulse.jar`.
