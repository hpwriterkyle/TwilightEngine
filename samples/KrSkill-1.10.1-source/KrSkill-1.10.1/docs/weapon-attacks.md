# 兵器普攻替代

插件加载 `plugins/KrSkill/Weapon/` 内所有 `.yml` / `.yaml`，支持子目录、任意数量的文件和条目。
第一次启动自动生成 `Weapon/examples.yml`，包含通用长剑、魔族长剑、职业长剑、长弓、法杖。示例默认关闭；把实际要用的条目改为 `enabled: true`，并填写服务器真实存在的 MM 技能名，然后执行 `/krskill reload`。

```yaml
weapons:
  longsword:
    enabled: true
    weight: 1
    mythic-skill: Weapon_LongSword_Attack
    base-attack-speed: 1.0
    conditions:
      lore-contains: ['长剑']
  demon-longsword:
    weight: 2
    mythic-skill: Weapon_DemonSword_Attack
    base-attack-speed: 1.0
    conditions:
      lore-contains: ['长剑']
      name-contains: ['魔族']
  guardian-longsword:
    weight: 99
    mythic-skill: Weapon_GuardianSword_Attack
    base-attack-speed: 1.0
    conditions:
      lore-contains: ['长剑']
      jobs: ['guardian']
```

同一条目的所有条件必须同时满足，匹配后只执行权重最高的一条。普通长剑走权重 1，名字带魔族走权重 2，guardian 职业持长剑走权重 99。同权重按文件路径排序，再按文件内条目声明顺序选择第一条。ID 建议全局唯一，便于查看日志。

支持的条件（单个字符串或字符串列表）：

| 条件 | 规则 |
| --- | --- |
| `lore-contains` | 列表内每个词都要在某一行 lore 中出现，可分布在不同行 |
| `name-contains` | 显示名称包含列表内全部词 |
| `jobs` | 当前 KrSkill 职业 ID 为列表内任意一个，使用当前档案，含 NightCity 临时职业 |
| `materials` | 主手材质为列表内任意一个，如 `BOW`、`IRON_SWORD` |
| `permissions` | 玩家拥有列表内全部权限 |

名称、lore 匹配忽略颜色和英文字母大小写。名称条件使用自定义显示名称。必须至少配置一个非空条件；未知条件、非法材质、无效攻速和正则会记录警告并跳过该条目，其他条目继续加载。

## 攻速

`base-attack-speed` 是基础每秒攻击次数，必须大于 0。默认从主手 lore 读取 `攻击速度: 1.0`，兼容中文冒号、空格和颜色。

实际每秒次数 = base-attack-speed × lore 攻击速度
攻击间隔秒数 = 1 / 实际每秒次数

基础为 2 时，lore 为 1.0 表示每秒 2 次，0.7 表示每秒 1.4 次（间隔约 0.715 秒），1.5 表示每秒 3 次。没有有效数值或负数回退到 1.0；0 表示禁止普攻。最短间隔 50ms，每秒最多 20 次，实际还受服务器 tick 与客户端输入频率影响；按住左键不会自动连发。

每个条目可自定义匹配正则，第一捕获组必须是倍率数值：

```yaml
    attack-speed-pattern: '攻击速度\s*[:：]\s*([+-]?(?:[0-9]+(?:\.[0-9]+)?|\.[0-9]+))'
```

没有右键独立配置时，普攻冷却按玩家共享，保持旧版行为；配置了 `right-click` 后，左键和右键各自使用独立间隔。切换兵器、切换职业、切换潜行状态或重载不清除已经开始的间隔。重连、重启清除内存中的普攻间隔。普攻不消耗技能蓝量，不受普通技能冷却缩减影响；MM 技能自己仍可配置额外条件、消耗和冷却。技能失败也保留本次间隔，日志记录失败。

## 触发和 MM 技能

匹配主手兵器后，左键挥手（包括潜行左键）接管普攻，优先于旧 LEFT / SHIFT_LEFT 绑定；冷却期间也不会落回旧技能或原版伤害。没有匹配时保留原技能触发逻辑。忽略副手挥动和丢物品引发的误触发。

匹配时取消原版近战及横扫伤害、左键方块交互及挖掘，长弓/弩的原版右键发射也会被取消。未启用弓蓄力时，右键技能绑定仍按已有系统处理。MM 的伤害（含延迟、投射物命中）通过其 `skill-damage` 元数据识别并保留，CUSTOM 伤害也保留。

插件以玩家为施法者，在玩家位置调用配置的 MM 技能。伤害数值、近战范围、视线检查、阵营/PVP 判断、目标选择、箭矢或法弹、动画、声音均由 MM 技能定义；普攻配置不限制技能必须近战。长弓/法杖可使用相同配置结构，只需改 lore 条件与技能名。请在 MM 内使用合适的目标选择器或射线/投射物命中技能；空挥同样会施法，没有自动注入被点击的实体目标。

死亡、观察者模式及 NightCity 未载入的隔离档案不会释放普攻。MM 的异步或延迟逻辑沿用 MM 自身的执行规则。

## 弓蓄力后松手释放（1.1.4）

在已有的长弓条目内增加以下配置，`mythic-skill` 仍填写松手后执行的 MM 技能：

```yaml
weapons:
  longbow:
    enabled: true
    weight: 1
    mythic-skill: Weapon_Longbow_Attack
    base-attack-speed: 1.0
    bow-charge:
      enabled: true
      min-seconds: 0.4
      scale-with-attack-speed: true
      allow-early-release: false
    conditions:
      lore-contains: ['长弓']
      materials: ['BOW']
```

- `bow-charge.enabled`：启用右键蓄力、松手释放。旧配置未填写时默认 false，继续使用左键普攻；新版示例的长弓已填写此项。
- `min-seconds`：基础最短蓄力时长，默认 0.4 秒，可设为非负数。
- `scale-with-attack-speed`：默认 true，所需蓄力时长 = min-seconds / lore 攻速倍率。false 时仅蓄力时长固定，原有普攻间隔仍受攻速影响。
- `allow-early-release`：默认 false，未达标松手时取消本次射击，不释放 MM，也不占用普攻冷却。true 时，原版有效的提前松手也可以释放 MM；原版箭矢始终取消。

以正常 20 TPS 计算，0.4 秒对应 8 tick；攻速倍率 2.0 时为 4 tick（0.2 秒），0.7 时向上取整到 12 tick（0.6 秒）。攻速 0 时禁止释放。长时间蓄力使用原版剩余使用 tick 检查，不受原版拉弓力度满值的限制。

启用后，该弓的 LEFT / SHIFT_LEFT / RIGHT / SHIFT_RIGHT 普攻和绑定技能入口会被接管，按下右键只开始蓄力，松手才尝试释放 MM；其他技能按键继续正常使用。只支持主手原版 `BOW`，弩的装填流程不属于此模式。依然需要满足原版拉弓条件（生存模式需要有箭）；原版不产生射击事件的极短松手不会释放 MM，即使设置允许提前松手或更短阈值也是如此。

原版箭矢取消，原版箭消耗取消；技能使用自己的投射物与伤害逻辑，不会自动获得本次原版箭的伤害、力度或目标。达标后还需通过已有的玩家共享普攻冷却；冷却中松手同样不会射箭或施法。若希望连续释放，可同时调整 `base-attack-speed`。MM 本身定义的额外消耗仍由 MM 处理。

更新 jar 后，已有 `Weapon` 文件不会被自动覆盖；按上方示例合并配置后执行 `/krskill reload`。

## 同一武器配置左右两套普攻

顶层 `mythic-skill` 和 `base-attack-speed` 代表左键普攻。新增 `right-click` 后，右键可以使用另一套 MythicMobs 技能、独立攻速间隔和独立弓蓄力参数：

```yaml
weapons:
  longbow-dual:
    enabled: true
    weight: 10
    mythic-skill: Weapon_Longbow_Left_Attack
    base-attack-speed: 1.5
    conditions:
      lore-contains: ['长弓']
      materials: ['BOW']
    right-click:
      mythic-skill: Weapon_Longbow_Draw_Attack
      base-attack-speed: 0.6
      bow-charge:
        enabled: true
        min-seconds: 0.8
        scale-with-attack-speed: false
        allow-early-release: false
```

左键挥击直接释放 `Weapon_Longbow_Left_Attack`，按住右键拉弓、松手释放 `Weapon_Longbow_Draw_Attack`。左键的间隔由 `1.5 × Lore 攻速` 计算，右键的间隔由 `0.6 × Lore 攻速` 计算；两套间隔互不占用。`right-click` 也可以不启用弓蓄力，这时右键交互会直接释放右键技能。

`right-click` 还接受 `skill-types` 和 `bow-charge` 四个字段。未配置 `right-click` 时，旧版单技能、旧版长弓蓄力和旧版冷却行为完全保留。也可将子配置写成 `right-attack`；插件会按 `right-click`、`right-attack`、`right` 的顺序读取。

## 全局原版近战伤害

从 1.1.6 起，所有玩家的原版近战和横扫伤害都会被取消，无论主手是否匹配 Weapon。需要造成伤害时请使用 MythicMobs 技能；带有 skill-damage 标记的 MythicMobs 技能伤害会正常放行。


## AP 攻速加成

1.10.1 起支持 config.yml 的 weapon-attack-speed 多来源百分比加成与总加成上限，详见 [攻速加成配置](attack-speed-bonus.md)。该倍率在主手 Lore 倍率之后统一计算，左右键、自动普攻及可缩放的弓蓄力共用。
