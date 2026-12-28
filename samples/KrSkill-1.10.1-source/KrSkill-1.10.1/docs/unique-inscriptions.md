# 1.9.0 独特刻印

独特刻印是镶嵌到技能宝石上的物品，用于替换该技能实际释放的 MythicMobs 技能。它使用技能镶嵌页现有的辅助槽，不占玩家五个被动刻印槽。

## 浴血 A → B

1. 在职业技能配置（active.yml / gems.yml，怒气技能用 ultimate.yml / rage-gems.yml）中，浴血仍配置原本的 mythic-skill: KrSkill_Bloodbath_A。
2. 把 unique-inscriptions.yml 中 gems.unique-inscriptions 合并到 plugins/KrSkill/config.yml 的 gems 节。不要覆盖原来的 materials 和 expansions。
3. 把示例里的 warrior、bloodbath 改成实际职业 ID、技能 ID；kind 使用 active 或 rage。mythic-item 为真实 MM 物品 ID，mythic-skill 为替换后的 B 技能名。
4. 在 MythicMobs 中建立刻印物品和 B 技能。mythic-example.yml 包含示范，物品和技能须分别放入 MythicMobs/Items/ 与 Skills/。
5. 重载 MythicMobs 与 KrSkill。通过服务器已有方式发放 KrSkill_Unique_Bloodbath_X 物品。
6. 打开 K → 技能镶嵌，在右侧背包选中独特刻印，左键浴血所在行的空辅助槽即可镶嵌。右键该槽取回刻印。

未镶嵌时释放 A；镶嵌 X 后只释放 B；取下 X 后恢复 A。名称、图标、等级、冷却、耗蓝、怒气消耗、读条、技能公式变量和其他辅助宝石依然属于原技能。B 可读取原有公式变量。独特刻印物品自身 Lore 不会作为普通辅助宝石伤害增益注入。

## 规则

- 默认职业技能、兑换技能宝石、取回后重新装入的技能、怒气技能均支持；普通已学习/装备主动技能及 Weapons 普攻不属于此技能宝石镶嵌入口。
- 按职业 ID + 技能 ID + active/rage 类型精确限制，只改显示名或 Lore 不能绕过。一个刻印可在 targets 中配置多个明确允许的技能，各自指定 B。
- 占用一个已解锁辅助槽，每颗技能宝石最多一个独特刻印，可与普通辅助宝石共存。不同技能宝石可各有一个。
- 镶嵌消耗背包中的一个刻印物品，拆卸返还该物品；背包满时无法拆卸。非法目标、重复刻印、锁定/占用槽位、施法期间的操作都不会消耗刻印。
- 镶嵌随技能宝石原有物品数据保存，取回、重装、切职业和重启后保留；副本档继续隔离。
- 重载时重新读取允许目标；被移除或不再匹配的映射不再生效，原技能恢复。物品仍可取回。损坏数据中存在多个独特刻印时也恢复原技能。
- B 不存在或释放失败时，按原职业技能失败流程返还耗蓝/怒气并撤销本次冷却，不会再补放 A。请先确保 MythicMobs 中 B 可用。
- 刻印物品的 MM ID 不可与升级/扩孔材料重复。重复物品 ID、缺少目标、重复目标或缺少字段会拒绝加载该配置，需要按日志修正后重载。

## 安装

同时替换 server/KrSkill-1.9.0.jar 和 client/krskillkeybind-1.9.0.jar，移走各自旧版本，重启两端。保留既有配置与 player-data-v2.yml；本次只添加 gems.unique-inscriptions 配置。示例不会自动激活，也不会替换服务器已有技能。

## 验证

覆盖精确白名单、默认/兑换/怒气技能、镶嵌和返还、重复与锁定槽拦截、热重载、替换失败退款，以及 B 的读条、消耗、冷却和公式变量传递。Maven 回归测试和客户端 Gradle 构建结果随包附 verification.json。尚未在真实 Minecraft 客户端联机验证。
