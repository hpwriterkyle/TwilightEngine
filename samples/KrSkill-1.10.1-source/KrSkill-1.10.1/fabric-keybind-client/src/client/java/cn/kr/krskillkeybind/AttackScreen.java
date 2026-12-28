package cn.kr.krskillkeybind;

import com.google.gson.*;
import dev.twilight.fabric.api.HtmlSurface;
import java.util.*;

public final class AttackScreen extends SkillPage {
    private String selected="";
    private int typePage;
    public AttackScreen(JsonObject state) {
        super("普攻替换",state); normalize();
    }
    private List<JsonObject> entries(String key){var result=new ArrayList<JsonObject>();if(state.has("basicAttacks"))state.getAsJsonObject("basicAttacks").getAsJsonArray(key).forEach(e->result.add(e.getAsJsonObject()));return result;}
    private List<JsonObject> attacks(){return entries("attacks");}
    private List<JsonObject> types(){return entries("types");}
    private JsonObject selected(){return attacks().stream().filter(a->str(a,"id").equals(selected)).findFirst().orElse(null);}
    private void normalize(){if(selected()==null)selected=attacks().isEmpty()?"":str(attacks().getFirst(),"id");}
    private String heldType(){return state.has("basicAttacks")?str(state.getAsJsonObject("basicAttacks"),"heldType"):"";}
    public void update(JsonObject next){
        if(next.get("revision").getAsLong()<state.get("revision").getAsLong())return;
        state=next;if(next.get("request").getAsLong()>=sequence)pending=false;
        if(!str(next,"message").isEmpty())notice=str(next,"message");normalize();if(client!=null)rebuild();
    }
    private int visibleTypes(){return Math.max(1,Math.min(5,(frame.width()-16)/70));}
    private int pageCount(){return Math.max(1,(types().size()+visibleTypes()-1)/visibleTypes());}
    private void back(){closed=true;client.setScreen(new GemScreen(state));}
    private JsonObject equipped(JsonObject type){return attacks().stream().filter(a->str(a,"id").equals(str(type,"equipped"))).findFirst().orElse(null);}
    private JsonArray details() {
        var lines=new ArrayList<String>();var attack=selected();
        if(attack==null){lines.add("§e暂无可用普攻");lines.add("");lines.add("通过服务器指令获得普攻后，会显示在这里。");}
        else {
            lines.add(str(attack,"name"));lines.add("§e武器类型："+str(attack,"typeName"));lines.add("");attack.getAsJsonArray("lore").forEach(v->lines.add(v.getAsString()));
            lines.add("");lines.add("§7基础攻速："+str(attack,"speed")+" 次/秒");if(yes(attack,"chargedBow"))lines.add("§7触发方式：弓蓄力释放");
            lines.add(yes(attack,"equipped")?"§a此类型已装配":"§e点击右下角装配");if(yes(attack,"active"))lines.add("§a当前手持武器正在使用此普攻");
            lines.add("");lines.add("§7同类型只能装配一个普攻");lines.add("§7新装配会替换该类型的旧普攻");lines.add("§7切换武器自动使用对应类型");lines.add("§7优先于所有 Weapon 普攻配置");
        }
        return SkillView.paragraphs(lines);
    }
    @Override void populate(JsonObject view) {
        typePage = Math.clamp(typePage,0,pageCount()-1);
        view.addProperty("attack",true); view.addProperty("heading","普攻替换"); view.addProperty("page","ATTACK");
        view.addProperty("pages",pageCount()); view.addProperty("number",typePage+1);
        view.addProperty("chosen",selected()!=null); view.addProperty("equipped",yes(selected(),"equipped"));
        view.add("details",details());
        var attacks=attacks(); var entries=view.getAsJsonArray("entries");
        for(int i=0;i<attacks.size();i++) {
            var attack=attacks.get(i); var card=SkillView.entry(attack,i);
            card.addProperty("active",str(attack,"id").equals(selected));
            card.addProperty("subtitle",SkillView.plain(str(attack,"typeName"))+(yes(attack,"equipped")?" · 已装配":""));
            entries.add(card);
        }
        var types=types(); var slots=view.getAsJsonArray("loadout");
        for(int i=typePage*visibleTypes();i<Math.min(types.size(),(typePage+1)*visibleTypes());i++) {
            var type=types.get(i); var cell=SkillView.entry(equipped(type),i);
            cell.addProperty("label",SkillView.plain(str(type,"name")));
            cell.addProperty("active",str(type,"id").equals(heldType())); cell.addProperty("locked",false);
            slots.add(cell);
        }
    }
    @Override void activate(HtmlSurface.Hit hit,int button,double x,double y) {
        if (button!=0) return;
        int i=hit.index();
        switch(hit.action()) {
            case "back" -> { back(); return; }
            case "all" -> jobSurface.scrollTo("list",0);
            case "previous" -> typePage--;
            case "next" -> typePage++;
            case "entry" -> {
                var list=attacks(); if(i<0||i>=list.size())return;
                selected=str(list.get(i),"id"); resetDetails();
            }
            case "slot" -> {
                var categories=types(); if(i<0||i>=categories.size())return;
                var type=categories.get(i); var attack=equipped(type); var list=attacks();
                if (attack==null) attack=list.stream().filter(a->str(a,"type").equals(str(type,"id"))).findFirst().orElse(null);
                if (attack==null) return;
                selected=str(attack,"id"); jobSurface.scrollTo("list",list.indexOf(attack)*36); resetDetails();
            }
            case "equip", "unequip" -> {
                var attack=selected(); if(attack==null || yes(attack,"equipped")!=hit.action().equals("unequip"))return;
                var json=request(yes(attack,"equipped")?"attack-unequip":"attack-equip");
                json.addProperty("attack",str(attack,"id")); json.addProperty("type",str(attack,"type")); submit(json);
            }
            default -> { return; }
        }
        rebuild();
    }
}
