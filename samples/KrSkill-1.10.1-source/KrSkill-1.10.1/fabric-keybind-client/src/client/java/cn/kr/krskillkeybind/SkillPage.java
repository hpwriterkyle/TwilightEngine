package cn.kr.krskillkeybind;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.twilight.fabric.api.HtmlSurface;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Shared session and logical viewport for career pages and attack replacement. */
abstract class SkillPage extends Screen {
    final HtmlSurface jobSurface = new HtmlSurface("krskill:twilight/jobs.html", "jobs");
    private final HtmlSurface cursor = new HtmlSurface("krskill:twilight/cursor.html", "cursor");
    JsonObject state;
    String notice = "";
    long sequence, sent;
    boolean pending, closed;
    private JsonObject model;
    private double uiScale;
    GemScreenLayout.Frame frame;

    SkillPage(String title, JsonObject state) {
        super(Text.literal(title));
        this.state = state;
        sequence = state.get("request").getAsLong();
    }
    public String session() { return str(state,"session"); }
    public void serverClosed() { closed=true; }
    static String str(JsonObject o,String key) { return o!=null && o.has(key) ? o.get(key).getAsString() : ""; }
    static int num(JsonObject o,String key) { return o!=null && o.has(key) ? o.get(key).getAsInt() : 0; }
    static boolean yes(JsonObject o,String key) { return o!=null && o.has(key) && o.get(key).getAsBoolean(); }
    @Override protected void init() {
        uiScale = GemScreenLayout.scale(width,height);
        width = (int)Math.floor(width/uiScale); height = (int)Math.floor(height/uiScale);
        frame = GemScreenLayout.frame(width,height);
        rebuild();
    }
    final void rebuild() { model = null; }
    final void resetDetails() { jobSurface.scrollTo("details",0); }
    final void resetScroll() { jobSurface.scrollTo("list",0); resetDetails(); }
    abstract void populate(JsonObject view);
    abstract void activate(HtmlSurface.Hit hit, int button, double x, double y);
    JsonObject carried() { return null; }
    String status() { return notice; }
    private JsonObject pageModel() {
        var view = new JsonObject();
        view.addProperty("x",frame.x()); view.addProperty("y",frame.y());
        view.addProperty("w",frame.width()); view.addProperty("h",frame.height());
        view.addProperty("pending",pending); view.addProperty("notice",pending?"正在处理…":SkillView.plain(status()));
        view.addProperty("attack",false); view.addProperty("picker",false); view.addProperty("dialog",false);
        view.addProperty("exchange",false); view.addProperty("sockets",false); view.addProperty("rageToggle",false);
        for (String array : new String[]{"tabs","entries","rows","catalog","inventory","loadout","details"}) view.add(array,new JsonArray());
        populate(view);
        return view;
    }
    @Override public final void render(DrawContext ctx,int mx,int my,float delta) {
        if (model == null) model = pageModel();
        int px=(int)(mx/uiScale), py=(int)(my/uiScale);
        ctx.getMatrices().push();
        try {
            ctx.getMatrices().scale((float)uiScale,(float)uiScale,1);
            if (!jobSurface.render(ctx,width,height,px,py,model,null)) return;
            var held = carried();
            if (held != null) {
                ctx.getMatrices().translate(px-8,py-8,400);
                cursor.render(ctx,16,16,-1,-1,SkillView.icon(held),null);
            }
        } finally { ctx.getMatrices().pop(); }
    }
    final HtmlSurface.Hit hit(double mx,double my) { return jobSurface.hit(mx/uiScale,my/uiScale); }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        if (model==null || !jobSurface.ready() || button>1) return true;
        var control=hit(mx,my);
        jobSurface.mouseClicked(mx/uiScale,my/uiScale,button);
        if (control.action().equals("close")) close();
        else if (!pending) activate(control,button,mx,my);
        return true;
    }
    @Override public boolean mouseReleased(double mx,double my,int button) {
        jobSurface.mouseReleased(mx/uiScale,my/uiScale,button); return true;
    }
    @Override public boolean mouseScrolled(double mx,double my,double horizontal,double vertical) {
        return jobSurface.mouseScrolled(mx/uiScale,my/uiScale,horizontal,vertical);
    }
    JsonObject request(String action) {
        var json=new JsonObject();json.addProperty("action",action);json.addProperty("session",session());
        json.addProperty("revision",state.get("revision").getAsLong());json.addProperty("request",++sequence);return json;
    }
    void submit(JsonObject json) {
        if (pending) return;
        pending=JobClient.act(json); sent=System.currentTimeMillis();
        if (!pending) notice="服务器连接不可用";
        rebuild();
    }
    void timeout() {}
    @Override public void tick() {
        if (pending && System.currentTimeMillis()-sent>3500) { pending=false; timeout(); notice="请求超时，请重试"; rebuild(); }
    }
    @Override public void removed() {
        jobSurface.close(); cursor.close();
        if (!closed) {
            var json=new JsonObject(); json.addProperty("action","close"); json.addProperty("session",session());
            JobClient.act(json); closed=true;
        }
    }
    @Override public boolean shouldPause() { return false; }
    @Override public void renderBackground(DrawContext ctx,int mx,int my,float delta) {}
    @Override protected void applyBlur(float delta) {}
}
