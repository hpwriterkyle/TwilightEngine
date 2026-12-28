package cn.kr.krskillkeybind;

import com.google.gson.JsonObject;
import dev.twilight.fabric.api.HtmlSurface;
import dev.twilight.fabric.api.SlotLayout;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.text.Text;

/** The original three-row auto-use menu. Inventory clicks, drag, hover and Shift remain vanilla. */
final class AutoAttackScreen extends GenericContainerScreen {
    private final HtmlSurface surface = new HtmlSurface("krskill:twilight/auto.html","auto");
    private final SlotLayout slots = new SlotLayout(63);
    private final JsonObject view = new JsonObject();

    static void display(JsonObject message) {
        var mc=MinecraftClient.getInstance();
        if(mc.player!=null && mc.currentScreen instanceof GenericContainerScreen screen
                && screen.getScreenHandler().getRows()==3 && screen.getTitle().getString().equals("自动攻击设置")) {
            mc.setScreen(new AutoAttackScreen(screen.getScreenHandler(),mc.player.getInventory(),screen.getTitle()));
        }
    }
    private AutoAttackScreen(GenericContainerScreenHandler handler,PlayerInventory inventory,Text title) {
        super(handler,inventory,title);
        view.addProperty("title",title.getString()); view.addProperty("inventory",inventory.getDisplayName().getString());
        for(int i=0;i<63;i++) {
            if(i<27) slots.require(i,6,16,164,56);
            else slots.require(i,6,83,164,78);
        }
        hideSlots();
    }
    private void hideSlots() { for(var slot:handler.slots) SlotLayout.move(slot,-10000,-10000); }
    @Override protected void drawBackground(DrawContext ctx,float delta,int mx,int my) {
        ctx.getMatrices().push();
        try {
            ctx.getMatrices().translate(x,y,0);
            if(surface.render(ctx,backgroundWidth,backgroundHeight,mx-x,my-y,view,slots))slots.apply(handler.slots);
            else hideSlots();
        } finally { ctx.getMatrices().pop(); }
    }
    @Override protected void drawForeground(DrawContext ctx,int mx,int my) {}
    @Override public boolean mouseClicked(double x,double y,int button) { return !surface.ready() || super.mouseClicked(x,y,button); }
    @Override public boolean mouseReleased(double x,double y,int button) { return !surface.ready() || super.mouseReleased(x,y,button); }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) { return !surface.ready() || super.mouseDragged(x,y,button,dx,dy); }
    @Override public void removed() { surface.close(); super.removed(); }
}
