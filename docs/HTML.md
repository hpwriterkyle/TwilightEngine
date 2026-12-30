# TwilightEngine 服务端 HTML 制作手册

适用 **Minecraft 1.21.1、TwilightEngine 0.6.0 双端、Vellum `0.10.1+twilight.4`**。旧 GitHub Release v0.5.0 没有这套功能，不能只换一个 JAR。服务端使用 Java 21，安装 Bukkit 引擎；客户端安装 Fabric API、Fabric 引擎和配套 Vellum。只有用到 KrForge / KrSkill 时才安装各自的双端扩展。

| 想做什么 | 服务端编辑位置 | 谁处理交互 |
|---|---|---|
| 独立全屏菜单，无箱子、无菜单 YAML | `plugins/TwilightEngine/pages/<id>.html` | 引擎声明 + 已注册的插件动作 |
| 给已有 TrMenu 菜单换肤 | `plugins/TwilightEngine/menus/trmenu/<菜单ID>.html` | 真实 TrMenu 会话和原版点击 |
| 修改工坊、职业、技能和目标 HUD | `plugins/KrForge/ui/`、`plugins/KrSkill/ui/` | 业务插件 + Fabric 扩展，使用引擎模块 |
| 动态远程 HUD | Bukkit 插件调用 `TwilightUi.openHtml(..., Layer.HUD, ...)` | 插件维护数据与动作；不使用 `tw-page` |

## 服主快速开始

1. 首次启动引擎生成 `pages/welcome.html`、`menus/trmenu/bridge.yml`、`menus/trmenu/example.html.disabled`。目录已存在时不会主动重铺示例。
2. 服务端 `plugins/TwilightEngine/config.yml` 默认 `ui-enabled: true`，兼容客户端进服自动连接。玩家直接执行 `/twpage open welcome` 或 `/twwelcome`，不需要 TwilightProfile 或管理权限。`/twui` 仅供 `twilight.admin`（默认 OP）管理。客户端 `client.serverPages=allow` 默认允许服务端 HTML 和页面脚本，`ask` 每次连接询问一次，`block` 拒绝。
3. 用 UTF-8 编辑服务端文件，再执行 `/twpage reload`（默认 OP，权限 `twilight.pages.reload`）。只扫描目录顶层 `.html`。成功时关闭独立页面，重新打开查看；桥接重新匹配，已连接模块会收到发生变化的模板组。校验失败时查看报错路径，修复后重试，已加载配置不被错误文件替换。文件通过检查不代表布局、脚本、数据或真实槽位一定有效。
4. 更新插件 JAR 不会覆盖服主已有的 `ui/*.html`。要恢复单个默认模板，先备份，再把该文件移出 `ui/`，重载时会从对应 Bukkit JAR 补齐。不要把服务端模板包放进客户端 `resourcepacks`，F3+T 不会重新读取服务器文件。

## 独立页：一份 HTML 完成菜单

保存为 `plugins/TwilightEngine/pages/travel.html`，重载后 `/twpage open travel`。本例不依赖经济、占位符或其他业务插件。

```html
<!doctype html>
<html><head><style>
body { margin:0; height:100vh; display:flex; align-items:center; justify-content:center; color:#fff; }
main { width:200px; padding:12px; background:#182c42; }
button { width:100%; margin-top:5px; background:#325672; color:#fff; padding:5px; }
button:hover { background:#436f8e; }
</style></head><body>
<tw-page id="travel" type="screen" command="twtravel" refresh="20"></tw-page>
<main>
  <mc-item id="minecraft:compass" size="24" tooltip></mc-item>
  <div>{{ player.name }} · {{ player.world }}</div>
  <div>生命 {{ player.health }} · 在线 {{ server.online }}</div>
  <button tw-message="祝你一路顺风！" tw-cooldown="20">问候</button>
  <button tw-refresh>刷新</button>
  <button tw-close>关闭</button>
</main>
</body></html>
```

- `tw-page` 可省略。默认用文件名作 ID，格式 `[a-z][a-z0-9_-]{0,47}`。目前只支持 `type="screen"`。`permission="travel.open"` 限制整页；`refresh` 单位 tick，0 表示不自动刷新，否则为 5–72000。`command` 是逗号分隔、无 `/`、无参数的玩家快捷入口，只处理未取消的命令预处理事件，跳过注册的插件命令和已知帮助主题；不注册 Brigadier 补全。优先用 `/twpage open <id>` 排错。
- 内置 `player.name / world / health / level`、`server.online`。可选 PlaceholderAPI：直接在**普通文本**写 `%player_name%`，或声明 `<tw-data name="money" provider="papi" value="%vault_eco_balance%"></tw-data>`，使用 `{{ money }}`。缺少插件、扩展或未解析时显示空字符串。结果作为数据发送，不拼入 HTML 或命令。
- `mc-item` 编译为 Vellum `<item>`，可用固定 `id` 或 `:id="字段"`、`size="1..256"`、`tooltip`。它只是展示物品，不会产生真实库存、交易或容器槽。自定义标签请显式闭合。

每个控件只写一个动作。动作属性被替换为会话内的按钮编号，命令、权限与插件处理器留在服务端。

| 属性 | 行为 |
|---|---|
| `tw-open="travel"` | 打开已加载的独立页，重新校验目标权限。不存在的目标会令重载失败。 |
| `tw-close` / `tw-refresh` | 关闭，或重新读取页面数据。 |
| `tw-message="固定文本"` | 给玩家发送固定消息。 |
| `tw-command="spawn"` | 关页后以该玩家身份执行固定命令，不带 `/`；不允许插值、PAPI 或控制台提权。 |
| `tw-action="market:buy"` | 转交给 `Market` 插件注册的 `buy` 处理器。 |
| `tw-permission="market.buy"` / `tw-cooldown="20"` | 附在上述动作上。无权限时隐藏，点击再校验；冷却为本页本按钮 0–72000 tick，重新打开会重置。不要把业务限购仅放在这里。 |

同一节点不能同时写声明动作与 `@click`，`tw-permission` 与 `v-if` 请分层。每页最多 64 个占位符绑定、256 个按钮。单份 HTML 上限 200,000 个 Java 字符、600,000 UTF-8 字节，还受客户端 `client.maxInlineHtmlChars` 限制。独立页 `data` 必须能装入 24 KiB 协议帧。

### 调用其他插件 API

业务插件 `plugin.yml` 声明 `depend: [TwilightEngine]`，编译时引用 Bukkit 引擎，不打包第二份 API。以下是插件名为 `Market` 的接入片段；`shop` 表示你的业务服务。普通按钮不需要额外 Fabric 模组。

```java
// onEnable 中，Bukkit 主线程
var pages = getServer().getServicesManager().load(dev.twilight.bukkit.api.TwilightPages.class);
if (pages == null) throw new IllegalStateException("Missing TwilightPages");
pages.register(this, "buy", (player, session) -> {
    if (!session.active() || !player.hasPermission("market.buy")) return;
    shop.buyStarterKit(player); // 业务服务查询真实价格、余额、库存，并负责去重
});
// 也可从插件的命令或事件中调用 pages.open(player, "travel");
```

HTML 使用 `<button tw-action="market:buy" tw-permission="market.buy">购买</button>`。命名空间是插件名称小写。处理器不接收客户端提供的价格、指令或目标玩家。需要复杂参数、推送自定义对象或 HUD 时用 `TwilightUi.openHtml` 或 [模块 API](MODULES.md)，而不是写任意反射或脚本执行入口。

## TrMenu

**实验性桥接**，按 [CoderKuo/TrMenu 3.12.6 的源码](https://github.com/CoderKuo/TrMenu/tree/2cb25e284097c64e1fb140de1c089a418eeaf47a) 和发布包类名适配。它仅覆盖已由 TrMenu 打开的 1–6 行箱型菜单，不代替 TrMenu 的 YAML、条件、分页、脚本或付款。未做真实联机兼容性验收，请先在测试服验证。

例如已有菜单 ID `server_main`，图标 ID `shop`。复制 `example.html.disabled` 为 `server_main.html`，或者编写：

```html
<main id="trmenu" style="background:#132130;color:white;padding:12px;width:220px">
  <div>{{ trmenu.title }}</div>
  <button tw-trmenu-icon="shop">
    <mc-item :id="trmenu.icons.shop.item" size="24"></mc-item>
    {{ trmenu.icons.shop.name }} × {{ trmenu.icons.shop.count }}
  </button>
</main>
```

保留唯一可见的 `#trmenu` 和至少一个绑定。`tw-trmenu-icon` 按当前页的活跃图标 ID 解析；同一图标占多格时改用 `tw-trmenu-slot="13"`（从 0 开始，必须是上半区有图标的真实槽）。最多 128 个绑定。可读 `trmenu.id`、`title`、`page` 和已绑定图标的 `item`、`name`、`count`、`slot`。`item` 仅为物品类型 ID，不传完整自定义模型或 NBT。不要在这些页面写 `tw-page`、`tw-data` 或独立菜单动作。

`plugins/TwilightEngine/menus/trmenu/bridge.yml` 只控制匹配；默认同名 `.html`，不需要逐个注册。若文件叫 `home.html` 而不是 `server_main.html`，可以这样配置：

```yaml
enabled: true
interval: 5       # 检查间隔，1–40 tick
exclude: [admin]  # 优先于映射
overrides:
  server_main: home.html
```

重载后用 **TrMenu 原来的方式**打开菜单，不是 `/twpage open`。普通左、右键和 Shift 点击经当前窗口、绑定与版本复核后，交还 Minecraft 原生容器点击；Esc 或背包键退出。模板未匹配、HTML 未启用、反射不兼容、图标不明确、普通箱子或非箱型容器均不应被接管。不要在需要自由拖拽、数字键换位的库存菜单上启用此桥。覆盖不是权限边界，TrMenu 仍须校验实际点击。

## KrForge 与 KrSkill

六份模板由各自的 Bukkit 插件提供。`KrForge/ui/workshop.html` 是工坊；`KrSkill/ui/` 下 `jobs.html` 是职业和技能面板，`auto.html` 是自动攻击，`cursor.html` 是拖动图标，`skills.html` 是技能栏，`targets.html` 是目标 HUD。保留各文件与文件名相同的根 ID。它们是**原样下发的 Vellum HTML**，不经过 `tw-page` 编译；使用 `<item>`、`<slot>` 与宿主约定的 `data-action`，不要替换成上述声明属性。

双端模块均为 v2。模板组只在 HTML 可用且模块版本匹配后同步；客户端整组接收后确认，断线或关闭 UI 即清空内存。模板变更时重发整组，不改动角色、物品、权限和交易逻辑。独立页则走 `openHtml` 本地缓存，不能在模板中写入密钥、私人数据。内联 CSS 和必要脚本，外部图片、字体等资源不会随模板自动分发。

**验收顺序**：先用默认欢迎页确认自动握手，再用改过的标题验证重载；用无权限玩家验证按钮限制。工坊检查 Shift / 拖动与继承目标，技能检查 K 键、镶嵌、自动攻击和目标 HUD。桥接检查普通箱子不受影响、缺图标时显示原界面、换页后旧点击失效。最后由管理员在隔离服测试 `/twui server off`、`/twui server on` 和断线重连。
