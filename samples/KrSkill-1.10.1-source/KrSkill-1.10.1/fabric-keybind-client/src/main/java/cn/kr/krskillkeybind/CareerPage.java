package cn.kr.krskillkeybind;

/** All career features share one screen and frame; only content and actions change. */
public enum CareerPage {
    JOBS("职业"), SKILLS("技能介绍"), INSCRIPTIONS("刻印"), EXCHANGE("技能兑换"), RAGE("怒气兑换"), SOCKETS("技能镶嵌");
    private final String label;
    CareerPage(String label) { this.label=label; }
    public String label() { return label; }
    public boolean exchange() { return this==EXCHANGE || this==RAGE; }
    public boolean career() { return this==JOBS || this==SKILLS || this==INSCRIPTIONS; }
    public String catalog() { return this==RAGE ? "rageCatalog" : "catalog"; }
    public String redeemAction() { return this==RAGE ? "gem-rage-redeem" : "gem-redeem"; }
    public static java.util.List<CareerPage> navigation(boolean hasJob) {
        return hasJob ? java.util.List.of(SOCKETS, EXCHANGE, INSCRIPTIONS, SKILLS)
                : java.util.List.of(JOBS, SOCKETS, EXCHANGE, INSCRIPTIONS, SKILLS);
    }
    public static CareerPage initial(boolean hasJob, String view) {
        return !hasJob || "jobs".equals(view) ? JOBS : SOCKETS;
    }
    public int slotCount(int activeSlots) { return this==INSCRIPTIONS ? 5 : activeSlots; }
}
