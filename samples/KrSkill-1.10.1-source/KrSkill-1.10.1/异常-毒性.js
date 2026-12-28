var priority = 1000
var combatPower = 2.0
var attributeName = "中毒伤害"
var attributeType = "ATTACK" 
var placeholder = "duxin"
var poisonedVersions = {}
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
    Utils.registerOtherAttribute("中毒附着", 0.0, "poison_application")
    Utils.registerOtherAttribute("额外中毒附加", 1.0, "yn_extra_poison_apply")
    Utils.registerOtherAttribute("全异常抗性", 1.0, "qyckx")
    Utils.registerOtherAttribute("异常积蓄加成", 5.0, "ycjxjc")
    Utils.registerOtherAttribute("异常积蓄上限", 3.0, "ycjxlimit")
    Utils.registerOtherAttribute("异常效果减免", 3.0, "yn_ailment_reduction")
    Utils.registerOtherAttribute("异常强度增加", 5.0, "ycqdzj")
    Utils.registerOtherAttribute("异常伤害加成", 5.0, "legend120_ailment_damage")
    Utils.registerOtherAttribute("会心几率", 1.0, "hxjl")
    Utils.registerOtherAttribute("会心抗性", 1.0, "hxkx")
    Utils.registerOtherAttribute("会心倍率", 3.0, "hxbl")
    Utils.registerOtherAttribute("中毒截止时间", 0.0, "unique_poison_until")
	Utils.registerOtherAttribute("中毒条", 1.0, "zdt")
	Utils.registerOtherAttribute("中毒系数", 1.0, "zdxs")
	Utils.registerOtherAttribute("中毒冷却", 1.0, "zdlq")
	Utils.registerOtherAttribute("中毒抗性", 1.0, "zdkx")
	Utils.registerOtherAttribute("毒素伤害加成", 1.0, "qdxs")
	Utils.registerOtherAttribute("中毒状态", 1.0, "poisoned")
	Utils.registerOtherAttribute("中毒持续时间加成", 1.0, "poisonedduration")
    Utils.registerOtherAttribute("本次中毒附着", 0.0, "skill_poison_application")
    Utils.registerOtherAttribute("附着冷却缩减", 1.0, "ailment_cooldown_reduction")
    Utils.registerOtherAttribute("异常标签持续时间增加", 1.0, "ailment_tag_duration")
    Utils.registerOtherAttribute("中毒标签", 0.0, "poison_tag")
    return Attr
}

function applyPoisonAttachment(Attr, attacker, entity, handle) {
    var applied = handle.getTempAttributeValue(attacker, "本次中毒附着")
    if (applied <= 0) applied = handle.getTempAttributeValue(attacker, "中毒附着")
    if (applied <= 0) applied = handle.getTempAttributeValue(attacker, "额外中毒附加")
    if (applied <= 0) return false
    var now = java.lang.System.currentTimeMillis()
    var owner = attacker.getUniqueId().toString()
    var key = owner + ":" + entity.getUniqueId().toString()
    var state = attachmentStates[key]
    if (state == null) state = {value: 0, last: 0, cooldown: 0}
    if (now < state.cooldown) return false
    if (now - state.last > 10000) state.value = 0
    var resistance = Attr.getRandomValue(entity, "中毒抗性", handle)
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
    state.cooldown = now + 7000 * (1 - reduction / 100)
    attachmentStates[key] = state
    var duration = 8000 * (1 + Attr.getRandomValue(attacker, "异常标签持续时间增加", handle) / 100)
    if (duration < 1000) duration = 1000
    if (duration > 30000) duration = 30000
    krSyncAttachment(entity, attacker, state, 500 * (1 + limit / 100), now + duration)
    var labelSource = "异常标签-中毒-" + owner
    var labelVersion = (labelVersions[key] || 0) + 1
    labelVersions[key] = labelVersion
    var data = Utils.getAttrData(entity)
    AttributeAPI.takeSourceAttribute(data, labelSource)
    AttributeAPI.addSourceAttribute(data, labelSource, Arrays.asList("中毒标签: 1"), true)
    AttributeAPI.runEntityTask(duration, labelSource, entity, false, function() {
        if (labelVersions[key] == labelVersion) AttributeAPI.takeSourceAttribute(Utils.getAttrData(entity), labelSource)
    })
    return true
}

function applyPoisoned(Attr, attacker, entity, handle) {
	var data = Utils.getAttrData(entity)
    var key = attacker.getUniqueId() + ":" + entity.getUniqueId()
    var source = "异常状态-中毒-" + attacker.getUniqueId()
	var version = (poisonedVersions[key] || 0) + 1
	poisonedVersions[key] = version
	var reduction = Attr.getRandomValue(entity, "异常效果减免", handle)
	if (reduction < 0) reduction = 0
	if (reduction > 35) reduction = 35
	var duration = (5000 + Attr.getRandomValue(attacker, "中毒持续时间加成", handle)) * (1 - reduction / 100)
	if (duration < 2000) duration = 2000
	if (duration > 10000) duration = 10000
    AttributeAPI.takeSourceAttribute(data, source)
    AttributeAPI.addSourceAttribute(data, source, Arrays.asList("中毒状态: 1", "中毒截止时间: " + (java.lang.System.currentTimeMillis() + duration)))
    AttributeAPI.addSourceAttribute(data, "异常状态-中毒减伤", Arrays.asList("伤害加成: -10"), true)
    AttributeAPI.runEntityTask(duration, source, entity, false, function(){
        if (poisonedVersions[key] == version) {
            AttributeAPI.takeSourceAttribute(data, source)
            AttributeAPI.takeSourceAttribute(data, "异常状态-中毒减伤")
        }
	})
}

function runAttack(Attr, attacker, entity, handle) {
	// 中毒属性值作为每次命中的固定附加伤害，爆发冷却不影响直伤。
	var directDamage = Attr.getRandomValue(attacker, handle) * (1 - Attr.getRandomValue(entity, "全异常抗性", handle)/100)
	if(directDamage > 0) Attr.addDamage(attacker, directDamage, handle)

    if (!applyPoisonAttachment(Attr, attacker, entity, handle)) return false
    var Data = Utils.getAttrData(entity)

    {
		var abnormalPower = 1 + Attr.getRandomValue(attacker, "异常强度增加", handle) / 100
		// 中毒爆发只基于中毒伤害属性，不再继承物理/魔法伤害。
		var damage = (Attr.getRandomValue(attacker, handle) * 2)*(1+Attr.getRandomValue(attacker, "毒素伤害加成", handle)/100) * abnormalPower
        var ailmentMultiplier = 1 + Attr.getRandomValue(attacker, "异常伤害加成", handle) / 100
        if (ailmentMultiplier < 0) ailmentMultiplier = 0
        damage *= ailmentMultiplier
		var huixin = Attr.chance(Attr.getRandomValue(attacker, "会心几率", handle) - Attr.getRandomValue(entity, "会心抗性", handle))
		if(huixin){
			entity.getWorld().playSound(entity.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.85, 1.1)
			damage = damage * (0.65 + Attr.getRandomValue(attacker, "会心倍率", handle) / 100)
		}
		if (damage < 0) damage = 0
		attacker.sendMessage("§7[§c毒素§7] §b毒素已触发")
	    entity.sendMessage("§7[§c毒素§7] §c你已中毒")
        AttributeAPI.takeSourceAttribute(Data, attributeName)
        applyPoisoned(Attr, attacker, entity, handle)
        queueBuildExtraDamage(Attr, attacker, entity, damage, handle)
		attacker.sendMessage("§7[§c毒素§7] §b造成毒素伤害§e"+damage.toFixed(0))
        var burnKey = attacker.getUniqueId() + ":" + entity.getUniqueId()
        var poisonVersion = poisonedVersions[burnKey]
        var dotDamage = damage * (1 + Attr.getRandomValue(attacker, "全局伤害加成", handle) / 100)
        var outgoingReduction = Attr.getRandomValue(attacker, "碎潮伤害削减", handle)
        if (outgoingReduction > 0) dotDamage *= Math.max(0, 1 - outgoingReduction / 100)
        for (var i = 1; i <= 4; i++) {
            AttributeAPI.runEntityTask(1000 * i, "中毒伤害-" + attacker.getUniqueId() + "-" + i, entity, false, function(){
                if (poisonedVersions[burnKey] == poisonVersion && Utils.getAttrData(entity).containsSource("异常状态-中毒-" + attacker.getUniqueId())) {
                    entity.damage(dotDamage)
                    attacker.sendMessage("§7[§c毒素§7] §b造成毒素伤害§e" + dotDamage.toFixed(0))
                }
            })
        }
	}
    return false    
}

// KrSkill 可选可视化桥接：只同步真实积蓄，不参与伤害与异常结算。
var krHudWarned = false
function krSyncAttachment(entity, attacker, state, threshold, activeUntil) {
    try {
        var plugin = Java.type("org.bukkit.Bukkit").getPluginManager().getPlugin("KrSkill")
        if (plugin == null || !plugin.isEnabled() || plugin.combatHud() == null) return
        plugin.combatHud().attachment(entity, attacker, "poison", state.value, threshold,
            state.last + 10000, state.cooldown, activeUntil || 0)
    } catch (error) {
        if (!krHudWarned) { print("[KrSkill HUD] 异常-毒性.js: " + error); krHudWarned = true }
    }
}
