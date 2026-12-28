> 这是实施前的资料，版本选择和待办以 [当前 README](../README.md) 为准。

# TwilightEngine · Minecraft 1.21.1 可行性与验证

**结论：建议做。** 使用 Vellum 承担 HTML 布局、脚本、输入和游戏内绘制；Twilight 负责客户端数据、原版界面适配、与 Bukkit 插件的通信。可让 HTML 成为 HUD 的主体，不需要把网页截图贴进游戏。需要安装客户端 Mod；只装插件的原版客户端只能用原版 UI。当前是可行性验证，**不是已联通的 Mod 和插件**。

## 先试 HTML HUD

1. 在独立的 Minecraft 1.21.1 Fabric 实例安装 Fabric API 和 Vellum Fabric 0.10.1。参考组合：Java 21、Loader 0.19.5、Fabric API `0.116.17+1.21.1`。
2. 将 [TwilightHUD-1.21.1.zip](../poc/TwilightHUD-1.21.1.zip) 放入该实例的 `resourcepacks`，在游戏里启用。也可直接复制 [TwilightHUD 目录](../poc/TwilightHUD)，二选一。
3. 进入单人世界，执行 `/vellum demo toast`。右上角应出现“暮色委托”，按 T 打开聊天后悬停紫水晶碎片、点击“模拟采集 +1”，观察原版提示、数量、进度条和按钮文字。到 8 后再点会回到 3。按 Esc 应恢复视角控制，F1 应隐藏 HUD。再次执行命令关闭演示。
4. 仅此验证包替换 Vellum 自带的 `toast.html`。聊天中 `Rivet's request: preview:4` 一类提示来自上游演示的本地 `answer` 回调，不是服务器回执。未连接背包，不增减真实物品。停用该包可恢复上游演示。正式项目应使用自己的 `assets/twilight/vellum/` 和事件命名。

[HTML 源码](../poc/TwilightHUD/assets/vellum/vellum/demo/toast.html) · [无界面测试](../poc/HudProbe.java) · [运行脚本](../poc/probe.ps1)

```powershell
# 在项目根目录运行；需要 JDK 21。首次下载 Vellum、Gson 到临时目录，校验 SHA-256。
.\poc\probe.ps1
# 修改 HTML 后重打包
jar --create --file poc/TwilightHUD-1.21.1.zip --no-manifest -C poc/TwilightHUD .
```

**已实测**：加载正式 Fabric JAR 内的 Vellum 引擎和 Rhino。320×240、640×360、854×480 三种 GUI 视口下验证右上定位、指针命中、点击、`patch`、物品属性、进度条宽度、完成/重置与发给宿主的消息。三个视口均通过。测试中 `3 → 4` 是点击，`4 → 6` 是外部数据更新，后续点击为 `7 → 8 → 3`。

**尚未实测**：无界面宿主使用近似字体和 16×16 物品占位，不调用游戏渲染器。上述进游戏步骤是验收方法，不是已完成的结果。物品模型、Tooltip、真实容器操作、Mixin 兼容性、联服通信和帧耗仍需在游戏内验证。

## 依赖选择

核对的上游：`MaxLeiter/vellum`，提交 `2c2e99b3215d422815b282e78855449a92d652b9`，版本 `0.10.1`，MIT。已下载并检查 1.21.1 发布包的 `fabric.mod.json` 和公共类，不用从 26.x 移植。客户端使用 Loom + Mojang mappings，并固定 Vellum 版本，先不 Fork。生产代码优先调用 `dev.vellum.mod.client` 公共 API；测试用的 `engine.*` 属于内部实现，升级时需复测。

```groovy
// 客户端 Gradle 依赖片段，不是完整构建文件
repositories {
    maven { url = 'https://maven.maxleiter.com'; content { includeGroup('dev.vellum') } }
}
dependencies {
    mappings loom.officialMojangMappings()
    modImplementation 'dev.vellum:vellum-fabric-1.21.1:0.10.1'
}
```

Vellum 是轻量 HTML/CSS 与脚本实现，支持 Flex/Grid、模板绑定和事件，不等同于 Chromium。不要以完整浏览器 API 或任意前端框架为前提。1.21.1 的 `<scene>` 不绘制场景，物品不能平滑淡出；这不妨碍普通物品图标、提示和 HUD。

## 谁负责什么

| 模块（拟建） | 职责 | 边界 |
| --- | --- | --- |
| `twilight-fabric` | 注册 HTML HUD、采样本地玩家状态、处理输入和原版界面替换 | 页面和资源放在客户端或资源包；Java 不硬编码每个物品或按钮的位置 |
| `twilight-protocol` | 协议版本、消息类型、大小限制、双端编解码测试 | 纯 Java，不引用 Minecraft、Bukkit 或 Vellum 类 |
| `twilight-bukkit` | 插件消息、会话、业务数据、权限和动作校验 | 只依赖 Bukkit API；不把 Vellum Mod 放进 `plugins/`，不要求混合服务端 |

### HTML 主导 HUD

- `VellumHud.register → push → show` 建立常驻页面；变更时 `patch` 顶层字段，不反复打开页面。生命、护甲和手持物等本地已知状态由客户端按变化更新；任务、货币由服务器推送。断线隐藏并清空旧数据，避免跨服显示。
- `<item id="minecraft:amethyst_shard" count="3" tooltip></item>` 用于展示。1.21.1 的 `McGui` 调用原版 `renderItem` 和 `renderItemDecorations`。复杂物品需要正确的 `components`（SNBT），仅传 `id/count` 不能还原附魔、自定义模型、名称和耐久。优先从客户端已有的物品栈取数据，空栈隐藏元素。
- 常驻 HUD 默认不抢鼠标；示例用 `WHEN_CHAT_OPEN`。若希望游戏中按住某键操作，客户端需要提供释放鼠标的专用 Screen；不能假设锁定视角时也能直接点击 HUD。完整表单使用 `VellumScreens.open`。
- 普通按钮使用 `vellum.send → driver.onMessage`。悬停、按下等反馈本地立即显示；购买、领取等先显示等待，结果由插件确认。真实背包格子则用 `<slot index="n">`，不能用一排 `<item>` 模拟库存交易。

### Fabric 与 Bukkit 的连接方案（待联调）

`VellumServer.open` 面向 Mod 服务端的 `ServerPlayer`，并非 Bukkit API。建议独立注册 `twilight:ui`，Fabric 用 `PayloadTypeRegistry.playS2C/playC2S` 和 `ClientPlayNetworking`，插件用 `Messenger` 注册双向通道及 `Player.sendPluginMessage`。双方约定同一种字节格式，例如每个 payload 直接承载一份限长 UTF-8 JSON，不混用 `writeUTF` 和 Minecraft 的字符串长度前缀。

1. 插件在 `PlayerRegisterChannelEvent` 或 `getListeningPluginChannels()` 确认客户端监听 `twilight:ui` 后再发首包，避免在玩家刚加入、通道尚未注册时静默丢包。Play 阶段通道就绪后协商 `HELLO / READY`（协议版本、支持页面、可选能力）。未握手、版本不兼容或缺少资源时保留原版。不根据通道存在就认定玩家安装了兼容客户端。
2. 插件发 `SHOW / PATCH / HIDE`，只引用允许的页面 ID。客户端把页面 `ACTION` 绑定到当前会话，插件通过当前连接识别玩家，校验会话、动作、权限、次数和业务状态，返回 `RESULT` 或最新状态。服务端绝不信任客户端提交的物品、价格或进度。
3. 限制消息大小、频率和 JSON 深度；交易去重，断线清理。第一版不下发任意 HTML/JS，不暴露执行命令、读取文件等桥接能力。自定义通道不会自动继承 Vellum 的服务端页面授权机制，应提供客户端按服禁用和退出开关。

### 原版覆写的关键限制

| 目标 | 推荐处理 | 验收重点 |
| --- | --- | --- |
| 生命、快捷栏等 | 1.21.1 Fabric 的 Vellum 在整个原版 HUD 后绘制。页面正常绘制后才用 Mixin 定点跳过已替代的绘制调用；不要取消整个 `Gui.render`。 | 重载失败、禁用或断线恢复原版；保留准星、聊天、坐骑、氧气等未接管内容。 |
| 暂停、标题等普通 Screen | 逐个适配，保留返回路径和暂停语义；标题画面还没连接服务器，必须有本地页面。 | Esc、切服、断线、窗口缩放与其他 Mod 添加的按钮。 |
| 普通箱子 | 不要为原版 `MenuType` 再调用 `registerContainer`。在原版创建界面到 `setScreen` 之间按条件替换为 `VellumContainerScreen`，复用同一个 `ChestMenu` 和容器 ID。 | 双击、拖动、Shift、数字键、丢弃、关闭、服务端拒绝操作；遇到错误应恢复槽位坐标或安全关闭，不能留不可见的可点击格。 |
| 生存背包、创造栏、铁砧等 | 不同 Screen 有独立逻辑，需要逐项适配；不能把普通箱子方案直接推广到所有界面。 | 配方书、搜索、重命名、模式切换。首版保持原版。 |

**重复注册结论的依据**：核对了上游 `VellumFabricClient.registerMenuScreen` 和本机 Minecraft 1.21.1 的 Mojang 映射字节码（`javap -p -c`）。前者调用 `MenuScreens.register`；后者若已有构造器会抛 `IllegalStateException`。`MenuScreens$ScreenConstructor.fromPacket` 先创建菜单、设置 `player.containerMenu` 再打开 Screen，适合作为保留原版菜单的候选适配点。该注入方案仍需实机验证。上游 `/vellum demo chest` 用的是自定义 `demo_chest`，不是覆写已有的箱子类型。

## 推荐第一个可交付版本

先在真实的 Fabric 1.21.1 客户端与 Paper 1.21.1 直连验证：插件推任务 → HTML HUD 展示物品 → 点击请求 → 插件校验并回传结果 → HTML 更新。再做**一个**带开关的原版 HUD 替换和**一个**普通箱子适配。用未安装 Mod 的客户端、断线重连、资源重载失败和不同 GUI 缩放做回归。不要把全界面替换列为第一版验收条件。

核对路径：上游 `docs/versions.md`、`docs/api/{setup,hud,elements,containers,pages,security}.md`、`VellumFabricClient`、`VellumClientCommands`、`VellumServer`、`VellumContainerScreen` 及 1.21.1 的 `McGui`。通信接口核对自 `fabric-networking-api-v1:4.3.1+d30f6a7919` 与 `spigot-api:1.21.1-R0.1-20241022.152140-54` 源码。
