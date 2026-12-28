# 精力、盾牌格挡与默认翻滚

服务端：KrSkill 1.1.11 / Bukkit 1.21.1。客户端：KrSkill Keybinds 1.1.2 / Fabric 1.21.1。
需要 AttributePlus；没有 AP 时关闭本次新增的战斗功能。Punchy 3.2b 为可选的动作播放器。

## 使用

- 盾牌格挡：原版右键，或按住新增 B 键。必须主手或副手持有盾牌。
- 默认翻滚：左 Alt；按住移动方向键可向该方向翻滚，不按方向则向前。服务端也可使用 /krskill roll [forward|back|left|right]。
- 两个新增按键均可在 Minecraft「选项 → 控制 → 按键绑定 → KrSkill」改成其他键盘键或鼠标键。
- 翻滚默认可用，无需技能书、职业或手动装配；消耗 40 精力，冷却 0.8 秒，地面位移；通过 combat.roll.mythic-skill 执行 MythicMobs 技能，免伤由该 MM 技能控制。
- 翻滚中暂时放下盾牌；禁止在空中、载具中、滑翔或游泳时使用，也遵守正在施法和 NightCity 隔离限制。

## 格挡规则

分档比例 = AP 完成攻击/防御属性结算后的本次基础伤害 ÷ 玩家最大生命值。
只处理原版已判定为实际盾牌格挡的攻击；背后攻击、跌落、火焰等无法被原版盾牌挡住的伤害不会获得保护或扣除精力。

| 伤害占最大生命值 | 精力消耗 | 保留本次伤害 |
| --- | --- | --- |
| ≤ 10% | 20 | 0% |
| > 10% 且 ≤ 50% | 45 | 10% |
| > 50% 且 ≤ 75% | 60 | 25% |
| > 75% | 100 | 45% |

精力大于 0 就允许完成当次格挡，若不够支付则扣到 0；翻滚必须足额支付 40。
精力为 0 时，服务端拒绝架盾，客户端同时拦截盾牌使用输入并放下已举起的盾牌。
重击档触发破盾，3 秒内不能架盾；补满精力也不能提前解除，短暂退出重连不能绕过此锁定。
剩余伤害通过 Bukkit 原伤害事件的 BLOCKING 修正器结算，不直接 setHealth，也不另行制造第二次伤害。
AP 的 AttrShieldBlockEvent 抵消率使用百分数 0–100，本插件同步该抵消率，并在 HIGHEST 阶段以 AP 结算后的伤害完成一次精力扣除。

## AP 精力属性

属性由现有 AP 资源脚本注册；KrSkill 通过 AP placeholderKey 映射表查询已注册属性，不重复注册。
AP 属性值保存在 AP 属性源内，没有另建 KrSkill 精力余额。

| 默认 AP 标识 | 默认属性名 | PAPI 占位符 |
| --- | --- | --- |
| jlnow | 精力当前 | %ap_jlnow:max% |
| jlmax | 精力上限 | %ap_jlmax:max% |
| jlregen | 精力恢复 | %ap_jlregen:max% |

KrSkill-精力基础 是普通 AP 属性源，提供 100 上限和每秒 10 点恢复。装备或其他 AP 属性源可增加「精力上限」「精力恢复」。
永夜-精力当前 是与魔力脚本一致的普通 AP 属性源，只存当前精力；请避免其他来源额外叠加「精力当前」。
精力不会跨服务器重启持久保存；AP 清除玩家数据后重新初始化。KrSkill 自身重载不会补满已有精力。
消耗后至少等待 40 tick，再按每秒频率恢复；恢复值取实时 AP「精力恢复」，最大值取实时 AP「精力上限」。

旧 KrSkill 配置会自动补入 stamina / combat 配置，原动作栏末尾会追加精力显示。数值、恢复延迟、翻滚速度和动作名均可在 config.yml 修改后 /krskill reload。
高级 AP 标识和属性源名应在部署前确定，运行中更名需清理旧 AP 属性源。

## Punchy 动作

客户端保留原创的 Punchy 破盾片段 krskill_shield_break。1.1.2 起已移除 KrSkill 内置翻滚片段与调用，翻滚动作由 MythicMobs 技能配置。
通过 Punchy 的公开 ClipRequest / playClip 接口播放，未修改或重新打包 Punchy。
本次客户端通过 TwilightEngine 的 `krskill` 模块 `combat` 主题接收服务器确认后的动作，不依赖 PunchyBridge 或 PunchyAction。
已有的 PunchyBridge / PunchyAction 可继续用于其他技能。
破盾片段为第一人称动作；实际位移由服务器处理，第三人称玩家全身翻滚动画未加入。

## 安装与验证

1. 替换服务端 KrSkill JAR，并保留现有 AttributePlus、MythicMobs 和配置。
2. 用 krskillkeybind-1.1.2.jar 替换客户端旧版同 ID 模组。保留 Punchy 以播放动作。
3. 重启服务端与客户端；进入服务器后检查动作栏精力和按键设置。
4. 检查 ≤10%、10–50%、50–75%、>75% 四档实际伤害，背后攻击不扣精力。
5. 在剩余 1 精力时格挡一次后应变为 0，无法继续架盾；重击破盾后立即补满精力也必须等待 3 秒。
6. 翻滚连续按键应只扣一次，少于 40 时不位移；等待恢复后可再次使用。

已执行插件单元测试与 Fabric 构建。自动测试覆盖临界值、AP 改写后的伤害、背后攻击、零精力、最后一次格挡、破盾锁定、翻滚方向及冷却；尚未在真实游戏中联机验证动作效果与完整 AP 环境。

## 1.1.9 属性映射修复

具体脚本修正与 AP attribute.yml 旧注册名称检查，参见 ap/stamina-registration-fix.md。jlnow 必须与 jlmax 对应不同属性名。

## 客户端 1.1.1 自动解除持盾姿势

精力耗尽时即使持续按住右键，客户端也会停止使用盾牌，并阻止 Punchy 3.2b 继续保留上一帧的持盾姿势；由 Punchy 自身结束并淡出该姿势。收到禁盾状态时立即执行，tick 开始时复查。仅需替换客户端 JAR，服务端可继续使用 1.1.9。

## 服务端 1.1.10 翻滚 MM 技能

默认调用 KrSkill_Roll，需先安装 docs/mythicmobs/KrSkill-Roll.yml 示例到 MythicMobs/Skills 并重载 MM。自定义技能名填写 combat.roll.mythic-skill；详细安装与免伤反馈说明参见 roll-mythicmobs.md。

## 服务端 1.1.11 / 客户端 1.1.2 四方向移动

翻滚动作交给 MM；四方向 x/y、左右输入优先及每玩家全局 CD 配置见 roll-directions.md。旧翻滚动作配置不再生效。
