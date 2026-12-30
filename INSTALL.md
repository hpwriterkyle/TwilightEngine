# TwilightEngine 0.6.0 · Minecraft 1.21.1

1. 客户端：Java 21、Fabric Loader 0.19.5 或兼容版本、Fabric API 0.116.17+1.21.1。将 `client/mods` 里的 **两个** JAR 放入实例的 `mods`。不要再装官方版 Vellum，两个版本的 Mod ID 相同。压缩包不含 Loader、Fabric API 或游戏本体。
2. 服务端：用 Java 21 运行 1.21.1 的 Paper / Spigot，将 `server/plugins` 里的 JAR 放进 `plugins`，完整重启。`TwilightProfile` 是独立示例，可按需移除；LuckPerms 可选。服务端不装 Fabric 或 Vellum。
3. 服务端 UI 默认开启。安装配套客户端后，普通玩家进服自动连接，不限制域名或 IP，无需管理权限或手动指令。直接执行 `/twpage open welcome` 验证；若安装了 TwilightProfile，可用 `/tprofile` 刷新档案或固定到 HUD，按 T 与 HUD 交互，Esc 退出页面。
4. 管理员用 `/twui hud all on` 开启本地 HTML HUD，`/twui hud all off` 恢复全部原版。将 `all` 换成 `health`、`food`、`armor`、`hotbar` 或 `xp` 即可单独控制，省略 `on/off` 则切换。保留 `/twui xp`。本地 HUD 默认关闭，断线重置，单人需开启作弊。
5. 可选：将 `examples/TwilightDock` 整个文件夹复制到客户端 `resourcepacks` 并启用，管理员执行 `/twui hud hotbar on`。快捷栏将变成左上角九宫格，其他组件仍为原版。编辑资源包内的 `player.html` 后按 F3+T 重载。开发说明见 `examples/HUD.md`（源码仓库为 `docs/HUD.md`）。
6. 安装了 TwilightProfile 时可用 `/tprofile html` 测试直传。`config/vellum.properties` 的 `client.serverPages=allow`（默认）允许缓存服务端 HTML 和运行 Vellum 页面脚本；`ask` 每次连接询问一次，`block` 禁用直传、TrMenu 换肤及依赖服务端 HTML 的扩展。修改后重新进服。磁盘模板缓存位于游戏目录 `twilight-html-cache/`，退出游戏后可删除。

7. 编辑 `plugins/TwilightEngine/pages/*.html` 制作单文件菜单；TrMenu 覆盖放在 `plugins/TwilightEngine/menus/trmenu/`。修改后执行 `/twpage reload`（默认 OP）。语法、快捷命令、PlaceholderAPI、插件动作及实验性 TrMenu 桥见 `examples/HTML.md`（源码仓库为 `docs/HTML.md`）。

多人服所有 `/twui` 命令仅限 `twilight.admin`（默认 OP）。`/twui server on` 和 `/twui server off` 控制全服，控制台也可执行，立即生效并写入 `plugins/TwilightEngine/config.yml` 的 `ui-enabled`，默认为 `true`。`/twui on` 和 `/twui off` 只调试管理员自己的服务器 UI，不改变其他玩家或本地 HUD。全服关闭时个人命令不能重新开启。

可选扩展：KrForge、KrSkill 另见 `TwilightSamples-0.6.0-mc1.21.1.zip` 中的 README。仅安装引擎不需要它们或其第三方依赖。安装扩展时必须同步更换相应的服务端插件与客户端模组，旧通信实现不可混装。模块 v2 将六份 HTML 保存到服务端 `plugins/KrForge/ui/`、`plugins/KrSkill/ui/`，使用 `/twpage reload` 更新，无需客户端资源包。接入接口见 `examples/MODULES.md`。

升级时请同时更换服务端插件、启动器分发的客户端文件及相应扩展，移走 0.5.x 旧 JAR 后完整重启。不要只换服务端或仅重载页面。直传需要配套的 `0.10.1+twilight.4` 分叉（含 `vellum_remote_html`，不能沿用 `+twilight.3`）。旧版 `experience.html` 请迁移到 `assets/twilight/twilight/player.html`。

`twilight.profile.open` 和 `twilight.profile.pin` 默认开放。示例显示的是服务端快照，点击刷新时才重新读取数据。演示没有真实物品交易或库存修改。

部署前请在测试服确认通道握手、物品悬浮提示、F1、界面缩放、资源重载及断线重连行为。没有安装客户端 Mod 的玩家不会得到自定义画面。
