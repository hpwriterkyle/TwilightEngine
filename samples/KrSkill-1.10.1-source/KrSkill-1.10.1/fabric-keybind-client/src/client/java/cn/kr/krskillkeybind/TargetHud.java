package cn.kr.krskillkeybind;

import com.google.gson.*;
import dev.twilight.fabric.api.HtmlSurface;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.util.hit.HitResult;
import org.joml.*;
import java.util.*;
import java.lang.Math;

/** Health bars anchored to interpolated world positions, shrinking with camera distance. */
final class TargetHud {
    private static final HtmlSurface bars = new HtmlSurface("krskill:twilight/targets.html", "targets");
    private static final int ROW_HEIGHT = 20;
    private static final int SIDE_WIDTH = 148;
    private static final int BAR_WIDTH = 144;
    private static final int PERCENT_WIDTH = 36;
    private static final int HUD_WIDTH = BAR_WIDTH + PERCENT_WIDTH + 5;
    private static final Map<UUID, Card> cards = new LinkedHashMap<>();
    private static Card self = new Card();
    private static Matrix4f projection;
    private static Vec3d camera;
    private static float tickDelta;
    private static long received, previous;
    private static double dt;
    private TargetHud() { }
    static void initialize() {
        WorldRenderEvents.LAST.register(context -> {
            if (!JobClient.active()) return;
            projection = new Matrix4f(context.projectionMatrix()).mul(context.positionMatrix());
            camera = context.camera().getPos(); tickDelta = context.tickCounter().getTickDelta(false);
        });
        HudRenderCallback.EVENT.register((ctx, counter) -> render(ctx));
    }
    private static long now() { return System.nanoTime() / 1000000; }
    static void reset() { bars.close(); cards.clear(); self = new Card(); projection = null; received = previous = 0; }
    static void update(JsonObject state) {
        if (state.getAsJsonArray("targets").size() > 64) return;
        long time = now(); self.updateRows(state.getAsJsonArray("self"), time);
        Set<UUID> alive = new HashSet<>();
        for (JsonElement element : state.getAsJsonArray("targets")) {
            JsonObject row = element.getAsJsonObject(); UUID id = UUID.fromString(row.get("uuid").getAsString()); alive.add(id);
            Card card = cards.computeIfAbsent(id, key -> new Card()); card.entityId = row.get("entityId").getAsInt();
            card.name = row.get("name").getAsString(); card.health(row.get("health").getAsDouble(), row.get("maxHealth").getAsDouble(), time);
            card.deadline = time + row.get("remainingMs").getAsLong(); card.updateRows(row.getAsJsonArray("attachments"), time);
        }
        cards.keySet().retainAll(alive); received = time;
    }
    private static double ease(double from, double to, double speed) { return from + (to - from) * (1 - Math.exp(-dt * speed)); }
    private static void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance(); long time = now();
        dt = previous == 0 ? 0.016 : Math.min(0.1, (time - previous) / 1000.0); previous = time;
        if (mc.player == null || mc.world == null || mc.options.hudHidden || mc.currentScreen != null) return;
        if (received == 0 || time - received > 2000) { if (received != 0) reset(); return; }
        self.animate(time);
        int width = Math.min(176, ctx.getScaledWindowWidth() - 20);
        int selfHeight = (int)Math.ceil(self.rowsHeight(ROW_HEIGHT));
        var attachments = new JsonArray();
        List<Placement> placements = new ArrayList<>();
        if (projection != null && camera != null) for (var entry : cards.entrySet()) {
            Card card = entry.getValue(); card.animate(time);
            var entity = mc.world.getEntityById(card.entityId);
            if (entity == null || !entity.getUuid().equals(entry.getKey()) || !entity.isAlive() || entity.isInvisibleTo(mc.player)
                    || time >= card.deadline || mc.player.squaredDistanceTo(entity) > 900 || entity == mc.player) continue;
            Vec3d position = entity.getLerpedPos(tickDelta);
            Vec3d anchor = position.add(0, entity.getHeight() + 0.55, 0);
            if (mc.world.raycast(new RaycastContext(camera, anchor, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player)).getType() != HitResult.Type.MISS) continue;
            Vec3d relative = anchor.subtract(camera);
            Vector4f clip = projection.transform(new Vector4f((float)relative.x, (float)relative.y, (float)relative.z, 1));
            if (clip.w <= 0 || clip.z < -clip.w || clip.z > clip.w) continue;
            float nx = clip.x / clip.w, ny = clip.y / clip.w;
            if (Math.abs(nx) > 1 || Math.abs(ny) > 1) continue;
            double distance = camera.squaredDistanceTo(position);
            float scale = TargetHudLayout.scale(distance);
            if (scale <= 0) continue;
            int w = TargetHudLayout.extent(HUD_WIDTH, scale);
            int h = TargetHudLayout.extent(22, scale);
            // Center the health bar itself over the entity; percent remains to its right.
            int x = Math.max(4, Math.min(ctx.getScaledWindowWidth() - w - 4,
                    (int)((nx + 1) * ctx.getScaledWindowWidth() / 2 - BAR_WIDTH * scale / 2)));
            int y = Math.max(4, Math.min(ctx.getScaledWindowHeight() - h - 4,
                    (int)((1 - ny) * ctx.getScaledWindowHeight() / 2) - h));
            placements.add(new Placement(card, x, y, w, h, distance, scale, false));
            if (card.rowsHeight(ROW_HEIGHT) > 1) {
                Vec3d body = position.add(0, entity.getHeight() * 0.65, 0);
                ScreenPoint center = project(body, ctx);
                if (center == null) continue;
                double left = center.x, right = center.x, radius = entity.getWidth() * 0.5;
                for (int dx : new int[]{-1, 1}) for (int dz : new int[]{-1, 1}) {
                    ScreenPoint edge = project(body.add(dx * radius, 0, dz * radius), ctx);
                    if (edge != null) { left = Math.min(left, edge.x); right = Math.max(right, edge.x); }
                }
                int sideW = TargetHudLayout.extent(SIDE_WIDTH, scale);
                int sideH = TargetHudLayout.extent((int)Math.ceil(card.rowsHeight(ROW_HEIGHT)), scale);
                int sideX = TargetHudLayout.sideX(left, right, sideW, ctx.getScaledWindowWidth());
                int sideY = Math.max(4, Math.min(ctx.getScaledWindowHeight() - sideH - 4, (int)center.y - sideH / 2));
                placements.add(new Placement(card, sideX, sideY, sideW, sideH, distance, scale, true));
            }
        }
        placements.sort(Comparator.comparingDouble(Placement::distance));
        List<Placement> placed = new ArrayList<>();
        if (selfHeight > 1 && !mc.player.isDead() && !mc.player.isSpectator())
            placed.add(new Placement(self, 10, Math.max(8, ctx.getScaledWindowHeight() - 54 - selfHeight - 20), width, selfHeight + 20, 0, 1, true));
        var targets = new JsonArray();
        for (Placement base : placements) {
            int y = base.y; boolean fits = false;
            for (int attempt = 0; attempt <= placed.size(); attempt++) {
                Placement clash = null;
                for (Placement other : placed) if (base.x < other.x + other.w + 4 && base.x + base.w + 4 > other.x && y < other.y + other.h + 4 && y + base.h + 4 > other.y) { clash = other; break; }
                if (clash == null) { fits = true; break; } y = clash.y - base.h - 4;
            }
            if (!fits || y < 4) continue;
            Placement result = new Placement(base.card, base.x, y, base.w, base.h, base.distance, base.scale, base.attachments);
            placed.add(result);
            if (!result.attachments) targets.add(view(result));
        }
        for (Placement p : placed) if (p.attachments) {
            boolean local = p.card == self;
            var block = new JsonObject();
            block.addProperty("self",local); block.addProperty("x",p.x); block.addProperty("y",p.y);
            block.addProperty("width",local ? width : SIDE_WIDTH); block.addProperty("scale",Math.round(p.scale*1000)/1000.0);
            block.add("rows",p.card.rowViews(time)); attachments.add(block);
        }
        if (targets.isEmpty() && attachments.isEmpty()) return;
        var model = new JsonObject();
        model.add("targets", targets);
        model.add("attachments", attachments);
        bars.renderHud(ctx,model);
    }
    private static JsonObject view(Placement p) {
        var item = new JsonObject();
        Card card = p.card;
        item.addProperty("name", MinecraftClient.getInstance().textRenderer.trimToWidth(card.name, BAR_WIDTH));
        item.addProperty("x", p.x); item.addProperty("y", p.y);
        item.addProperty("scale", Math.round(p.scale * 1000) / 1000.0);
        item.addProperty("hp", Math.round(BAR_WIDTH * card.smooth));
        item.addProperty("trail", Math.round(BAR_WIDTH * card.trail));
        item.addProperty("percent", Math.round(Math.max(0, Math.min(1, card.hp / card.max)) * 100));
        return item;
    }
    private record ScreenPoint(double x, double y) { }
    private static ScreenPoint project(Vec3d point, DrawContext ctx) {
        Vec3d relative = point.subtract(camera);
        Vector4f clip = projection.transform(new Vector4f((float)relative.x, (float)relative.y, (float)relative.z, 1));
        if (clip.w <= 0 || clip.z < -clip.w || clip.z > clip.w) return null;
        return new ScreenPoint((clip.x / clip.w + 1) * ctx.getScaledWindowWidth() / 2,
                (1 - clip.y / clip.w) * ctx.getScaledWindowHeight() / 2);
    }
    private record Placement(Card card, int x, int y, int w, int h, double distance, float scale, boolean attachments) { }
    private static final class Card {
        int entityId; String name = ""; long deadline, damaged; double hp, max = 20, smooth = -1, trail;
        final Map<AttachmentStyle, AttachmentProgress> rows = new EnumMap<>(AttachmentStyle.class);
        void health(double value, double maximum, long time) {
            if (!Double.isFinite(value) || !Double.isFinite(maximum) || maximum <= 0) return;
            if (value < hp) damaged = time;
            hp = value; max = maximum;
            if (smooth < 0) smooth = trail = Math.max(0, Math.min(1, hp / max));
        }
        void updateRows(JsonArray values, long time) {
            rows.values().forEach(row -> row.present = false);
            if (values == null) return;
            for (JsonElement element : values) {
                try {
                    JsonObject data = element.getAsJsonObject();
                    AttachmentStyle style = AttachmentStyle.find(data.has("id") ? data.get("id").getAsString() : null);
                    if (style == null && data.has("name")) style = AttachmentStyle.find(data.get("name").getAsString());
                    if (style == null) continue;
                    var row = rows.computeIfAbsent(style, key -> new AttachmentProgress());
                    row.update(data.get("value").getAsDouble(), data.get("max").getAsDouble(),
                            data.get("expiresMs").getAsLong(), data.get("activeMs").getAsLong(), data.get("cooldownMs").getAsLong(), time);
                } catch (RuntimeException ignored) { /* A malformed row must not hide other targets or elements. */ }
            }
        }
        void animate(long time) {
            double ratio = Math.max(0, Math.min(1, hp / max)); smooth = ease(smooth, ratio, 15);
            if (ratio >= trail) trail = ratio; else if (time - damaged > 350) trail = ease(trail, ratio, 3.8);
            for (AttachmentProgress row : rows.values()) {
                row.visibility = ease(row.visibility, row.visible(time) ? 1 : 0, 13);
                row.fill = ease(row.fill, row.ratio(time), 14);
            }
        }
        double rowsHeight(int height) { return rows.values().stream().mapToDouble(row -> row.visibility * height).sum(); }
        JsonArray rowViews(long time) {
            var data=new JsonArray();
            for (var entry : rows.entrySet()) {
                var style=entry.getKey(); var row=entry.getValue();
                if (row.visibility<=0.05) continue;
                var value=new JsonObject(); boolean active=row.active>time;
                value.addProperty("label",row.hasBuildup(time) ? number(row.value)+"/"+number(row.max)
                        : active ? "已触发 "+seconds(row.active-time) : "冷却 "+seconds(row.cooldown-time));
                value.addProperty("name",style.name); value.addProperty("symbol",style.symbol);
                value.addProperty("color","#"+Integer.toHexString(style.color).substring(2));
                value.addProperty("height",Math.round(ROW_HEIGHT*row.visibility));
                value.addProperty("alpha",Math.round(row.visibility*100)/100.0);
                value.addProperty("fill",Math.round(row.fill*1000)/10.0);
                value.addProperty("pulse",active ? Math.round(50+20*Math.sin(time/160.0))/100.0 : 0);
                data.add(value);
            }
            return data;
        }
    }
    private static String number(double n) { return n >= 10000 ? String.format(Locale.ROOT, "%.1fk", n / 1000) : String.format(Locale.ROOT, "%.0f", n); }
    private static String seconds(long ms) { return String.format(Locale.ROOT, "%.1fs", Math.max(0, ms) / 1000.0); }
}
