package dev.twilight.fabric;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.twilight.fabric.HudLayout.Part;
import dev.vellum.mod.client.DocumentDriver;
import dev.vellum.mod.client.render.McCanvas;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import org.slf4j.LoggerFactory;

import java.util.EnumSet;
import java.util.Locale;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

/** Local-only, drawn inside vanilla's HUD pass, not on the remote plugin overlay channel. */
public final class PlayerHud implements DocumentDriver.Owner {
    public static final PlayerHud INSTANCE = new PlayerHud();
    private static final String PAGE = "twilight:twilight/player.html";
    private final EnumSet<Part> enabled = EnumSet.noneOf(Part.class);
    private final HudLayout layout = new HudLayout();
    private final McCanvas.SlotSink slots = layout::place;
    private DocumentDriver driver;
    private JsonObject last;
    private final EnumSet<Part> lastVisible = EnumSet.noneOf(Part.class);
    private int width, height;
    private boolean dirty;

    private PlayerHud() {}
    @Override public McCanvas.SlotSink slots() { return slots; }
    @Override public void closeDocument() { reset(); }
    public HudLayout layout() { return layout; }
    public boolean enabled() { return !enabled.isEmpty(); }
    void tick(Minecraft mc) { dirty = true; }

    LiteralArgumentBuilder<FabricClientCommandSource> commands() {
        var hud = literal("hud").then(target("all", EnumSet.allOf(Part.class)));
        for (Part part : Part.values()) hud.then(target(part.key, EnumSet.of(part)));
        return hud;
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> target(String key, EnumSet<Part> parts) {
        return literal(key).executes(ctx -> change(ctx.getSource(), parts, !enabled.containsAll(parts)))
                .then(literal("on").executes(ctx -> change(ctx.getSource(), parts, true)))
                .then(literal("off").executes(ctx -> change(ctx.getSource(), parts, false)));
    }

    int toggleXp(FabricClientCommandSource source) {
        return change(source, EnumSet.of(Part.XP), !enabled.contains(Part.XP));
    }

    private int change(FabricClientCommandSource source, EnumSet<Part> parts, boolean on) {
        source.sendFeedback(Component.literal("[Twilight] " + change(parts, on)));
        return 1;
    }

    String control(String target, String mode) {
        var parts = target.equals("all") ? EnumSet.allOf(Part.class) : EnumSet.of(Part.valueOf(target.toUpperCase(Locale.ROOT)));
        return change(parts, mode.equals("toggle") ? !enabled.containsAll(parts) : mode.equals("on"));
    }

    private String change(EnumSet<Part> parts, boolean on) {
        if (on) enabled.addAll(parts); else enabled.removeAll(parts);
        dirty = true;
        if (enabled.isEmpty()) reset();
        return "本地 HTML HUD：" + (enabled.isEmpty() ? "已恢复原版" : enabled);
    }

    void reset() {
        enabled.clear();
        layout.begin(0, 0);
        width = height = 0;
        last = null;
        var old = driver;
        driver = null;
        if (old != null) old.close();
    }

    /** Prepare the very same frame that the individual Gui injections will consult. */
    public void render(GuiGraphics g, boolean vehicleHearts) {
        layout.begin(g.guiWidth(), g.guiHeight());
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (!enabled() || mc.options.hideGui || p == null || mc.gameMode == null || mc.getCameraEntity() != p
                || mc.gameMode.getPlayerMode() == GameType.SPECTATOR) return;
        try {
            var visible = enabled.clone();
            if (!mc.gameMode.canHurtPlayer()) {
                visible.remove(Part.HEALTH);
                visible.remove(Part.ARMOR);
                visible.remove(Part.FOOD);
            }
            if (vehicleHearts) visible.remove(Part.FOOD);
            if (!mc.gameMode.hasExperience() || p.jumpableVehicle() != null) visible.remove(Part.XP);
            if (visible.isEmpty()) return;
            if (driver == null) driver = new DocumentDriver(this, PAGE, null, -1);
            if (dirty || last == null || !lastVisible.equals(visible)) {
                publish(sample(p, visible));
                lastVisible.clear();
                lastVisible.addAll(visible);
                dirty = false;
            }
            if (width != g.guiWidth() || height != g.guiHeight()) {
                width = g.guiWidth();
                height = g.guiHeight();
                driver.resize(width, height);
            }
            if (driver.document() == null) return; // also covers missing resources, until a reload
            driver.extract(g, -1, -1);
            if (driver == null) return; // vellum.close()
            if (!PAGE.equals(driver.url())) { reset(); return; }
            layout.finish(driver.document(), visible);
        } catch (RuntimeException failure) {
            LoggerFactory.getLogger("TwilightEngine").warn("Restoring vanilla HUD", failure);
            reset();
        }
    }

    private static JsonObject flags(EnumSet<Part> parts) {
        var show = new JsonObject();
        for (var part : Part.values()) show.addProperty(part.key, parts.contains(part));
        return show;
    }

    private void publish(JsonObject next) {
        if (last == null) driver.push(next);
        else {
            var changes = new JsonObject();
            next.entrySet().forEach(e -> {
                if (!e.getValue().equals(last.get(e.getKey()))) changes.add(e.getKey(), e.getValue());
            });
            if (changes.size() == 1) {
                var entry = changes.entrySet().iterator().next();
                driver.patch(entry.getKey(), entry.getValue());
            } else if (changes.size() > 1) driver.merge(changes);
        }
        last = next;
    }

    private static JsonObject sample(LocalPlayer p, EnumSet<Part> visible) {
        var data = new JsonObject();
        data.add("show", flags(visible));
        data.addProperty("health", p.getHealth());
        data.addProperty("maxHealth", p.getMaxHealth());
        data.addProperty("absorption", p.getAbsorptionAmount());
        data.addProperty("hurt", p.hurtTime > 0);
        data.addProperty("poisoned", p.hasEffect(MobEffects.POISON));
        data.addProperty("withered", p.hasEffect(MobEffects.WITHER));
        data.addProperty("frozen", p.isFullyFrozen());
        data.addProperty("armor", p.getArmorValue());
        data.addProperty("food", p.getFoodData().getFoodLevel());
        data.addProperty("saturation", p.getFoodData().getSaturationLevel());
        data.addProperty("hungry", p.hasEffect(MobEffects.HUNGER));
        data.addProperty("air", p.getAirSupply());
        data.addProperty("maxAir", p.getMaxAirSupply());
        data.addProperty("level", p.experienceLevel);
        data.addProperty("progress", Math.clamp(Math.round(p.experienceProgress * 100), 0, 100));
        data.addProperty("selected", p.getInventory().selected);
        data.addProperty("mainArm", p.getMainArm() == HumanoidArm.LEFT ? "left" : "right");
        var hotbar = new JsonArray(9);
        for (int i = 0; i < 9; i++) hotbar.add(item(p, p.getInventory().getItem(i)));
        data.add("hotbar", hotbar);
        data.add("mainHand", hotbar.get(p.getInventory().selected));
        data.add("offHand", item(p, p.getOffhandItem()));
        // Armor alone must clear extra rows of vanilla hearts (including absorption).
        int rows = Math.max(1, (int) Math.ceil((p.getMaxHealth() + Math.ceil(p.getAbsorptionAmount())) / 20));
        data.addProperty("extraHeartHeight", (rows - 1) * Math.max(3, 12 - rows));
        return data;
    }

    // Public display fields only. Native slot drawing still receives the original, unmodified stack.
    private static JsonObject item(LocalPlayer player, ItemStack stack) {
        var info = new JsonObject();
        info.addProperty("id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        info.addProperty("count", stack.getCount());
        info.addProperty("damage", stack.getDamageValue());
        info.addProperty("maxDamage", stack.getMaxDamage());
        info.addProperty("foil", stack.hasFoil());
        info.addProperty("cooldown", player.getCooldowns().getCooldownPercent(stack.getItem(), 0));
        return info;
    }
}
