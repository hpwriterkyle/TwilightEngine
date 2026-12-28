package cn.krforge.ui;
/** Same logical dimensions are used for rendering and mouse coordinates. */
public record ForgeLayout(int width,int height,double scale) {
 public static boolean showReforgeResult(boolean candidate,String tab){return candidate&&"REFORGE".equals(tab);}
 public static String affixLabel(String id){return id.contains("前缀")?"前缀":id.contains("后缀")?"后缀":"词条";}

 public static ForgeLayout fit(int screenWidth,int screenHeight){
  double scale=Math.min(1.0,Math.min(Math.max(1,screenWidth-12)/600.0,Math.max(1,screenHeight-12)/300.0));
  return new ForgeLayout(Math.min(740,(int)Math.floor(Math.max(1,screenWidth-12)/scale)),Math.min(340,(int)Math.floor(Math.max(1,screenHeight-12)/scale)),scale);
 }
 public int inventoryY(){return height-81;}
 public int actionY(){return height-140;}
}
