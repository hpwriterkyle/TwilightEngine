# 普攻替换 1.6.0

本次更新 KrSkill 服务端和 krskillkeybind 客户端至 1.6.0。已有 KrDamageAP 1.0.3 无需替换；保留 1.5.1 的方形宝石槽、背包和拖拽交互。

## 使用

职业技能页左下角“学习卷轴”按钮改为“普攻替换”。宝石界面顶部也有同名入口。玩家可用 /krskill attack 直接打开。

页面左侧只显示玩家已获得的普攻，右侧显示名称、介绍、类型、基础攻速。选中普攻后点击右下角“装配”；同类型会直接替换旧装配，不会失去旧普攻的拥有权。“卸下”恢复该类型原有 Weapon 匹配。底部按武器类型显示当前装配，金色框标记手持武器识别到的类型；类型较多时可翻页。

默认类型为 staff（法杖）、bow（弓）、greatsword（大剑）、longsword（长剑）。不同类型可以同时装配，切换武器自动选择对应普攻，不占用 R/T/G/H/V/Q/F 技能槽。

## 授予指令

- /krskill attack give <在线玩家> <普攻ID>：授予当前档案中的普攻拥有权。
- /krskill attack remove <在线玩家> <普攻ID>：收回拥有权，同时解除该普攻的装配。
- /krskill attack：玩家打开自己的普攻替换页面。

授予与收回要求 krskill.admin（默认 OP／控制台）。重复授予不重复添加，也不会自动装配。普通玩家只能装配自己已获得的普攻，不能通过界面或自发插件消息获得未授予内容。旧 /krskill scroll 指令继续可用。

## 配置

首次启动自动释放 plugins/KrSkill/BasicAttacks/examples.yml。可拆分为多个 yml/yaml 文件并使用子目录，通过 /krskill reload 重载。types、attacks 支持跨文件引用，ID 使用小写字母、数字、下划线或连字符。

示例配置包含四个类型和四个普攻，仅作为模板；不会自动授予玩家。必须将 mythic-skill 改为自己的 MythicMobs 技能名。

类型示例：

```yaml

types:
  longsword:
    display: '&e长剑'
    material: IRON_SWORD
    priority: 20
    conditions:
      lore-contains: ['长剑']

attacks:
  longsword_slash:
    type: longsword
    display: '&e疾风斩'
    material: IRON_SWORD
    custom-model-data: 1001
    mythic-skill: Your_Mythic_Attack
    base-attack-speed: 1.2
    skill-types: [melee]
    lore:
      - '&7向前方快速挥砍。'

```

配置示例以发布包中的 BasicAttacks/examples.yml 为准。

conditions 沿用 Weapon 的条件：lore-contains、name-contains、materials、jobs、permissions；不同条件同时满足才匹配，lore/name 列表中的各项也需全部匹配。材质列表允许任意一种。必须至少设置一个非空识别条件。默认长剑／大剑／法杖根据物品 lore 识别，弓按 BOW 材质识别；请根据实际武器 lore 调整。

priority 只决定一把武器同时符合多个“类型”时属于哪一类。例如同时包含“大剑”和“长剑”的物品按默认优先级归为大剑；如果未装配大剑替换，回退原 Weapon，不错误借用长剑替换。

已装配普攻在对应类型上始终先于 Weapon 匹配，即使原 Weapon 配置的 weight 为 2147483647。无需调整已有 Weapon 权重。未获得、未装配、类型不匹配或配置失效时继续使用原 Weapon。

普攻参数支持现有 base-attack-speed、attack-speed-pattern、bow-charge、skill-types；基础攻速受手持物品攻击速度 lore 倍率影响。弓类型默认继承原蓄力流程，可在普攻条目覆盖 bow-charge 参数。

## 数据与验证

拥有权、每类型装配保存在现有 player-data-v2.yml 的 basic-attacks 数据中，旧数据默认为空。普通档案和 KrRogue 临时档案分别持有数据；切职业保留当前档案的普攻装配。切换或重载普攻不会清除攻击冷却。

沿用 Weapon 的攻击提交、被动触发和 MM 伤害流程；替换既影响近战点击，也影响弓蓄力释放。没有额外启用原版普攻。

自动回归覆盖命令权限、最高优先级、同类型替换、多类型切换、未拥有拒绝、撤销恢复、弓蓄力、攻速冷却、数据重载、界面过期会话与重复请求。正式服仍需用实际 MM 技能联机确认攻击特效和伤害。
