# TwilightSamples 0.5.0 · Minecraft 1.21.1

这是 **TwilightEngine 的可选扩展包**，不是独立安装包。两个扩展的界面全部由六个可换肤的 HTML 文档绘制。按键、投影、原生容器交互与服务端业务保持分离。样例各自依赖引擎，互相不依赖。源码目录中的原始 ZIP 和旧 `client`、`server` 目录是历史文件，请勿混装。

## 安装

请使用同一份当前源码构建引擎及样例（旧 GitHub Release v0.5.0 不兼容），先安装 `TwilightEngine-0.5.0-mc1.21.1.zip` 中的服务端 TwilightEngine、客户端 TwilightEngine 和配套 Vellum 分叉。使用 Java 21、Paper 1.21.1、Fabric Loader 0.19.5 和 Fabric API 0.116.17+1.21.1。TwilightProfile 和 LuckPerms 不是这两个样例的前置。再按需安装下表中同一行的双端文件，先备份数据、移出旧版、完整重启。

| 扩展 | `server/plugins` | `client/mods` | 额外服务端依赖 |
|---|---|---|---|
| 工坊 | `KrForge-Paper-1.3.5-twilight.jar` | `KrForge-Fabric-1.3.5-twilight.jar` | SX-Item 4.5.10；收费方案另需 Vault 和经济插件 |
| 技能 | `KrSkill-1.10.1-twilight.jar` | `KrSkill-Fabric-1.10.1-twilight.jar` | MythicMobs 5.13.0；精力、盾牌和翻滚需要 AttributePlus，KrRogue 等为可选桥接 |

- 在信任的服务器输入 `/twui on`。工坊用 `/krforge`，技能用 K 键或 `/krskill job`（需 `krskill.use`）。`/twui off` 撤销本次授权并清理客户端扩展状态；缺少对应客户端模块或未授权时仍可通过服务端命令走原版菜单。空白新服没有职业时，按需配置 `plugins/KrSkill/job`，源码 `docs/job-example/guardian` 提供示例。
- `krforge` v2：`workshop` 主题传候选、词条、对比和界面版本，`operate` 提交操作。物品移动仍走 Minecraft 自带容器；服务端验证真实容器、玩家、会话令牌、版本和材料。
- `krskill` v2：`jobs`、`skills`、`targets`、`combat` 分别传职业/宝石/普攻、技能栏、目标及附着、战斗状态。`auto` 在真实的自动攻击容器打开后通知客户端接管布局。`job`、`press`、`roll` 是服务端注册的动作。Shift+F 保留原版交换事件供菜单插件使用。业务侧仍校验角色档案、权限、版本、请求序号和技能频率。
- 所有自定义通信走引擎 `twilight:ui`。不需要旧版通道、心跳或命令防刷白名单。双端模块版本不匹配时不会启用。样例包不包含额外的依赖插件或可选桥实现。

## 编辑界面

**只在服务端改 HTML**。首次注册模块时引擎从两个 Bukkit 插件的 `ui/` 目录释放缺失的模板。直接编辑下表文件，运行 `/twpage reload`。玩家只需安装对应 Fabric 扩展并在可信连接执行 `/twui on`，不用下载另一个资源包。客户端只在当前连接保留模板，断线清空。更新 JAR 不会覆盖已经修改的文件。要恢复某个模板，请先备份并移出该文件，再重载。

`TwilightServerUI-0.5.0-mc1.21.1.zip` 和样例包的 `examples/plugins/` 是同一套可编辑副本。仅需按需复制到服务端，不要直接覆盖已有定制，也不要把 ZIP 放到 `resourcepacks`。原 `TwilightSamplesUI` 已停用。改源码默认模板时编辑对应 Bukkit 项目的 `src/main/resources/ui/`。这里使用原生 Vellum HTML，并不编译独立页面的 `tw-*` 声明。

| 服务端文件 | HTML 负责的部分 | 保留的原生逻辑 |
|---|---|---|
| `plugins/KrForge/ui/workshop.html` | `#workshop` 深色工坊全部页签、输入位、操作、重铸对比、词条锁定、翻页和背包 | 真实物品、容器点击与拖放、服务端重铸判定 |
| `plugins/KrSkill/ui/jobs.html` | `#jobs` 棕金色职业、技能介绍、镶嵌、背包选择、普通/怒气兑换、刻印、装配栏、普攻替换、确认及警告弹窗 | 手势、业务状态、服务端权限与事务 |
| `plugins/KrSkill/ui/cursor.html` | `#cursor` 拖动技能与材料的物品图标 | 跟随鼠标、校验放置目标 |
| `plugins/KrSkill/ui/auto.html` | `#auto` 原三排自动攻击设置及玩家背包 | 原有 Bukkit 自动使用配置、真实道具放入/取出、Shift 和拖动 |
| `plugins/KrSkill/ui/skills.html` | `#skills` 18px 技能格、按键、冷却数字和缺魔遮罩 | 按键绑定、服务端技能判定 |
| `plugins/KrSkill/ui/targets.html` | `#targets` 名称、生命、百分比、扣血拖尾、目标与自身的属性附着 | 实体验证、投影、遮挡、距离缩放、避让和计时 |

保留表中的根 ID 和控件的 `data-action`、`:data-id`。宿主用 `HtmlSurface.hit` 查询实际 DOM，包括滚动后的物品、子元素与左右键目标；不要在两端另写点击坐标或额外通信。工坊 `10/12/14` 是常驻输入，`19` 只在 `target` 为真时出现，`54–80` 为玩家背包、`81–89` 为快捷栏。自动攻击菜单使用 `0–26` 和 `27–62`。`<slot>` 必须整组合法；缺失、重复、越界、重叠时隐藏全部槽位并停用点击，修正服务端模板后执行 `/twpage reload` 恢复。可按 Esc 关闭。授权的两个界面不再用 Java 重画备用控件，未授权时服务端原版菜单仍保留。

职业未选时按 K 进入职业选择；已选角色默认打开 HTML 技能镶嵌。详情区可滚动查看长说明。左键拖动技能到按键格，右键卸下；点空技能槽打开背包选择，Esc 返回。兑换先选卡片、再点“兑换”，经确认才提交。模板拿不到会话和请求序号，服务端仍检查权限、版本及真实库存。没有职业配置时显示空状态。若缺少 PlaceholderAPI 或 AttributePlus 扩展，含未解析占位符的旧原版 ActionBar 不再刷屏，不影响 HTML 技能栏。

## 从仓库根目录构建

准备 JDK 21。Git 仓库不存放外部插件 JAR 和原始压缩包。构建 KrForge 前，将原始源码包 `source/libs/` 中的 `SX-Item-4.5.10.jar` 和 `nbt-runtime.jar` 放入 `samples/KrForge-1.3.5-hotfix/KrForge-1.3.5-hotfix/source/libs/`。Paper API 优先查 Maven 本地仓库。KrSkill 编译默认读取用户 `Downloads` 中的 `MythicMobs-5.13.0.jar`、`AttributePlus-3.3.3.5.jar`。已构建的引擎 JAR 只作编译依赖，业务 JAR 不重复内置它们。

```powershell
.\build.ps1 -Samples
# 只生成服务端 HTML 模板 ZIP（需已构建的 Vellum）
.\gradlew.bat -p samples sampleUiPack
# 或先执行 .\build.ps1，再指定依赖路径单独构建：
.\gradlew.bat -p samples sampleDistribution '-PmythicJar=D:/libs/MythicMobs-5.13.0.jar' '-PattributeJar=D:/libs/AttributePlus-3.3.3.5.jar' '-PkrRogueJar=D:/libs/KrRogue-2.3.0.jar'
```

没有 `KrRogue-2.3.0.jar` 时，Gradle 使用 `samples/compat/krrogue` 中按现有调用推断的三个接口作为**仅编译和测试**的契约，不会打入业务插件，也不提供 KrRogue 功能。实际需要联动 KrRogue 时请通过 `-PkrRogueJar` 指向真实插件并重新构建、验证。原 Maven 构建仍需真实的 KrRogue 文件。

`sampleJars` 执行四个项目的构建与回归，结果在 `samples/build/twilight-samples`；`sampleDistribution` 另运行 Vellum 模板与命中测试并检查成品资源、依赖与旧通信引用，生成 `build/distributions/TwilightSamples-0.5.0-mc1.21.1.zip`。不带 `-Samples` 的普通引擎构建不查找这些额外插件。引擎接口详见仓库 `docs/MODULES.md`，联调步骤见 `docs/SMOKE.md`。
