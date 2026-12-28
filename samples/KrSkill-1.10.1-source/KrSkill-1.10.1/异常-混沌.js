var priority = 1000
var combatPower = 2.5
var attributeName = "混沌伤害"
var attributeType = "ATTACK"
var placeholder = "yn_chaos"
var chaosVersions = {}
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
    Utils.registerOtherAttribute("混沌附着", 0.0, "chaos_application")
    Utils.registerOtherAttribute("额外混沌附加", 1.0, "yn_extra_chaos_apply")
    Utils.registerOtherAttribute("全异常抗性", 1.0, "qyckx")
    Utils.registerOtherAttribute("异常积蓄加成", 5.0, "ycjxjc")
    Utils.registerOtherAttribute("异常积蓄上限", 3.0, "ycjxlimit")
    Utils.registerOtherAttribute("异常效果减免", 3.0, "yn_ailment_reduction")
    Utils.registerOtherAttribute("异常强度增加", 5.0, "ycqdzj")
    Utils.registerOtherAttribute("异常伤害加成", 5.0, "legend120_ailment_damage")
    Utils.registerOtherAttribute("受到伤害增加", 1.0, "sdshzj")
    Utils.registerOtherAttribute("魔法抗性", 1.0, "mffy")
    Utils.registerOtherAttribute("会心几率", 1.0, "hxjl")
    Utils.registerOtherAttribute("会心抗性", 1.0, "hxkx")
    Utils.registerOtherAttribute("会心倍率", 3.0, "hxbl")
    Utils.registerOtherAttribute("混沌条", 1.0, "yn_chaos_bar")
    Utils.registerOtherAttribute("混沌抗性", 3.0, "yn_chaos_resist")
    Utils.registerOtherAttribute("混沌状态", 1.0, "yn_chaos_state")
    Utils.registerOtherAttribute("混沌伤害加成", 1.0, "yn_chaos_damage_bonus")
    Utils.registerOtherAttribute("本次混沌附着", 0.0, "skill_chaos_application")
    Utils.registerOtherAttribute("附着冷却缩减", 1.0, "ailment_cooldown_reduction")
    Utils.registerOtherAttribute("异常标签持续时间增加", 1.0, "ailment_tag_duration")
    Utils.registerOtherAttribute("混沌标签", 0.0, "chaos_tag")
    return Attr
}

function applyChaosAttachment(Attr, attacker, entity, handle) {
    var applied = handle.getTempAttributeValue(attacker, "本次混沌附着")
    if (applied <= 0) applied = handle.getTempAttributeValue(attacker, "混沌附着")
    if (applied <= 0) applied = handle.getTempAttributeValue(attacker, "额外混沌附加")
    if (applied <= 0) return false
    var now = java.lang.System.currentTimeMillis()
    var owner = attacker.getUniqueId().toString()
    var key = owner + ":" + entity.getUniqueId().toString()
    var state = attachmentStates[key]
    if (state == null) state = {value: 0, last: 0, cooldown: 0}
    if (now < state.cooldown) return false
    if (now - state.last > 10000) state.value = 0
    var resistance = Attr.getRandomValue(entity, "混沌抗性", handle)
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
    state.cooldown = now + 8000 * (1 - reduction / 100)
    attachmentStates[key] = state
    var duration = 8000 * (1 + Attr.getRandomValue(attacker, "异常标签持续时间增加", handle) / 100)
    if (duration < 1000) duration = 1000
    if (duration > 30000) duration = 30000
    krSyncAttachment(entity, attacker, state, 500 * (1 + limit / 100), now + duration)
    var labelSource = "异常标签-混沌-" + owner
    var labelVersion = (labelVersions[key] || 0) + 1
    labelVersions[key] = labelVersion
    var data = Utils.getAttrData(entity)
    AttributeAPI.takeSourceAttribute(data, labelSource)
    AttributeAPI.addSourceAttribute(data, labelSource, Arrays.asList("混沌标签: 1"), true)
    AttributeAPI.runEntityTask(duration, labelSource, entity, false, function() {
        if (labelVersions[key] == labelVersion) AttributeAPI.takeSourceAttribute(Utils.getAttrData(entity), labelSource)
    })
    return true
}

function applyChaos(Attr, entity, handle) {
    var data = Utils.getAttrData(entity)
    var key = entity.getUniqueId().toString()
    var version = (chaosVersions[key] || 0) + 1
    chaosVersions[key] = version
    var reduction = Attr.getRandomValue(entity, "异常效果减免", handle)
    if (reduction < 0) reduction = 0
    if (reduction > 35) reduction = 35
    var duration = 8000 * (1 - reduction / 100)
    var curses = ["伤害加成: -10", "移速加成: -20", "受到伤害增加: 10"]
    AttributeAPI.takeSourceAttribute(data, "异常状态-混沌")
    var curse = curses[0]
    if (Attr.chance(33.33)) curse = curses[1]
    else if (Attr.chance(50)) curse = curses[2]
    AttributeAPI.addSourceAttribute(data, "异常状态-混沌", Arrays.asList("混沌状态: 1", "魔法抗性: -15", curse), true)
    AttributeAPI.runEntityTask(duration, "异常状态-混沌", entity, false, function(){
        if (chaosVersions[key] == version) AttributeAPI.takeSourceAttribute(data, "异常状态-混沌")
    })
}

function runAttack(Attr, attacker, entity, handle) {
    // 混沌属性值作为每次命中的固定附加伤害，异常冷却不影响直伤。
    var directDamage = Attr.getRandomValue(attacker, handle) * (1 - Attr.getRandomValue(entity, "全异常抗性", handle)/100)
    if (directDamage > 0) Attr.addDamage(attacker, directDamage, handle)

    if (!applyChaosAttachment(Attr, attacker, entity, handle)) return false
    var data = Utils.getAttrData(entity)
    applyChaos(Attr, entity, handle)
    var abnormalPower = 1 + Attr.getRandomValue(attacker, "异常强度增加", handle) / 100
    var damage = Attr.getRandomValue(attacker, handle) * 1.5 * abnormalPower
    damage = damage * (2.5 + Attr.getRandomValue(attacker, "混沌伤害加成", handle) / 100)
    var ailmentMultiplier = 1 + Attr.getRandomValue(attacker, "异常伤害加成", handle) / 100
    if (ailmentMultiplier < 0) ailmentMultiplier = 0
    damage *= ailmentMultiplier
    var huixin = Attr.chance(Attr.getRandomValue(attacker, "会心几率", handle) - Attr.getRandomValue(entity, "会心抗性", handle))
    if (huixin) {
        entity.getWorld().playSound(entity.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.85, 1.1)
        damage = damage * (0.25 + Attr.getRandomValue(attacker, "会心倍率", handle) / 100)
    }
    if (damage < 0) damage = 0
    attacker.sendMessage("§7[§5混沌§7] §d混沌爆发已触发！")
    entity.sendMessage("§7[§5混沌§7] §c你陷入了混沌状态！")
    queueBuildExtraDamage(Attr, attacker, entity, damage, handle)
    attacker.sendMessage("§7[§5混沌§7] §d混沌爆发造成伤害 §e" + damage.toFixed(0))
    return false
}

// KrSkill 可选可视化桥接：只同步真实积蓄，不参与伤害与异常结算。
var krHudWarned = false
function krSyncAttachment(entity, attacker, state, threshold, activeUntil) {
    try {
        var plugin = Java.type("org.bukkit.Bukkit").getPluginManager().getPlugin("KrSkill")
        if (plugin == null || !plugin.isEnabled() || plugin.combatHud() == null) return
        plugin.combatHud().attachment(entity, attacker, "chaos", state.value, threshold,
            state.last + 10000, state.cooldown, activeUntil || 0)
    } catch (error) {
        if (!krHudWarned) { print("[KrSkill HUD] 异常-混沌.js: " + error); krHudWarned = true }
    }
}
