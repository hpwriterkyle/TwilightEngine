package cn.kr.krskillkeybind;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import net.minecraft.util.Formatting;

/** Presentation data only. Never expose sessions, authoritative item ids, requests or commands to a pack. */
final class SkillView {
    private SkillView() {}
    static String plain(String text) { return Formatting.strip(text); }
    static JsonObject icon(JsonObject value) {
        var data = new JsonObject();
        boolean empty = value == null || !value.has("material") || value.has("empty") && value.get("empty").getAsBoolean();
        data.addProperty("empty", empty);
        data.addProperty("item", empty ? "minecraft:air" : "minecraft:" + value.get("material").getAsString());
        int model = !empty && value.has("customModelData") ? value.get("customModelData").getAsInt() : -1;
        data.addProperty("components", model < 0 ? "{}" : "{\"minecraft:custom_model_data\":" + model + "}");
        return data;
    }
    static JsonObject entry(JsonObject item, int index) {
        var cell = icon(item);
        String name = item != null && item.has("name") ? plain(item.get("name").getAsString()) : "";
        var tooltip = new StringBuilder(name);
        if (item != null && item.has("lore")) item.getAsJsonArray("lore").forEach(line -> {
            if (tooltip.length() < 1024) tooltip.append('\n').append(plain(line.getAsString()));
        });
        cell.addProperty("index", index); cell.addProperty("name", name); cell.addProperty("tip", tooltip.toString());
        return cell;
    }
    // Keep long lore scrollable without creating a DOM node per line. Text is bound, never parsed as HTML.
    static JsonArray paragraphs(List<String> lines) {
        var out = new JsonArray();
        String color = "";
        var buffer = new StringBuilder();
        for (String line : lines) {
            String next = "#ffead2";
            if (line.length()>1 && line.charAt(0)=='§') {
                var code = Formatting.byCode(line.charAt(1));
                if (code != null && code.getColorValue() != null) next = String.format("#%06x", code.getColorValue());
            }
            if (!color.equals(next) || buffer.length()>4096) {
                if (!buffer.isEmpty()) out.add(paragraph(color,buffer));
                buffer.setLength(0); color = next;
            }
            buffer.append(plain(line)).append('\n');
        }
        if (!buffer.isEmpty()) out.add(paragraph(color,buffer));
        return out;
    }
    private static JsonObject paragraph(String color,StringBuilder buffer) {
        var block = new JsonObject();
        block.addProperty("color",color); block.addProperty("text",buffer.substring(0,buffer.length()-1));
        return block;
    }
}
