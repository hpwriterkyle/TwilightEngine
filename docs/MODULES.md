# TwilightEngine 0.6.0 · 界面模块与嵌入式 HTML

只需要 HTML 页面、HUD 和按钮时，用 `TwilightUi.open`（资源包）或 `TwilightUi.openHtml`（服务端直传）即可。不需要为每个页面安装 Fabric 扩展。已有原生容器、按键、3D 目标标记或需要并行更新多个 HUD 时，使用 `TwilightModules` 和 `ClientModules`。它们与 HTML 共用引擎握手和同一物理通道，不占用 `TwilightUi` 的 `SCREEN` / `HUD` 会话。普通 `register` 用于数据；`registerHtml` 可另外同步服务端模板，按远程 Vellum 文档处理，不提供类加载或通用命令。独立页面和 TrMenu 换肤优先看 [HTML 制作手册](HTML.md)。

## 最小接入

服务端 `compileOnly` 引用 TwilightEngine-Bukkit，`plugin.yml` 声明 `depend: [TwilightEngine]`。Fabric 端只在编译时引用 TwilightEngine-Fabric，声明 `"twilightengine": ">=0.6.0"`。不要将引擎 API 再打包。`ClientModules` 的通信签名只用 Java 和 Gson。嵌入式渲染 API 还使用 Minecraft 类型；Yarn 项目请用 Loom 的 `modCompileOnly files("…/TwilightEngine-Fabric-0.6.0.jar")` 引入 remap 后的 JAR，不能只用 `compileOnly files(...)`。客户端需要同时安装 `0.10.1+twilight.4` 分叉。

Bukkit 插件中（`dev.twilight.bukkit.api.TwilightModules`）：

```java
private TwilightModules.Endpoint journal;
@Override public void onEnable() {
    var engine = Objects.requireNonNull(getServer().getServicesManager().load(TwilightModules.class));
    journal = engine.register(this, "journal", 1, Map.of("refresh", (player, args) -> {
        if (!player.hasPermission("journal.read")) return;
        var data = new JsonObject();
        data.addProperty("level", player.getLevel());
        journal.publish(player, "summary", data);
    }), player -> {}, player -> {});
}
@Override public void onDisable() { if (journal != null) journal.close(); }
```

Fabric 客户端中（`dev.twilight.fabric.api.ClientModules`）：

```java
private ClientModules.Endpoint journal;
private JsonObject summary;
@Override public void onInitializeClient() {
    journal = ClientModules.register("journal", 1,
            Map.of("summary", data -> summary = data), () -> summary = null);
}
// 在自己的按键或按钮回调中调用，不要自行发送网络包。
boolean refresh() { return journal.active() && journal.action("refresh", new JsonObject()); }
```

## 由业务插件提供模板

服务端将 `ui/meter.html` 打进业务插件的 `src/main/resources`，文档中保留唯一且可见的 `id="meter"`。以下替代上节的双端注册，不要重复注册同一模块：

```java
// Bukkit：engine 是 TwilightModules，journal 是 TwilightModules.Endpoint
journal = engine.registerHtml(this, "journal", 2, Map.of(),
        player -> {}, player -> {}, Set.of("meter"));
// 在业务数据变化时，只向 journal.ready(player) 的玩家 publish 主题 summary。
```

```java
// Fabric：journal 是 ClientModules.Endpoint
journal = ClientModules.registerHtml("journal", 2,
        Map.of("summary", data -> summary = data), () -> summary = null, Set.of("meter"));
// 持有该实例，在 HUD 绘制回调使用 renderHud(ctx, summary)，移除时 close()。
HtmlSurface meter = HtmlSurface.server("journal", "meter");
```

- 模板名单必须完全相同；最多 32 个，使用模块名的字符规则，不含路径或 `.html`。首启提取到 `plugins/<所属插件>/ui/`，不覆盖已有文件。单文件最多 200,000 个 Java 字符、600,000 UTF-8 字节，整组 JSON 最多 4 MiB。HTML 是原始 Vellum 文档，不做 `tw-*` 宏编译。
- 客户端声明 HTML 能力后，先收齐 `twilight.html` 模板组，校验名称、类型与本地长度上限，再回送 `twilight.ready`。这两个名称为引擎保留。确认表示收到模板，不代表渲染成功。模板只缓存在本次连接的内存中，与 `TwilightUi.openHtml` 的磁盘缓存不同。
- `/twpage reload` 校验后向匹配的连接重发有变化的整组模板。`HtmlSurface.server` 在下一次绘制时重建变化的文档；资源缺失、根 ID 不合法或超限时应修复后重载。首次加载失败不激活该模块。业务插件仍应处理 `ready`、`active`、`render` 返回 false 的情况，不能在客户端另存一份默认 HTML。

## 生命周期与限制

- 两端均在游戏主线程操作。每个客户端扩展在初始化时注册一次，模块名全局唯一。模块、动作与主题名使用 `[a-z][a-z0-9_.-]{0,47}`，版本为 1 至 999999999 的正整数。客户端最多注册 64 个模块。
- 服务端 UI 开启时，玩家进服自动握手，无需输入命令。`client.serverPages=ask` 会等确认结果再发送模块清单；拒绝或 `block` 时仅协商不要求模板的模块，TrMenu 不接管。服务端只激活同名同版本模块，后注册的插件也会匹配在线玩家。`register` 的最后两个回调依次为就绪和清理；对已在线玩家，就绪回调可能在 `register` 返回前同步触发。高频发布前先判断 `ready(player)`，避免对未就绪玩家构造状态。
- 每一对玩家和模块有独立的连接内编号。全服关闭 UI、管理员对自身执行 `/twui off`、退出服务器、通道失效、关闭端点或业务插件停用会清理相关状态；重新激活不能复用旧编号。清理回调负责丢弃业务会话、界面缓存、输入状态；无需再次发包。客户端按 `active()` 决定是否接管原版操作。
- 使用 `EVENT` 传入已注册动作，参数为最多 2048 字节的 UTF-8 JSON 对象，不开放反向分片。动作与页面共享每连接 32 条/秒的窗口，断开帧不受该预算阻塞。动作发送成功不代表业务成功，结果需通过快照反馈。
- `publish` 只向已就绪玩家推送 JSON 快照。小消息直接发送；大消息由引擎切为 16 KiB 的原始片段、以 Base64 放入不超过 24 KiB 的物理帧。单份最多 4 MiB，每连接最多一份未完成快照，超时 10 秒。编号、模块、主题、总长或顺序不一致的分片不会触发业务回调。`publish` 返回 false 表示当前不可用或数据过大；不合法名称、过深 JSON 等属于调用错误。普通页面数据和动作仍保持原来的 24 KiB 单包限额；`openHtml` 的模板走独立的分片、缓存及确认流程。
- 协商不是身份认证。插件必须重新校验权限、玩家状态、会话令牌、业务版本、请求顺序和冷却。客户端不能决定权威库存、货币或技能结果。不要把玩家交来的字符串当成命令执行。

## 在已有 HUD / Screen 中使用 HTML

`dev.twilight.fabric.api.HtmlSurface` 是客户端的嵌入文档，可以使用上面的服务端模板或下面的本地资源；它不打开新 Screen、不占用远程 `TwilightUi` 会话，也不发送网络消息。一个组件长期持有同一个实例，在客户端线程绘制。传入固定的本地资源名和一个**可见的根元素 ID**，不要由服务端拼接 URL。下面使用 Yarn 名称；官方映射中的 `DrawContext` 是 `GuiGraphics`。

```java
private final HtmlSurface meter = new HtmlSurface("journal:twilight/meter.html", "meter");
private final HtmlSurface panel = new HtmlSurface("journal:twilight/panel.html", "panel",
        Map.of("refresh", ignored -> refresh()));

// 在 HudRenderCallback 中，先判断模块激活、F1、玩家及当前 Screen 状态。
void hud(DrawContext ctx) {
    if (journal.active() && summary != null && !meter.renderHud(ctx, summary)) drawNativeMeter(ctx);
}
// 在 Screen.render 中。mx/my、width/height 与传入绘制矩阵的局部坐标系一致。
boolean paint(DrawContext ctx, int mx, int my) {
    return summary != null && panel.render(ctx, width, height, mx, my, summary, null);
}
```

`assets/journal/twilight/panel.html` 片段：

```html
<main id="panel">
  <span>等级 {{ level }}</span>
  <button @click="vellum.send('action',{name:'refresh'})">刷新</button>
</main>
```

- 在页面生效时转发 `mouseClicked(x,y,button)`、`mouseReleased(x,y,button)`、`mouseScrolled(x,y,horizontal,vertical)`，并隔离下层原生按钮。HUD 用 `renderHud`，不传指针。不是完整浏览器输入法或通用键盘桥。
- 每次转发鼠标左键释放时最多派发一个已注册的 `action`，`args` 缺省为空对象。动作在文档输入处理返回后执行，允许切页或关闭。定时器或页面加载时的 `send` 不直接触发回调。需要关闭宿主时注册显式的 `close` 动作。不要把模板中的动作名或参数无条件转发给服务端。
- 模板只接收显示数据。会话令牌、版本、请求序号留在 Java，由回调按当前状态构造业务请求。文档自动跳过相同的 JSON 快照。按 F3+T 可重新载入资源。`render` 返回 `false` 时禁用交互或使用完整的备用布局，不能继续处理不可见的控件。切页、`Screen.removed()` 和模块清理时调用相应的 `close()`，下次绘制会新建文档。

### DOM 命中与拖动

对于需区分左键、右键、拖动和释放目标的界面，给控件加 `data-action` 和可选的 `data-id`。例如 `<div data-action="slot" :data-id="cell.index"><item :id="cell.item"></item></div>`。在宿主的输入回调中调用 `panel.hit(localX,localY)`，查找真实 DOM 命中结点及其最近的控件祖先。子物品、滚动偏移、裁剪和变换都由 Vellum 处理，不必再维护 Java 碰撞矩形。滚动条、无效文档或未命中时返回 `Hit.NONE`。`panel.scrollTo("details",0)` 可在切换条目时复位详情滚动。

```java
var hit = panel.hit(localX, localY);
int i = hit.index(); // 非整数为 -1
if (button == 1 && hit.action().equals("slot") && i >= 0 && i < slots.size()) {
    unbind(slots.get(i)); // 从当前业务快照取真实对象，不接受页面传来的操作名或服务端 ID
}
```

`hit` 是本地查询，不会分发 `action` 或创建网络请求。宿主仍要把左键按下、释放及滚轮转给需要滚动的文档，不要为同一个控件重复绑定 `@click` 和手势处理器。所有 `data-*` 都是可由资源包修改的不可信字符串。缩放页面时，输入先除以绘制比例，再减去文档原点。

## 绑定已有容器的真实槽位

`dev.twilight.fabric.api.SlotLayout` 在每帧收集 `<slot index="…">` 的 16×16 物品区域。以原生容器左上角作为文档原点（先平移绘制矩阵），再在原生物品渲染之前应用。以下例子只允许索引 10 出现在 `(4,4)` 起的 60×44 区域中：

```java
// 在创建或改变布局时配置，不要每帧重复 require。
SlotLayout layout = new SlotLayout(handler.slots.size()).require(10, 4, 4, 60, 44);
// 在 drawBackground 内，模板应包含可见根节点和 <slot index="10"></slot>。
ctx.getMatrices().push();
try {
    ctx.getMatrices().translate(x, y, 0);
    if (panel.render(ctx, backgroundWidth, backgroundHeight, -1, -1, model, layout)) {
        layout.apply(handler.slots);
    } else {
        restoreNativePositions(); // 恢复整组原生坐标和背景，不保留上一帧位置
    }
} finally { ctx.getMatrices().pop(); }
```

- 参数是容器槽位索引，不是物品 ID 或底层 `PlayerInventory` 索引。必须显式列出所有待绑定的槽位，且每个只出现一次。未列出的槽位不会被 `apply` 改动；不该显示的装饰槽由宿主用 `SlotLayout.move(slot, -10000, -10000)` 等方式移出命中范围。
- 引擎检查必需项、范围、冲突和视口。Vellum 分叉会在 GUI 外层平移和正向缩放下先还原文档坐标，再按 16×16 居中取整。容器仍负责将鼠标换算到同一逻辑坐标系。不支持旋转或镜像整个容器。不要用 CSS 将原生物品本身缩放到不同尺寸。
- `apply` 只提交当前成功帧一次，不重排 `handler.slots` 列表、不改物品栈，也不替代原版点击包或服务端 `InventoryClickEvent`。玩家背包的普通点击交回原版处理时，避免在事件内提前调用 `updateInventory()` 发回旧光标。
