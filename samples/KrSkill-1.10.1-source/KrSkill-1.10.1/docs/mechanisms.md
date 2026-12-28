# KrSkill 1.3.0 / AttributeConditionPlus 1.3.0

Paper/Spigot 1.21.1、Java 21、MythicMobs 5.13.0、AttributePlus 3.3.3.5。ACP 源码实际位于 D:/MCCodex/1.12.2六界/AttributeConditionPlus；本次未更改 KrRogue 的集成副本。

## 安装与启用

替换 KrSkill 和 ACP 的旧 jar，保留原配置并完整重启。KrSkill 的 Java API 包含在 KrSkill jar 内；其他插件 compileOnly 引用，不能 shade。ACP 的 KrSkill 联动是可选服务：缺少 KrSkill 时原条件属性和旧 attack/hurt/aura 命令触发器继续工作，新结构化机制输出诊断。

ACP 首次启动额外生成 mechanism-examples.yml，其中 equipment 与 triggers 复制到 lore-triggers.yml 的同名节点后生效；将所需条目的 enabled 改为 true，然后 /acp reload。模板默认全部关闭，不自动给装备加词条，不覆盖现有 lore-triggers.yml。

装备示例 Lore：

```text
装备ID: 刀光之刃
[追射]
[刀光印记]
```

lore-triggers.equipment.blade.lore-contains 用稳定文字识别装备配置；词条 lore 去颜色后整行匹配。一个 AP 来源必须同时满足装备身份与词条，不会把武器的身份和别的饰品词条拼接。同款装备的多个生效来源只生成一组规则作用域；不同配置 ID 分离。仅读取 AP 当前 condition=true 的装备和 API 来源，包括提交完整 Lore 的第三方饰品。只有数值、没有原始 Lore 的饰品来源需由其插件提供 Lore 才能识别。

## 技能类型与被动技能

普通 Skills、职业 active/ultimate 及 Weapon 配置统一使用 skill-types: [projectile, fire]；职业周期被动在 job.yml 的 passive.skill-types 配置。标签自由命名，去空白并转小写。缺省为空，绝不根据弓、技能名或 MM mechanic 自动推断。

KrSkill 的已装配被动也可直接声明 mechanisms，无需 ACP：

```yaml
skills:
  echo-passive:
    mode: PASSIVE
    mythic-skill: ''
    equipment-id: talent-echo
    mechanisms:
      echo:
        trigger: CAST
        action: REPEAT
        skill-types: [projectile]
        chance: 25
        cooldown-ticks: 20
```

现有被动装配规则继续适用。未填写 equipment-id 的技能机制使用 skill:<技能ID>。技能主动施法的装备来源可通过 equipment-id 声明；Weapon 使用武器配置 ID。事件另保存释放时所有生效词条 token，换装不会把新装备词条套在旧投射物上。

## 触发与动作

trigger: CAST / HIT / DAMAGE / HURT / BLOCK / DODGE / ROLL / KILL。

- CAST：MM 返回成功后触发；冷却阻止、吟唱取消、执行失败不触发。REPEAT 要求过滤器含 projectile，免费额外执行一次，保留本次职业 temp_0，不重复扣蓝、怒气或刷新技能冷却；额外施法不触发 CAST 词条，命中正常触发。
- HIT：接触目标；DAMAGE：最终有效伤害大于零。伤害取消、闪避、零伤害不会叠伤害印记或消耗待用必暴。多段攻击按各次 occurrence 区分。
- MARK：duration-ticks、max-stacks、damage-per-stack（百分比点）。本次攻击使用原有层数，伤害成功后+1；满层且配置 full-stack-skill 时先消耗再执行 MM。spread.radius/max-targets 控制死亡时一层传播，默认传播不触发满层爆炸。
- GROWTH：KILL 动作，必须填写正的 duration-ticks。普通击杀+1，满层击杀也续期；超时一次清空，不逐层衰减。elite-display-contains / boss-display-contains 按怪物显示名去颜色后包含匹配，区分大小写，首领优先。精英满层；boss-refresh-cooldowns 清除 KrSkill 的普通/职业/Weapon 技能冷却，不清除词条冷却。无等级限制，低级怪也可续期，符合本次选定规则。
- SKILL：同步施放 skill，带实体 target/trigger；由 MM 决定伤害范围、阵营和表现。机制产生的技能标为 proc，不再次激活机制动作，阻断爆炸自叠和反伤循环。
- CRIT：在 duration-ticks 内下一次成功的 AP 攻击必暴。crit-attribute、crit-resist-attribute、crit-dodge-attribute 必须对应已注册 AP 属性；单次 AttributeHandle 注入，不写全局属性。AP 未执行 crit 属性或技能禁止暴击时状态保留。配置的 AP 全局暴击上限仍由 AP 控制。
- REDUCTION：HURT 后在 window-ticks 内累计 hits 次，获得 duration-ticks 的 reduction-percent 减伤；计数窗口由每次有效受击续期。
- GUARD：伤害将玩家压到 health-percent 阈值以下时生效，cancel-damage=true 取消本次伤害，false 使用 reduction-percent；必须填写正的 cooldown-ticks，可同时播放 skill。冷却在保护触发时立即保留。

chance 固定使用 0—100 百分比，与旧 passive-chance 的兼容写法独立。interval-ticks 为判定间隔，cooldown-ticks 为成功判定后的独立词条冷却。持续时间都以服务器 tick 计。include-players 默认 false；需要 PVP 目标时显式开启。阵营/友伤仍应在 MM 或外部伤害插件中判定。

## 命中回调与伤害归属

可关联的真实 Bukkit 投射物会自动携带施法 ID；MM 虚拟投射物使用 tracker.getData 的施法变量识别 contact。延迟/自定义 MM 子技能应使用：

```yaml
Bolt_OnHit:
  Skills:
    - krskillhit{skill=Bolt_Damage} @trigger
Bolt_Damage:
  Skills:
    - damage{amount=10} @target
```

krskillhit 的 skill 子技能在本次施法上下文中同步执行，AP/Bukkit 伤害能得到精确技能和装备身份。已有自动碰撞的命中 ID 会传入回调并去重。只加 krskillhit 而把 damage 放到后面，无法为后面的伤害建立同步上下文；请使用 skill 包裹。子技能内部若 delay，需要在延迟后再次包裹；每一段可用 hit-id=first / second 显式区分。同一投射物在同一 tick 对同一目标的重复接触合并；需要同 tick 独立多段时显式给不同 hit-id。

MM 自定义免伤请在明确取消伤害后的反馈中调用 krskilldodge @trigger；普通外部取消不会被猜测为闪避。实际 AP dodge 成功会自动上报；成功翻滚与真实盾牌格挡也会自动上报，不能将发动翻滚直接等同躲掉一次攻击。

完整示例在 examples/mythicmobs/KrSkill-Mechanisms.yml。请在实际 MM 配置验证 targeter、阵营、粒子及技能名，示例不自动安装到 MM。无法从事件可靠关联的外部自定义技能必须显式回调或使用 API，系统不使用“玩家最近技能”推测归属。

## Java API

```java
MechanismApi api = Bukkit.getServicesManager().load(MechanismApi.class);
api.register(yourPlugin, rules, player -> List.of(new EquipmentBinding("rule-id", "equipment-config-id")));
// 仅确认成功后上报：
api.signal(MechanismTrigger.DODGE, player, attacker, uniqueOccurrenceId);
// 自定义伤害提供者先 prepare，提交最终伤害成功后 settle；两次复用同一 UUID。
var prepared = api.prepareDamage(attacker, target, castContext, occurrenceId, damage);
if (!prepared.isCancelled()) {
    // 使用你的伤害实现提交 prepared.getDamage()。
    api.settleDamage(attacker, target, castContext, occurrenceId, actualDamage);
}
```

接口与状态服务仅限服务器主线程。MechanismEvent 是不可变成功通知；MechanismDamageEvent 可修改或取消最终伤害。States 的 Key 为玩家 UUID、可空目标 UUID、装备配置 ID、机制 ID；API 提供 stacks/add/consume/ready/cooldown/removeIf，值仅保存在内存。

AP 与 Bukkit 共用一次 occurrence，AP 路径不重复结算 Bukkit 伤害。原生 AP 直接扣血在同步技能边界后确认生命变化；缺少同步边界的原生 AP 伤害延后一个 tick 确认，因此精确多段伤害请使用 krskillhit 包裹。其他插件完全绕开 AP/Bukkit 直接 setHealth 的伤害须主动调用上述 API，不保证自动识别。

## 生命周期、构建和验收

离线、死亡、卸装、世界/肉鸽作用域切换、重载会清除临时状态；卸装定时清理每5 tick一次，事件执行时立即复核生效来源。内部词条冷却保留至自然结束，避免反复卸装刷新保护。插件重启后状态及词条冷却重置。施法上下文默认保留1200 tick，可配置 mechanisms.context-lifetime-ticks；超过保留时间的旧投射物失效。印记按“玩家+目标+装备+机制”隔离，不向玩家写全局增伤属性。

KrSkill：JDK21 下 mvn test package。ACP：先构建 KrSkill，再 gradlew.bat build -PkrskillJar=<KrSkill.jar>。本机中文目录若触发 Gradle worker ClassNotFoundException，使用 verify.ps1 -Gradle <英文路径gradle.bat> -GradleHome <英文缓存路径> -KrSkillJar <jar>，它编译后直接运行相同 JUnit 测试。

发布验收需在 Paper 1.21.1 + MM 5.13.0 + AP 3.3.3.5 实服完成：并发抛射物/延迟命中、AP 最终伤害与格挡、真实闪避和必暴、死亡传播、饰品来源生效/卸装、精英/首领 Display 分类及肉鸽隔离。本次离线测试不能替代实服效果验证。
