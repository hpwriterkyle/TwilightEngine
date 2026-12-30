# 用 HTML 改造玩家 HUD · 1.21.1

## 直接试用

1. 安装两个客户端模组，进入世界。多人服需要 `twilight.admin`（默认 OP），单人需开启作弊。用 `/twui hud all on` 开启默认的本地 HTML 状态栏。它与自动连接的服务器 UI 和 `/tprofile` 独立。
2. 将安装包中的 `examples/TwilightDock` 整个文件夹放进客户端 `resourcepacks/`，在游戏中启用。这个示例只提供左上角九宫格工具盘，所以即使开启 `all`，其余四个组件也会保留原版。滚轮、数字键、副手和物品使用不变。
3. 编辑这个资源包的 `assets/twilight/twilight/player.html`，用 F3+T 重载。移除或停用资源包即可回到默认主题。0.1.x 的 `experience.html` 已合并到此文件，原有自定义经验条请迁移到 `#xp-track`。

## 指令

`/twui hud <health|food|armor|hotbar|xp|all> [on|off]`。不指定 `on/off` 时切换；`all` 在全部开启时切换为全部关闭，否则全部开启。`/twui xp` 是 `/twui hud xp` 的简写。设置只在当前连接有效。

- `/twui hud all off`：恢复全部原版组件。`/twui off` **只**关闭管理员自己本次连接的远程页面、HUD 和模块。
- `/twui hud health on` 与 `/twui hud food off` 可组合使用。原版经验等级、氧气、跳跃条、坐骑生命、副手及攻击指示器不在替换范围内。
- 旁观模式、非玩家视角、F1 隐藏时不接管本地状态栏。创造模式只接管快捷栏。坐骑有生命条时不画饥饿条，可跳跃坐骑上不画经验条。

## 布局契约

`player.html` 是一张本地页面，不是服务端 `Layer.HUD`。在原版绘制组件前运行当前帧的布局和绘制，随后只对已启用且具有有效标记的组件跳过原版绘制。页面无法加载或发生引擎错误时不取消原版。缺少某个组件、标记在屏幕外、未布局、不可见或累计不透明度小于 0.5 时，该组件退回原版。不要用透明空盒冒充有效内容。请用 `v-if` 对应开关，否则模板自己画出的内容可能和原版叠加。

|开关|根元素 id|说明|
|---|---|---|
|`show.health`|`health-track`|生命、最大生命及吸收值；注意中毒、凋零、受伤等反馈|
|`show.food`|`food-track`|饥饿条，通常为 0–20|
|`show.armor`|`armor-track`|默认模板只在护甲值大于 0 时绘制|
|`show.xp`|`xp-track`|替换进度条，等级数字仍由原版绘制|
|`show.hotbar`|`hotbar-track`|必须有九个实际绘制的 `<slot>`，索引 0–8 各一次|

每个 `<slot>` 的内容中心对应 16×16 GUI 像素的原生物品区。原生物品区不可重叠或超出视口，坐标来自本帧绘制，不读取上帧的位置；若槽位无效，九格整体保留原版。不要用 `<item>` 仿造玩家背包。这里的 `<slot>` 只为 HUD 布局，不发起容器点击、不改变物品。滚轮、数字键、堆叠数量、耐久、附魔光效、冷却及拾取动画走原版 `Gui.renderSlot` 等路径。副手框与攻击指示器仍在原版位置，做主题时请留出空间。

```html
<div id="hotbar-track" v-if="show.hotbar"
     style="position:fixed;top:8px;left:8px;display:grid;grid-template-columns:repeat(3,22px)">
  <slot v-for="i in 9" :index="i - 1" :class="{active: selected === i - 1}"></slot>
</div>
```

## 只读显示数据

这些字段来自客户端本地玩家。启用且有可显示组件时按客户端 tick 采样；单字段变化用 `patch`，多字段同时变化用 `merge`。页面可直接使用 `{{ health }}`、`:style`、`v-if` 和 `vellum.data`。本地驱动不注册到服务器的 `action` 转发，数据不会通过 `twilight:ui` 上传；不要把客户端显示数据当作服务端业务依据。只启用可信来源的资源包。

|字段|内容|
|---|---|
|`show`|本帧允许接管的五个开关，不等于实际替换是否成功|
|`health`, `maxHealth`, `absorption`, `armor`|数值；生命单位为点，2 点等于一颗心|
|`hurt`, `poisoned`, `withered`, `frozen`, `hungry`|受伤、中毒、凋零、完全冻结、饥饿效果的布尔标记|
|`food`, `saturation`, `air`, `maxAir`|饥饿、客户端所知的饱和度、氧气与上限|
|`extraHeartHeight`|只换护甲、保留原版多排心时用于避让的额外高度|
|`level`, `progress`|等级与本级整数进度百分比 0–100|
|`selected`, `mainArm`|选中槽位 0–8；惯用手 `left` / `right`|
|`hotbar`, `mainHand`, `offHand`|九项数组、主手与副手。每项含 `id`, `count`, `damage`, `maxDamage`, `foil`, `cooldown`（0–1）。空格数量为 0；不暴露原始 NBT 或组件。渲染时直接使用真实物品栈，不根据这些摘要重建。|
