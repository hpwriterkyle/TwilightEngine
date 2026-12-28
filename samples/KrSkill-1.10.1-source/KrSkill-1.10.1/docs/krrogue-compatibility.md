# KrRogue 兼容（KrSkill 1.3.1）

适配 D:/MCCodex/1.21.1/KrRogue 中的 KrRogue 2.3.0。插件实际名称为 KrRogue。

KrSkill 注册 cn.kr.rogue.api 的 RunSkillHook、QueDPIsolationHook、ProfessionHook。职业列表及选择沿用 KrRogue 配套适配实现；入场只导出职业 ID、主动技能选择和职业按键，保留显式清空的职业按键。不带入局外已学技能、装备技能绑定、被动装备、卷轴进度、技能点或技能升级等级。

局内技能、职业进度与冷却由 KrRogue 实例状态保存，局外 player-data-v2.yml 独立保存。同实例重复加载保留当前修改，不同实例同时加载会拒绝。进入隔离时清理被动、召唤物与待执行施法，退出时移除局内档案。

隔离仅识别 krrogue-isolated 元数据及 krrogue:isolated 持久标记。已移除 NightCity 服务注册、编译依赖、softdepend、旧菜单物品拦截及 ncreload 命令别名。

使用 /krskill reload、/krskill hotreload 或 /krskill roguereload 重载并重连。重复重连各接口只保留一个 KrSkill 提供者。未启用 KrRogue 时跳过注册。

Java 21 构建：mvn test package。pom.xml 的 krrogue.jar 默认指向本机 KrRogue-2.3.0.jar，可用 -Dkrrogue.jar=绝对路径 覆盖；KrRogue API 不打包进 KrSkill JAR。

实服验收：启动后执行 /krg admin validate，确认职业列表和选择；入场检查局内职业、装备技能与施法；退出确认局外档案恢复；断线重连与同实例恢复确认局内进度。自动测试不代替实服副本及客户端联调。
