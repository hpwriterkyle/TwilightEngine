package cn.krforge;
import java.util.*;
import java.util.regex.*;
/** Visibility is read from template conditions and existing Lore, never inferred by deleting rendered lines. */
public final class AffixVisibility {
 private static final Pattern QUALITY=Pattern.compile("<b:<l:品质>:([^>]+)>");
 private static final Pattern RANDOM=Pattern.compile("<(s_only|s):([^<>]+)>");
 public record Slots(Set<String> declared,Set<String> visible){}
 public static Slots slots(List<String> template,Map<String,String> locks){
  Set<String> declared=new HashSet<>(),visible=new HashSet<>();Map<String,Integer> counts=new HashMap<>();
  for(String line:template){boolean show=true;Matcher condition=QUALITY.matcher(line);while(condition.find())show &= Arrays.asList(condition.group(1).split(":")).contains(locks.get("品质"));
   Matcher token=RANDOM.matcher(line);while(token.find()){String key=token.group(2);int index=counts.getOrDefault(key,0);counts.put(key,index+1);String id=key+"#"+index;declared.add(id);if(show)visible.add(id);}
  }return new Slots(declared,visible);
 }
 public static String plain(String s){return s==null?"":s.replaceAll("(?i)[§&][0-9a-fk-or]","").replaceAll("\\s+","").trim();}
 public static boolean consumeLore(List<String> available,String text){String wanted=plain(text);if(wanted.isEmpty()||wanted.contains("<")||wanted.contains("DeleteLore"))return false;var pieces=Arrays.stream(text.split("\\n")).map(AffixVisibility::plain).filter(v->!v.isEmpty()).toList();var copy=new ArrayList<>(available);for(String piece:pieces){int at=copy.indexOf(piece);if(at<0)return false;copy.remove(at);}available.clear();available.addAll(copy);return true;}
}
