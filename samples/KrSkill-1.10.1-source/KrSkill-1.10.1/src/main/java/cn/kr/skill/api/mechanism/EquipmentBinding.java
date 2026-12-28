package cn.kr.skill.api.mechanism;
/** configuration IDs, never ItemStack identity or inventory slot numbers. */
public record EquipmentBinding(String ruleId, String equipmentId) {
    public EquipmentBinding {
        if (ruleId == null || ruleId.isBlank() || equipmentId == null || equipmentId.isBlank()) throw new IllegalArgumentException("rule-id and equipment-id required");
    }
    public String token() { return equipmentId.length() + ":" + equipmentId + ruleId; }
}
