package cn.kr.krskillkeybind;

import com.google.gson.*;
import dev.twilight.fabric.api.HtmlSurface;
import java.util.*;

/** Only business state and gestures. All positions, clipping, hover and controls belong to jobs.html. */
public class GemScreen extends SkillPage {
    private CareerPage page;
    private String selectedJob="", selectedCareer="";
    private int inscriptionSlot;
    private String row="", selectedSkill="", trigger="R";
    private int material=-1, tier, targetSocket=-1;
    private boolean inventoryPicker;
    private JsonObject draggedSkill;
    private record Dialog(String title, List<String> lines, String skill, int level, long revision) { boolean purchase() { return !skill.isEmpty(); } }
    private Dialog dialog;
    private String duplicateWarningKey = "";
    private boolean waitingPurchase;
    private double dragStartX, dragStartY;
    private boolean draggingSkill, inventoryPressed, draggingInventory;
    private List<List<Integer>> groups=List.of();

    public GemScreen(JsonObject state) {
        super("职业与技能",state);
        page=CareerPage.initial(!str(state,"currentJob").isEmpty(),str(state,"view")); selectedJob=str(state,"currentJob");
        normalize(); applyDuplicateWarning(state);
    }
    public GemScreen(JsonObject state, CareerPage page) { this(state); this.page=page; normalize(); }
    private JsonObject gems() { return state.getAsJsonObject("gems"); }
    private List<JsonObject> array(String name) {
        var out=new ArrayList<JsonObject>();
        if(gems()!=null&&gems().has(name)) gems().getAsJsonArray(name).forEach(e->out.add(e.getAsJsonObject()));
        return out;
    }
    private List<JsonObject> socketRows() { return gems()!=null&&gems().has("socketRows")?array("socketRows"):array("rows"); }
    private void pickSocket(int index) {
        targetSocket=index;inventoryPicker=true;jobSurface.scrollTo("inventory",0);clearMaterial();clearDrag();notice="选择背包中的技能宝石，点击即可镶嵌";rebuild();
    }
    private void equipSocket(int index,int slot) { send("gem-socket-equip","",slot,index); }
    private List<String> keys() {
        if(page==CareerPage.INSCRIPTIONS)return List.of("0","1","2","3","4");
        var out=new ArrayList<String>(); state.getAsJsonArray("slots").forEach(e->out.add(e.getAsString())); return out;
    }
    private JsonObject selected() {
        if(page==CareerPage.JOBS)return jobs().stream().filter(e->str(e,"id").equals(selectedJob)).findFirst().orElse(null);
        if(page.career())return careerEntries().stream().filter(e->careerKey(e).equals(selectedCareer)).findFirst().orElse(null);
        return (page.exchange()?array(page.catalog()):array("rows")).stream()
                .filter(e->str(e,page.exchange()?"id":"row").equals(page.exchange()?selectedSkill:row)).findFirst().orElse(null);
    }
    private List<JsonObject> stateArray(String name) {
        var out=new ArrayList<JsonObject>();if(state.has(name))state.getAsJsonArray(name).forEach(e->out.add(e.getAsJsonObject()));return out;
    }
    private List<JsonObject> jobs() { return stateArray("jobs"); }
    private List<JsonObject> careerEntries() {
        return page==CareerPage.JOBS?jobs():stateArray(page==CareerPage.INSCRIPTIONS?"passiveSkills":"skills");
    }
    private String careerKey(JsonObject entry) { return str(entry,"source")+":"+str(entry,"job")+":"+yes(entry,"ultimate")+":"+str(entry,"id"); }
    private JsonObject inscription(int index) { return state.getAsJsonArray("inscriptions").get(index).getAsJsonObject(); }
    private String sourceLabel(JsonObject entry) {
        return switch(str(entry,"source")) {
            case "PASSIVE" -> "刻印技能";case "LEARNED" -> "学习技能";case "EQUIPMENT" -> "武器技能";
            case "GEM" -> yes(entry,"ultimate")?"怒气宝石":"技能宝石";default -> yes(entry,"ultimate")?"默认怒气技能":"默认职业技能";
        };
    }
    private void careerRequest(String action) { careerRequest(action,selected()); }
    private void careerRequest(String action,JsonObject entry) {
        var json=request(action);json.addProperty("trigger",selectedSlot());
        json.addProperty("job",page==CareerPage.JOBS?selectedJob:entry==null?str(state,"currentJob"):str(entry,"job"));
        json.addProperty("source",page==CareerPage.JOBS||entry==null?"JOB":str(entry,"source"));json.addProperty("skill",str(entry,"id"));
        json.addProperty("ultimate",yes(entry,"ultimate"));submit(json);
    }
    private JsonObject inventoryItem(int slot) {
        return array("inventory").stream().filter(e->num(e,"slot")==slot&&!yes(e,"empty")).findFirst().orElse(null);
    }
    private JsonObject binding(String key) {
        if(page==CareerPage.INSCRIPTIONS) {
            String id=str(inscription(Integer.parseInt(key)),"skill"); if(id.isEmpty())return null;
            var value=new JsonObject();value.addProperty("source","PASSIVE");value.addProperty("id",id);return value;
        }
        var bindings=state.getAsJsonObject("bindings"); return bindings.has(key)?bindings.getAsJsonObject(key):null;
    }
    private JsonObject assignedSkill(String key) {
        var assigned=binding(key); if(assigned==null)return null;
        return state.getAsJsonArray(page==CareerPage.INSCRIPTIONS?"passiveSkills":"skills").asList().stream().map(JsonElement::getAsJsonObject).filter(e->
                str(e,"source").equals(str(assigned,"source"))&&str(e,"id").equals(str(assigned,"id"))
                && (!str(e,"source").equals("JOB") || str(e,"job").equals(str(assigned,"job"))&&yes(e,"ultimate")==yes(assigned,"ultimate")))
                .findFirst().orElse(null);
    }
    private void normalize() {
        if(page==CareerPage.RAGE && state.has("rageEnabled") && !yes(state,"rageEnabled"))page=CareerPage.EXCHANGE;
        var tiers=array("levels");
        if(tiers.stream().noneMatch(e->num(e,"level")==tier))tier=tiers.isEmpty()?0:num(tiers.getFirst(),"level");
        var grouped=new LinkedHashMap<Integer,List<Integer>>();
        var offers=array(page.catalog());
        for(int i=0;i<offers.size();i++)grouped.computeIfAbsent(num(offers.get(i),"minimum"),ignored->new ArrayList<>()).add(i);
        groups=new ArrayList<>();
        for (var group : grouped.values()) for (int from=0;from<group.size();from+=4)
            groups.add(group.subList(from,Math.min(from+4,group.size())));
        if(jobs().stream().noneMatch(e->str(e,"id").equals(selectedJob)))selectedJob=jobs().isEmpty()?"":str(jobs().getFirst(),"id");
        if(page.career()&&page!=CareerPage.JOBS&&selected()==null)selectedCareer=careerEntries().isEmpty()?"":careerKey(careerEntries().getFirst());
    }
    private void applyDuplicateWarning(JsonObject source) {
        if (!source.has("duplicateWarnings")) return;
        var lines = new ArrayList<String>(); source.getAsJsonArray("duplicateWarnings").forEach(value -> lines.add(value.getAsString()));
        if (lines.isEmpty()) return;
        String signature = String.join("\n", lines);
        if (!signature.equals(duplicateWarningKey)) {
            duplicateWarningKey = signature;
            if (dialog == null) dialog = new Dialog("重复装配警告", lines, "", 0, 0);
        }
    }
    public void update(JsonObject next) {
        if(next.get("revision").getAsLong()<state.get("revision").getAsLong())return;
        var held=material<0?null:inventoryItem(material);
        applyDuplicateWarning(next);
        boolean changedJob=!str(next,"currentJob").equals(str(state,"currentJob")); state=next;
        if(next.get("request").getAsLong()>=sequence) {
            pending=false;
            if(waitingPurchase && !str(next,"message").isEmpty()) {
                waitingPurchase=false; dialog=new Dialog("兑换结果",List.of(str(next,"message")),"",0,0);
            }
        }
        if(!str(next,"message").isEmpty())notice=str(next,"message");
        // A server-side inventory change invalidates the visual material selection too.
        if(held!=null&&!held.equals(inventoryItem(material)))clearMaterial();
        if(changedJob){dialog=null;waitingPurchase=false;page=str(state,"currentJob").isEmpty()?CareerPage.JOBS:CareerPage.SOCKETS;selectedJob=str(state,"currentJob");row=selectedSkill=selectedCareer="";targetSocket=-1;inventoryPicker=false;clearMaterial();clearDrag();resetScroll();}
        normalize();if(client!=null)rebuild();
    }
    private void switchPage(CareerPage next) {
        if(inventoryPicker)notice="";
        page=next;targetSocket=-1;inventoryPicker=false;resetScroll();row=selectedSkill=selectedCareer="";
        clearMaterial();clearDrag();normalize();rebuild();
    }
    private String selectedSlot() { return page==CareerPage.INSCRIPTIONS?Integer.toString(inscriptionSlot):trigger; }
    private String slotLabel(String key) { return page==CareerPage.INSCRIPTIONS?"刻印 "+(Integer.parseInt(key)+1):KrSkillKeybindClient.bindingLabel(key); }
    private boolean slotUnlocked(String key) { return page!=CareerPage.INSCRIPTIONS || yes(inscription(Integer.parseInt(key)),"unlocked"); }
    private void purchase() {
        var entry=selected();if(pending||entry==null)return;
        int minimum=num(entry,"minimum");
        var levels=array("levels").stream().filter(e->num(e,"count")>0).map(e->num(e,"level")).sorted().toList();
        int level=GemPurchaseChoice.level(tier,minimum,levels);
        if(level==0) {
            dialog=new Dialog("无法兑换",List.of("缺少 "+minimum+" 级及以上的技能宝石。","获得合适等级的技能宝石后再来兑换。"),"",0,0);
        } else {
            tier=level;
            dialog=new Dialog("确认购买",List.of(str(entry,"name"),"消耗：1 颗 "+level+" 级技能宝石","获得："+level+" 级技能，直接放入背包","是否确认兑换？"),str(entry,"id"),level,state.get("revision").getAsLong());
        }
        clearDrag();rebuild();
    }
    @Override JsonObject request(String action) {
        var json=super.request(action); json.addProperty("trigger",trigger); return json;
    }
    private void send(String action,String target,int slot,int socket) {
        if(pending)return;var json=request(action);json.addProperty("row",target);json.addProperty("inventorySlot",slot);
        json.addProperty("socket",socket);json.addProperty("gemLevel",tier);json.addProperty("skill",selectedSkill);submit(json);
    }
    private void bindSkill(JsonObject entry) {
        if(pending||entry==null)return;
        if(page==CareerPage.INSCRIPTIONS){if(slotUnlocked(selectedSlot()))careerRequest("inscription-equip",entry);return;}
        if(entry.has("row")&&!yes(entry,"fixed")){send("gem-bind",str(entry,"row"),-1,-1);return;}
        var json=request("bind");
        json.addProperty("skill",entry.has("row")?str(entry,"skillId"):str(entry,"id"));
        json.addProperty("source",entry.has("row")?"JOB":str(entry,"source"));
        json.addProperty("job",entry.has("row")?str(state,"currentJob"):str(entry,"job"));
        json.addProperty("ultimate",yes(entry,"ultimate"));submit(json);
    }
    @Override void submit(JsonObject json) {
        super.submit(json); if(!pending)waitingPurchase=false; clearMaterial(); clearDrag();
    }
    private void clearMaterial(){material=-1;inventoryPressed=draggingInventory=false;}
    private void clearDrag(){draggedSkill=null;draggingSkill=false;inventoryPressed=draggingInventory=false;}
    private void appendLines(List<String> lines,JsonObject entry,String key) {
        if(entry!=null&&entry.has(key))entry.getAsJsonArray(key).forEach(v->lines.add(v.getAsString()));
    }
    private JsonArray details() {
        var entry=selected();var raw=new ArrayList<String>();
        if(page==CareerPage.JOBS) {
            if(entry==null)raw.add("暂无可选职业");
            else {
                raw.add(str(entry,"name"));raw.add("");appendLines(raw,entry,"description");
                raw.add("");raw.add("§6"+str(entry,"passiveName"));appendLines(raw,entry,"passiveLore");
                raw.add("");raw.add("§6默认技能");
                if(entry.has("skills"))entry.getAsJsonArray("skills").forEach(v->{var ability=v.getAsJsonObject();raw.add((yes(ability,"ultimate")?"§e怒气 · ":"§f")+str(ability,"name"));});
                if(!yes(entry,"available"))raw.add("§c当前没有选择该职业的权限");
            }
        } else if(page.career()) {
            if(entry!=null) {
                raw.add(str(entry,"name"));raw.add("§e"+sourceLabel(entry));
                if(num(entry,"level")>0)raw.add("等级 "+num(entry,"level"));raw.add("");appendLines(raw,entry,"lore");
                raw.add("");raw.add("冷却："+str(entry,"cooldown")+" 秒");
                if(page==CareerPage.INSCRIPTIONS)raw.add("触发方式："+str(entry,"passiveTrigger"));
                else {raw.add("魔力消耗："+str(entry,"mana"));raw.add("施法时间："+str(entry,"castTime")+" 秒");if(yes(entry,"ultimate"))raw.add("§6怒气消耗："+str(entry,"rage"));}
            } else raw.add(page==CareerPage.INSCRIPTIONS?"暂无可装配刻印":"暂无可装配技能");
            raw.add("");
            if(page==CareerPage.INSCRIPTIONS) {
                raw.add("初始两个刻印槽，其余需等级及金币解锁");raw.add("玩家等级："+str(state,"inscriptionLevel"));
                if(entry!=null) {
                    raw.add("刻印等级："+num(entry,"level")+" / "+num(entry,"maxLevel"));
                    raw.add("刻印种类："+str(entry,"inscriptionType")+(num(entry,"inscriptionTypeLimit")>=0?"（最多 "+num(entry,"inscriptionTypeLimit")+" 个）":""));
                    if(yes(entry,"upgradeAvailable")) raw.add("升级材料："+str(entry,"upgradeMaterial")+" × "+num(entry,"upgradeCost"));
                    else if(num(entry,"level")>=num(entry,"maxLevel")) raw.add("已达到最高等级");
                }
                var socket=inscription(inscriptionSlot);
                if(!yes(socket,"unlocked")){raw.add("解锁等级："+str(socket,"level"));raw.add("解锁费用："+str(socket,"coins")+" 金币");}
            }
            raw.add("左键拖动到下方槽位装配");raw.add("右键槽位卸下");
        } else if(entry!=null) {
            raw.add(str(entry,"name"));raw.add("最低宝石等级："+num(entry,"minimum"));
            if(yes(entry,"ultimate"))raw.add("§6怒气消耗："+str(entry,"rage"));
            appendLines(raw,entry,"lore");
            if(!yes(entry,"available"))raw.add("缺少对应等级及以上的技能宝石");raw.add("点击技能名下方的兑换按钮后确认购买");
        }
        return SkillView.paragraphs(raw);
    }
    private void startSkillDrag(JsonObject skill,double mx,double my) {
        clearMaterial();draggedSkill=skill;draggingSkill=false;dragStartX=mx;dragStartY=my;
    }
    private void pressSlot(int slot,int button,double mx,double my) {
        if(page==CareerPage.INSCRIPTIONS) {
            inscriptionSlot=slot;if(button==1&&binding(selectedSlot())!=null)careerRequest("inscription-clear");
            else if(button==0&&slotUnlocked(selectedSlot())) {var skill=assignedSkill(selectedSlot());if(skill!=null)startSkillDrag(skill,mx,my);}
            rebuild();return;
        }
        trigger=keys().get(slot);
        if(button==1&&binding(trigger)!=null) {
            if(material>=0) {
                var assigned=assignedSkill(trigger);String target="";
                if(assigned!=null) {
                    if(str(assigned,"source").equals("GEM"))target=str(assigned,"id");
                    else if(str(assigned,"source").equals("JOB")) for(var entry:array("rows"))if(yes(entry,"fixed")&&str(entry,"skillId").equals(str(assigned,"id"))&&yes(entry,"ultimate")==yes(assigned,"ultimate"))target=str(entry,"row");
                }
                if(!target.isEmpty())send("gem-modify",target,material,-1);
            } else {
                String source=str(binding(trigger),"source");
                send(source.equals("JOB")||source.equals("GEM")?"gem-unequip":"unbind","",-1,-1);
            }
        }
        else if(button==0&&material<0) {var skill=assignedSkill(trigger);if(skill!=null)startSkillDrag(skill,mx,my);}
        rebuild();return;
    }
    private List<CareerPage> tabs() { return CareerPage.navigation(!str(state,"currentJob").isEmpty()); }
    private boolean rageToggle() { return page.exchange() && (!state.has("rageEnabled") || yes(state,"rageEnabled")); }
    private boolean canSelect() { return yes(selected(),"available") && !selectedJob.equals(str(state,"currentJob")); }
    @Override void populate(JsonObject view) {
        view.addProperty("page",page.name()); view.addProperty("heading","职业与技能 · "+page.label());
        view.addProperty("picker",inventoryPicker); view.addProperty("sockets",page==CareerPage.SOCKETS);
        view.addProperty("exchange",page.exchange()); view.addProperty("rageToggle",rageToggle());
        view.addProperty("attacks",state.has("basicAttacks"));
        var tabs=view.getAsJsonArray("tabs");
        for(var tab:tabs()) {
            var choice=new JsonObject(); choice.addProperty("id",tab.name()); choice.addProperty("label",tab.label());
            choice.addProperty("active",tab==page || tab==CareerPage.EXCHANGE && page==CareerPage.RAGE); tabs.add(choice);
        }
        var loadout=view.getAsJsonArray("loadout");
        for(String key:keys()) {
            var cell=SkillView.entry(assignedSkill(key),loadout.size());
            cell.addProperty("label",slotLabel(key)); cell.addProperty("active",selectedSlot().equals(key));
            cell.addProperty("locked",!slotUnlocked(key)); loadout.add(cell);
        }
        var entry=selected(); view.addProperty("chosen",entry!=null); view.addProperty("bound",binding(selectedSlot())!=null);
        if(page.career()) {
            var list=view.getAsJsonArray("entries");
            for(var value:careerEntries()) {
                var card=SkillView.entry(value,list.size()); card.addProperty("active",value==entry);
                String hint=page==CareerPage.JOBS ? (str(value,"id").equals(str(state,"currentJob"))?"当前职业":"查看介绍") : sourceLabel(value);
                if(page!=CareerPage.JOBS && num(value,"level")>0) hint+=" · Lv."+num(value,"level");
                card.addProperty("subtitle",hint); list.add(card);
            }
            view.addProperty("current",selectedJob.equals(str(state,"currentJob")));
            view.addProperty("canSelect",page==CareerPage.JOBS && canSelect());
            view.addProperty("locked",!slotUnlocked(selectedSlot()));
            view.addProperty("coins",page==CareerPage.INSCRIPTIONS?str(inscription(inscriptionSlot),"coins"):"");
            view.addProperty("upgrade",yes(entry,"upgradeAvailable")); view.addProperty("legacy",yes(state,"legacyJewelry"));
        } else if(page.exchange()) {
            view.addProperty("tier",tier); view.addProperty("levels",!array("levels").isEmpty());
            var catalog=view.getAsJsonArray("catalog"); var all=array(page.catalog());
            for(var group:groups) {
                var section=new JsonObject(); section.addProperty("level",num(all.get(group.getFirst()),"minimum"));
                var items=new JsonArray(); section.add("items",items); catalog.add(section);
                for(int i:group) {
                    var value=all.get(i); var cell=SkillView.entry(value,i); cell.addProperty("active",value==entry);
                    cell.addProperty("available",yes(value,"available")); items.add(cell);
                }
            }
        } else {
            view.addProperty("locked",false); view.addProperty("material",material>=0); view.addProperty("target",targetSocket+1);
            int columns=9;
            int size=frame.inventoryCell(inventoryPicker);
            view.addProperty("columns",columns); view.addProperty("size",size);
            var inventory=view.getAsJsonArray("inventory");
            var bySlot=new JsonObject[36];
            for(var value:array("inventory")) {
                int slot=num(value,"slot"); if(slot>=0 && slot<36)bySlot[slot]=value;
            }
            for(int i=0;i<36;i++) {
                int index=(i+9)%36; var value=bySlot[index]; var cell=SkillView.entry(value,index);
                cell.addProperty("count",num(value,"count")); cell.addProperty("active",material==index); inventory.add(cell);
            }
            var rows=view.getAsJsonArray("rows");
            for(var value:socketRows()) {
                int index=rows.size(); var description=value.has("description")?value.getAsJsonObject("description"):value;
                var card=SkillView.entry(description,index); card.addProperty("vacant",yes(value,"empty"));
                card.addProperty("active",!row.isEmpty() && str(value,"row").equals(row)); card.addProperty("level",num(value,"level"));
                var supports=new JsonArray(); card.add("supports",supports); rows.add(card);
                if (yes(value,"empty")) continue;
                var binds=new ArrayList<String>();
                value.getAsJsonArray("bindings").forEach(e->binds.add(KrSkillKeybindClient.bindingLabel(e.getAsString())));
                card.addProperty("subtitle",(yes(value,"fixed")?"默认":yes(value,"ultimate")?"怒气":"技能")+" · "+(binds.isEmpty()?"未绑定":String.join(" / ",binds)));
                for(int j=0;j<=5;j++) {
                    var item=j==0?value:value.getAsJsonArray("supports").get(j-1).getAsJsonObject();
                    var cell=SkillView.entry(item,index*6+j); cell.addProperty("locked",j>num(value,"slots"));
                    cell.addProperty("unique",yes(item,"uniqueInscription")); supports.add(cell);
                }
            }
        }
        if(page!=CareerPage.SOCKETS) view.add("details",details());
        if(dialog!=null) {
            view.addProperty("dialog",true); view.addProperty("purchase",dialog.purchase());
            view.addProperty("caption",dialog.title()); view.add("message",SkillView.paragraphs(dialog.lines()));
        }
    }
    @Override String status() {
        return material<0 ? notice : yes(inventoryItem(material),"uniqueInscription") ? "独特刻印：左键空辅助槽镶嵌；每技能限一个" : "已选材料：辅助槽左键镶嵌，技能右键升级；原格取消";
    }
    @Override JsonObject carried() { return dialog!=null ? null : material>=0 ? inventoryItem(material) : draggingSkill ? draggedSkill : null; }
    private void closePicker() { inventoryPicker=false; targetSocket=-1; notice=""; jobSurface.scrollTo("inventory",0); rebuild(); }
    private void confirm() {
        if(!dialog.purchase()) return;
        if(dialog.revision()!=state.get("revision").getAsLong()) {
            dialog=new Dialog("信息已更新",List.of("背包或技能数据已变化，请重新选择后确认。"),"",0,0); return;
        }
        selectedSkill=dialog.skill(); tier=dialog.level(); dialog=null; waitingPurchase=true;
        send(page.redeemAction(),"",-1,-1);
    }
    private void inventory(int index,int button,double mx,double my) {
        if(index<0 || index>=36) return;
        var entry=inventoryItem(index);
        if(inventoryPicker) {
            if(button!=0)return;
            if(yes(entry,"skillGem")) { equipSocket(targetSocket,index); closePicker(); }
            else notice="请选择当前职业的技能宝石";
        } else if(button==0) {
            clearDrag(); material=material==index||entry==null?-1:index;
            inventoryPressed=material>=0; dragStartX=mx; dragStartY=my;
        } else if(material>=0)send("gem-bag-modify","",material,index);
    }
    private void socket(int index,int support,int button,double mx,double my) {
        var rows=socketRows(); if(index<0||index>=rows.size())return;
        var entry=rows.get(index);
        if(yes(entry,"empty")) {
            if(button==0) {
                if(material>=0&&yes(inventoryItem(material),"skillGem"))equipSocket(index,material);
                else pickSocket(index);
            }
            return;
        }
        row=str(entry,"row");
        if(support>0) {
            if(support>num(entry,"slots"))notice="此辅助槽尚未解锁";
            else if(material>=0)send("gem-support-insert",row,material,support-1);
            else if(button==1)send("gem-support-remove",row,-1,support-1);
        } else if(button==1)send(material>=0?"gem-modify":"gem-remove",row,material,-1);
        else if(material<0)startSkillDrag(entry,mx,my);
    }
    @Override void activate(HtmlSurface.Hit hit,int button,double mx,double my) {
        String action=hit.action(); int index=hit.index();
        if(dialog!=null) {
            if(button==0 && action.equals("dismiss"))dialog=null;
            else if(button==0 && action.equals("confirm")) confirm();
            rebuild(); return;
        }
        if(button!=0 && !Set.of("slot","bag","socket","support").contains(action))return;
        switch(action) {
            case "tab" -> { for(var tab:tabs())if(tab.name().equals(hit.id()))switchPage(tab); }
            case "rage" -> { if(rageToggle())switchPage(page==CareerPage.RAGE?CareerPage.EXCHANGE:CareerPage.RAGE); }
            case "auto" -> { if(state.has("basicAttacks"))submit(request("auto-settings")); }
            case "attacks" -> { if(state.has("basicAttacks")) { closed=true; client.setScreen(new AttackScreen(state)); } return; }
            case "back" -> closePicker();
            case "slot" -> { if(index>=0 && index<keys().size())pressSlot(index,button,mx,my); }
            case "bag" -> { if(page==CareerPage.SOCKETS)inventory(index,button,mx,my); }
            case "socket", "support" -> {
                if(page!=CareerPage.SOCKETS || inventoryPicker || index<0)return;
                boolean nested=action.equals("support"); socket(nested?index/6:index,nested?index%6:0,button,mx,my);
            }
            case "entry" -> {
                var entries=careerEntries(); if(!page.career()||index<0||index>=entries.size())return;
                var value=entries.get(index);
                if(page==CareerPage.JOBS)selectedJob=str(value,"id");
                else { selectedCareer=careerKey(value); startSkillDrag(value,mx,my); }
                resetDetails();
            }
            case "offer", "buy" -> {
                var list=array(page.catalog()); if(!page.exchange()||index<0||index>=list.size())return;
                String id=str(list.get(index),"id");
                boolean buy=GemPurchaseChoice.confirm(id.equals(selectedSkill),action.equals("buy"));
                selectedSkill=id; resetDetails(); if(buy)purchase();
            }
            case "tier" -> {
                var levels=array("levels"); if(!page.exchange()||levels.isEmpty())return;
                int at=0; for(int i=0;i<levels.size();i++)if(num(levels.get(i),"level")==tier)at=i;
                tier=num(levels.get((at+1)%levels.size()),"level");
            }
            case "select" -> { if(page==CareerPage.JOBS && canSelect())careerRequest("select"); }
            case "equip" -> {
                if(page==CareerPage.INSCRIPTIONS && !slotUnlocked(selectedSlot()))careerRequest("inscription-unlock");
                else if(page==CareerPage.INSCRIPTIONS || page==CareerPage.SKILLS || page==CareerPage.SOCKETS)bindSkill(selected());
            }
            case "unequip" -> {
                if(binding(selectedSlot())==null)return;
                if(page==CareerPage.INSCRIPTIONS)careerRequest("inscription-clear");
                else if(page==CareerPage.SKILLS)careerRequest("unbind");
                else if(page==CareerPage.SOCKETS)send("unbind","",-1,-1);
            }
            case "upgrade" -> { if(page==CareerPage.INSCRIPTIONS && yes(selected(),"upgradeAvailable"))careerRequest("inscription-upgrade"); }
            case "recover" -> { if(page==CareerPage.INSCRIPTIONS && yes(state,"legacyJewelry"))careerRequest("recover-jewelry"); }
            case "install" -> { if(page==CareerPage.SOCKETS && material>=0)send("gem-equip","",material,-1); }
            default -> { return; }
        }
        rebuild();
    }
    @Override public boolean mouseDragged(double mx,double my,int button,double dx,double dy) {
        if(button==0 && dialog==null && Math.hypot(mx-dragStartX,my-dragStartY)>3) {
            draggingSkill=draggedSkill!=null; draggingInventory=inventoryPressed;
        }
        return true;
    }
    @Override public boolean mouseReleased(double mx,double my,int button) {
        super.mouseReleased(mx,my,button);
        if(button!=0 || dialog!=null || pending)return true;
        var hit=hit(mx,my); int i=hit.index();
        if((draggingSkill||draggingInventory) && hit.action().equals("slot") && i>=0 && i<keys().size()) {
            if(page==CareerPage.INSCRIPTIONS)inscriptionSlot=i;else trigger=keys().get(i);
            if(draggingSkill)bindSkill(draggedSkill);
            else if(material>=0&&!str(inventoryItem(material),"instance").isEmpty())send("gem-equip","",material,-1);
            rebuild();
        } else if(draggingInventory && material>=0 && page==CareerPage.SOCKETS && hit.action().equals("socket")) {
            var rows=socketRows(); if(i>=0 && i<rows.size() && yes(rows.get(i),"empty"))equipSocket(i,material);
        }
        clearDrag(); return true;
    }
    @Override void timeout() { waitingPurchase=false; }
    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if(key==org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
            if(dialog!=null) { dialog=null; rebuild(); return true; }
            if(inventoryPicker) { closePicker(); return true; }
        }
        return super.keyPressed(key,scan,modifiers);
    }
}
