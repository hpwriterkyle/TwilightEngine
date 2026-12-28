# KrSkill 1.9.4：Weapon 左右键双普攻

本次只更新服务端插件。将 `server/KrSkill-1.9.4.jar` 替换 plugins 中旧 KrSkill，重启或执行 `/krskill reload`。客户端 Mod 不需要更新。

## 配置示例

顶层配置仍是左键普攻；新增 `right-click` 后，右键可以使用独立技能和独立间隔：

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

左键立即释放 `Weapon_Longbow_Left_Attack`；右键开始拉弓，松手释放 `Weapon_Longbow_Draw_Attack`。两套配置各自读取主手 Lore 攻速并使用独立普攻间隔，左键冷却不会阻塞右键，右键冷却也不会阻塞左键。

`right-click` 支持 `mythic-skill`、`base-attack-speed`、`skill-types` 和独立 `bow-charge`。也接受别名节名 `right-attack` 或 `right`。没有右键节时，旧版行为保持不变：顶层技能用于左键，旧版长弓蓄力仍使用顶层配置。

左键子配置可使用 `left-click` / `left-attack` / `left` 作为技能名和间隔的来源；顶层字段仍然是左键默认值。左右键都匹配同一个 Weapon 条件，权重和条件只判断一次。

## 验证

服务端 Maven 测试通过：233 项，0 失败、0 错误、0 跳过。覆盖旧版单技能兼容、左右技能选择、独立间隔、右键弓蓄力、旧版长弓行为和技能类型传递。尚未在真实服务器中联机测试 MythicMobs 技能效果。
