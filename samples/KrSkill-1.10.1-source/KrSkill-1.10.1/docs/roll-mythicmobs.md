# 翻滚 MythicMobs 技能（KrSkill 1.1.10）

每次通过权限、状态、精力、冷却检查后，以翻滚玩家为施法者和实体目标、玩家当前位置为位置目标，立即调用一次配置的 MM 技能。MM 调用在实际位移和客户端动作之前执行，因此免伤应直接写在技能首行。

## 安装

1. 替换服务端插件为 KrSkill-1.1.10.jar；客户端继续使用 krskillkeybind-1.1.1.jar。
2. 将本目录 mythicmobs/KrSkill-Roll.yml 复制到服务端 plugins/MythicMobs/Skills/KrSkill-Roll.yml。插件首次启动还会把相同示例放在 plugins/KrSkill/examples/mythicmobs/KrSkill-Roll.yml，供复制。
3. 执行 /mm reload 加载技能，然后 /krskill reload。
4. KrSkill config.yml 配置：

```yaml
combat:
  roll:
    mythic-skill: KrSkill_Roll
    cost: 40
    cooldown-ticks: 16
    duration-ticks: 8
```

旧配置会自动补入 combat.roll.mythic-skill。若已有自己的 MM 翻滚技能，直接将技能名填入此项；空字符串关闭 MM 调用，保留原来的位移和客户端动作。

## 示例效果

KrSkill_Roll 使用 onDamaged 施加 8 tick（0.4 秒）的取消伤害光环，并播放翻滚音效、云粒子。窗口内触发受击时，通过 KrSkill_Roll_DodgeFeedback 播放额外声音与粒子。
免伤时长由 MM 技能的 duration=8 控制；KrSkill 的 duration-ticks 控制翻滚禁盾时长，两者可分别修改。不要在免伤机制之前添加 delay。

精力不足、空中、冷却中或其他状态不允许翻滚时，不执行 MM 技能。配置的技能不存在时不扣精力、不位移；MM API 返回失败或抛出运行异常时退还本次精力并解除本次翻滚冷却。MM 已经执行的其他技能副作用无法回滚，请让技能的条件与机制配置保持可执行。
同一次翻滚不会由客户端再次执行 MM 技能，也不会在每 tick 或每个方向键上重复调用。自身冷却在调用 MM 前写入，防止技能内部再次执行翻滚指令导致递归。

## 验证

已执行服务端构建与单元测试，包括成功调用一次、施法顺序、冷却拦截、精力不足不调用、缺失技能不扣费、释放失败退款及主动关闭 MM 调用。
示例使用当前本地 MythicMobs 5.13.0 JAR 已有的 onDamaged / cancelEvent / duration 参数。尚未在真实服务器联机验证 AP 伤害与 MM 光环组合的最终效果。

## 1.1.11 方向技能与动画

KrSkill 不再触发内置翻滚动画，动作全部写入 MM 技能。可通过 combat.roll.directions.<forward|back|left|right>.mythic-skill 为四方向分别指定技能，空值回退公共 mythic-skill；一次翻滚只执行一个技能。最新 x/y 与全局 CD 配置见 roll-directions.md。
