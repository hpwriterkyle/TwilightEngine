var priority = 14
var combatPower = 2.0
var attributeName = "闪电伤害"
var attributeType = "ATTACK" 
var placeholder = "lyszh"
var attachmentStates = {}
var attachmentOperations = 0
var labelVersions = {}
var shockedVersions = {}

function queueBuildExtraDamage(Attr, attacker, entity, damage, handle) {
    if (damage <= 0) return
    Attr.addDamage(attacker, damage, handle)
}

function onLoad(Attr) {
    Attr.setSkipFilter(true)
    Attr.setAsync(false)
    Utils.registerOtherAttribute("元素伤害", 1.0, "ysjt")
    Utils.registerOtherAttribute("元素强度增加", 3.0, "ysqdzj")
    Utils.registerOtherAttribute("闪电附着", 0.0, "lightning_application")
    Utils.registerOtherAttribute("额外闪电附加", 1.0, "yn_extra_lightning_apply")
    Utils.registerOtherAttribute("异常积蓄加成", 5.0, "ycjxjc")
    Utils.registerOtherAttribute("闪电异常抗性", 3.0, "yn_lightning_resist")
    Utils.registerOtherAttribute("异常积蓄上限", 3.0, "ycjxlimit")
    Utils.registerOtherAttribute("异常效果减免", 3.0, "yn_ailment_reduction")
    Utils.registerOtherAttribute("异常伤害加成", 5.0, "legend120_ailment_damage")
    Utils.registerOtherAttribute("受到伤害增加", 1.0, "sdshzj")
    Utils.registerOtherAttribute("会心几率", 1.0, "hxjl")
    Utils.registerOtherAttribute("会心抗性", 1.0, "hxkx")
    Utils.registerOtherAttribute("会心倍率", 3.0, "hxbl")
    // 仅保留基础属性注册
    Utils.registerOtherAttribute("雷元素精通", 1.0, "lysjt")
    Utils.registerOtherAttribute("雷元素抗性", 1.0, "lyskx")
    Utils.registerOtherAttribute("雷元素附着", 1.0, "lysfz")
    Utils.registerOtherAttribute("本次闪电附着", 0.0, "skill_lightning_application")
    Utils.registerOtherAttribute("附着冷却缩减", 1.0, "ailment_cooldown_reduction")
    Utils.registerOtherAttribute("异常标签持续时间增加", 1.0, "ailment_tag_duration")
    Utils.registerOtherAttribute("感电标签", 0.0, "lightning_tag")
    Utils.registerOtherAttribute("雷元素伤害附加", 1.0, "lysshfj")
    Utils.registerOtherAttribute("感电状态", 1.0, "shocked")
    Utils.registerOtherAttribute("感电易伤", 1.0, "shockvulnerable")
    Utils.registerOtherAttribute("闪电伤害加成", 1.0, "lyshjc")
    Utils.registerOtherAttribute("闪电积蓄伤害", 1.0, "lyjxsh")
    Utils.registerOtherAttribute("闪电积累加成", 1.0, "lyjl")
    return Attr
}

function applyLightningAttachment(Attr, attacker, entity, handle) {
    var applied = handle.getTempAttributeValue(attacker, "本次闪电附着")
    if (applied <= 0) applied = handle.getTempAttributeValue(attacker, "闪电附着")
    if (applied <= 0) applied = handle.getTempAttributeValue(attacker, "额外闪电附加")
    if (applied <= 0) return false
    var now = java.lang.System.currentTimeMillis()
    var owner = attacker.getUniqueId().toString()
    var key = owner + ":" + entity.getUniqueId().toString()
    var state = attachmentStates[key]
    if (state == null) state = {value: 0, last: 0, cooldown: 0}
    if (now < state.cooldown) return false
    if (now - state.last > 10000) state.value = 0
    var resistance = Attr.getRandomValue(entity, "闪电异常抗性", handle)
    if (resistance < 0) resistance = 0
    if (resistance > 60) resistance = 60
    var buildup = Attr.getRandomValue(attacker, "异常积蓄加成", handle) + Attr.getRandomValue(attacker, "闪电积累加成", handle)
    state.value += applied * (1 + buildup / 100) * (1 - resistance / 100)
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
    state.cooldown = now + 5000 * (1 - reduction / 100)
    attachmentStates[key] = state
    var duration = 5000 * (1 + Attr.getRandomValue(attacker, "异常标签持续时间增加", handle) / 100)
    if (duration < 1000) duration = 1000
    if (duration > 30000) duration = 30000
    krSyncAttachment(entity, attacker, state, 500 * (1 + limit / 100), now + duration)
    var labelSource = "异常标签-感电-" + owner
    var labelVersion = (labelVersions[key] || 0) + 1
    labelVersions[key] = labelVersion
    var data = Utils.getAttrData(entity)
    AttributeAPI.takeSourceAttribute(data, labelSource)
    AttributeAPI.addSourceAttribute(data, labelSource, Arrays.asList("感电标签: 1"), true)
    AttributeAPI.runEntityTask(duration, labelSource, entity, false, function() {
        if (labelVersions[key] == labelVersion) AttributeAPI.takeSourceAttribute(Utils.getAttrData(entity), labelSource)
    })
    return true
}

function applyShocked(Attr, attacker, entity, handle) {
    var data = Utils.getAttrData(entity)
    var key = entity.getUniqueId().toString()
    var version = (shockedVersions[key] || 0) + 1
    shockedVersions[key] = version
    AttributeAPI.takeSourceAttribute(data, "元素状态-感电")
    var vulnerable = 15 + Attr.getRandomValue(attacker, "感电易伤", handle)
    AttributeAPI.addSourceAttribute(data, "元素状态-感电", Arrays.asList("感电状态: 1", "受到伤害增加: " + vulnerable.toFixed(2)), true)
    var reduction = Attr.getRandomValue(entity, "异常效果减免", handle)
    if (reduction < 0) reduction = 0
    if (reduction > 35) reduction = 35
    var duration = 5000 * (1 - reduction / 100)
    AttributeAPI.runEntityTask(duration, "元素状态-感电", entity, false, function(){
        if (shockedVersions[key] == version) AttributeAPI.takeSourceAttribute(data, "元素状态-感电")
    })
}

function resolveSegmentDamage(Attr, attacker, entity, handle, damage) {
    if (damage <= 0) return 0
    return damage
}

function runAttack(Attr, attacker, entity, handle) {
    // 元素直伤只读取雷属性本身；附加值并入同一个元素基础值。
	var elementDamage = Attr.getRandomValue(attacker, handle) + Attr.getRandomValue(attacker, "雷元素伤害附加", handle)
    var defense = Attr.getRandomValue(entity, "雷元素抗性", handle)
    var master = Attr.getRandomValue(attacker, "雷元素精通", handle)
    var masteryMultiplier = 1 + master / 100
    var elementPower = (1 + Attr.getRandomValue(attacker, "元素伤害", handle) / 100) * (1 + Attr.getRandomValue(attacker, "元素强度增加", handle) / 100)
    var lightningBonus = 1 + Attr.getRandomValue(attacker, "闪电伤害加成", handle) / 100
    var directDamage = elementDamage * masteryMultiplier * elementPower * lightningBonus * (1 - defense / 100)
    var huixin = Attr.chance(Attr.getRandomValue(attacker, "会心几率", handle) - Attr.getRandomValue(entity, "会心抗性", handle))
    if(huixin){
        entity.getWorld().playSound(entity.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.85, 1.1)
        directDamage = directDamage * (0.25 + Attr.getRandomValue(attacker, "会心倍率", handle) / 100)
    }
    directDamage = resolveSegmentDamage(Attr, attacker, entity, handle, directDamage)
    if (directDamage > 0) Attr.addDamage(attacker, directDamage, handle)
    if (!applyLightningAttachment(Attr, attacker, entity, handle)) return false
    var Data = Utils.getAttrData(entity)
    {
        // 达到阈值，触发“超导爆发”：单体瞬伤 + 范围AOE
        attacker.sendMessage("§7[§b雷元素§7] §9雷电过载！")
        entity.sendMessage("§7[§b雷元素§7] §c你被狂雷击中！")
        
        // 清除当前附着
        AttributeAPI.takeSourceAttribute(Data, attributeName)
        applyShocked(Attr, attacker, entity, handle)
        
        // 雷电爆发只基于闪电伤害属性，不再继承物理/魔法伤害。
        var burstDamage = elementDamage * 2.5 * elementPower * masteryMultiplier * (1 + Attr.getRandomValue(attacker, "闪电积蓄伤害", handle) / 100) * (1 - defense / 100)
        var ailmentMultiplier = 1 + Attr.getRandomValue(attacker, "异常伤害加成", handle) / 100
        if (ailmentMultiplier < 0) ailmentMultiplier = 0
        burstDamage *= ailmentMultiplier
		var huixin = Attr.chance(Attr.getRandomValue(attacker, "会心几率", handle) - Attr.getRandomValue(entity, "会心抗性", handle))
		if (huixin) burstDamage = burstDamage * (0.25 + Attr.getRandomValue(attacker, "会心倍率", handle) / 100)
        burstDamage = resolveSegmentDamage(Attr, attacker, entity, handle, burstDamage)
        if (burstDamage > 0) {
            queueBuildExtraDamage(Attr, attacker, entity, burstDamage, handle)
            attacker.sendMessage("§7[§b雷元素§7] §9雷霆一击，造成 §b§l" + burstDamage.toFixed(0) + " §9点伤害！")
            entity.sendMessage("§7[§b雷元素§7] §c受到雷霆爆破伤害！")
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
        plugin.combatHud().attachment(entity, attacker, "lightning", state.value, threshold,
            state.last + 10000, state.cooldown, activeUntil || 0)
    } catch (error) {
        if (!krHudWarned) { print("[KrSkill HUD] 元素-雷元素伤害.js: " + error); krHudWarned = true }
    }
}
