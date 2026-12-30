# 本机双端联调

联调入口：[LoopbackProbe](../fabric/src/smoke/java/dev/twilight/smoke/LoopbackProbe.java)。需要可运行 Minecraft 的图形桌面和 Java 21。普通构建不启动游戏，不下载 Paper 或 LuckPerms，不代用户同意 EULA。请在独立的临时测试目录和世界操作，不要修改线上服。

## 0.6.0 双端验收

Minecraft 1.21.1、Fabric、Vellum `0.10.1+twilight.4` 和 Paper 1.21.1-133 在本机隔离服通过两轮各 16 个阶段的探针。普通角色在无管理权限时自动连接，管理命令被拒绝，档案、直传详情和独立欢迎页可正常操作。管理员在全服关闭时进服，控制台在线开启后无需重连，个人 UI 与本地 HUD 分别关闭，配置写回磁盘。两轮均使用 `client.serverPages=allow`。没有用此版本实机验证 TrMenu、KrForge 和 KrSkill 的完整业务流程；下方旧版截图和历史测试不代表本版全量验收。

## 复测

1. 运行 `./build.ps1`，取 ZIP 中的两个服务端 JAR。自行准备已获授权的 Paper 1.21.1 测试实例，在 `plugins` 中放入这两个 JAR。可选安装 LuckPerms Bukkit。使用和平难度的生存世界，避免探针受怪物攻击；普通玩家测试无需 OP。确保测试服只绑定 `server-ip=127.0.0.1`、`server-port=25941`、关闭查询和 RCON；探针是一名没有在线登录凭据的本机测试玩家，因此仅在**不对外开放、没有端口转发**的专用测试服使用 `online-mode=false` 与 `enforce-secure-profile=false`。启动并等待服务端就绪。
2. 普通玩家测试：保持 `ui-enabled: true`、客户端 `client.serverPages=allow`，不要授予 `TwSmoke` 管理权限。在项目根目录执行：

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
.\gradlew.bat :fabric:runSmokeClient -PsmokePlayer --console=plain
```

探针确认客户端没有注册同名命令、服务端没有下发 `/twui`，尝试 `/twui off` 后仍能打开 `/tprofile`、刷新、固定到 HUD，用 `/tprofile html` 打开和更新直传模板，最后执行 `/twpage open welcome` 验证独立 HTML 页面及关闭按钮。无需手动启用。

3. 管理员测试：只在该隔离服给 `TwSmoke` 授予 `twilight.admin`，去掉 `-PsmokePlayer` 重跑，检查本地 HUD 开关、个人 UI 开关和资源包重载。下方的装备和样例流程也需要这一权限。可在控制台执行 `twui server off` 后进服，等探针阶段 1 通过后立即执行 `twui server on`，验证在线启用无需重连。测试后移除临时权限。

任务用 Loom 的生产运行器启动实际 remap 后的 TwilightEngine、配套 Vellum、Fabric API 和单独编译的测试探针。它把 `fabric/build/smoke-client` 当作专用实例，重写该目录内的测试选项，连接 `127.0.0.1:25941`，不使用玩家的个人账号或游戏目录。不要把个人存档放入此目录。测试结束自动退出客户端；检查 `fabric/build/smoke-client/logs/latest.log` 的 `PROBE PASSED`、`screenshots` 子目录及 Gradle 退出状态。最后在测试服控制台使用 `stop`。

## 复现带权限组、装备的测试

安装 LuckPerms 后，先在测试服控制台执行 `lp creategroup builder`，再改用以下 Gradle 参数：

```powershell
.\gradlew.bat :fabric:runSmokeClient -PsmokeEquipped '-PsmokeGroup=builder' --console=plain
```

等待 `TwSmoke` 加入后，在测试服控制台输入以下命令。`-PsmokeEquipped` 会等装备、副手、第 1 格物品和等级，探针整体超时 120 秒。装备和权限会保存在此临时世界及测试服数据库中，下次可直接复测。

```text
lp user TwSmoke parent set builder
item replace entity TwSmoke hotbar.0 with minecraft:diamond_pickaxe[minecraft:damage=480,minecraft:enchantment_glint_override=true]
item replace entity TwSmoke hotbar.1 with minecraft:oak_log 32
item replace entity TwSmoke hotbar.2 with minecraft:stone_bricks 64
item replace entity TwSmoke hotbar.3 with minecraft:torch 16
item replace entity TwSmoke hotbar.4 with minecraft:compass
item replace entity TwSmoke hotbar.8 with minecraft:golden_apple 3
item replace entity TwSmoke armor.chest with minecraft:diamond_chestplate
item replace entity TwSmoke armor.legs with minecraft:iron_leggings
item replace entity TwSmoke weapon.offhand with minecraft:shield
experience set TwSmoke 27 levels
experience set TwSmoke 54 points
```

## 既有截图与验证范围

Minecraft 1.21.1、Java 21、Fabric Loader 0.19.5、Fabric API 0.116.17+1.21.1、Vellum 0.10.1+twilight.3、Paper 1.21.1-133、LuckPerms Bukkit 5.5.95，960×540，界面缩放 2。第一轮开发环境也验证了无 LuckPerms 时可打开和刷新档案。正式 JAR 联调验证了 `builder` 主权限组与以下链路：

- HELLO、UI 握手、`/tprofile`、[档案页面](screenshots/profile.png)、[原生指南针提示](screenshots/tooltip.png)、刷新回包和固定。
- [本地五组件与远程 HUD 共存](screenshots/pinned.png)、无聊天界面时不接受 HUD 点击、[隐藏 GUI](screenshots/hidden.png)、资源重载、[聊天中点击刷新](screenshots/refreshed.png)及取消固定。
- [仅恢复原版饥饿条](screenshots/mixed.png)、[全部恢复](screenshots/vanilla.png)、启用 [TwilightDock](screenshots/dock.png) 只重排九格而不吞掉原版状态条、停用资源包后恢复默认 HTML。

当前探针通过真实 Minecraft 连接发送命令，由 Bukkit 校验权限并执行，页面指针与点击由 Vellum 自动化接口注入 Minecraft 输入链路，隐藏界面和重载调用的是对应的游戏 API，并非人工按键。探针断言页面状态、消息返回、原生 Tooltip 请求和真实槽位位置，截图用于人工核对外观，不做像素级回归。未覆盖所有游戏模式、坐骑、其他 HUD 模组、代理服及跨网络部署。

## 可选：实测 KrForge + KrSkill

按 [样例说明](../samples/README.md) 构建并将两个业务插件、SX-Item 和 MythicMobs 安装至上述隔离服。测试任务从 `samples/build/twilight-samples/client/mods` 读取两个实际 remap 后的客户端 JAR。使用新的客户端选项（K 键为默认绑定，窗口 960×540，GUI 比例 2）。

```powershell
.\gradlew.bat :fabric:runSmokeClient -PsmokeSamples --console=plain
```

使用**未选择职业**的独立测试角色。阶段 15–49 除检查业务状态外，还会断言文档确实生效，避免原生降级被误判为 HTML 成功。只有探针读取样例的内部状态，不随发布 JAR 分发。

- `/twui off` 后技能栏已清空，`/krforge` 仍是原版箱子。管理员对自身执行 `/twui on` 后，检查 [HTML 技能栏](screenshots/skillbar.png)，可选检查 [目标血条](screenshots/targets.png)。
- [重铸](screenshots/workshop.png) 真实背包槽 54 的局部 x 为 11；加 `-PsmokeEquipped` 时以缩放后的鼠标坐标拿起并放回槽 81 的物品，跨服务端更新验证光标和物品。点击 [强化](screenshots/strengthen.png) 后等 `STRENGTHEN` 回包，切到 [继承](screenshots/inherit.png) 后检查槽 19 出现。
- 故意把当前文档中第一个 `<slot>` 改成未授权的 0，验证整个容器的交互被停用（槽 54 与槽 0 一并隐藏），重载后恢复 x=11。此测试只修改内存 DOM，不改客户端文件。
- 模拟 K 键进入 [HTML 职业选择](screenshots/skills.png)，大快照模式会滚动长说明，点击 [技能镶嵌](screenshots/sockets.png) 后检查 36 格与“装配”按钮；装备模式还逐一对比背包非空物品数量，选择材料并检查独立的 HTML 光标，再取消选择。点空槽进入[背包选择](screenshots/picker.png)并返回，再切换[刻印](screenshots/inscriptions.png)、[技能介绍](screenshots/abilities.png)。
- 未选职业没有正常的兑换目录，探针仅在客户端快照的副本中补入一个[技能和辅助槽](screenshots/support-fixture.png)、一个普通/怒气兑换选项和一颗可用的测试宝石。验证锁定辅助槽的右键反馈、[切换目录](screenshots/exchange-fixture.png)、选卡、[确认弹窗](screenshots/confirm-fixture.png)及取消，然后恢复真实快照。没有提交购买、选择职业、消耗材料或触发实际重铸。工坊非空词条的选中、锁按钮和对比另由 `TemplatesTest` 使用模拟数据验证 DOM。
- 打开[普攻替换](screenshots/attacks.png)并返回，打开[自动攻击设置](screenshots/auto.png)并验证真实三排库存对应的 HTML 文档与槽位。点击真实的返回槽，恢复职业页，再关闭自身 UI，检查 Screen 和两层 HUD 释放。探针任务发现 `Error in template` 也会失败。

**分片复测**：将 KrSkill 源码的 `docs/job-example/guardian` 复制到测试服的 `plugins/KrSkill/job/guardian`，在测试副本 `job.yml` 的 `passive.lore` 追加足够多的测试行，确保此职业排在未选角色可见列表的首位，再启动服务器。加入 `-PsmokeLargeJob` 后探针要求还原后的 JSON 超过 24 KiB。实测追加 900 条含中文的说明，客户端还原 **48,805 字节**，同色说明按块显示，支持在 HTML 详情区连续滚动，服务端会话和完整快照不传给模板。

**可选实测目标**：额外传入 `-PsmokeTarget`。TwSmoke 加入后，在测试服控制台于该角色前方约 2.6 格的平地创建一只测试牛（已有则不重复创建）。等客户端日志出现 `PROBE waiting for magic damage` 后，再执行第二条命令。KrSkill 默认阻止普通近战，因此使用服务端归因于玩家的魔法伤害，不在客户端伪造目标数据。

```text
execute at TwSmoke run summon minecraft:cow ~ ~ ~2.6 {NoAI:1b,PersistenceRequired:1b,Silent:1b,Tags:["twilight_probe"],CustomName:'{"text":"Twilight"}'}
damage @e[tag=twilight_probe,limit=1] 3 minecraft:magic by TwSmoke
```

完整联调命令：

```powershell
.\gradlew.bat :fabric:runSmokeClient -PsmokeSamples -PsmokeTarget -PsmokeLargeJob -PsmokeEquipped '-PsmokeGroup=builder' --console=plain
```

0.5.0 与 Vellum `0.10.1+twilight.3`、Paper 1.21.1-133、LuckPerms 5.5.95、SX-Item 4.5.10、MythicMobs 5.13.0 联调 **50 个阶段通过**，目标由满血降为 70%。未安装 AttributePlus、KrRogue、Punchy 或 TrMenu，相关联动不属于此次实机验收。停服时 MythicMobs 5.13.0 自身记录了 `lastStateByPlayer` 为空的清理警告；测试客户端已正常退出，服务器已保存并停止。
