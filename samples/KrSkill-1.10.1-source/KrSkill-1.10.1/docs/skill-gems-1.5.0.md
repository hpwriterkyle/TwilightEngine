# KrSkill 1.5.0 技能宝石

同时更新 KrSkill 1.5.0、krskillkeybind 1.5.0、KrDamageAP 1.0.3。运行环境沿用 Minecraft 1.21.1、Java 21、MythicMobs 5.13、AttributePlus 3.3.3.5；SX-Item 桥接按本机 4.5.10 API 实现。

## 配置与迁移

先备份 player-data-v2.yml、职业配置和玩家背包数据。默认 active／ultimate 及其等级、按键保留，每个技能初始化两个空辅助槽；技能点数据保留但生产环境职业升级入口统一使用技能宝石。原学习、武器、刻印保留。

1. 将 examples/gems/gems.yml 放入 plugins/KrSkill/job/<职业ID>/gems.yml。每项包含现有职业技能参数，以及 gem-level（最低兑换等级）、sx-item（SX-Item 模板 ID）。每级最多四项。不要把兑换技能同时添加进 active.yml。
2. 将 examples/gems/sx-item.yml 安装到 SX-Item 的 Item 目录。随机 lore 使用服务器 AP 能识别的名称；示例模板关闭自动 Update，避免 SX-Item 重建物品、重掷词条或覆盖等级说明。
3. 将 examples/mythicmobs/KrSkill-Gems.yml 安装到 MythicMobs 的 Items 目录，将 examples/gems/mythic-skills.yml 安装到 Skills 目录。示例伤害属性名也须匹配服务器 AP 配置。
4. config.yml 的 gems.materials 配置等级到 MM 物品 ID，gems.expansions 配置 3／4／5 槽材料 ID。ID 不得重复。现有配置文件可添加发布包中的 gems 配置段；最高等级沿用 jobs.leveling.max-level（默认 10）。

辅助物品无需注册：去除颜色格式后的任意一行 lore 包含“辅助宝石”即可；其属性 lore 由 AP 解析。允许相同辅助重复镶嵌。

## 操作

K 或 /krskill 进入职业界面，选职业后进入兑换页。兑换按最低等级分行，每行最多四项并居中；滚轮及滚动条查看更多等级。无合格宝石时图标变暗。底部切换所用宝石等级，点击技能直接兑换，另有兑换按钮。每次消耗一颗，结果等级等于宝石等级。

技能镶嵌页列出默认技能和已装入的兑换技能。背包按钮覆盖右侧介绍栏，左键选择实际背包材料；选择下方按键后点击“装入背包技能”装配 SX 技能。每职业最多装入七件兑换技能，每个实例最多绑定一个按键；默认技能保留现有按键规则。

选中高等级宝石或扩容材料后，右键左侧技能行使用；右键右侧背包中的技能也能升级、扩容。升级直接达到材料等级，保留随机词条及辅助；扩容直接设为材料对应槽数，允许 2→5，不能降级。未选材料时右键兑换技能取回本体，默认技能本体不可取出。

选中辅助物品后点击空辅助槽镶嵌；未选材料时右键辅助槽取回。背包满时拒绝兑换或取回。兑换技能可交易，但必须匹配当前职业才能装配。

无模组客户端使用分页箱子菜单，底部玩家背包用作材料选择区；左键选材料，右键技能操作，顶部切换兑换／镶嵌。底部按钮切换等级、页码与按键。

## 属性语义

装入的 SX 技能本体作为独立 AP 属性源对玩家全局生效；取出、切职业、切 KrRogue 档案时同步撤销。辅助物品不注册玩家属性源，只在对应技能施法时保存 lore 快照，通过 MM 的 kr_gem_cast 变量传入 KrDamageAP。

KrDamageAP 创建独立 AP 属性副本，剔除 basic=false 所排除的玩家基础伤害后加入辅助属性，再应用 bam／baml／al。辅助提供的伤害不会被 basic=false 再次清零。直接 caster.ap/ap3 引用读取独立副本，外部 PAPI 保留全局语义。已有 temp_0…temp_9 在释放时按技能等级和玩家属性求值。

延迟、多段、投射物及 MM 子技能需要保留原 SkillMetadata 变量；不要手工清除 kr_gem_cast。通过现有重复施法机制重放会继承辅助快照；独立 proc 使用新上下文。默认快照期限沿用 mechanisms.context-lifetime-ticks（默认 1200 tick），过期或切档不再提供辅助加成。

## 验证边界

自动测试覆盖兑换失败不扣材料、直接跨级升级、扩容不降级、背包满、默认技能不可取出、职业限制、绑定替换与数据保存，以及独立属性合并的基础值隔离。

正式服启用前联机检查不同 GUI 缩放、SX 随机物品、AP 自定义属性和百分比、延迟／投射物变量继承、交易及 KrRogue 进出。离线构建无法替代 MythicMobs／AttributePlus／SX-Item 的完整运行时验收。
