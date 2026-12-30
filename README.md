# TwilightEngine · 0.6.0

面向 Minecraft 1.21.1 的 HTML 自定义界面引擎。Fabric 客户端用独立的 Vellum 分叉渲染，Bukkit 插件通过 `twilight:ui` 传输资源包页面 ID 或直接同步 HTML 模板、数据和动作。第三方插件可打开**非原版**页面，不必创建箱子、注册 `MenuType` 或修改引擎代码。

[下载 0.6.0 双端及扩展](https://github.com/hpwriterkyle/TwilightEngine/releases/tag/v0.6.0) · [安装与体验](INSTALL.md) · [构建与分叉维护](#构建与分叉维护) · [早期可行性评估](docs/feasibility.md)

## 用一个 HTML 做菜单

安装 0.6.0 双端并开启服务端 UI 后，玩家进服自动连接，无需输入授权命令，不限制域名或 IP。使用 `/twpage open welcome` 打开欢迎页。独立页面放 `plugins/TwilightEngine/pages/`，在 HTML 内直接声明物品、权限、动作和刷新，不必另建菜单 YAML。给 TrMenu 换肤则将同名 HTML 放到 `plugins/TwilightEngine/menus/trmenu/`，使用原有 TrMenu 命令打开。该桥接为实验功能，未做真实联机验收。服务端文件改完用 `/twpage reload`。

[HTML 制作手册](docs/HTML.md) · [欢迎页](bukkit/src/main/resources/pages/welcome.html) · [TrMenu 示例](bukkit/src/main/resources/menus/trmenu/example.html.disabled) · [项目内制作 Skill](.agents/skills/twilight-html-ui/SKILL.md)（例如：`$twilight-html-ui 为现有 server_main 菜单制作 HTML 覆盖`）

## KrForge / KrSkill 扩展

两个业务插件及其 Fabric 界面通过引擎的[模块 API](docs/MODULES.md) 共用 `twilight:ui`，不再各自维护通道、心跳、分片或聊天命令转发。引擎不依赖这两个插件；普通 HTML 页面继续使用 `TwilightUi`。两个扩展可以同时运行，不占用远程 HTML HUD 槽位。

两个扩展都使用全 HTML 界面，沿用原有布局。KrForge 的深色工坊包括词条对比、锁定、翻页和[继承目标](docs/screenshots/inherit.png)；KrSkill 的棕金色面板包括[镶嵌](docs/screenshots/sockets.png)、兑换、[刻印](docs/screenshots/inscriptions.png)、技能介绍、普攻替换和确认弹窗。自动攻击菜单、技能栏、[目标血条](docs/screenshots/targets.png)及附着提示也使用 HTML。Minecraft 仍负责真实物品、容器操作和世界投影。**六份模板均改由 Bukkit 提供**：直接编辑 `plugins/KrForge/ui/` 和 `plugins/KrSkill/ui/`，执行 `/twpage reload`。Fabric 扩展不再打包这些 HTML。

[安装、依赖与构建](samples/README.md) · [模块接口](docs/MODULES.md) · [工坊](docs/screenshots/workshop.png) · [强化切页](docs/screenshots/strengthen.png) · [职业与技能](docs/screenshots/skills.png)

## 验证路线

- 客户端用 Java 21、Fabric Loader 0.19.5、Fabric API `0.116.17+1.21.1` 和压缩包 `client/mods` 下两个 JAR。不要额外安装官方 Vellum。服务端将 `server/plugins` 下两个 JAR 放进 Paper/Spigot 1.21.1。LuckPerms 可选。
- 安装了示例插件后，普通玩家可直接输入 `/tprofile`。档案是 HTML Screen，不是库存 GUI。指南针使用原生 `<item tooltip>`。刷新时从 Bukkit 读取统计，如存在 LuckPerms 则通过它的 API 读取当前权限组，无此插件时退回 Bukkit 基础档案。
- `/tprofile html` 打开只存在于服务端的档案模板。点击“查看详情”和“返回”会在同一会话中更新 HTML；“刷新”只同步数据。使用当前源码构建的两端和配套 Vellum `+twilight.4`，不需要另装页面资源包。
- 点击“固定到 HUD”后全屏页关闭，档案变为常驻 HTML HUD。按 T 打开聊天再点击“刷新”或“取消固定”。没有开启聊天时，HUD 不拦截视角和鼠标。
- **管理员**：`/twui hud all on` 切换到本地 HTML HUD；`/twui hud food off` 只恢复原版饥饿条；`/twui hud all off` 恢复全部。五个组件 `health / food / armor / hotbar / xp` 互相独立，保留 `/twui xp`。原版 HUD 覆写默认关闭，断线重置，单人需开启作弊。
- 试用资源包 [TwilightDock](examples/TwilightDock)：仅用 HTML 把九个原生快捷栏物品移动到左上角工具盘，不接管其余组件。见 [HUD 字段及主题开发](docs/HUD.md)、[默认页面](fabric/src/main/resources/assets/twilight/twilight/player.html)、[本地数据绑定](fabric/src/main/java/dev/twilight/fabric/PlayerHud.java) 和 [原版注入点](fabric/src/main/java/dev/twilight/fabric/mixin/GuiMixin.java)。

**1.21.1 实机截图**：[独立档案与 LuckPerms](docs/screenshots/profile.png) · [物品 Tooltip](docs/screenshots/tooltip.png) · [本地 + 远程 HUD](docs/screenshots/pinned.png) · [九宫格工具盘](docs/screenshots/dock.png) · [混合原版饥饿条](docs/screenshots/mixed.png)

## 服务器开关与权限

多人服由 Bukkit 注册 `/twui`，所有子命令都要求 `twilight.admin`（默认仅 OP）。普通玩家不需要这个权限，业务插件仍需校验自己的权限。请同时更新 Fabric 客户端和 Bukkit 插件，旧客户端不会自动握手。

| 管理命令 | 范围 |
|---|---|
| `/twui server on`、`/twui server off` | 全服，控制台也可执行。立即作用于在线玩家，并保存到 `plugins/TwilightEngine/config.yml` 的 `ui-enabled`（默认 `true`）。 |
| `/twui on`、`/twui off` | 仅管理员自己本次连接的服务器 UI，不影响其他人，不能越过全服关闭。 |
| `/twui hud <组件> [on/off]`、`/twui xp` | 仅管理员自己的本地 HUD 调试，与服务器页面开关独立。 |

全服开启、重新连接或插件重载时，兼容客户端自动回应 `HELLO`，再协商 HTML 能力和已安装模块。关闭后清理页面、远程 HUD、传输和模块会话；重新开启只恢复连接，不重放旧页面。没有客户端模组的玩家不会收到自定义 UI。

`/twpage reload` 仍由独立权限 `twilight.pages.reload` 控制（默认 OP）。普通玩家只需原有页面和业务权限。

## 开发自己的插件界面

完整代码：[API](bukkit/src/main/java/dev/twilight/bukkit/api/TwilightUi.java) · [示例插件入口](example/src/main/java/dev/twilight/example/ProfilePlugin.java) · [页面及回调](example/src/main/java/dev/twilight/example/ProfilePage.java) · [LuckPerms 适配](example/src/main/java/dev/twilight/example/LuckPermsBridge.java) · [页面 HTML](fabric/src/main/resources/assets/twilight/twilight/profile.html) · [HUD HTML](fabric/src/main/resources/assets/twilight/twilight/travel.html)

1. 在自己的插件中 `compileOnly` 引入 `TwilightEngine-Bukkit-0.6.0.jar` 和所需第三方 API，**不要**把引擎 API 再打包。`plugin.yml` 添加 `depend: [TwilightEngine]`；其他插件按需 `depend` 或 `softdepend`。在 Bukkit 主线程调用服务。
2. `openHtml` 可直接下发独立 HTML，见下文。若使用 `open`，通过已启用的客户端资源包或服务器资源包提供 HTML，1.21.1 的 `pack_format` 是 34。页面 `myquests:daily` 映射到 `assets/myquests/twilight/daily.html`。可使用相对路径引用 CSS 和 JS。替换已有页面也只需提供同路径的资源。调试时可用 F3+T 重载。插件 JAR 自身的 resources 不会自动发到远端客户端。
3. 将业务数据作为 `JsonObject` 传入，页面只发动作名和参数。以下示例在 `JavaPlugin` 类内执行，`player` 为当前玩家：

```java
TwilightUi ui = getServer().getServicesManager().load(TwilightUi.class);
if (ui == null || !ui.ready(player) || !player.hasPermission("myquests.read")) return;
JsonObject initial = new JsonObject();
initial.addProperty("level", player.getLevel());
ui.open(this, player, TwilightUi.Layer.SCREEN, "myquests:daily", initial, Map.of(
    "refresh", (session, args) -> {
        if (!player.hasPermission("myquests.read")) { session.close(); return; }
        JsonObject next = new JsonObject();
        next.addProperty("level", player.getLevel()); // 在此处调用实际业务插件 API
        session.update(next);
    }
));
```

```html
<main style="width:160px; margin:auto; background:#132036; color:white; padding:10px">
  <item id="minecraft:experience_bottle" tooltip></item>
  当前等级 {{ level }}
  <button @click="vellum.send('action', {name:'refresh',args:{}})">刷新</button>
  <button @click="vellum.close()">关闭</button>
</main>
```

`Layer.HUD` 使用同样的接口。一个连接同时保有一个远程 Screen 和一个远程 HUD，同层打开新页面会使旧句柄失效。`Session.update()` **替换**整个数据对象；`active()` 和 `close()` 管理生命周期。耗时操作请异步完成，返回主线程后重新确认 `session.active()` 和业务权限。禁用所属插件、关闭页面或断线时会清理会话。

### 服务端直接同步 HTML

在 Bukkit 主线程调用。`html` 可来自插件内置模板或预先读取的 UTF-8 文件。`page` 是稳定的命名空间 ID，不是文件路径。`SCREEN` 与 `HUD` 共用下面的 API：

```java
TwilightUi ui = getServer().getServicesManager().load(TwilightUi.class);
if (ui == null || !ui.supportsHtml(player)) return; // 老客户端可另走 ui.open(...)
String html = "<main>欢迎，{{ name }} <button @click=\"vellum.close()\">关闭</button></main>";
JsonObject data = new JsonObject();
data.addProperty("name", player.getName());
TwilightUi.Session session = ui.openHtml(this, player, TwilightUi.Layer.SCREEN,
        "myquests:welcome", html, data, Map.of());
// 需要更新布局时，在原会话调用 session.updateHtml(newHtml)；仅换数据用 session.update(next)。
```

- 只传单份 Vellum HTML，CSS 和页面脚本请内联；不传目录、ZIP、图片或外部依赖。已有客户端资源可用绝对资源 ID。服务端模板不能跳转到其他页面，换页请通过已注册的动作请求 `updateHtml`。完整示例见 [ProfilePage.openHtml](example/src/main/java/dev/twilight/example/ProfilePage.java)。
- 按服务器地址和页面 ID 隔离缓存。客户端先核对长度和 SHA-256；命中时不请求正文，否则按 16 KiB 分片接收。只在完整性、UTF-8 和大小检查通过后，用临时文件原子替换旧缓存。确认完成后，服务端才发送最新数据并显示页面。切换模板保留会话和动作，但会重建 DOM 和页面脚本状态。
- 每层同时只保留一次传输，10 秒超时。更新中继续显示旧版，接收或写入失败不覆盖旧模板；首次同步失败会关闭会话。`updateHtml` 的 `true` 表示接受更新请求，不代表渲染成功。普通资源包会话或失效会话会返回 `false`。页面关闭、断线或服务器 UI 关闭 取消在途同步；缓存不会自动打开或授予下次连接权限。
- HTML 上限 200,000 个 Java 字符（最多 600,000 个 UTF-8 字节），还受 `config/vellum.properties` 的 `client.maxInlineHtmlChars` 限制。`client.serverPages=block` 禁用此功能。游戏目录 `twilight-html-cache/` 最多保留 64 份模板，按写入时间淘汰，退出游戏后可删除。**不要把玩家数据、令牌或秘密拼入缓存的 HTML**，动态内容通过 `data` 传送，不写入模板缓存。

### 信任边界与限制

- HTML 无权任意调用插件方法或执行控制台指令。服务端只分发当前玩家、当前会话、已注册的动作；`args` 仍不可信。余额、价格、库存、资格均须由业务插件重新查询，写操作还应自行去重。不要使用玩家输入拼接 HTML。
- 协议 v1：一条 plugin message = 一份 UTF-8 JSON，无额外字符串前缀。单包上限 24 KiB，JSON 从根对象计最大深度 12；服务端每连接每秒窗口最多处理 32 条消息（断开帧除外）。HTML 传输需额外的 `HTML_CAPABLE` 能力声明，业务数据和动作仍须放入单包。若有其他 Screen 打开或资源页不存在，拒绝打开并通知服务端。客户端无 Mod、服务器 UI 关闭或握手未完成时 `ready()` 为 false。需直传时另查 `supportsHtml()`。
- `config/vellum.properties` 的 `client.serverPages=allow`（默认）会自动缓存服务端 HTML、运行 Vellum 页面脚本。连接不信任的服务器前可选 `ask`（每次连接确认一次）或 `block`（不接收服务端 HTML）。拒绝后仍可用资源包页面，但 TrMenu 换肤、KrForge 和 KrSkill 的 HTML 模板不会启用。
- 引擎支持五个原版 HUD 组件独立覆写，以及按模板选择性覆盖 TrMenu 箱型菜单。其他容器接管需客户端扩展主动绑定，不全局替换玩家背包。尚不提供通用物品交易、完整建筑 `<scene>` 绘制或任意浏览器 API。

## 构建与分叉维护

部署请使用 `build/distributions/TwilightEngine-0.6.0-mc1.21.1.zip`，同步更新启动器和服务端，移走旧 JAR 并完整重启。旧版客户端仍可能提示手动授权。

Windows：Git、JDK 21（需要 javac），第一次构建需要联网。以下脚本优先使用 `C:\Program Files\Java\jdk-21`，也可传 `-Jdk` 指向其他 JDK 21。不会更改系统 Java 配置。

```powershell
.\build.ps1
```

- [hpwriterkyle/vellum](https://github.com/hpwriterkyle/vellum/tree/twilight/1.21.1) 是独立维护的 Fabric 1.21.1 分叉。构建固定到 [9226512](https://github.com/hpwriterkyle/vellum/commit/92265129a61a3a713824e64f135f071dffa959a4)（`0.10.1+twilight.4`），不跟随分支最新提交。该版本包含动态 HUD 释放、容器局部槽位和服务端 HTML 接口，详见 [TWILIGHT.md](https://github.com/hpwriterkyle/vellum/blob/92265129a61a3a713824e64f135f071dffa959a4/TWILIGHT.md)。
- 首次构建自动克隆到 `upstream/vellum`，检出固定提交（分离 HEAD）。`origin` 指向自己的分叉，`upstream` 指向 `MaxLeiter/vellum`。已有目录不会被重置；从 `+twilight.3` 升级时，先将旧目录备份到项目外，再运行脚本。旧的[补丁快照](upstream/vellum-1.21.1.patch)仅记录从上游 `2c2e99b` 到 `+twilight.4` 的改动，不要重复应用。
- 本地开发分叉：在 `upstream/vellum` 中切换到 `twilight/1.21.1` 或新建开发分支，使用 `./build.ps1 -LocalVellum` 测试未提交的修改。此开关仅跳过提交和工作区校验，仍要求对应版本。升级依赖时先推送分叉，再修改 `build.ps1` 中的 `$vellumRevision`。
- 备好分叉源码后，也可手工分两次运行：`./gradlew -p upstream/vellum --configure-on-demand :fabric:1.21.1:remapJar`，然后 `./gradlew distribution`。第二步从本地读取独立 JAR，构建 `protocol`、`fabric`、`bukkit`、`example`，执行测试并生成 `build/distributions` 下的 ZIP。分叉修改版本时同步更新 `build.gradle`、`samples/build.gradle` 和 `fabric.mod.json`。
- 后续建筑预览的扩展点是分叉的 1.21.1 `client/replaced/SceneContent.java` 和 `client/render/Scene.java`（构建后位于 `upstream/vellum/common/versions/1.21.1/src/main/java/dev/vellum/mod/`），当前前者的 `paint` 仍为空。

## 验证

- `distribution` 执行 [协议测试](protocol/src/test/java/dev/twilight/protocol/FrameTest.java)、[业务会话与 HTML 交互测试](example/src/test/java/dev/twilight/bukkit/ProfileFlowTest.java)、[HUD 模板与降级测试](fabric/src/test/java/dev/twilight/fabric/PlayerHudTest.java) 和 [槽位校验](fabric/src/test/java/dev/twilight/fabric/api/SlotLayoutTest.java)。`sampleDistribution` 还会运行[HTML 模板与交互测试](samples/src/test/java/dev/twilight/samples/TemplatesTest.java)。使用真实 HTML/CSS、Rhino 和 Java 处理器；这组测试不要求游戏或服务器进程。
- 额外的 [双端联调](docs/SMOKE.md) 使用真实 Minecraft 1.21.1、Fabric 发布 JAR、Paper 1.21.1-133、TwilightProfile、LuckPerms 5.5.95。探针位于独立 `smoke` 源集，不随模组发布，不在普通构建中自动启动游戏。`poc/` 是早期实验，不是部署依赖。
