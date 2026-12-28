package cn.krforge;

import cn.krstrengthen.service.LockedExpressionHandler;
import org.bukkit.ChatColor;
import org.bukkit.inventory.ItemStack;
import java.util.*;
import java.util.regex.Pattern;

/** Reconcile old ChaReforge snapshots only when every difference belongs to one known affix. */
final class LegacyAffixReplay {
    private static final Pattern NUMBER=Pattern.compile("[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)");
    private record Replacement(String key,int index,String value){}
    static boolean reconcile(ItemStack source,ItemStack rendered,Map<String,String> locks,
                             List<LockedExpressionHandler.SlotReplay> replay) {
        if(!Objects.equals(source.getItemMeta().getDisplayName(),rendered.getItemMeta().getDisplayName()))return false;
        var old=ForgeService.lore(source);var fresh=ForgeService.lore(rendered);
        if(old.size()!=fresh.size())return false;
        List<Replacement> changes=new ArrayList<>();Set<String> used=new HashSet<>();
        for(int line=0;line<old.size();line++){
            if(old.get(line).equals(fresh.get(line)))continue;
            var candidates=new LinkedHashMap<String,Replacement>();
            for(var slot:replay){
                if(!(slot.key().contains("前缀")||slot.key().contains("后缀"))||!slot.expression().contains("<"))continue;
                String text=ChatColor.translateAlternateColorCodes('&',slot.text());
                if(text.isBlank()||text.contains("\n")||!fresh.get(line).endsWith(text))continue;
                String prefix=fresh.get(line).substring(0,fresh.get(line).length()-text.length());
                if(!old.get(line).startsWith(prefix))continue;
                String value=old.get(line).substring(prefix.length());
                // Only the numeric value/spacing of the same attribute may differ.
                // A different stat name, removed line or external section is never guessed.
                String a=AffixVisibility.plain(text),b=AffixVisibility.plain(value);
                if(!NUMBER.matcher(a).find()||!NUMBER.matcher(a).replaceAll("#").equals(NUMBER.matcher(b).replaceAll("#")))continue;
                String id=slot.key()+"#"+slot.index();
                if(!used.contains(id))candidates.put(id,new Replacement(slot.key(),slot.index(),value));
            }
            if(candidates.size()!=1)return false;
            var chosen=candidates.values().iterator().next();
            used.add(chosen.key()+"#"+chosen.index());changes.add(chosen);
        }
        if(changes.isEmpty())return false;
        // Work on a copy: partial/ambiguous repairs must never escape.
        var updated=new LinkedHashMap<>(locks);
        for(var change:changes){
            var values=new ArrayList<>(ForgeRules.slots(updated.get(change.key())));
            if(change.index()>=values.size())return false;
            values.set(change.index(),change.value());
            updated.put(change.key(),String.join(LockedExpressionHandler.MULTI_VALUE_SEPARATOR,values));
            LockedExpressionHandler.forgetSlot(updated,change.key(),change.index());
        }
        locks.clear();locks.putAll(updated);return true;
    }
}
