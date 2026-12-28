# KrSkill 1.9.1：关闭怒气机制及 V 槽修复

## 安装

1. 将 server/KrSkill-1.9.1.jar 替换服务端旧 KrSkill，将 client/krskillkeybind-1.9.1.jar 替换客户端旧版 Mod，重启两端。
2. 在 plugins/KrSkill/config.yml 已有的 jobs.rage 节中设置 enabled: false。示例见 examples/disable-rage.yml，只合并此字段，保留其他配置。
3. 已启动的服务器修改配置后执行 /krskill reload。重新打开 K 菜单，将普通技能装到 V；不再需要创建“未启用”占位技能。

## 修复

- 全局关闭怒气后，不加载默认怒气技能和怒气兑换目录，不显示怒气条目及兑换按钮，V 恢复普通技能槽用途。
- 服务端职业技能、技能宝石、镶嵌页、技能介绍和 HUD 使用统一的有效怒气按键判断；V 可以装配、显示和实际释放普通技能。
- 已保存的旧默认怒气绑定在加载当前职业时清除，过期宝石绑定不会覆盖界面中的新装配；原有普通 V 装配保留。
- 已保存的旧怒气宝石及辅助宝石/独特刻印数据保留，不显示也不占用有效镶嵌槽位。重新明确启用怒气后仍可恢复相关物品数据。
- 即使只是删除 ultimate.yml、删除其对应技能节点或设置技能 enabled: false，也不会使整个职业加载失败。没有任何有效默认/兑换怒气技能时，自动释放 V。
- 单个职业还可在 job.yml 设置 rage-enabled: false，或 rage-skill: none，关闭该职业怒气（包含兑换）。
- 仅删除默认 ultimate.yml 时，若该职业的 rage-gems.yml 仍有可用怒气技能，仍算启用了怒气系统。要完整关闭请使用 jobs.rage.enabled: false。
- 新默认配置关闭怒气。需要继续使用的服务器可明确设置 jobs.rage.enabled: true。其他职业、普攻替换、独特刻印与 TrMenu SHIFT+F 兼容功能保留。

## 验证

服务端 231 项回归测试通过，0 失败、0 错误、0 跳过；覆盖删除怒气文件、禁用技能节点、显式关闭、清理旧绑定、隐藏旧物品、普通技能/宝石绑定 V、HUD 显示、实际施法与装配存储。客户端 Gradle build 和 HUD/镶嵌布局检查通过。尚未进行真实 Minecraft 联机验收。
