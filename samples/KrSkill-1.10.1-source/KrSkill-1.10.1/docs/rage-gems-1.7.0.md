# 怒气宝石与统一职业界面 1.7.0

同时更新服务端 KrSkill 1.7.0 和 Fabric 客户端 krskillkeybind 1.7.0。KrDamageAP 继续使用 1.0.3。

## 怒气技能兑换

每个职业新增独立配置：`plugins/KrSkill/job/<职业ID>/rage-gems.yml`。
格式与普通 `gems.yml` 一致，并用 `rage-cost` 指定怒气消耗。文件不存在时怒气兑换页为空，不影响原有默认怒气技能。

配置示例：


```yaml
# 复制到 job/<职业ID>/rage-gems.yml，怒气兑换页只读取本文件。
# 与普通 gems.yml 使用相同的等级宝石、SX-Item、升级及辅助槽规则。
# 每个 gem-level 最多四个技能；仅能装到该职业的怒气按键。
skills:
  rage_burst:
    display: '&6怒气爆发'
    gem-level: 3
    sx-item: KrSkill_RageBurst
    mythic-skill: KrSkill_RageBurst
    material: NETHER_STAR
    level: 1
    rage-cost: 100
    mana-cost: 10
    cooldown: 15
    cast-time: 0
    damage: '20 + level * 10'
    skill-types: [spell, fire]
    lore:
      - '&7消耗怒气释放爆发攻击。'
      - '&7在技能镶嵌页装入怒气按键，可添加辅助宝石。'
```

普通兑换页只读取 gems.yml；怒气兑换页只读取 rage-gems.yml。两页允许使用相同技能 ID，物品保存技能类别，按自己的目录读取配置。
每个最低等级最多四个技能；消耗一颗符合等级的 MM 技能宝石，兑换等级等于所消耗宝石等级。确认购买、缺材料提示、居中卡片、等级标签和暗图标与普通页一致。

兑换物品使用 SX-Item 模板生成并放入背包，只能装到怒气按键：多技能模式按 jobs.rage-trigger，单技能模式按 jobs.ultimate-trigger。升级、初始两个辅助槽及扩容到 3/4/5 槽、右键取下和交易都沿用现有技能宝石规则。

怒气、魔力、冷却、施法时间与等级伤害公式均正常生效。技能本体属性沿用原有全局生效规则；辅助属性只传给释放该技能的 KrDamageAP，不加在玩家身上。

## 一个窗口切换所有页面

职业、全部技能、刻印、技能兑换、怒气兑换、技能镶嵌现在都在同一窗口内切换。窗口最大为 780 × 440，随 GUI 可用空间缩小；切换页面不再跳到旧的小窗口。旧职业入口也复用此窗口。

职业页保留介绍、被动说明和职业选择，选择成功后切到技能兑换。刻印页保留五个槽位、等级与金币解锁、拖拽装配、右键卸下和旧珠宝取回。普通技能按键及宝石背包拖拽保留；技能镶嵌页右侧仍默认显示背包。

普攻替换页也采用相同外框尺寸，返回统一窗口。

## 安装与兼容

1. 替换服务端和客户端 jar，重启服务端与客户端。
2. 合并所需的 rage-gems.yml 到各职业目录；示例不会自动作为玩家技能启用。
3. 将对应 SX-Item 模板、MythicMobs 技能与材料安装到各自插件中。发布包 examples 提供示例。
4. 原 active.yml、ultimate.yml、gems.yml 和玩家数据可继续使用。默认怒气技能取下时优先读取 ultimate.yml 的 sx-item，再查同 ID 的 rage-gems.yml，最后兼容原 gems.yml。

无模组 Bukkit 备用菜单新增“怒气技能兑换”入口，继续使用单独的确认购买操作。

## 验证

自动验证覆盖普通／怒气同 ID 的配置隔离、等级与材料校验、怒气槽限制、新怒气技能的等级伤害与资源消耗，以及六种 GUI 尺寸下的共用外框、导航、方形槽位和拖拽命中区域。

已执行的完整测试结果见发布包 VALIDATION.txt。未在实际 Minecraft 联机环境中检查视觉和第三方插件模板。
