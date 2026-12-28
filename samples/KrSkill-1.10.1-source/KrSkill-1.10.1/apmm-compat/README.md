# KrDamageAP 1.0.5

独立的 MythicMobs → AttributePlus 伤害核心，面向 Minecraft 1.21.1 / Java 21。
不设注册码、联网验证或授权检查；运行不需要 AttributeMM、CraneCore、KrSkill。

## 1.0.5 伤害标签倍率

- 机制新增 `flags` 参数，例如 `flags=群体,闪电`。
- `config.yml` 的 `damage-flags` 可无限添加“标签: AP Other 属性”映射。示例中的 `群体技能伤害: 10` 和 `闪电技能伤害: 10` 会让该次伤害乘以 `1 + (10 + 10) / 100 = 1.20`。
- 标签倍率作用于 AP 结算后的本次最终伤害，因此不会错误放大暴击率、穿透等攻击属性；事件监听器仍可修改最终伤害。
- 标签分隔符支持英文逗号和中文逗号；空白会忽略，重复标签只计算一次。未知标签、未注册的 AP 属性或非有限属性值按 0% 处理，并在 `debug=true` 时记录。
- KrDamageAP 不负责创建 AttributePlus 的 Other 属性。属性本身仍需由 AttributePlus 脚本或配置注册；`damage-flags` 只负责无限扩展标签到属性的映射。
- 5 项标签回归通过；整套测试 41 项通过、4 项跳过。

示例：

```yaml
damage-flags:
  群体: 群体技能伤害
  闪电: 闪电技能伤害
  火焰: 火焰技能伤害
```

```yaml
- KrDamageAp{type=spell;flags=群体,闪电;al={魔法伤害=100};pi=true} @Target
```

如果施法者的两个属性都是 10，该句先按 AP 计算 100，再按标签倍率结算为 120。`flags` 只影响这一次伤害语句。

## 1.0.4 Paper 击杀经验修复

- 修复 AP 直接扣血击杀怪物时，Paper 没有记录玩家击杀者，导致原版经验球和依赖 `EntityDeathEvent#getEntity().getKiller()` 的怪物经验插件都不发放经验。
- 在最终 AP 扣血前登记 Paper 的 `LivingEntity#setKiller(Player)`；玩家直接施法和驯服宠物施法都会归属到玩家。登记发生在 Bukkit 自定义事件通过之后，取消或零伤害不会污染击杀归属。
- 通过反射调用 Paper 方法，仍可使用当前 Spigot API 编译；在非 Paper 核心上安全跳过，不影响伤害结算。
- 4 项经验归属回归通过；整套测试 36 项通过、4 项跳过。尚未在实际 Paper 服务端击杀并拾取经验实测。

## 1.0.2 受击反馈修复

- AP 实际扣血成功且目标存活时，调用 Minecraft 1.21.1 的受击动画，让实体显示变红反馈；反伤扣血同样处理。
- 动画在本次扣血后发送，不额外调用 damage()，不重复计算伤害。取消、零伤害、未扣血、结算失败不播放；致死攻击保留死亡动画。
- 保留 1.0.1 的 MM 通用参数兼容、basic=false 语义与转义占位符修复。
- 6 项新增受击反馈回归通过；整套测试 29 项通过、4 项跳过。尚未在实际 Minecraft 联机环境验收。

## 1.0.1 修复

- 删除 1.0.0 的自定义参数白名单。之前白名单错误地拒绝了 delay、repeat 等 MM 通用参数，导致整条机制加载失败。
- 将原始配置交给 MythicMobs 5.13.0 的 SkillMechanic 父类处理，使用 MM 自己的 delay、repeat、repeatInterval/repeatI、targetInterval/targetI、cooldown/cd、charges、chance、power、sync 等参数、目标选择器和条件处理。没有重写另一套调度器，也没有叠加第二次延迟/重复。
- basic=false 改为仅排除施法者的基础物理伤害、基础魔法伤害，保留其余 AP 属性；随后应用 al。暴击、穿透、吸血、元素属性等可继续由 AP 攻防流程处理。
- 兼容公式中的转义占位符（例如反斜杠紧接 <skill.var.temp_0>），避免反斜杠留在算式中导致运算失败。

“兼容 MM 通用参数”是指沿用当前 MM 版本原生支持的语义。不代表实现其它 MM 机制的专属参数、APMM 专属选项，或让 MM 本身不认识的参数产生效果。
MM 的调度、条件、范围及特定版本限制仍然适用。KrDamageAP 的 AP 结算也仍受下方已有边界限制，例如目标即使被 targetCreative 选中，本插件也不会对创造/旁观玩家扣血。

## 更新安装

1. 停服后用 KrDamageAP-1.0.5.jar 替换旧 KrDamageAP JAR。不要同时放两个版本。
2. 保留现有 plugins/KrDamageAP/config.yml 和技能配置，完整重启服务器。
3. 确认启动日志不再出现该技能行的 Unsupported parameter: delay / repeat。
4. 开启技能行 debug=true，在测试服验证变量值、AP 攻击属性和实际扣血。

依赖：MythicMobs 5.13.0、AttributePlus 3.3.3.5。百分号占位符另外需要 PlaceholderAPI 与对应扩展。

用户提供的技能行可以保持不变。也可移除多余的 baml 清零项，使用下面更直观的写法：

```yaml
- KrDamageAp{type=melee;basic=false;al={物理伤害=<skill.var.temp_0>};pi=true;delay=1} @Target
```

此时假设施法者原物理伤害 100、魔法伤害 50、暴击几率 35，temp_0=20：本次 AP 攻击的物理伤害基础值为 20，魔法伤害基础值为 0，暴击几率仍为 35。20 是交给 AP 后续攻防计算的值，不承诺最终扣血恰好 20。

带重复参数：

```yaml
- KrDamageAp{type=melee;basic=false;al={物理伤害=<skill.var.temp_0>};pi=true;delay=1;repeat=3;repeatInterval=5;debug=true} @Target
```

重复次数、起始时机及 delay 与 repeat 组合规则遵照 MM 5.13.0。机制执行时读取该次 SkillMetadata 的变量，缺失或非数字会报错而不是悄悄当成零。

## basic、倍率与固定属性

- basic=true（默认）：保留所有施法者 AP 基础属性。
- basic=false：只将配置的两个基础伤害属性清零，其余属性继续继承。
- bam/BaseAttributeMultiple：对继承基础值使用的全局倍率，默认 1。
- baml/BaseAttributeMultipleList：单属性倍率，覆盖对应 bam；basic=false 已排除的基础值不能被倍率重新带回来。
- al/AttributeList：在前述处理之后追加数值。可用于固定物理或魔法伤害，也可追加其它属性。

顺序：读取全部基础属性 → basic=false 时清零两个基础伤害 → 对保留的基础值应用 bam/baml → 追加 al → AP 计算。
例如 basic=false 保留暴击几率 35，再写 al={暴击几率=10} 时，该属性为 45。

默认排除名是物理伤害和魔法伤害。已有 1.0.0 配置没有新增字段也会使用这个默认值。
如果服务器改过属性名，可以在 config.yml 中配置对应的 AP 显示名或默认名：

```yaml
basic-excluded-attributes:
  - 物理伤害
  - 魔法伤害
```

这是 KrDamageAP 的新语义，与 APMM 的 basic=false 完全不继承基础属性不同。
其它 AP 属性“被保留”不等于强制生效；AP 的 SkillOptions、技能禁用属性和属性脚本条件仍决定是否触发。

## 其它支持项

- 机制名称 krdamageap / krdap。
- pi/PreventImmunity：跳过本插件的受击无敌时间检查，结算后恢复原时间，不绕过保护插件或无敌实体。
- type/t：通过 KrDamageAPEvent.getSkillType() 提供，默认 spell。
- debug：记录占位符值、公式结果和非零攻击属性。
- 公式支持常数、括号、+-*/^、科学计数法和 exp4j 自带函数。
- <skill.var.xxx> 直接读当前技能上下文；其它 MM 占位符使用 MM 的公开接口。
- <caster.ap.属性.min/max/random>、<target.ap.属性.min/max/random>、<trigger.ap.属性.min/max/random> 原生支持，ap3 同义。
- PAPI 百分号占位符以玩家施法者为上下文解析。

## 已有兼容边界

未复刻 APMM 的召唤者自动替换、光环/信号控制、条件插件合集、属性组、仇恨、其它属性机制、APMM 专属事件/API 或 CraneAttribute 后端。
旧脚本读取 me.monsterxz.attributemm.API.type 等 APMM 状态时，需要单独迁移；type=melee 不会自动创建旧 API 状态。
攻击使用专属 AttributeData 快照，不增删玩家临时属性源。最终通过 AP.attackTo 结算；不模拟完整原版护甲、吸收心、盾牌、图腾或击退链。
最终扣血前发出可取消的 Bukkit EntityDamageByEntityEvent 子类；AP 原生攻防脚本先执行，最终事件取消不会回滚此前脚本副作用。

## 修复与待验收状态

| 项目 | 当前状态 |
| --- | --- |
| delay/repeat 导致 KrDamageAP 加载失败 | 已修复，原始日志配置与 MM 参数解析离线测试通过 |
| basic=false 保留非基础伤害属性 | 已实现，属性组合回归通过 |
| 转义数值占位符 | 已修复，回归通过 |
| AP 扣血后实体没有变红 | 已补受击动画，离线回归通过，实服画面待验收 |
| MM 调度执行 | 原生父类执行路径保留；已验证无间隔 repeat 循环，延迟间隔实服时序待验收 |
| 职业监听被 MM 判无效 | 待修复，尚未提供具体监听名称、完整日志与配置 |
| 相关伤害段、被动、闪避实际生效 | 待实服验收，不依据 Lore 宣称已生效 |
| 原生 AP 全链路、护盾等 | 完整 AP/TabooLib 集成环境尚缺，见上述兼容边界 |

本轮测试用真实 MM 5.13.0 的 SkillMechanic 与 MythicLineConfigImpl，隔离 MM 数值工厂和服务器上下文；不是完整服务端启动测试。完整测试结果和跳过项见 verification.json。

## 原 APMM 调查记录

原 APMM 3.22.2 对照实验中，模拟 temp_0=10 后 baml 的 1.8*<skill.var.temp_0> 可得到 18.0。原插件最初“没有计算”的现场根因仍未确认。
本次 delay/repeat 加载报错是 KrDamageAP 1.0.0 白名单引入的问题，已直接修正。

## 构建

Java 21，Maven 3.9。按本机位置调整 pom.xml 中 MM/AP/PAPI JAR 路径，执行 mvn package。
可选原插件对照测试：mvn test "-Dapmm.original=true"，需要原 APMM、CraneCore JAR。
3 项 AP 原生集成测试需完整 AP 运行库后用 "-Dap.runtime.available=true" 启用；当前仍明确跳过。
