# FoliaPulse

面向 **Lophine 26.3（Folia 分支）** 的轻量级 Minecraft 服务器状态监控插件，配套 **iOS / iPadOS Scriptable 主屏与锁屏小组件**，以及可选的 **Bark TPS 告警推送**。

- 适用环境：Lophine 26.3（Folia 26.3 API）+ Java 25 及以上
- 当前版本：`v1.1.3`
- 通信方式：插件仅监听本机回环地址 `127.0.0.1:8791/status`，通过 Bearer Token 鉴权，无需开启 RCON 或暴露游戏端口

## 主要功能

- **只读状态接口**：周期性采集全局调度器估算 TPS 与在线玩家所在区域的 5 秒 / 1 分钟 TPS，通过 `/status` 返回 JSON 快照。
- **iOS 主屏 & 锁屏小组件**：基于 [Scriptable](https://apps.apple.com/app/scriptable/id1405459188)（[FoliaPulse.js](./FoliaPulse.js)），支持小号 / 中号 / 大号主屏组件、锁屏矩形组件，点击可打开每 5 秒刷新的实时详情页。
- **Bark TPS 异常推送（可选）**：当有人（或假人）在线且最低 TPS 持续低于阈值或采样停滞时，由服务端独立线程通过 HTTPS 推送通知到 iPhone，恢复稳定后推送恢复通知。
- **Lophine / Leaves 内置假人兼容**：自动反射检测 `Server#getBotManager().getBots()` 追踪 `/bot` 假人（不引入编译期分支依赖），以 `[假人]` 前缀展示，并始终将真人玩家排在假人之前。

## 快速开始

可直接前往 [Releases](https://github.com/Alifmis/FoliaPulse/releases/latest) 下载编译好的 `FoliaPulse.jar` 与 `FoliaPulse.js`。

### 1. 安装服务端插件

1. 正常停服，将 `FoliaPulse.jar` 放入服务端 `plugins/` 目录，再启动服务器（只保留一个版本）。
2. 查看启动日志，确认出现：
   ```text
   Listening on 127.0.0.1:8791/status. Private token in FoliaPulse/config.yml
   ```
   首次启动会自动生成 `plugins/FoliaPulse/config.yml`，内含 `port` 和随机生成的 `token`。若端口冲突，停服后修改 `port`。
3. 在服务器本机访问 `http://127.0.0.1:8791/status`，未带密钥时返回 **HTTP 401** 即表示接口正常启动。

### 2. 配置私有 HTTPS 入口（供手机访问）

推荐使用 [Tailscale Serve](https://tailscale.com/docs/reference/tailscale-cli/serve)（不要开启公开 Funnel）；如已有私有 HTTPS 反向代理，只需将 `/status` 转发到 `http://127.0.0.1:8791/status` 并保留 `Authorization` 请求头。

```sh
tailscale serve --bg --https=8443 http://127.0.0.1:8791
```

记下输出中的 `https://<机器名>.<私网名>.ts.net:8443`。用手机 Safari 访问该地址加 `/status`，同样应返回 401。

### 3. 添加 iOS 主屏 / 锁屏小组件

1. 在 iPhone / iPad 安装 [Scriptable](https://apps.apple.com/app/scriptable/id1405459188) 并打开一次。
2. 将仓库中的 [FoliaPulse.js](./FoliaPulse.js) 保存到 iCloud 云盘的 `Scriptable` 目录，或在 Scriptable 中新建脚本并粘贴全部代码，命名为 `FoliaPulse`。
3. 在 Scriptable 中运行一次脚本，按提示输入显示名称、上一步的 HTTPS 地址以及 `config.yml` 中的 `token`（不含引号）。连通测试通过后将加密保存至系统钥匙串。
4. 在主屏幕或锁屏界面添加 **Scriptable** 小组件，长按编辑小组件并将 Script 设为 `FoliaPulse`（`When Interacting` 选 `Run Script`）。

### 4. 开启 Bark TPS 推送（可选）

仅需告警推送时，无需安装 Scriptable 或配置 Tailscale。

1. 在 iPhone 安装 [Bark](https://apps.apple.com/cn/app/id1403753865)，从示例地址 `https://api.day.app/<你的设备密钥>/示例文字` 中复制设备密钥。
2. 编辑 `plugins/FoliaPulse/alerts.yml`（首次启动自动生成）：
   ```yaml
   enabled: true
   device-key: '替换成你自己的Bark设备密钥'
   test-on-start: true
   low-tps: 10.0
   low-seconds: 15
   recover-tps: 19.0
   recover-seconds: 30
   ```
3. 重启服务器，收到「FoliaPulse · 测试」通知后将 `test-on-start` 改回 `false` 即可。

| 触发条件 | 推送通知 |
| --- | --- |
| 有人或假人在线，监测最低 TPS 持续 15 秒低于 10.0 | 发送一次 TPS 告警 |
| 有人或假人在线，全局或任一玩家区域采样停滞 20 秒 | 发送一次采样停滞通知 |
| 告警后，所有监测值达到 19.0 且持续稳定 30 秒 | 发送一次恢复通知 |
| 无人且无假人在线 | 静默，不告警也不发恢复通知 |

## 数据口径与隐私说明

- **区域最低 TPS**：取所有已采样在线玩家（含追踪到的 Leaves 假人）所在区域的 5 秒 TPS 最小值，每 60 tick 采样一次；未有玩家/假人所在的区域不计入。
- **全局估算 TPS**：由全局调度器每 100 tick 的实际耗时估算；空服时小组件展示该值。
- **排序规则（v1.1.3）**：真人玩家优先排在 `[假人]` 之前，组内按不区分大小写的名称排序。大号小组件最多展示前 6 人，但隐藏的假人仍计入总人数、最低 TPS 与告警判断。
- **隐私边界**：插件只绑定 `127.0.0.1`；Bark 推送仅发送标题与状态摘要，不包含玩家名、坐标、服务器名或小组件 token。

## 源码结构与本地测试

```text
├── src/                  # 插件 Java 源码、plugin.yml 与默认 alerts.yml
├── tests/                # HTTP/告警/假人冒烟测试与 Node.js 小组件模拟测试
├── docs/                 # 详细安装说明、推送设置与各版本更新说明
├── FoliaPulse.js         # iOS Scriptable 小组件脚本
├── build.gradle          # Gradle 构建配置（JDK 25）
└── settings.gradle
```

构建与测试命令：

```sh
# 构建插件 JAR（需 JDK 25 及对应 Gradle）
gradle jar

# 运行 Java 冒烟测试（Endpoint / BarkAlerts / BotRoster）
gradle smoke

# 运行 iOS Scriptable 小组件模拟测试（需 Node.js）
node tests/widget.cjs
```

## 更多文档

- [详细安装说明](docs/安装说明.md)
- [Bark 推送设置与排障](docs/推送设置.md)
- [v1.1.2 更新说明（Leaves 假人兼容）](docs/更新说明-1.1.2.md)
- [v1.1.3 更新说明（真人优先排序）](docs/更新说明-1.1.3.md)
