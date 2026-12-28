var priority = 1
var combatPower = 0.0
var attributeName = "永夜资源核心"
var attributeType = "RUNTIME"
var placeholder = "yn_resource_core"

function onLoad(Attr) {
    Attr.setSkipFilter(true)
    Utils.registerOtherAttribute("魔力上限", 3.0, "mlmax")
    Utils.registerOtherAttribute("精力上限", 3.0, "jlmax")
    Utils.registerOtherAttribute("精力当前", 0.0, "jlnow")
    Utils.registerOtherAttribute("魔力当前", 0.0, "mlnow")
    Utils.registerOtherAttribute("精力恢复", 8.0, "jlregen")
    Utils.registerOtherAttribute("魔力恢复", 8.0, "mlregen")
    Utils.registerOtherAttribute("魔力汲取", 1.0, "mljq")
    Utils.registerOtherAttribute("魔力恢复延迟", 1.0, "mlregendelay")
    Utils.registerOtherAttribute("魔力已初始化", 0.0, "mlinitialized")
    return Attr
}

function run(Attr, entity, handle) {
    var data = Utils.getAttrData(entity)
    // Every player has 20 base soul capacity; equipment and passives add to this source.
    AttributeAPI.addSourceAttribute(data, "永夜-精魂基础", Arrays.asList("精魂上限: 20"), true)
    var manaMax = Attr.getRandomValue(entity, "魔力上限", handle)
    var manaNow = Attr.getRandomValue(entity, "魔力当前", handle)
    var manaRegen = Attr.getRandomValue(entity, "魔力恢复", handle)
    var manaJiqu = Attr.getRandomValue(entity, "魔力汲取", handle)
    var initialized = Attr.getRandomValue(entity, "魔力已初始化", handle)

    // 每次 RUNTIME 间隔按 attribute.yml 配置执行，默认魔力上限为 50、基础回复为 5。
    if (manaMax <= 0) manaMax = 50
    if (manaMax != manaMax || manaMax < 0) manaMax = 50
    else manaMax += 50

    if (manaNow != manaNow) manaNow = 0
    if (manaRegen != manaRegen || manaRegen < 0) manaRegen = 0
    manaRegen = (2 + manaRegen) * (1 + manaJiqu / 20)
    if (manaRegen != manaRegen || manaRegen < 0) manaRegen = 0

    if (initialized <= 0) {
        manaNow = manaMax
        AttributeAPI.addSourceAttribute(data, "永夜-魔力初始化", Arrays.asList("魔力已初始化: 1"), true)
    } else {
        if (manaNow < 0) manaNow = 0
        manaNow = manaNow + manaRegen
        if (manaNow > manaMax) manaNow = manaMax
    }

    AttributeAPI.addSourceAttribute(data, "永夜-魔力当前", Arrays.asList("魔力当前: " + manaNow.toFixed(2)), true)
    return false
}
