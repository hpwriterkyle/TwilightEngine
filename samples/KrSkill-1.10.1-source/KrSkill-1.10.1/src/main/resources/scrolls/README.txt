KrSkill 技能学习卷轴配置

每张卷轴一个文件：scrolls/<卷轴ID>.yml
任务文件放在同名目录：scrolls/<卷轴ID>/<排序-任务ID>.yml
文件名按字母/数字排序，任务节点会自动按蛇形 S 路线显示，可无限增加。

卷轴文件示例：
id: lower-sword
display: '&c下级剑术卷轴'
icon: IRON_SWORD
required-level: 0

任务文件字段：
id: basic-slash
display: '&f基础斩击'
skill: SwordSlash
type: LEVEL # KILL_BOSS / ITEM / COINS / LEVEL
amount: 5

KILL_BOSS 额外字段：target: MythicMob内部名
ITEM 额外字段：material: IRON_INGOT，name: '&f精炼铁锭'（名称留空则不检测名称）
COINS 需要 Vault 经济插件；LEVEL 使用玩家原版等级。

玩家指令：/krskill scroll [卷轴ID]
不同卷轴的任务可同时接取；同一卷轴必须按顺序完成前置节点。
