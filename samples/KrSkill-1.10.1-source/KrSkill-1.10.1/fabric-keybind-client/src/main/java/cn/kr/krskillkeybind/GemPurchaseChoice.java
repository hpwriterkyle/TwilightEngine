package cn.kr.krskillkeybind;
import java.util.List;
/** Keep an explicitly chosen eligible tier; otherwise use the least eligible tier. */
public final class GemPurchaseChoice {
    public static boolean confirm(boolean selected, boolean onButton) { return selected && onButton; }
    private GemPurchaseChoice() {}
    public static int level(int selected,int minimum,List<Integer> available) {
        if(selected>=minimum&&available.contains(selected))return selected;
        return available.stream().mapToInt(Integer::intValue).filter(level->level>=minimum).min().orElse(0);
    }
}
