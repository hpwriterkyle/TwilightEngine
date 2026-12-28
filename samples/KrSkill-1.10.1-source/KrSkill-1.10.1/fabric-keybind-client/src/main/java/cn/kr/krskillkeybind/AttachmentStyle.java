package cn.kr.krskillkeybind;

import java.util.Locale;

/** Display names and text glyphs; no item renderer or resource pack is required. */
enum AttachmentStyle {
    FIRE("fire", "火焰", "☀", 0xffff5555),
    ICE("ice", "冰冻", "❄", 0xff55ffff),
    LIGHTNING("lightning", "感电", "⚡", 0xffffff55),
    POISON("poison", "中毒", "☠", 0xff55ff55),
    BLEED("bleed", "流血", "♥", 0xffff557f),
    AETHER("aether", "以太", "✦", 0xff55aaff),
    CHAOS("chaos", "混沌", "◆", 0xffd078ff),
    PHASE("phase", "虚化", "◇", 0xffaaaaff);

    final String id, name, symbol;
    final int color;
    AttachmentStyle(String id, String name, String symbol, int color) {
        this.id = id; this.name = name; this.symbol = symbol; this.color = color;
    }
    static AttachmentStyle find(String value) {
        if (value == null) return null;
        String name = value.replaceAll("(?i)[§&][0-9a-fk-orx]", "").trim().toLowerCase(Locale.ROOT);
        name = name.replace("元素-", "").replace("异常-", "");
        return switch (name) {
            case "fire", "火", "火焰", "火元素", "火焰伤害", "火元素伤害", "点燃" -> FIRE;
            case "ice", "frost", "冰", "冰冻", "冰元素", "冰元素伤害", "冰冻伤害", "冻结" -> ICE;
            case "lightning", "雷", "雷电", "闪电", "雷元素", "雷元素伤害", "闪电伤害", "感电" -> LIGHTNING;
            case "poison", "毒", "毒性", "毒素", "中毒", "中毒伤害", "毒素伤害" -> POISON;
            case "bleed", "流血", "流血伤害", "出血" -> BLEED;
            case "aether", "以太", "以太伤害" -> AETHER;
            case "chaos", "混沌", "混沌伤害" -> CHAOS;
            case "phase", "虚化", "虚化伤害" -> PHASE;
            default -> null;
        };
    }
}
