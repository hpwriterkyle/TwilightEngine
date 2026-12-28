var priority = 1000
var combatPower = 2.0
var attributeName = "流血伤害"
var attributeType = "ATTACK" 
var placeholder = "liuxue" // 占位符改为流血拼音
var bleedingVersions = {}
var attachmentStates = {}
var attachmentOperations = 0
var labelVersions = {}

function queueBuildExtraDamage(Attr, attacker, entity, damage, handle) {
    if (damage <= 0) return
    Attr.addDamage(attacker, damage, handle)
}

function onLoad(Attr) {
    Attr.setSkipFilter(true)
    Attr.setAsync(false)
    Utils.registerOtherAttribute("流血附着", 0.0, "bleed_application")
    Utils.registerOtherAttribute("额外流血附加", 1.0, "yn_extra_bleed_apply")
    Utils.registerOtherAttribute("异常积蓄加成", 5.0, "ycjxjc")
    Utils.registerOtherAttribute("异常积蓄上限", 3.0, "ycjxlimit")
    Utils.registerOtherAttribute("异常效果减免", 3.0, "yn_ailment_reduction")
    Utils.registerOtherAttribute("异常强度增加", 5.0, "ycqdzj")
    Utils.registerOtherAttribute("异常伤害加成", 5.0, "legend120_ailment_damage")
    Utils.registerOtherAttribute("会心几率", 1.0, "hxjl")
    Utils.registerOtherAttribute("会心抗性", 1.0, "hxkx")
    Utils.registerOtherAttribute("会心倍率", 3.0, "hxbl")
	// 注册流血相关的自定义属性
	Utils.registerOtherAttribute("全异常抗性", 1.0, "qyckx")
	Utils.registerOtherAttribute("流血条", 1.0, "xuetiao")
	Utils.registerOtherAttribute("流血系数", 1.0, "xuexs")
	Utils.registerOtherAttribute("流血冷却", 1.0, "xuelq")
	Utils.registerOtherAttribute("流血抗性", 1.0, "xuekx")
    Utils.registerOtherAttribute("流血伤害加成", 1.0, "qlxs") // 对应之前的强毒系数
    Utils.registerOtherAttribute("流血状态", 1.0, "bleeding")
    Utils.registerOtherAttribute("流血持续时间加成", 1.0, "bleedingduration")
    Utils.registerOtherAttribute("本次流血附着", 0.0, "skill_bleed_application")
    Utils.registerOtherAttribute("附着冷却缩减", 1.0, "ailment_cooldown_reduction")
    Utils.registerOtherAttribute("异常标签持续时间增加", 1.0, "ailment_tag_duration")
    Utils.registerOtherAttribute("流血标签", 0.0, "bleed_tag")
    return Attr
}

function applyBleedAttachment(Attr, attacker, entity, handle) {
    var applied = handle.getTempAttributeValue(attacker, "本次流血附着")
    if (applied <= 0) applied = handle.getTempAttributeValue(attacker, "流血附着")
    if (applied <= 0) applied = handle.getTempAttributeValue(attacker, "额外流血附加")
    if (applied <= 0) return false
    var now = java.lang.System.currentTimeMillis()
    var owner = attacker.getUniqueId().toString()
    var key = owner + ":" + entity.getUniqueId().toString()
    var state = attachmentStates[key]
    if (state == null) state = {value: 0, last: 0, cooldown: 0}
    if (now < state.cooldown) return false
    if (now - state.last > 10000) state.value = 0
    var resistance = Attr.getRandomValue(entity, "流血抗性", handle)
    if (resistance < 0) resistance = 0
    if (resistance > 60) resistance = 60
    state.value += applied * (1 + Attr.getRandomValue(attacker, "异常积蓄加成", handle) / 100) * (1 - resistance / 100)
    state.last = now
    var limit = Attr.getRandomValue(entity, "异常积蓄上限", handle)
    if (limit < 0) limit = 0
    if (limit > 50) limit = 50
    attachmentStates[key] = state
    attachmentOperations++
    if (attachmentOperations % 256 == 0) {
        for (var oldKey in attachmentStates) if (now - attachmentStates[oldKey].last > 30000 && now >= attachmentStates[oldKey].cooldown) delete attachmentStates[oldKey]
    }
    krSyncAttachment(entity, attacker, state, 500 * (1 + limit / 100), 0)
    if (state.value < 500 * (1 + limit / 100)) return false
    state.value = 0
    var reduction = Attr.getRandomValue(attacker, "附着冷却缩减", handle)
    if (reduction < 0) reduction = 0
    if (reduction > 70) reduction = 70
    state.cooldown = now + 6000 * (1 - reduction / 100)
    attachmentStates[key] = state
    var duration = 6000 * (1 + Attr.getRandomValue(attacker, "异常标签持续时间增加", handle) / 100)
    if (duration < 1000) duration = 1000
    if (duration > 30000) duration = 30000
    krSyncAttachment(entity, attacker, state, 500 * (1 + limit / 100), now + duration)
    var labelSource = "异常标签-流血-" + owner
    var labelVersion = (labelVersions[key] || 0) + 1
    labelVersions[key] = labelVersion
    var data = Utils.getAttrData(entity)
    AttributeAPI.takeSourceAttribute(data, labelSource)
    AttributeAPI.addSourceAttribute(data, labelSource, Arrays.asList("流血标签: 1"), true)
    AttributeAPI.runEntityTask(duration, labelSource, entity, false, function() {
        if (labelVersions[key] == labelVersion) AttributeAPI.takeSourceAttribute(Utils.getAttrData(entity), labelSource)
    })
    return true
}

function applyBleeding(Attr, attacker, entity, handle, tickDamage) {
    var data = Utils.getAttrData(entity)
    var key = attacker.getUniqueId() + ":" + entity.getUniqueId()
    var source = "异常状态-流血-" + attacker.getUniqueId()
    var version = (bleedingVersions[key] || 0) + 1
    bleedingVersions[key] = version
    var reduction = Attr.getRandomValue(entity, "异常效果减免", handle)
    if (reduction < 0) reduction = 0
    if (reduction > 35) reduction = 35
    var duration = (6000 + Attr.getRandomValue(attacker, "流血持续时间加成", handle)) * (1 - reduction / 100)
    if (duration < 2000) duration = 2000
    if (duration > 12000) duration = 12000
    AttributeAPI.takeSourceAttribute(data, source)
    AttributeAPI.addSourceAttribute(data, source, Arrays.asList("流血状态: 1"))
    AttributeAPI.addSourceAttribute(data, "异常光环-流血易伤", Arrays.asList("易伤: 1"), true)
    AttributeAPI.runEntityTask(duration, source, entity, false, function(){
        if (bleedingVersions[key] == version) {
            AttributeAPI.takeSourceAttribute(data, source)
            AttributeAPI.takeSourceAttribute(data, "异常光环-流血易伤")
        }
    })
    for (var i = 1; i * 1000 < duration; i++) {
        AttributeAPI.runEntityTask(1000 * i, "流血持续伤害-" + attacker.getUniqueId() + "-" + i, entity, false, function(){
            if (bleedingVersions[key] == version && Utils.getAttrData(entity).containsSource(source)) entity.damage(tickDamage)
        })
    }
}

function runAttack(Attr, attacker, entity, handle) {
	// 流血属性值作为每次命中的固定附加伤害，爆发冷却不影响直伤。
	var directDamage = Attr.getRandomValue(attacker, handle) * (1 - Attr.getRandomValue(entity, "全异常抗性", handle)/100)
	if(directDamage > 0) Attr.addDamage(attacker, directDamage, handle)

    if (!applyBleedAttachment(Attr, attacker, entity, handle)) return false
    var Data = Utils.getAttrData(entity)

    {
		// --- 触发流血效果 ---
		
		// 流血爆发只基于流血伤害属性，不再继承物理/魔法伤害。
		var baseDamage = Attr.getRandomValue(attacker, handle)
		var abnormalPower = 1 + Attr.getRandomValue(attacker, "异常强度增加", handle) / 100
        var damage = (baseDamage * 5) * (1 + Attr.getRandomValue(attacker, "流血伤害加成", handle) / 100) * abnormalPower
        var ailmentMultiplier = 1 + Attr.getRandomValue(attacker, "异常伤害加成", handle) / 100
        if (ailmentMultiplier < 0) ailmentMultiplier = 0
        damage *= ailmentMultiplier
		var huixin = Attr.chance(Attr.getRandomValue(attacker, "会心几率", handle) - Attr.getRandomValue(entity, "会心抗性", handle))
		if(huixin){
			entity.getWorld().playSound(entity.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.85, 1.1)
			damage = damage * (0.25 + Attr.getRandomValue(attacker, "会心倍率", handle) / 100)
		}
		if (damage < 0) damage = 0
		
		attacker.sendMessage("§7[§c流血§7] §b流血已触发，目标物理抗性降低！")
	    entity.sendMessage("§7[§c流血§7] §c你开始剧烈流血，且物理抗性降低！")
	    
        // 清除积累的流血条
        AttributeAPI.takeSourceAttribute(Data, attributeName)
        var dotDamage = damage * 0.5 * (1 + Attr.getRandomValue(attacker, "全局伤害加成", handle) / 100)
        var outgoingReduction = Attr.getRandomValue(attacker, "碎潮伤害削减", handle)
        if (outgoingReduction > 0) dotDamage *= Math.max(0, 1 - outgoingReduction / 100)
        applyBleeding(Attr, attacker, entity, handle, dotDamage)
        
        // 添加流血冷却（防止短时间内重复触发）
        queueBuildExtraDamage(Attr, attacker, entity, damage, handle)
		attacker.sendMessage("§7[§c流血§7] §b爆血造成伤害 §e"+damage.toFixed(0))
		
	}
    return false    
}

// KrSkill 可选可视化桥接：只同步真实积蓄，不参与伤害与异常结算。
var krHudWarned = false
function krSyncAttachment(entity, attacker, state, threshold, activeUntil) {
    try {
        var plugin = Java.type("org.bukkit.Bukkit").getPluginManager().getPlugin("KrSkill")
        if (plugin == null || !plugin.isEnabled() || plugin.combatHud() == null) return
        plugin.combatHud().attachment(entity, attacker, "bleed", state.value, threshold,
            state.last + 10000, state.cooldown, activeUntil || 0)
    } catch (error) {
        if (!krHudWarned) { print("[KrSkill HUD] 异常-流血.js: " + error); krHudWarned = true }
    }
}
