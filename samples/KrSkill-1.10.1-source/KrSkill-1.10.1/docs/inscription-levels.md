# 刻印等级与升级材料

`skills` 中的 `PASSIVE` 技能可以使用 `level` 和 `damage` 参数：

```yaml
炽焰弹:
  mode: PASSIVE
  mythic-skill: 元素刻印_炽焰弹
  level: 1
  damage: '90+level*5'
  damage1: '40+level*2'
  passive-trigger: ATTACK
```

释放 MythicMobs 技能时，插件会注入 `temp_0`、`temp_1` 等变量。`damage` 与 `damage0` 等价，最多支持 `damage0` 到 `damage9`。公式支持数字、`level`、`+ - * /`、括号和已有的 `%占位符%`。

全局升级规则写在 `config.yml` 的 `inscriptions.leveling`：

```yaml
inscriptions:
  leveling:
    max-level: 10
    tiers:
      1-5:
        mythic-item: 刻印残片I
        formula: '10*level'
      6-10:
        mythic-item: 刻印残片II
        formula: '10*level'
```

刻印种类和种类上限可以单独配置。技能中的 `inscription-type` 是自定义种类；没有填写时沿用 `passive-type`。例如：

```yaml
skills:
  终极刻印:
    mode: PASSIVE
    passive-type: ultimate
    inscription-type: ultimate

inscriptions:
  type-limits:
    ultimate: 1
```

装配时会检查同种类已装配数量，超过上限会拒绝装配。配置改小后，已经存在的超限刻印会在运行时全部失效，打开界面仍会显示种类和上限，方便清理。

区间使用刻印的当前等级计算升级消耗；材料通过 MythicMobs 物品 ID 匹配背包内物品，成功升级后会消耗对应数量并保存玩家等级。客户端技能界面会显示当前等级、上限、材料和“升级”按钮。
