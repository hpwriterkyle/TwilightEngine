package cn.kr.krskillkeybind;

/** Logical viewport limits only. Positions and hit areas live in the HTML document. */
public final class GemScreenLayout {
    private GemScreenLayout() {}
    public static double scale(int width,int height) {
        return Math.min(1.0,Math.min(Math.max(1,width)/530.0,Math.max(1,height)/352.0));
    }
    public static Frame frame(int screenWidth,int screenHeight) {
        int width=Math.min(780,screenWidth-12), height=Math.min(440,screenHeight-12);
        return new Frame((screenWidth-width)/2,(screenHeight-height)/2,width,height);
    }
    public record Frame(int x,int y,int width,int height) {
        public int inventoryCell(boolean picker) {
            return picker ? Math.min(34,(width-40)/9) : Math.min(26,(width-width*60/100-26)/9);
        }
    }
}
