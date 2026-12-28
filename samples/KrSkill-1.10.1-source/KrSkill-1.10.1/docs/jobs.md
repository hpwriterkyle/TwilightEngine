# 职业配置

插件读取 `plugins/KrSkill/job/<职业ID>/job.yml`、`active.yml`、`ultimate.yml`。
可以创建任意多个职业文件夹；职业列表和主动技能列表自动分页。插件仅创建空 job 目录，不生成默认职业。
将本文同目录的 `job-example/necromancer` 复制到 job 下可作为模板，需替换其中 MM 技能名、AP 属性行和精魂技能 ID 为服务器实际配置。

`job.yml` 中 id 必须等于文件夹名；name 和 description 控制职业展示。职业和职业技能均可配置 `material` 与 `custom-model-data`，用于职业界面和客户端技能栏图标；模型数据省略或小于 0 时使用物品原版模型。职业技能字段示例：`material: BLAZE_POWDER`、`custom-model-data: 12001`。
`default: true` 表示所有玩家可选择该职业，并非自动替玩家选择。
false 时通过权限 `krskill.job.<id>` 解锁选择；已有职业继续保留。每名玩家同时选择一个职业，选择后菜单直接打开介绍。介绍页面右下角有“切换职业”，点击返回可用职业列表；选定其他职业后切换并使用新职业的首个主动技能。退出选择页面不改变当前职业，重新选择同一职业会保留当前主动技能。切换不清除职业技能冷却，职业被动及精魂在下一次被动刷新时更新。
`active-skills` 引用 active.yml 的 skills 下 ID；留空表示显示全部。`rage-skill` 引用 ultimate.yml 中一个技能 ID。
被动使用 `attribute-lines` 提供 AP 属性，display/lore 自定义介绍；`soul-skills` 引用已有精魂被动，自动生效且不占用普通天赋树槽位、也不扣普通天赋树精魂容量。
精魂死亡重召、退出清理沿用原召唤服务。同一技能同时由职业和天赋树提供时只执行一次。

## 怒气与触发

旧 config 无需删除，在末尾合并以下配置可调整默认行为：

```yaml
jobs:
  active-trigger: R
  ultimate-trigger: T
  rage:
    max: 100
resources:
  rage-source: PAPI
  rage-attribute-source: '永夜-怒气当前'
  rage-placeholder: '%ap_nqnow:max%'
  rage-consume-commands: []
```

请在 AttributePlus 中配置 `rage-attribute-source` 对应的 AP 资源，并将 `rage-placeholder` 改为服务器实际怒气占位符。本插件不会创建或维护怒气属性。
怒气只通过 AP/PlaceholderAPI 读取；扣除时优先写入 `rage-attribute-source`，失败后执行 `rage-consume-commands`，行为与魔力配置相同。
`rage-source` 用于声明资源模式，当前推荐 `PAPI`。本插件不监听攻击事件、不自动增加怒气，怒气积累由 AP、MythicMobs 或其他资源脚本完成。
怒气不足或 AP 扣除失败不会释放大招；MM 返回失败时尝试退回本次消耗。主动技能默认只走冷却；配置 `mana-cost` 后可使用现有蓝量系统扣蓝。

有职业的玩家默认 R/T 由职业接管，即使正在冷却也不会改为释放普通绑定技能。其他按键及旧技能学习/天赋树正常使用。
可把 active-trigger/ultimate-trigger 改成不同的 G/H/V；使用 Fabric 按键模组时仍可把物理 R/T 换绑鼠标侧键。
职业技能使用自己的固定冷却，不受普通技能的冷却缩减配置影响。切换主动技能不会清除此前技能冷却。
怒气不会被插件自动追加到 ActionBar；请在 `actionbar.text` 中直接填写对应 AP 占位符。当前示例同时显示护盾和怒气，使用的占位符由服务器配置决定。重载配置使用 `/krskill reload`。

主菜单为五行：职业位于第一行中央，武器技能/被动天赋树/学习技能位于第三行。
职业菜单展示自定义被动 Lore、当前主动技能与大招，点击主动技能可选择列表中的其他技能。

职业选择纳入现有玩家数据编码，因此 NightCity 临时档案与外部档案分离；临时职业可在档案中配置 `job.id` 和 `job.active`。

兵器普攻替代：见 [Weapon 配置说明](weapon-attacks.md)，支持 lore/名称/职业条件、权重覆盖及 lore 攻速倍率。


## 职业技能蓝耗与施法时间（1.1.7）

在职业的 active.yml 或 ultimate.yml 的每个技能条目内添加：

```yaml
skills:
  guardian_command:
    display: '&e守护号令'
    mythic-skill: guardian_command
    cooldown: 45
    mana-cost: 20
    cast-time: 1.5
```

- mana-cost：非负整数，默认 0，表示不耗蓝。读取及扣除沿用 config.yml 的 resources.mana-source、mana-placeholder、mana-attribute-source、mana-consume-commands。AP 扣除失败时不释放职业技能。
- cast-time：非负秒数，可用小数，默认 0，立即施法。向上取整到服务器 tick，1.5 秒对应 30 tick。职业技能菜单自动展示蓝耗和施法时间。
- 主动技能及大招均支持，单技能模式和多技能装配模式均生效。大招可以同时设置 rage-cost 与 mana-cost。

开始时检查资源；施法时间结束后重新读取并扣除当时的蓝量和怒气，再执行 MM。成功释放后开始职业技能冷却。资源不足或扣除失败不会释放 MM；MM 返回失败或抛出异常时尝试退回已扣资源，未成功释放不进入技能冷却。自定义资源命令应正确返回执行结果，插件无法确认外部命令是否按预期修改了资源。

职业吟唱期间不接受新的主动技能或普攻：Weapon 左键近战、旧 LEFT/SHIFT_LEFT 绑定和弓箭松手射击均被阻止，未匹配 Weapon 的原版弓也会取消射击。先前已经发出的投射物、MM 延迟伤害和自动被动技能继续按原逻辑处理。

死亡、下线、切换职业、切换 NightCity 档案、重载或关闭插件都会使待释放职业技能失效并解除普攻锁；取消时尚未扣除资源。移动不打断吟唱。更新后在实际职业文件合并字段并执行 /krskill reload；旧配置不填写这两个字段时保留零蓝耗、立即施法。

## 职业技能升级与 Fabric 页面（1.2.0）

安装、等级/技能点配置、Damage 公式与 MM temp_0 用法见 [职业技能升级说明](job-progression.md)。
