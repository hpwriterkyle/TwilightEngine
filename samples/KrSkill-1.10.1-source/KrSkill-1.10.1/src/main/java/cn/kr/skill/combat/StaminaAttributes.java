package cn.kr.skill.combat;

import org.bukkit.entity.Player;
import java.util.List;
import java.util.Map;

/** AP boundary; names refer to registered server attribute names, not placeholder IDs. */
interface StaminaAttributes {
    record Names(String current, String maximum, String regeneration) {}
    Names names(String currentId, String maximumId, String regenerationId);
    boolean hasSource(Player player, String source);
    double value(Player player, String attribute);
    void replaceSource(Player player, String source, List<String> attributes);

    static Names resolve(Map<String, String> placeholders, String currentId, String maximumId, String regenerationId) {
        String current = registered(placeholders, currentId);
        String maximum = registered(placeholders, maximumId);
        String regeneration = registered(placeholders, regenerationId);
        if (current.equals(maximum) || current.equals(regeneration) || maximum.equals(regeneration))
            throw new IllegalStateException("AP 精力属性重名：" + currentId + "=" + current + ", "
                    + maximumId + "=" + maximum + ", " + regenerationId + "=" + regeneration
                    + "。请把脚本 jlnow 注册为 精力当前，jlmax 注册为 精力上限，jlregen 注册为 精力恢复，并检查 AP attribute.yml 中 attribute.key.other 的对应名称，然后重启服务器。");
        return new Names(current, maximum, regeneration);
    }
    private static String registered(Map<String, String> placeholders, String id) {
        String name = placeholders.get(id);
        if (name == null || name.isBlank())
            throw new IllegalStateException("AP 尚未注册精力属性标识 '" + id + "'。请检查资源脚本是否加载成功。");
        return name;
    }
}
