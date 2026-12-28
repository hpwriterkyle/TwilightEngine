var priority = 12
var combatPower = 2.0
var attributeName = "冰冻伤害"
var attributeType = "ATTACK" 
var placeholder = "byssh"
var frozenVersions = {}
var attachmentStates = {}
var attachmentOperations = 0
var labelVersions = {}

var PotionEffect = Java.type("org.bukkit.potion.PotionEffect")
var PotionEffectType = Java.type("org.bukkit.potion.PotionEffectType")

function onLoad(Attr) {
    Attr.setSkipFilter(true)
    Attr.setAsync(false)
    Utils.registerOtherAttribute("元素伤害", 1.0, "ysjt")
    Utils.registerOtherAttribute("元素强度增加", 3.0, "ysqdzj")
    Utils.registerOtherAttribute("冰冻附着", 0.0, "frost_application")
    Utils.registerOtherAttribute("额外冰冻附加", 1.0, "yn_extra_frost_apply")
    Utils.registerOtherAttribute("异常积蓄加成", 5.0, "ycjxjc")
    Utils.registerOtherAttribute("冰冻异常抗性", 3.0, "yn_frost_resist")
    Utils.registerOtherAttribute("异常积蓄上限", 3.0, "ycjxlimit")
    Utils.registerOtherAttribute("异常效果减免", 3.0, "yn_ailment_reduction")
    Utils.registerOtherAttribute("异常伤害加成", 5.0, "legend120_ailment_damage")
    Utils.registerOtherAttribute("会心几率", 1.0, "hxjl")
    Utils.registerOtherAttribute("会心抗性", 1.0, "hxkx")
    Utils.registerOtherAttribute("会心倍率", 3.0, "hxbl")
    // 仅保留基础属性注册
    Utils.registerOtherAttribute("冰元素精通", 1.0, "bysjt")
    Utils.registerOtherAttribute("冰元素抗性", 1.0, "byskx")
    Utils.registerOtherAttribute("冰元素附着", 1.0, "bysfz")
    Utils.registerOtherAttribute("冰元素伤害附加", 1.0, "bysshfj")
    Utils.registerOtherAttribute("冻结状态", 1.0, "frozenstate")
    Utils.registerOtherAttribute("冻结效果增加", 0.0, "frozenduration")
    Utils.registerOtherAttribute("冰冻积蓄伤害", 1.0, "byjxsh")
    Utils.registerOtherAttribute("冻结伤害加成", 1.0, "jdshjc")
    Utils.registerOtherAttribute("冻结碎裂增伤", 1.0, "shatterbonus")
    Utils.registerOtherAttribute("冰冻伤害加成", 1.0, "byshjc")
    Utils.registerOtherAttribute("冰冻积累加成", 1.0, "byjl")
    Utils.registerOtherAttribute("本次冰冻附着", 0.0, "skill_frost_application")
    Utils.registerOtherAttribute("附着冷却缩减", 1.0, "ailment_cooldown_reduction")
    Utils.registerOtherAttribute("异常标签持续时间增加", 1.0, "ailment_tag_duration")
    Utils.registerOtherAttribute("冰冻标签", 0.0, "frost_tag")
    return Attr
}

function applyFrozen(Attr, attacker, entity, handle) {
    var data = Utils.getAttrData(entity)
    var key = entity.getUniqueId().toString()
    var version = (frozenVersions[key] || 0) + 1
    frozenVersions[key] = version
    var reduction = Attr.getRandomValue(entity, "异常效果减免", handle)
    if (reduction < 0) reduction = 0
    if (reduction > 35) reduction = 35
    var duration = (10000 + Attr.getRandomValue(attacker, "冻结效果增加", handle)) * (1 - reduction / 100)
    if (duration < 3000) duration = 3000
    if (duration > 20000) duration = 20000
    AttributeAPI.takeSourceAttribute(data, "元素状态-冻结")
    AttributeAPI.addSourceAttribute(data, "元素状态-冻结", Arrays.asList("冻结状态: 1"), true)
    AttributeAPI.runEntityTask(duration, "元素状态-冻结", entity, false, function(){
        if (frozenVersions[key] == version) AttributeAPI.takeSourceAttribute(data, "元素状态-冻结")
    })
    var slowTicks = duration / 50
    if (slowTicks < 1) slowTicks = 1
    var slowWhole = 0
    while (slowWhole < slowTicks) slowWhole = slowWhole + 1
    entity.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, slowWhole, 1, false, false, false))
}

function resolveSegmentDamage(Attr, attacker, entity, handle, damage) {
    if (damage <= 0) return 0
    return damage
}

function applyFrozenAttachment(Attr, attacker, entity, handle) {
    var applied = handle.getTempAttributeValue(attacker, "本次冰冻附着")
    if (applied <= 0) applied = handle.getTempAttributeValue(attacker, "冰冻附着")
    if (applied <= 0) applied = handle.getTempAttributeValue(attacker, "额外冰冻附加")
    if (applied <= 0) return false
    var now = java.lang.System.currentTimeMillis()
    var owner = attacker.getUniqueId().toString()
    var target = entity.getUniqueId().toString()
    var key = owner + ":" + target
    var state = attachmentStates[key]
    if (state == null) state = {value: 0, last: 0, cooldown: 0}
    if (now < state.cooldown) return false
    if (now - state.last > 10000) state.value = 0

    var resistance = Attr.getRandomValue(entity, "冰冻异常抗性", handle)
    if (resistance < 0) resistance = 0
    if (resistance > 60) resistance = 60
    var buildup = Attr.getRandomValue(attacker, "异常积蓄加成", handle) + Attr.getRandomValue(attacker, "冰冻积累加成", handle)
    state.value += applied * (1 + buildup / 100) * (1 - resistance / 100)
    state.last = now

    var limit = Attr.getRandomValue(entity, "异常积蓄上限", handle)
    if (limit < 0) limit = 0
    if (limit > 50) limit = 50
    var threshold = 500 * (1 + limit / 100)
    attachmentStates[key] = state
    attachmentOperations++
    if (attachmentOperations % 256 == 0) {
        for (var oldKey in attachmentStates) if (now - attachmentStates[oldKey].last > 30000 && now >= attachmentStates[oldKey].cooldown) delete attachmentStates[oldKey]
    }
    krSyncAttachment(entity, attacker, state, threshold, 0)
    if (state.value < threshold) return false

    state.value = 0
    var cooldownReduction = Attr.getRandomValue(attacker, "附着冷却缩减", handle)
    if (cooldownReduction < 0) cooldownReduction = 0
    if (cooldownReduction > 70) cooldownReduction = 70
    state.cooldown = now + 8000 * (1 - cooldownReduction / 100)
    attachmentStates[key] = state

    var labelDuration = 8000 * (1 + Attr.getRandomValue(attacker, "异常标签持续时间增加", handle) / 100)
    if (labelDuration < 1000) labelDuration = 1000
    if (labelDuration > 30000) labelDuration = 30000
    krSyncAttachment(entity, attacker, state, threshold, now + labelDuration)
    var labelSource = "异常标签-冰冻-" + owner
    var labelVersion = (labelVersions[key] || 0) + 1
    labelVersions[key] = labelVersion
    var data = Utils.getAttrData(entity)
    AttributeAPI.takeSourceAttribute(data, labelSource)
    AttributeAPI.addSourceAttribute(data, labelSource, Arrays.asList("冰冻标签: 1"), true)
    AttributeAPI.runEntityTask(labelDuration, labelSource, entity, false, function() {
        if (labelVersions[key] == labelVersion) AttributeAPI.takeSourceAttribute(Utils.getAttrData(entity), labelSource)
    })
    return true
}

function runAttack(Attr, attacker, entity, handle) {
    // 元素直伤只读取冰属性本身；附加值并入同一个元素基础值。
    var elementDamage = Attr.getRandomValue(attacker, handle) + Attr.getRandomValue(attacker, "冰元素伤害附加", handle)
    var defense = Attr.getRandomValue(entity, "冰元素抗性", handle)
    var master = Attr.getRandomValue(attacker, "冰元素精通", handle)
    var masteryMultiplier = 1 + master / 100
    var elementPower = (1 + Attr.getRandomValue(attacker, "元素伤害", handle) / 100) * (1 + Attr.getRandomValue(attacker, "元素强度增加", handle) / 100)
    var isFrozen = Utils.getAttrData(entity).containsSource("异常标签-冰冻-" + attacker.getUniqueId())
    var frozenBonus = isFrozen ? 1 + Attr.getRandomValue(attacker, "冻结伤害加成", handle) / 100 : 1
    var directDamage = elementDamage * masteryMultiplier * elementPower * (1 + Attr.getRandomValue(attacker, "冰冻伤害加成", handle) / 100) * frozenBonus * (1 - defense / 100)
    var huixin = Attr.chance(Attr.getRandomValue(attacker, "会心几率", handle) - Attr.getRandomValue(entity, "会心抗性", handle))
    if(huixin){
        entity.getWorld().playSound(entity.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.85, 1.1)
        directDamage = directDamage * (0.25 + Attr.getRandomValue(attacker, "会心倍率", handle) / 100)
    }
    directDamage = resolveSegmentDamage(Attr, attacker, entity, handle, directDamage)
    if (directDamage > 0) Attr.addDamage(attacker, directDamage, handle)
    
    if (!applyFrozenAttachment(Attr, attacker, entity, handle)) return false
    
    var Data = Utils.getAttrData(entity)
    
    {
        // 达到阈值，触发“降低魔抗”与“减速”效果
        attacker.sendMessage("§7[§b冰元素§7] §3冰元素已冻结！")
        entity.sendMessage("§7[§b冰元素§7] §b你陷入了寒霜状态！")
        
        // 清除当前附着
        AttributeAPI.takeSourceAttribute(Data, attributeName)
        applyFrozen(Attr, attacker, entity, handle)
        // 冻结爆发只基于冰冻伤害属性，不再继承物理/魔法伤害。
        var burstDamage = elementDamage * 2.5 * masteryMultiplier * elementPower * (1 + (Attr.getRandomValue(attacker, "冰冻积蓄伤害", handle) + Attr.getRandomValue(attacker, "冻结碎裂增伤", handle)) / 100) * (1 - defense / 100)
        var ailmentMultiplier = 1 + Attr.getRandomValue(attacker, "异常伤害加成", handle) / 100
        if (ailmentMultiplier < 0) ailmentMultiplier = 0
        burstDamage *= ailmentMultiplier
		var huixin = Attr.chance(Attr.getRandomValue(attacker, "会心几率", handle) - Attr.getRandomValue(entity, "会心抗性", handle))
		if (huixin) burstDamage = burstDamage * (0.25 + Attr.getRandomValue(attacker, "会心倍率", handle) / 100)
		burstDamage = resolveSegmentDamage(Attr, attacker, entity, handle, burstDamage)
        if (burstDamage > 0) Attr.addDamage(attacker, burstDamage, handle)
        attacker.sendMessage("§7[§b冰元素§7] §b冻结爆发造成伤害 §e" + burstDamage.toFixed(0))

    }
    
    return false    
}

// KrSkill 可选可视化桥接：只同步真实积蓄，不参与伤害与异常结算。
var krHudWarned = false
function krSyncAttachment(entity, attacker, state, threshold, activeUntil) {
    try {
        var plugin = Java.type("org.bukkit.Bukkit").getPluginManager().getPlugin("KrSkill")
        if (plugin == null || !plugin.isEnabled() || plugin.combatHud() == null) return
        plugin.combatHud().attachment(entity, attacker, "ice", state.value, threshold,
            state.last + 10000, state.cooldown, activeUntil || 0)
    } catch (error) {
        if (!krHudWarned) { print("[KrSkill HUD] 元素-冰元素伤害.js: " + error); krHudWarned = true }
    }
}
