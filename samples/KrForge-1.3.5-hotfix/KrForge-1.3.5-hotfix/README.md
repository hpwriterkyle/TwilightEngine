# KrForge · TwilightEngine 版 1.3.5-twilight

Paper 1.21.1 的统一装备工坊，以及 Fabric 1.21.1 的客户端界面。服务端要求 Java 21 和 SX-Item 4.5.10。Fabric API 是客户端前置；Vault 与经济插件仅在强化配置收取金币时需要。

> 双端均依赖 TwilightEngine 0.5.0；客户端还需要配套 Vellum。请先在仓库根目录执行 `./build.ps1 -Samples`，使用 `TwilightSamples` 新包。原发行包中的旧 JAR、校验和与验证报告不适用于本分支。详见仓库 `samples/README.md`。

## 安装

1. 备份服务器和玩家数据，停服后移出旧 KrStrengthen / ChaReforge / KrReforge JAR。
2. 将发布包中的 KrForge-Paper-1.3.5-twilight.jar 放进服务端 plugins。保留 SX-Item。
3. 客户端把 KrForge-Fabric-1.3.5-twilight.jar 与 Fabric API 放进 Fabric 1.21.1 的 mods。
4. 在信任的服务器执行 `/twui on` 后输入 `/krforge`。没有装模组的玩家会使用箱子菜单。

首次启动读取同一 plugins 目录下的旧插件 config.yml，导入前将配置副本保存至 plugins/KrForge/migration-backup，并生成 migration-report.txt。未找到旧配置时使用本项目随附的“部分配置”。旧插件目录不修改。检测到旧插件仍被服务器加载时，KrForge 会停止启用，防止重复处理同一次操作。

## 操作

Fabric 端左上角菜单栏切换重铸、强化和继承。左侧仅显示装备、道具、辅助槽位，继承页显示来源与目标；槽位说明直接位于槽位上侧。操作使用独立的“执行”“采用新结果”“保留原装备”按钮，背包位于下方。

右侧按前缀（金色）与后缀（蓝色）展示卡片。未生成重铸候选时只显示原词条，结果列、箭头与新词条悬停提示均隐藏；执行重铸后，原词条与候选结果按同一槽位编号配对，变化的词条显示向右箭头并高亮新结果。采用、放弃候选后恢复为原词条单列。卡片右侧可直接锁定、解锁。文字过长时悬停查看完整内容，底部翻页或滚轮翻页。未装 Fabric 的玩家保留服务端箱子菜单。

右侧只列出模板品质条件允许，且实际装备 Lore 中存在的词条；Lock 中保留的隐藏词条不显示，也不作为普通随机重铸候选。此过滤不删除或重写装备已有 Lore。

上游历史版本：服务端 1.3.5，客户端 Fabric 1.3.2。撤回 1.3.4 将隐藏染噬 Lock 判为已染噬的逻辑；染噬石/染噬余烬按原 ChaReforge 品质规则进入统一渲染器，支持装备本地 Random 池。旧前后缀的数值与当前配置回放不一致时，仅在可唯一定位、其他属性全部一致的情况下保留原可见词条。详见 docs/强化词条与染噬修复.md。

重铸每生成一次候选消耗一份材料。放弃、关窗和退出时，候选不会生效，也不返还已经支付的材料。继续重铸始终基于当前已确认装备，采用候选后才改变当前装备。

锁定保护下一次成功生成的词条重铸。即使放弃这次候选，保护也已用完。普通魔力余烬等随机词条操作会排除被锁槽；指定位置或品质变更操作若会改动被锁词条，则拒绝且不扣材料。强化、继承、重铸失败和无法生成结果不会用掉保护。

继承要求同属武器、盔甲、饰品或副手类别，且来源的对应强化系数高于目标。普通与遗物继承石分别转移“强化系数”和“遗物强化倍率”。目标必须已经支持对应字段。先预览，再点击确认；确认成功才销毁来源装备、消耗道具并替换目标。

背包拿道具右键装备会直接应用一次重铸或强化，并提示结果。魔镜复制使用此快捷入口；背包需有空格。背包快捷操作也使用同一个校验和渲染服务。

## 品质强化路线

| 装备 Lore 包含的品质 | 强化到 +1～+15 | 强化到 +16～+30 |
| --- | --- | --- |
| 平凡 / 奥术 / 以太 / 染噬 | 强化石 | 纯净强化石 |
| 独特 | 纯净强化石 | 无暇强化石 |
| 极品 | 失色强化石 | 失色强化石 |

品质只检测当前装备 Lore 的包含文本，忽略颜色，不读取物品名称或品质 Lock。没有匹配品质时拒绝操作；同时出现多个品质时按极品、染噬、独特、以太、奥术、平凡的优先级选择路线，不再拦截旧装备。+14→+15 使用前阶段材料；+15→+16 切换到后阶段；+30 后拒绝继续消耗。界面和背包右键共用服务端校验。“无暇强化石”和旧配置的“无瑕强化石”均兼容。

路线在 strengthen.yml 的 strengthening-routes 下配置，stone 指向原 stones 的 ID（纯净强化石沿用旧拼写 mideum）。路线覆盖普通强化石的 min-level/max-level，但保留其 success/cost 表。强化卷轴、遗物强化倍率和升阶石不受品质路线限制。

按本次要求只修改材料路线，不补写数值：success 的键是强化前等级（例如 +15→+16 读取 success.15）。原表中缺失的成功率、新失色强化石的空概率表，以及模板中缺失的 SX 等级显示或倍率，都会在随机判定、扣材料与金币之前拒绝并说明原因。此版本并不自动开放所有等级；管理员补齐对应值后才会开放。明确写为 0 的成功率仍按 0% 执行。

参考 SX RandomString.yml 的显示只到 20显示，倍率只到 22基数；本次保持原样。填写 +21～+30 时需要同时完善模板用到的显示与基数。新失色强化石的 SX 物品示例见 examples/SX-Item-新增道具.yml，完整说明见 docs/品质强化路线.md。

已有配置首次升级会备份到 migration-backup/config-split-*/，再迁移到对应功能文件；不覆盖原有概率、金币费用或其他选项。设置 strengthen.yml 的 strengthening-routes.enabled: false 可恢复旧范围规则。

## 命令与配置

- /krforge、/creforge、/chareforge：打开工坊。
- /ks、/krstrengthen：打开强化页。
- /krforge inherit：打开继承页。
- /krforge reload：关闭工坊、返还输入物品、校验并重载配置。
- /krforge inspect：检查手持单件装备能否准确回放，不修改物品。
- /krforge reset：将手持装备普通强化系数设为 0，并同步显示。
- /krforge give lock [数量]：发放词条锁定石。
- /krforge give inherit [数量]：发放强化继承石。
- /krforge give relic-inherit [数量]：发放遗物继承石。

管理命令要求 krforge.admin，默认 OP。新增道具也可使用 examples/SX-Item-新增道具.yml 在 SX-Item 中配置。

| 文件 | 内容 |
| --- | --- |
| config.yml | 全局开关、公共 Lore 保留规则、操作日志、language.reforge / language.strengthen 语言文本 |
| reforge.yml | reforge-settings、重铸石与重铸规则、forge.lock-item 锁词条道具 |
| strengthen.yml | 强化品质路线、强化石/卷轴、成功率、费用、幸运石、强化 GUI、upgrade-settings / upgrade-stones 升阶配置 |
| inherit.yml | inherit-item / relic-inherit-item 继承道具 |

原 lang.yml 合并到 config.yml 的 language.reforge，原 messages 合并到 language.strengthen；原 upgrade-stones.yml 合并到 strengthen.yml。迁移完成后旧文件只保存在备份目录，不再参与加载。已有独立功能配置文件优先于旧总配置；首次拆分后不会重复导入旧值。详细迁移与重载说明见 docs/配置文件拆分.md。

## 数据与稳定性

物品 Lock 是数据来源，名称与 Lore 是渲染结果。普通随机池、多次 s_only、嵌套表达式、整数与小数随机值统一回放；随机数按词条槽位保存，避免一条词条变化时牵动其他槽位。

旧装备首次操作前必须能重现当前名称与 Lore。不能准确还原的旧物品拒绝操作，不自动重新抽取缺失词条。渲染失败不会再只更新强化系数。所有修改在物品副本上完成，成功后才提交。宝石区段按配置边界保留，符文槽按顺序保留，其他物品元数据从原物品保留。

已经纳入 KrForge 的装备带有 krforge:state_version，阻止 SX-Item 在别的自动更新流程中独立重新生成它。临时锁定放在 krforge:protected_slots，管理发放材料带有 krforge:material。SX-Item.Lock 内 __kr_rng__: 前缀保存各槽位的随机回放数据。请勿手动清除此类状态。

候选确认检查装备、材料、目标的原始快照，避免过期候选覆盖变化后的物品。输入、预览和按钮槽分离；数字键交换、双击收集与跨界面拖动受限制。关窗、退出、正常停服只返还真实输入。死亡时将真实输入按 keepInventory 规则返还或加入死亡掉落。

plugins/KrForge/operations 下记录带有物品二进制快照的操作准备日志，供管理员诊断。日志不会自动补发物品，不能视为玩家数据与经济系统之间的崩溃原子事务。强制结束进程的恢复需要结合服务器备份和日志人工检查。

## 构建与验证

根目录为 Paper 工程，fabric/ 为客户端工程。Java 21 下运行：

    ./gradlew.bat build

本机离线缓存完整时可添加 --offline。Paper 构建至 build/libs，客户端构建至 fabric/build/libs。`./build.ps1 -Test` 同样使用 Gradle，输出目录相同。

check 会运行独立的规则、词条回放、神铸和公式回归程序。最终验证结果见 VALIDATION.md。游戏内联机与压力测试清单见 docs/验收清单.md。

原始两个项目保留在原位置。本项目 reference/ 保存迁移时的旧入口副本，不参与新插件构建。
