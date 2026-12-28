将 gems.yml 放入 plugins/KrSkill/job/<职业ID>/gems.yml（普通技能兑换）。
将 rage-gems.yml 放入同一职业目录（独立的怒气技能兑换页）。
两种技能使用相同的 MM 等级宝石、SX-Item 本体、辅助槽与升级规则。
怒气技能仅能装入怒气按键，按 rage-cost 消耗怒气。
MM 物品 ID 在 config.yml 的 gems.materials / gems.expansions 配置。
SX-Item 模板须安装在 SX-Item 中；技能本体 lore 由 AttributePlus 解析。
辅助宝石无需注册，只要 lore 含“辅助宝石”，每件物品占一个槽；辅助属性只在本技能 KrDamageAP 中应用。
客户端 1.7.0 的职业、刻印、技能兑换、怒气兑换和镶嵌共用一个窗口。
