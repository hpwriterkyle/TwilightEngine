package cn.kr.krskillkeybind;

/** Viewport and business rules. DOM geometry and pointer targets are covered by TemplatesTest. */
public final class GemScreenLayoutCheck {
    private static void check(boolean pass,String message){if(!pass)throw new AssertionError(message);}
    public static void main(String[] args) {
        int[][] sizes={{320,240},{427,240},{540,352},{640,360},{960,540},{1920,1080}};
        for(int[] size:sizes) {
            double scale=GemScreenLayout.scale(size[0],size[1]);
            var frame=GemScreenLayout.frame((int)(size[0]/scale),(int)(size[1]/scale));
            check(scale>0 && scale<=1,"Logical scale");
            check(frame.x()>=6 && frame.y()>=6,"Frame has margins");
            check(frame.width()>=517 && frame.width()<=780 && frame.height()>=339 && frame.height()<=440,"Usable viewport");
            check(frame.inventoryCell(false)>=20 && frame.inventoryCell(false)*9<=frame.width()*.4-20,"Nine bag columns");
            check(frame.inventoryCell(true)*9<=frame.width()-40,"Picker fits the frame");
        }
        check(CareerPage.INSCRIPTIONS.slotCount(7)==5,"Inscription has five slots");
        check(CareerPage.navigation(true).equals(java.util.List.of(CareerPage.SOCKETS,CareerPage.EXCHANGE,CareerPage.INSCRIPTIONS,CareerPage.SKILLS)),"Selected careers have exactly four ordered tabs");
        check(!CareerPage.navigation(true).contains(CareerPage.JOBS),"Career selection is hidden after choosing");
        check(CareerPage.navigation(false).getFirst()==CareerPage.JOBS,"New players can select a career");
        check(CareerPage.initial(true,"")==CareerPage.SOCKETS,"Normal opening defaults to sockets");
        check(CareerPage.initial(true,"jobs")==CareerPage.JOBS,"Command opens career selection even with a career");
        check(!GemPurchaseChoice.confirm(false,true),"First click only selects, even at button position");
        check(!GemPurchaseChoice.confirm(true,false),"Selected icon and title only show details");
        check(GemPurchaseChoice.confirm(true,true),"Only selected card button opens confirmation");
        check(!CareerPage.RAGE.catalog().equals(CareerPage.EXCHANGE.catalog()),"Rage and ordinary catalogs are separate");
        check(CareerPage.RAGE.redeemAction().equals("gem-rage-redeem"),"Rage page uses server rage transaction");
        check(CareerPage.EXCHANGE.redeemAction().equals("gem-redeem"),"Ordinary page keeps ordinary transaction");
        check(GemPurchaseChoice.level(8,3,java.util.List.of(1,3,8))==8,"Keep selected qualifying purchase tier");
        check(GemPurchaseChoice.level(1,3,java.util.List.of(1,5,8))==5,"Choose lowest qualifying tier");
        check(GemPurchaseChoice.level(8,3,java.util.List.of())==0,"No gems shows missing-material dialog");
        check(GemPurchaseChoice.level(1,3,java.util.List.of(1,2))==0,"Low-level gems cannot be spent");
        System.out.println("GemScreenLayoutCheck: viewport, navigation and purchase rules passed at six GUI sizes");
    }
}
