package cn.krforge.client;

import cn.krforge.ui.ForgeLayout;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.twilight.fabric.api.HtmlSurface;
import dev.twilight.fabric.api.SlotLayout;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** The document owns every control. Vanilla retains the real container, carried stack and inventory protocol. */
public final class ForgeScreen extends GenericContainerScreen {
    private final HtmlSurface workshop = new HtmlSurface("krforge:twilight/workshop.html", "workshop");
    private double uiScale;
    private int page, pages;
    private String selected = "", session = "";
    private SlotLayout slots;
    private boolean target, pending;
    private JsonObject source, view;
    private JsonArray rows;

    public ForgeScreen(GenericContainerScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
    }
    @Override protected void init() {
        var layout = ForgeLayout.fit(width, height);
        uiScale = layout.scale();
        backgroundWidth = layout.width(); backgroundHeight = layout.height();
        width = (int)Math.ceil(width/uiScale); height = (int)Math.ceil(height/uiScale);
        super.init();
        slots = null; source = null;
        hideSlots();
    }
    private void hideSlots() {
        for (var slot : handler.slots) SlotLayout.move(slot, -10000, -10000);
    }
    private void prepare() {
        var state = KrForgeClient.state;
        String tab = state.has("tab") ? state.get("tab").getAsString() : "REFORGE";
        boolean showTarget = tab.equals("INHERIT") || handler.getSlot(19).hasStack();
        if (source == state && showTarget == target) return;
        source = state;
        if (slots == null || showTarget != target) {
            target = showTarget;
            slots = new SlotLayout(handler.slots.size());
            for (int id : new int[]{10,12,14,19}) {
                if (id != 19 || target) slots.require(id, 5, 32, 174, backgroundHeight-178);
            }
            for (int id=54; id<handler.slots.size(); id++) slots.require(id, 5, backgroundHeight-90, 174, 88);
            hideSlots();
        }
        String current = state.has("session") ? state.get("session").getAsString() : "";
        if (!current.equals(session)) { page = 0; selected = ""; session = current; }
        pending = state.has("candidate") && state.get("candidate").getAsBoolean();
        boolean result = ForgeLayout.showReforgeResult(pending, tab);
        rows = state.has("comparisons") ? state.getAsJsonArray("comparisons") : new JsonArray();
        int perPage = Math.max(2, (backgroundHeight-93)/36);
        pages = Math.max(1, (rows.size()+perPage-1)/perPage);
        page = Math.clamp(page, 0, pages-1);
        view = new JsonObject();
        view.addProperty("tab", tab); view.addProperty("target", target);
        view.addProperty("pending", pending); view.addProperty("result", result);
        view.addProperty("number", page+1); view.addProperty("pages", pages);
        view.addProperty("stride", (backgroundHeight-93)/perPage);
        var cards = new JsonArray();
        for (int i=page*perPage; i<Math.min(rows.size(), (page+1)*perPage); i++) {
            var row = rows.get(i).getAsJsonObject();
            String id = row.get("id").getAsString();
            var card = new JsonObject();
            card.addProperty("index", i); card.addProperty("active", id.equals(selected));
            card.addProperty("label", ForgeLayout.affixLabel(id)); card.addProperty("prefix", id.contains("前缀"));
            card.add("locked", row.get("locked")); card.add("changed", row.get("changed"));
            card.addProperty("before", Formatting.strip(row.get("original").getAsString()));
            card.addProperty("after", Formatting.strip(row.get("candidate").getAsString()));
            cards.add(card);
        }
        view.add("cards", cards);
    }
    @Override protected void drawBackground(DrawContext ctx, float delta, int mx, int my) {
        prepare();
        ctx.getMatrices().push();
        try {
            ctx.getMatrices().translate(x,y,0);
            if (workshop.render(ctx,backgroundWidth,backgroundHeight,mx-x,my-y,view,slots)) slots.apply(handler.slots);
            else hideSlots(); // An incomplete resource override must never leave clickable ghost slots.
        } finally { ctx.getMatrices().pop(); }
    }
    @Override protected void drawForeground(DrawContext ctx,int mx,int my) {}
    @Override public void render(DrawContext ctx,int mx,int my,float delta) {
        ctx.getMatrices().push();
        try {
            ctx.getMatrices().scale((float)uiScale,(float)uiScale,1);
            super.render(ctx,(int)(mx/uiScale),(int)(my/uiScale),delta);
        } finally { ctx.getMatrices().pop(); }
    }
    private void turn(int amount) { page = Math.clamp(page+amount,0,pages-1); source = null; }
    private void activate(HtmlSurface.Hit hit) {
        String action = hit.action(), affix = "";
        switch (action) {
            case "prev" -> { turn(-1); return; }
            case "next" -> { turn(1); return; }
            case "tab:REFORGE", "tab:STRENGTHEN", "tab:INHERIT" -> { if (pending) return; }
            case "accept", "cancel" -> { if (!pending) return; }
            case "execute" -> {}
            case "select", "toggle" -> {
                int i = hit.index();
                if (pending || i < 0 || i >= rows.size()) return;
                var row = rows.get(i).getAsJsonObject();
                if (action.equals("toggle")) {
                    if ("—".equals(Formatting.strip(row.get("original").getAsString()))) return;
                    action = row.get("locked").getAsBoolean() ? "unlock" : "lock";
                }
                selected = affix = row.get("id").getAsString(); source = null;
            }
            default -> { return; }
        }
        KrForgeClient.action(action,affix);
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        mx/=uiScale; my/=uiScale;
        if (!workshop.ready() || source != KrForgeClient.state) return true;
        var hit = workshop.hit(mx-x,my-y);
        if (hit.action().isEmpty()) return super.mouseClicked(mx,my,button);
        if (button == 0) activate(hit);
        return true;
    }
    @Override public boolean mouseReleased(double mx,double my,int button) {
        return !workshop.ready() || super.mouseReleased(mx/uiScale,my/uiScale,button);
    }
    @Override public boolean mouseDragged(double mx,double my,int button,double dx,double dy) {
        return !workshop.ready() || super.mouseDragged(mx/uiScale,my/uiScale,button,dx/uiScale,dy/uiScale);
    }
    @Override public boolean mouseScrolled(double mx,double my,double horizontal,double vertical) {
        if (workshop.ready() && mx/uiScale-x >= 192 && vertical != 0) { turn(vertical<0?1:-1); return true; }
        return super.mouseScrolled(mx/uiScale,my/uiScale,horizontal,vertical);
    }
    @Override public void removed() { workshop.close(); super.removed(); }
}
