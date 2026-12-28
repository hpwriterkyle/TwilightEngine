package cn.kr.krskillkeybind;

import java.util.HashSet;

/** Regression cases for name-based styles and real buildup/active/cooldown phases. */
public final class AttachmentHudCheck {
    private static void check(boolean ok, String name) { if (!ok) throw new AssertionError(name); }
    public static void main(String[] args) {
        var symbols = new HashSet<String>();
        var colors = new HashSet<Integer>();
        for (var style : AttachmentStyle.values()) {
            check(AttachmentStyle.find(style.id) == style, "ID lookup: " + style.id);
            check(AttachmentStyle.find(style.name) == style, "Display-name lookup: " + style.name);
            check(symbols.add(style.symbol), "Distinct symbol: " + style.name);
            check(colors.add(style.color), "Distinct color: " + style.name);
        }
        String[] attributes = {"火焰伤害", "冰冻伤害", "闪电伤害", "中毒伤害", "流血伤害", "以太伤害", "混沌伤害", "虚化伤害"};
        for (int i = 0; i < attributes.length; i++)
            check(AttachmentStyle.find(attributes[i]) == AttachmentStyle.values()[i], "AP attribute name: " + attributes[i]);
        check(AttachmentStyle.find("&c元素-火元素伤害") == AttachmentStyle.FIRE, "Colored fire alias");
        check(AttachmentStyle.FIRE.symbol.equals("☀") && AttachmentStyle.FIRE.color == 0xffff5555, "Fire matches &c sun");
        check(AttachmentStyle.find("异常-毒性") == AttachmentStyle.POISON, "Poison name alias");
        check(AttachmentStyle.find("§b冻结") == AttachmentStyle.ICE, "Ice alias");
        check(AttachmentStyle.find("unknown") == null && AttachmentStyle.find(null) == null, "Unknown rows excluded");
        var row = new AttachmentProgress();
        check(!row.visible(1000), "No data, no fake attachment");
        check(!row.update(Double.NaN, 500, 10000, 0, 0, 1000), "Reject invalid buildup");
        check(row.update(125, 500, 10000, 0, 0, 1000), "Accept buildup");
        check(row.visible(1000) && row.ratio(1000) == 0.25, "Quarter buildup visible");
        check(!row.visible(11000), "Expired buildup hidden");
        row.update(0, 500, 10000, 8000, 6000, 12000);
        check(row.visible(12000) && row.ratio(12000) == 1, "Triggered state visible after resetting buildup");
        check(row.ratio(16000) == 0.5, "Active timer drains");
        row.update(0, 500, 6000, 4000, 2000, 16000);
        check(row.ratio(16000) == 0.5, "Repeated snapshots must not restart active timer");
        check(!row.visible(22000), "All timers finished: hidden");
        row.update(0, 500, 0, 0, 4000, 23000);
        check(row.ratio(25000) == 0.5, "Cooldown timer drains");
        row.present = false;
        check(!row.visible(25000) && row.ratio(25000) == 0, "Absent snapshot fades out");
        row.update(900, 500, 10000, 0, 0, 30000);
        check(row.ratio(30000) == 1, "Over-threshold values capped");
        System.out.println("AttachmentHudCheck: styles, buildup, active/cooldown timers passed");
    }
}
