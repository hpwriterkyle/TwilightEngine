var priority = 1000
var combatPower = 2.5
var attributeName = "以太伤害"
var attributeType = "ATTACK" 
var placeholder = "xkfs"
var corrodedVersions = {}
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
    Utils.registerOtherAttribute("以太附着", 0.0, "aether_application")
    Utils.registerOtherAttribute("额外以太附加", 1.0, "yn_extra_aether_apply")
    Utils.registerOtherAttribute("全异常抗性", 1.0, "qyckx")
    Utils.registerOtherAttribute("以太抗性", 3.0, "yn_aether_resist")
    Utils.registerOtherAttribute("异常积蓄加成", 5.0, "ycjxjc")
    Utils.registerOtherAttribute("异常积蓄上限", 3.0, "ycjxlimit")
    Utils.registerOtherAttribute("异常效果减免", 3.0, "yn_ailment_reduction")
    Utils.registerOtherAttribute("异常强度增加", 5.0, "ycqdzj")
    Utils.registerOtherAttribute("异常伤害加成", 5.0, "legend120_ailment_damage")
    Utils.registerOtherAttribute("魔力当前", 0.0, "mlnow")
    Utils.registerOtherAttribute("会心几率", 1.0, "hxjl")
    Utils.registerOtherAttribute("会心抗性", 1.0, "hxkx")
    Utils.registerOtherAttribute("会心倍率", 3.0, "hxbl")
	// 注册以太相关的自定义属性
	Utils.registerOtherAttribute("以太裂隙", 1.0, "ytlx")   // 层数
    Utils.registerOtherAttribute("以太伤害加成", 1.0, "ytshjc")   // 影响最终爆发的伤害倍率
    Utils.registerOtherAttribute("以太状态", 1.0, "aetherstate")
    Utils.registerOtherAttribute("本次以太附着", 0.0, "skill_aether_application")
    Utils.registerOtherAttribute("附着冷却缩减", 1.0, "ailment_cooldown_reduction")
    Utils.registerOtherAttribute("异常标签持续时间增加", 1.0, "ailment_tag_duration")
    Utils.registerOtherAttribute("以太标签", 0.0, "aether_tag")
    return Attr
}

function applyAetherAttachment(Attr, attacker, entity, handle) {
    var applied = handle.getTempAttributeValue(attacker, "本次以太附着")
    if (applied <= 0) applied = handle.getTempAttributeValue(attacker, "以太附着")
    if (applied <= 0) applied = handle.getTempAttributeValue(attacker, "额外以太附加")
    if (applied <= 0) return false
    var now = java.lang.System.currentTimeMillis()
    var owner = attacker.getUniqueId().toString()
    var key = owner + ":" + entity.getUniqueId().toString()
    var state = attachmentStates[key]
    if (state == null) state = {value: 0, last: 0, cooldown: 0}
    if (now < state.cooldown) return false
    if (now - state.last > 10000) state.value = 0
    var resistance = Attr.getRandomValue(entity, "以太抗性", handle)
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
    var duration = 6000 * (1 + Attr.getRandomValue(attacker, "异常标签持续时间增加", handle) / 100)
    if (duration < 1000) duration = 1000
    if (duration > 30000) duration = 30000
    krSyncAttachment(entity, attacker, state, 500 * (1 + limit / 100), now + duration)
    var labelSource = "异常标签-以太-" + owner
    var labelVersion = (labelVersions[key] || 0) + 1
    labelVersions[key] = labelVersion
    var data = Utils.getAttrData(entity)
    AttributeAPI.takeSourceAttribute(data, labelSource)
    AttributeAPI.addSourceAttribute(data, labelSource, Arrays.asList("以太标签: 1"), true)
    AttributeAPI.runEntityTask(duration, labelSource, entity, false, function() {
        if (labelVersions[key] == labelVersion) AttributeAPI.takeSourceAttribute(Utils.getAttrData(entity), labelSource)
    })
    return true
}

function applyAether(Attr, attacker, entity, handle) {
    var data = Utils.getAttrData(entity)
    var key = entity.getUniqueId().toString()
    var version = (corrodedVersions[key] || 0) + 1
    corrodedVersions[key] = version
    AttributeAPI.takeSourceAttribute(data, "异常状态-以太")
    AttributeAPI.addSourceAttribute(data, "异常状态-以太", Arrays.asList("以太状态: 1", "移速加成: -25"), true)
    var reduction = Attr.getRandomValue(entity, "异常效果减免", handle)
    if (reduction < 0) reduction = 0
    if (reduction > 35) reduction = 35
    var duration = 5000 * (1 - reduction / 100)
    AttributeAPI.runEntityTask(duration, "异常状态-以太", entity, false, function(){
        if (corrodedVersions[key] == version) AttributeAPI.takeSourceAttribute(data, "异常状态-以太")
    })
}

function runAttack(Attr, attacker, entity, handle) {
	// 以太属性值作为每次命中的固定附加伤害，爆发冷却不影响直伤。
	var directDamage = Attr.getRandomValue(attacker, handle) * (1 - Attr.getRandomValue(entity, "全异常抗性", handle)/100)
	if(directDamage > 0) Attr.addDamage(attacker, directDamage, handle)

    if (!applyAetherAttachment(Attr, attacker, entity, handle)) return false
    var Data = Utils.getAttrData(entity)

    {
		// --- 触发流血效果 ---
		
		// 以太爆发只基于以太伤害属性，不再继承物理/魔法伤害。
		var baseDamage = Attr.getRandomValue(attacker, handle)
		var abnormalPower = 1 + Attr.getRandomValue(attacker, "异常强度增加", handle) / 100
		var damage = (baseDamage * 2.5) * (1 + Attr.getRandomValue(attacker, "以太伤害加成", handle) / 100) * abnormalPower
        var ailmentMultiplier = 1 + Attr.getRandomValue(attacker, "异常伤害加成", handle) / 100
        if (ailmentMultiplier < 0) ailmentMultiplier = 0
        damage *= ailmentMultiplier
		var huixin = Attr.chance(Attr.getRandomValue(attacker, "会心几率", handle) - Attr.getRandomValue(entity, "会心抗性", handle))
		if(huixin){
			entity.getWorld().playSound(entity.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.85, 1.1)
			damage = damage * (0.25 + Attr.getRandomValue(attacker, "会心倍率", handle) / 100)
		}
		if (damage < 0) damage = 0
		
		attacker.sendMessage("§7[§d以太§7] §b以太溢出已触发，目标魔力被汲取！")
	    entity.sendMessage("§7[§d以太§7] §b你的魔力溢出，移动速度降低！")
	    
        // 清除积累的流血条
        AttributeAPI.takeSourceAttribute(Data, attributeName)
        applyAether(Attr, attacker, entity, handle)
        
        var targetMana = Attr.getRandomValue(entity, "魔力当前", handle)
        if (targetMana < 0) targetMana = 0
		var stolenMana = targetMana
        if (stolenMana > 10) stolenMana = 10
        AttributeAPI.addSourceAttribute(Data, "永夜-魔力当前", Arrays.asList("魔力当前: " + (targetMana - stolenMana).toFixed(2)), true)
        queueBuildExtraDamage(Attr, attacker, entity, damage, handle)
		attacker.sendMessage("§7[§d以太§7] §b以太溢出造成伤害 §e"+damage.toFixed(0))
		
	}
    return false    
}

// KrSkill 可选可视化桥接：只同步真实积蓄，不参与伤害与异常结算。
var krHudWarned = false
function krSyncAttachment(entity, attacker, state, threshold, activeUntil) {
    try {
        var plugin = Java.type("org.bukkit.Bukkit").getPluginManager().getPlugin("KrSkill")
        if (plugin == null || !plugin.isEnabled() || plugin.combatHud() == null) return
        plugin.combatHud().attachment(entity, attacker, "aether", state.value, threshold,
            state.last + 10000, state.cooldown, activeUntil || 0)
    } catch (error) {
        if (!krHudWarned) { print("[KrSkill HUD] 异常-以太.js: " + error); krHudWarned = true }
    }
}
