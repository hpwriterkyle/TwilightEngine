# 四方向翻滚（服务端 1.1.11 / 客户端 1.1.2）

KrSkill 已移除翻滚动画调用及内置 krskill_roll 动画资源。翻滚仍执行 MythicMobs 技能；动作、免伤和反馈由 MM 配置。盾牌破盾动作及零精力自动放盾继续保留。

## 方向输入

| 输入（默认移动按键） | 翻滚方向 |
| --- | --- |
| W + Alt | 前 |
| S + Alt | 后 |
| A + Alt | 左 |
| D + Alt | 右 |
| W/S + A + Alt | 左 |
| W/S + D + Alt | 右 |

客户端读取 Minecraft 当前移动按键绑定；修改过 WASD 时使用修改后的移动按键。翻滚触发键仍可在设置中修改。
左右轴优先于前后轴，不执行斜向翻滚。同轴相反按键同时按住时抵消；A+D 同时按住时回退到 W/S。没有有效方向时，Alt 单独按下沿用默认向前翻滚。按住方向再按 Alt 即可触发一次。
方向由玩家视角的水平朝向决定，抬头/低头不会改变水平距离。

## 配置


```yaml
combat:
  roll:
    mythic-skill: KrSkill_Roll
    cost: 40
    global-cooldown-ticks: 16
    duration-ticks: 8
    directions:
      forward:
        x: 0.9
        y: 0.15
        mythic-skill: ''
      back:
        x: 0.8
        y: 0.15
        mythic-skill: ''
      left:
        x: 1.0
        y: 0.15
        mythic-skill: ''
      right:
        x: 1.0
        y: 0.15
        mythic-skill: ''

```

x 表示沿选中方向的水平初速度（方块/tick），不是世界坐标的 X 轴；y 表示竖直初速度（方块/tick），正数向上、负数向下。该实现通过服务器速度移动，实际最终距离受地面摩擦、重力、障碍物等影响，不是固定距离传送。水平 x 可设为 0–4，竖直 y 可设为 -4–4；非有限数值使用默认值。
四方向共用每个玩家自己的 global-cooldown-ticks，默认 16 tick；20 tick 为 1 秒。换方向、使用命令或短暂重连都不能绕过尚未结束的翻滚冷却，服务器重启后清空。
duration-ticks 是翻滚期间禁盾时间，与 MM 免伤动作持续时间独立。

## MM 不同方向动作

公共 mythic-skill 用于默认翻滚技能。需要四个方向分别播放不同 MM 动作时，直接填写对应方向的 mythic-skill，例如 forward 填 KrSkill_Roll_Forward、left 填 KrSkill_Roll_Left；方向配置为空时回退公共技能。每次只调用一个 MM 技能，不会同时调用公共技能和方向技能。
技能以玩家为施法者和目标，在位移前执行一次；免伤和 playeranimation 等动作机制由你配置在该技能内。示例 docs/mythicmobs/KrSkill-Roll.yml 继续提供免伤与反馈，可在其中加入你的动作。

## 升级

替换服务端 JAR 和客户端 JAR。旧 combat.roll.speed 自动迁移为四方向 x，旧 cooldown-ticks 自动迁移为 global-cooldown-ticks，已有方向参数保留；旧 animation 配置移除。执行 /krskill reload 后生效。
服务器不再向客户端发送翻滚动作名；客户端删除内置翻滚片段，并忽略旧版服务器发来的 krskill_roll 请求，避免与 MM 动作重复播放。

已补充并执行方向优先级、朝向、x/y 参数、共用冷却、MM 分方向技能和不触发内置动作的回归测试；客户端已构建。未在 Minecraft 中联机实测。
