var priority = 13
var combatPower = 2.0
var attributeName = "火焰伤害"
var attributeType = "ATTACK" 
var placeholder = "hyssh"
var burningVersions = {}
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
    Utils.registerOtherAttribute("火焰附着", 0.0, "fire_application")
    Utils.registerOtherAttribute("额外火焰附加", 1.0, "yn_extra_fire_apply")
    Utils.registerOtherAttribute("异常积蓄加成", 5.0, "ycjxjc")
    Utils.registerOtherAttribute("火焰异常抗性", 3.0, "yn_fire_resist")
    Utils.registerOtherAttribute("异常积蓄上限", 3.0, "ycjxlimit")
    Utils.registerOtherAttribute("异常效果减免", 3.0, "yn_ailment_reduction")
    Utils.registerOtherAttribute("异常伤害加成", 5.0, "legend120_ailment_damage")
    Utils.registerOtherAttribute("会心几率", 1.0, "hxjl")
    Utils.registerOtherAttribute("会心抗性", 1.0, "hxkx")
    Utils.registerOtherAttribute("会心倍率", 3.0, "hxbl")
    // 仅保留基础属性注册
    Utils.registerOtherAttribute("火元素精通", 1.0, "hysjt")
    Utils.registerOtherAttribute("火元素抗性", 1.0, "hyskx")
    Utils.registerOtherAttribute("火元素附着", 1.0, "hysfz")
    Utils.registerOtherAttribute("本次火焰附着", 0.0, "skill_fire_application")
    Utils.registerOtherAttribute("火元素伤害附加", 1.0, "hysshfj")
    Utils.registerOtherAttribute("点燃状态", 1.0, "burning")
    Utils.registerOtherAttribute("点燃持续时间加成", 0.0, "burntime")
    Utils.registerOtherAttribute("火焰持续伤害加成", 1.0, "hydot")
    Utils.registerOtherAttribute("火焰伤害加成", 1.0, "hyshjc")
	Utils.registerOtherAttribute("火焰积蓄伤害", 1.0, "hyjxsh")
    Utils.registerOtherAttribute("火焰积累加成", 1.0, "hyjl")
    Utils.registerOtherAttribute("元素伤害", 1.0, "ysjt")
    Utils.registerOtherAttribute("元素强度增加", 3.0, "ysqdzj")
    Utils.registerOtherAttribute("附着冷却缩减", 1.0, "ailment_cooldown_reduction")
    Utils.registerOtherAttribute("异常标签持续时间增加", 1.0, "ailment_tag_duration")
    Utils.registerOtherAttribute("点燃标签", 0.0, "fire_tag")
    return Attr
}

function applyFireAttachment(Attr, attacker, entity, handle) {
    var applied = handle.getTempAttributeValue(attacker, "本次火焰附着")
    if (applied <= 0) applied = handle.getTempAttributeValue(attacker, "火焰附着")
    if (applied <= 0) applied = handle.getTempAttributeValue(attacker, "额外火焰附加")
    if (applied <= 0) return false
    var now = java.lang.System.currentTimeMillis()
    var owner = attacker.getUniqueId().toString()
    var key = owner + ":" + entity.getUniqueId().toString()
    var state = attachmentStates[key]
    if (state == null) state = {value: 0, last: 0, cooldown: 0}
    if (now < state.cooldown) return false
    if (now - state.last > 10000) state.value = 0
    var resistance = Attr.getRandomValue(entity, "火焰异常抗性", handle)
    if (resistance < 0) resistance = 0
    if (resistance > 60) resistance = 60
    var buildup = Attr.getRandomValue(attacker, "异常积蓄加成", handle) + Attr.getRandomValue(attacker, "火焰积累加成", handle)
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
    state.cooldown = now + 6000 * (1 - reduction / 100)
    attachmentStates[key] = state
    var duration = 8000 * (1 + Attr.getRandomValue(attacker, "异常标签持续时间增加", handle) / 100)
    if (duration < 1000) duration = 1000
    if (duration > 30000) duration = 30000
    krSyncAttachment(entity, attacker, state, 500 * (1 + limit / 100), now + duration)
    var labelSource = "异常标签-点燃-" + owner
    var labelVersion = (labelVersions[key] || 0) + 1
    labelVersions[key] = labelVersion
    var data = Utils.getAttrData(entity)
    AttributeAPI.takeSourceAttribute(data, labelSource)
    AttributeAPI.addSourceAttribute(data, labelSource, Arrays.asList("点燃标签: 1"), true)
    AttributeAPI.runEntityTask(duration, labelSource, entity, false, function() {
        if (labelVersions[key] == labelVersion) AttributeAPI.takeSourceAttribute(Utils.getAttrData(entity), labelSource)
    })
    return true
}

function applyBurning(Attr, attacker, entity, handle) {
    var data = Utils.getAttrData(entity)
    var key = attacker.getUniqueId() + ":" + entity.getUniqueId()
    var source = "元素状态-点燃-" + attacker.getUniqueId()
    var version = (burningVersions[key] || 0) + 1
    burningVersions[key] = version

    var reduction = Attr.getRandomValue(entity, "异常效果减免", handle)
    if (reduction < 0) reduction = 0
    if (reduction > 35) reduction = 35
    var duration = (10000 + Attr.getRandomValue(attacker, "点燃持续时间加成", handle)) * (1 - reduction / 100)
    if (duration < 3000) duration = 3000
    if (duration > 20000) duration = 20000

    AttributeAPI.takeSourceAttribute(data, source)
    AttributeAPI.addSourceAttribute(data, source, Arrays.asList("点燃状态: 1"))
    AttributeAPI.runEntityTask(duration, source, entity, false, function(){
        if (burningVersions[key] == version) {
            AttributeAPI.takeSourceAttribute(data, source)
        }
    })
}

function resolveSegmentDamage(Attr, attacker, entity, handle, damage) {
    if (damage <= 0) return 0
    return damage
}

function runAttack(Attr, attacker, entity, handle) {
    // 元素直伤只读取火属性本身；附加值并入同一个元素基础值。
    var elementDamage = Attr.getRandomValue(attacker, handle) 
	var exdamage = Attr.getRandomValue(attacker, "火元素伤害附加", handle)
    var defense = Attr.getRandomValue(entity, "火元素抗性", handle)
    var master = Attr.getRandomValue(attacker, "火元素精通", handle)
    var masteryMultiplier = 1 + master / 100
    var elementPower = (1 + Attr.getRandomValue(attacker, "元素伤害", handle) / 100) * (1 + Attr.getRandomValue(attacker, "元素强度增加", handle) / 100)
    var fireBonus = 1 + Attr.getRandomValue(attacker, "火焰伤害加成", handle) / 100
    var directDamage = elementDamage * masteryMultiplier * elementPower * fireBonus * (1 - defense / 100) 
    var huixin = Attr.chance(Attr.getRandomValue(attacker, "会心几率", handle) - Attr.getRandomValue(entity, "会心抗性", handle))
    if(huixin){
        entity.getWorld().playSound(entity.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.85, 1.1)
        directDamage = directDamage * (0.25 + Attr.getRandomValue(attacker, "会心倍率", handle) / 100)
    }
    directDamage = resolveSegmentDamage(Attr, attacker, entity, handle, directDamage)
    if (directDamage > 0) Attr.addDamage(attacker, directDamage, handle)
    exdamage = exdamage * masteryMultiplier * elementPower
    exdamage = resolveSegmentDamage(Attr, attacker, entity, handle, exdamage)
    if (exdamage > 0) Attr.addDamage(attacker, exdamage, handle)
	
    // 2. 叠层机制（硬编码固定数值）
    var Data = Utils.getAttrData(entity)
    if (applyFireAttachment(Attr, attacker, entity, handle)) {
        // 达到阈值后先施加可被其他异常读取的点燃标签，再结算持续燃烧。
        attacker.sendMessage("§7[§c火元素§7] §b火元素已点燃！")
        entity.sendMessage("§7[§c火元素§7] §c你正在持续燃烧！")
        
        applyBurning(Attr, attacker, entity, handle)
        var burnKey = attacker.getUniqueId() + ":" + entity.getUniqueId()
        var burnVersion = burningVersions[burnKey]
        
        // 点燃爆发只基于火焰伤害属性，不再继承物理/魔法伤害。
        var ailmentMultiplier = 1 + Attr.getRandomValue(attacker, "异常伤害加成", handle) / 100
        if (ailmentMultiplier < 0) ailmentMultiplier = 0
        var burstDamage = Attr.getRandomValue(attacker, handle) * 1.2 * elementPower * masteryMultiplier * (1 + Attr.getRandomValue(attacker, "火焰积蓄伤害", handle) / 100) * (1 - defense / 100) * ailmentMultiplier
		var huixin = Attr.chance(Attr.getRandomValue(attacker, "会心几率", handle) - Attr.getRandomValue(entity, "会心抗性", handle))
		if (huixin) burstDamage = burstDamage * (0.25 + Attr.getRandomValue(attacker, "会心倍率", handle) / 100)
        burstDamage = resolveSegmentDamage(Attr, attacker, entity, handle, burstDamage)
        queueBuildExtraDamage(Attr, attacker, entity, burstDamage, handle)
        var fireDamage = Attr.getRandomValue(attacker, handle)
        // 在DoT快照之前触发；直接加进本次快照，避免AP句柄缓存遗漏新属性源。
        var dotBonus = Attr.getRandomValue(attacker, "火焰持续伤害加成", handle)
        var dotDamage = fireDamage * 0.26 * masteryMultiplier * elementPower * (1 + dotBonus / 100)
        dotDamage = dotDamage * (1 + Attr.getRandomValue(attacker, "全局伤害加成", handle) / 100) * ailmentMultiplier
        var outgoingReduction = Attr.getRandomValue(attacker, "碎潮伤害削减", handle)
        if (outgoingReduction > 0) dotDamage *= Math.max(0, 1 - outgoingReduction / 100)
        if (dotDamage < 0) dotDamage = 0
        for(var i = 1; i <= 10; i++){
            AttributeAPI.runEntityTask(1000 * i, "火元素持续伤害-" + attacker.getUniqueId() + "-" + i, entity, false, function(){
                if (burningVersions[burnKey] == burnVersion && Utils.getAttrData(entity).containsSource("元素状态-点燃-" + attacker.getUniqueId())) {
                    entity.damage(dotDamage)
                    attacker.sendMessage("§7[§c火元素§7] §b造成持续灼烧伤害 §e" + dotDamage.toFixed(0))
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
        plugin.combatHud().attachment(entity, attacker, "fire", state.value, threshold,
            state.last + 10000, state.cooldown, activeUntil || 0)
    } catch (error) {
        if (!krHudWarned) { print("[KrSkill HUD] 元素-火元素伤害.js: " + error); krHudWarned = true }
    }
}
