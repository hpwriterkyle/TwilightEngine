# 前期选择流程指令

以下指令可由控制台或具有 `krskill.admin` 权限的管理员执行，目标玩家必须在线。

```text
krskill setmain 玩家名 主天赋技能ID
krskill setjob 玩家名 职业ID
```

也可使用：

```text
krskill set 玩家名 main 主天赋技能ID
krskill set 玩家名 job 职业ID
```

主天赋必须为 `mode: PASSIVE` 且 `passive-type: main`，玩家已学习或技能配置 `default: true` 才能装配。装配会替换当前主天赋，原技能保留已学习状态。
职业必须为已加载职业。管理员/控制台可设置非默认职业，无需额外给玩家 `krskill.job.<职业ID>` 权限；普通菜单的职业选择仍遵循默认和权限规则。
切换到新职业后选择其第一个主动技能，重复设置同一职业保留主动技能选择；职业技能冷却不会清空。
主天赋及职业被动在下一次被动刷新（一般1秒内）更新。MM 外部光环的到期移除仍由 MM 脚本处理。
示例：`krskill setjob Steve guardian`。

菜单/任务插件请使用控制台身份执行以上指令，将 `玩家名` 替换为该插件支持的玩家占位符。无需给普通玩家管理员权限。
玩家档案使用现有存储流程保存，NightCity 运行中的修改进入对应临时档案，隔离状态下拒绝执行。
