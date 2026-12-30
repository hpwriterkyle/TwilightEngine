---
name: twilight-html-ui
description: 为本仓库的 Minecraft 1.21.1 TwilightEngine 制作或修改 Vellum HTML 界面。用于单文件菜单、TrMenu 的 HTML 覆盖、KrForge/KrSkill 服务端模板、物品与真实槽位、HUD、按钮和 Bukkit 插件 API 绑定。
---

# Twilight HTML UI

先找页面的实际所有者。不要为了换肤创建新菜单、复制业务逻辑或增加网络通道。

| 需求 | 修改入口 | 先读 |
|---|---|---|
| 新建独立菜单或插件入口 | 服端 `plugins/TwilightEngine/pages/<id>.html`；仓库默认页在 `bukkit/src/main/resources/pages/` | [单文件语法](../../../docs/HTML.md)、[欢迎页](../../../bukkit/src/main/resources/pages/welcome.html) |
| 为现有 TrMenu 菜单换肤 | `plugins/TwilightEngine/menus/trmenu/<菜单ID>.html`；只有非同名映射或排除才改 `bridge.yml` | [覆盖示例](../../../bukkit/src/main/resources/menus/trmenu/example.html.disabled)、[桥接限制](../../../docs/HTML.md#trmenu) |
| KrForge、KrSkill 或原生手势 | 对应 **Bukkit** 项目 `src/main/resources/ui/` 或已部署插件的 `ui/`，不是 Fabric 资源包 | [六份模板对照](../../../samples/README.md)、[模块与槽位](../../../docs/MODULES.md) |
| 原版 HUD 组件换肤 | 客户端资源包 `assets/twilight/twilight/player.html`；独立远程 HUD 用 `TwilightUi.openHtml` 的 `HUD` 层 | [HUD](../../../docs/HUD.md) |

## 制作约束

- 读对应原模板、数据生产者及点击处理器后再改。Vellum 不是浏览器；用内联 CSS、显式闭合自定义元素、`{{ 字段 }}`、`v-if`、`v-for` 和 `:属性`。布局与反馈放在 HTML，检查小视口、缩放、长文本、禁用态与滚动命中。不要假定能用外部脚本、CDN 或完整浏览器 DOM。
- 只有 `pages` / `menus/trmenu` 经过声明编译。独立页一个按钮一个 `tw-*` 动作；非原版业务走 `tw-action="插件名小写:动作"` + `TwilightPages.register`，服务端重查权限、库存与价格。禁止从客户端接收命令或把秘密写进模板。不要杜撰未实现的标签。
- TrMenu 必须有可见 `#trmenu`。按实际图标 ID 绑定 `tw-trmenu-icon`；同一图标占多个槽位时指定 `tw-trmenu-slot`。不重放命令、脚本或交易，不拦截无对应模板的原版容器。
- 模块 HTML 原样同步：保留 `#workshop`、`#jobs`、`#auto`、`#cursor`、`#skills` 或 `#targets` 以及 `data-action`、`:data-id`。显示物品用 `<item>`，真实原生槽位才用 `<slot>`。工坊保留 10/12/14、按 `target` 条件出现的 19 和 54–89；自动攻击保留 0–62。不得缺失、重复、越界或重叠。

## 验收

有 JDK 21 与配套 Vellum 时，在仓库根运行 `./gradlew.bat :bukkit:test :example:test :fabric:test`；改样例模板运行 `./gradlew.bat -p samples test`。完整构建用 `./build.ps1 -Samples`，依赖见样例说明。部署到已有服务器需修改数据目录副本，更新 JAR 不会覆盖它。交付时说明目标路径、前置条件和实际验证结果；没有真实客户端与服务器联调时不要声称已联调。只在用户指定的测试服执行 `/twpage reload`。

0.6.0 的兼容客户端在服务器开启 UI 时自动握手。用普通玩家直接执行 `/twpage open welcome` 验证，检查点击、关闭、断线重连及缺失依赖时的降级。不提示玩家手动授权；`/twui` 系列仅供 `twilight.admin`（默认 OP）管理。若直传不可用，核对双端版本、服务端 `ui-enabled` 和客户端 `client.serverPages`。
