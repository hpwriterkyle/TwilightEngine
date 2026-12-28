package cn.krforge;
import java.util.*;
/** Pure rules shared by item operations and regression tests. */
public final class ForgeRules {
 public static List<String> slots(String v){return v==null||v.isEmpty()?List.of():Arrays.asList(v.split("\u001f",-1));}
 public static int integer(String v){try{return Integer.parseInt(v);}catch(Exception e){throw new IllegalArgumentException("强化系数缺失或无效");}}
 public static boolean canInherit(String a,String b,int from,int to){return a!=null&&a.equals(b)&&from>to&&to>=0;}
 public static List<Integer> unlocked(int size,Set<Integer> locked){var out=new ArrayList<Integer>();for(int i=0;i<size;i++)if(!locked.contains(i))out.add(i);return out;}
 public static List<String> diff(List<String> a,List<String>b){var out=new ArrayList<String>();int n=Math.max(a.size(),b.size());for(int i=0;i<n;i++){String x=i<a.size()?a.get(i):"",y=i<b.size()?b.get(i):"";if(!x.equals(y)){out.add("§c− "+x);out.add("§a+ "+y);}}return out;}
}
