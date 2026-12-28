# 精魂召唤迁移（MythicMobs 5.13.0 / Bukkit 1.21.1）

## 原因与修复

旧报错位于 `ActiveMob.setOwnerUUID()` 的狼分支：MythicMobs 引用了该服务器 API 中不存在的 `Attribute.MAX_HEALTH`。
KrSkill 直接生成 MythicMob 后，通过兼容层写入 owner UUID、主人缓存、parent UUID、父系缓存和 MythicMobs 的实体持久化标记。
狼等可驯服实体同时绑定 Bukkit 主人；绑定时保留配置的最大生命值基础值和当前血量。
兼容层不调用出错的 `setOwnerUUID()`，也不修改 MythicMobs JAR。

每名玩家每个召唤技能保持单只召唤物。死亡或实体消失后按 `summon.respawn-seconds` 重召，默认 10 秒。
卸下天赋、玩家退出、插件关闭和 KrSkill 重载均清理受管理的召唤物及重召任务。
owner/parent 关联使脚本可以定位玩家；它本身不复制 AttributePlus 属性，也不改写现有伤害脚本。

## KrSkill 技能配置

以下是合并到原技能节点的字段，不是完整技能文件。保留原有 display、lore、soul-cost 等字段。

`plugins/KrSkill/Skills/五域宝库/极夜霜星.yml`：

```yaml
skills:
  霜狼契约:
    mode: PASSIVE
    passive-type: soul
    mythic-skill: ''
    summon:
      mob: 五域精魂_霜狼
      respawn-seconds: 10
```

`plugins/KrSkill/Skills/五域宝库/虚界断誓.yml`：

```yaml
skills:
  虚界逐影灵:
    mode: PASSIVE
    passive-type: soul
    mythic-skill: ''
    summon:
      mob: 五域精魂_逐影灵
      respawn-seconds: 10
```

停止这两个技能原来调用的“维持 → 召唤”链。仅增加 `summon` 而继续执行旧召唤链会产生额外实体。

## MythicMobs 配置

检查 `plugins/MythicMobs/Mobs/008五域宝库/精魂召唤物.yml` 和
`plugins/MythicMobs/Skills/五域宝库/精魂技能.yml` 中这两只召唤物的专用逻辑：

- 移除刷新存在、检查租约和 `remove{delay=400}` 等旧租约/20 秒移除逻辑。
- 停止旧维持、召唤技能的调用；若节点被其他实体引用，保留节点，只移除这两个精魂的调用。
- 保留模型、AI、攻击和以 `@owner` 为来源的现有伤害计算。
- 避免再对这两只狼调用 MythicMobs 原生 `setowner`，否则仍可能触发原有 API 错误。

本次工作区没有上述服务器配置文件，因此未直接修改它们。替换 JAR 前备份配置；停服替换 KrSkill JAR 后启动服务器。
旧版本已经遗留的实体不在新服务的记录中，需要另外清理对应旧召唤物。

## 上服验证

装配后确认只生成一只，能够跟随主人、选取主人的战斗目标，并按现有脚本造成伤害。
杀死召唤物后等待配置间隔，确认只重召一只；卸下天赋及玩家退出后确认实体消失。
分别使用两个玩家检查召唤物不会关联到其他玩家。
检查原始最大血量和受伤后血量不会因绑定/周期检查发生变化。

编译和独立兼容验证已通过；实际服务器 AI、模型与伤害脚本尚需按以上步骤验证。
