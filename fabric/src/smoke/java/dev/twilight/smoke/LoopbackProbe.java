package dev.twilight.smoke;

import dev.twilight.fabric.HudLayout.Part;
import dev.twilight.fabric.PlayerHud;
import dev.twilight.fabric.api.HtmlSurface;
import dev.vellum.mod.client.DocumentDriver;
import dev.vellum.mod.client.VellumAutomation;
import dev.vellum.mod.client.VellumScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.LoggerFactory;

/** No login data, op or remote DNS. Only for the dedicated throwaway localhost test server. */
public final class LoopbackProbe implements ClientModInitializer {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("TwilightProbe");
    private static final ResourceLocation REMOTE = ResourceLocation.parse("twilight:remote");
    private static final String GROUP = System.getProperty("twilight.smoke.group", "");
    private static final boolean PLAYER = Boolean.getBoolean("twilight.smoke.player");
    private static final boolean SAMPLES = Boolean.getBoolean("twilight.smoke.samples");
    private int stage, delay;
    private long deadline;

    @Override public void onInitializeClient() {
        deadline = System.nanoTime() + 160_000_000_000L;
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (stage < 0) return;
            try {
                if (System.nanoTime() > deadline) throw new IllegalStateException("Timeout, screen: " + mc.screen);
                if (mc.player == null || mc.getConnection() == null || mc.getOverlay() != null || delay-- > 0) return;
                if (mc.getCurrentServer() == null || !"127.0.0.1:25941".equals(mc.getCurrentServer().ip))
                    throw new IllegalStateException("Unexpected target");
                if (step(mc)) {
                    LOG.info("PROBE stage {} passed", stage++);
                    delay = stage == 2 ? 240 : 18;
                }
            } catch (Exception | AssertionError e) {
                LOG.error("PROBE FAILED at stage {}", stage, e);
                stage = -1;
                mc.stop();
            }
        });
    }

    private boolean step(Minecraft mc) throws Exception {
        var layout = PlayerHud.INSTANCE.layout();
        switch (stage) {
            case 0 -> { return mc.screen == null && ClientCommandManager.getActiveDispatcher() != null; }
            case 1 -> {
                if (Boolean.getBoolean("twilight.smoke.equipped") && (mc.player.getArmorValue() == 0
                        || mc.player.getInventory().getItem(0).isEmpty() || mc.player.getOffhandItem().isEmpty()
                        || mc.player.experienceLevel == 0)) return false;
                if (ClientCommandManager.getActiveDispatcher().getRoot().getChild("twui") != null)
                    throw new AssertionError("Client shadowed the server command");
                if (PLAYER) {
                    if (mc.getConnection().getCommands().getRoot().getChild("twui") != null)
                        throw new AssertionError("Player can see the admin command");
                    mc.getConnection().sendCommand("twui off");
                } else mc.getConnection().sendCommand("twui hud all on");
            }
            case 2 -> {
                if (PLAYER) {
                    mc.getConnection().sendCommand("tprofile");
                    return true;
                }
                capture(mc, "local");
                for (Part part : Part.values()) {
                    if (part == Part.ARMOR && mc.player.getArmorValue() == 0) continue;
                    if (!layout.replaces(part)) throw new AssertionError("No layout: " + part);
                }
                mc.getConnection().sendCommand("tprofile");
            }
            case 3 -> {
                if (!(mc.screen instanceof VellumScreen screen)) return false;
                var data = screen.driver().data().getAsJsonObject();
                LOG.info("PROBE provider={} group={}", data.get("provider"), data.get("groupName"));
                if (!GROUP.isEmpty() && (!"LuckPerms".equals(data.get("provider").getAsString())
                        || !GROUP.equals(data.get("groupName").getAsString()))) throw new AssertionError("Wrong group");
                capture(mc, "profile");
                if (!VellumAutomation.screen().orElseThrow().hover("item")) throw new AssertionError("No item target");
            }
            case 4 -> {
                var screen = VellumAutomation.screen().orElseThrow();
                if (!screen.tooltipShown()) throw new AssertionError("No item tooltip");
                capture(mc, "tooltip");
                if (!screen.click("#refresh")) throw new AssertionError("Refresh unavailable");
            }
            case 5 -> {
                var screen = (VellumScreen) mc.screen;
                if (!screen.driver().document().getElementById("feedback").textContent().contains("已从服务器刷新")) return false;
                if (!VellumAutomation.screen().orElseThrow().click("#pin")) throw new AssertionError("Pin unavailable");
            }
            case 6 -> {
                if (mc.screen != null) return false;
                var hud = VellumAutomation.hud(REMOTE).orElseThrow();
                if (!hud.exists("#travel") || hud.hover("#dismiss")) throw new AssertionError("Remote HUD input state");
                capture(mc, "pinned");
                mc.options.hideGui = true;
            }
            case 7 -> {
                capture(mc, "hidden");
                mc.options.hideGui = false;
                mc.reloadResourcePacks();
            }
            case 8 -> {
                if (!PLAYER && (!layout.replaces(Part.HOTBAR) || !layout.replaces(Part.HEALTH))) throw new AssertionError("Reload");
                mc.setScreen(new ChatScreen(""));
            }
            case 9 -> {
                if (!VellumAutomation.hud(REMOTE).orElseThrow().click("#refresh")) throw new AssertionError("Chat input");
            }
            case 10 -> {
                var hud = VellumAutomation.hud(REMOTE).orElseThrow();
                if (!hud.text("#travel").orElseThrow().contains("已从服务器刷新")) return false;
                capture(mc, "refreshed");
                if (!hud.click("#dismiss")) throw new AssertionError("Dismiss unavailable");
            }
            case 11 -> {
                if (VellumAutomation.hud(REMOTE).isPresent()) throw new AssertionError("Dismiss failed");
                mc.setScreen(null);
                if (PLAYER) { mc.getConnection().sendCommand("tprofile html"); return true; }
                mc.getConnection().sendCommand("twui hud food off");
                mc.gui.getChat().clearMessages(false);
            }
            case 12 -> {
                if (PLAYER) {
                    if (!(mc.screen instanceof VellumScreen)) return false;
                    if (!VellumAutomation.screen().orElseThrow().click("#details")) throw new AssertionError("No server HTML");
                    return true;
                }
                if (layout.replaces(Part.FOOD) || !layout.replaces(Part.HEALTH)) throw new AssertionError("Part toggle failed");
                capture(mc, "mixed");
                mc.getConnection().sendCommand("twui off");
                mc.getConnection().sendCommand("twui hud all off");
                mc.gui.getChat().clearMessages(false);
            }
            case 13 -> {
                if (PLAYER) {
                    if (!VellumAutomation.screen().orElseThrow().exists("#back")) return false;
                    mc.screen.onClose();
                    mc.getConnection().sendCommand("twpage open welcome");
                    return true;
                }
                if (PlayerHud.INSTANCE.enabled()) throw new AssertionError("Reset failed");
                capture(mc, "vanilla");
                var packs = mc.getResourcePackRepository();
                packs.reload();
                if (!packs.addPack("file/TwilightDock")) throw new AssertionError("Cannot select resource pack");
                mc.reloadResourcePacks();
                mc.getConnection().sendCommand("twui hud all on");
                mc.gui.getChat().clearMessages(false);
            }
            case 14 -> {
                if (PLAYER) {
                    if (!(mc.screen instanceof VellumScreen)) return false;
                    var page = VellumAutomation.screen().orElseThrow();
                    if (!page.exists("#welcome") || !page.click("#close")) throw new AssertionError("Welcome page unavailable");
                    return true;
                }
                if (!layout.replaces(Part.HOTBAR) || layout.x(0) > 40 || layout.y(0) > 50
                        || layout.x(0) != layout.x(3) || layout.y(3) <= layout.y(0))
                    throw new AssertionError("Resource pack did not move the actual hotbar");
                if (layout.replaces(Part.XP) || layout.replaces(Part.HEALTH) || layout.replaces(Part.FOOD)
                        || layout.replaces(Part.ARMOR)) throw new AssertionError("Missing meters failed to fall back");
                capture(mc, "dock");
                mc.getResourcePackRepository().removePack("file/TwilightDock");
                mc.reloadResourcePacks();
            }
            case 15 -> {
                if (PLAYER) {
                    if (mc.screen != null) return false;
                    finish(mc);
                    return true;
                }
                if (!layout.replaces(Part.XP) || !layout.replaces(Part.HEALTH) || !layout.replaces(Part.HOTBAR))
                    throw new AssertionError("Original layout not restored");
                if (!SAMPLES) { finish(mc); return true; }
                if (skillHud().has("slots")) throw new AssertionError("HUD remained after revocation");
                // Vanilla inventory while opted out; enabling again must renegotiate both modules.
                mc.getConnection().sendCommand("krforge");
            }
            case 16 -> {
                if (mc.screen == null) return false;
                if (mc.screen.getClass() != net.minecraft.client.gui.screens.inventory.ContainerScreen.class)
                    throw new AssertionError("Not the vanilla container: " + mc.screen);
                mc.screen.onClose();
                mc.getConnection().sendCommand("twui on");
                mc.gui.getChat().clearMessages(false);
            }
            case 17 -> {
                if (!skillHud().has("slots") || !surface("SkillHud", "bar").ready()) return false;
                capture(mc, "skillbar");
                if (Boolean.getBoolean("twilight.smoke.target")) {
                    var cows = mc.level.getEntitiesOfClass(net.minecraft.world.entity.animal.Cow.class,
                            mc.player.getBoundingBox().inflate(3), cow -> cow.getName().getString().equals("Twilight"));
                    if (cows.isEmpty()) throw new AssertionError("Missing test cow");
                    mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, cows.getFirst().getEyePosition());
                    mc.player.setYRot(mc.player.getYRot() + 14);
                    // KrSkill disables vanilla melee. The console supplies a real player-attributed magic hit.
                    LOG.info("PROBE waiting for magic damage to Twilight");
                }
            }
            case 18 -> {
                if (Boolean.getBoolean("twilight.smoke.target")) {
                    var bars = surface("TargetHud", "bars");
                    if (!bars.ready()) return false;
                    var target = driver(bars).document().querySelector(".target");
                    if (target == null || !target.textContent().contains("Twilight")) throw new AssertionError("Target not bound");
                    LOG.info("PROBE target {}", target.textContent());
                    capture(mc, "targets");
                }
                mc.getConnection().sendCommand("krforge");
            }
            case 19 -> {
                if (mc.screen == null || !mc.screen.getClass().getSimpleName().equals("ForgeScreen")) return false;
                capture(mc, "workshop");
                var menu = mc.player.containerMenu;
                var surface = (HtmlSurface) field(mc.screen, "workshop");
                LOG.info("PROBE HTML workshop={}, first bag x={}, target x={}", surface.ready(), menu.getSlot(54).x, menu.getSlot(19).x);
                if (!surface.ready() || menu.getSlot(54).x != 11 || menu.getSlot(0).x >= 0 || menu.getSlot(19).x >= 0)
                    throw new AssertionError("Unexpected HTML layout");
                if (Boolean.getBoolean("twilight.smoke.equipped")) clickFirstHotbar(mc);
            }
            case 20 -> {
                if (Boolean.getBoolean("twilight.smoke.equipped")) {
                    if (mc.player.containerMenu.getCarried().isEmpty()) throw new AssertionError("Pickup failed");
                    clickFirstHotbar(mc);
                }
            }
            case 21 -> {
                if (!mc.player.containerMenu.getCarried().isEmpty() || Boolean.getBoolean("twilight.smoke.equipped")
                        && !mc.player.containerMenu.getSlot(81).hasItem()) throw new AssertionError("Return failed");
                workshopClick(mc,"#strengthen");
            }
            case 22 -> {
                if (!"STRENGTHEN".equals(((com.google.gson.JsonObject)field(mc.screen,"view")).get("tab").getAsString())) return false;
                capture(mc, "strengthen");
                workshopClick(mc,"#inherit");
            }
            case 23 -> {
                if (mc.player.containerMenu.getSlot(19).x < 0) return false;
                if (!((HtmlSurface) field(mc.screen, "workshop")).ready()) throw new AssertionError("Missing target slot");
                capture(mc, "inherit");
                // Damage just this in-memory DOM as a broken resource pack would; never move slot 0.
                var workshop = (HtmlSurface) field(mc.screen,"workshop");
                driver(workshop).document().querySelector("slot").setAttribute("index", "0");
            }
            case 24 -> {
                var workshop = (HtmlSurface) field(mc.screen,"workshop");
                var menu = mc.player.containerMenu;
                if (workshop.ready() || menu.getSlot(54).x >= 0 || menu.getSlot(0).x >= 0)
                    throw new AssertionError("Invalid HTML left a clickable slot");
                driver(workshop).reload();
            }
            case 25 -> {
                if (!((HtmlSurface) field(mc.screen,"workshop")).ready() || mc.player.containerMenu.getSlot(54).x != 11)
                    throw new AssertionError("Workshop did not recover after reload");
                mc.screen.onClose();
            }
            case 26 -> {
                if (mc.screen != null) return false;
                net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(75));
            }
            case 27 -> {
                if (mc.screen == null || !mc.screen.getClass().getSimpleName().equals("GemScreen")) return false;
                int bytes = field(mc.screen,"state").toString().getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                LOG.info("PROBE reassembled job snapshot = {} bytes", bytes);
                if (Boolean.getBoolean("twilight.smoke.largeJob") && bytes <= dev.twilight.protocol.Frame.MAX_BYTES)
                    throw new AssertionError("Job fixture should exceed one physical frame");
                capture(mc, "skills");
                var doc=jobs(mc,"JOBS");
                if (Boolean.getBoolean("twilight.smoke.largeJob")) {
                    var details=doc.getElementById("details");
                    if (doc.querySelectorAll(".copy").size()>40 || details.scrollHeight()<1000) throw new AssertionError("Long lore not scrollable");
                    float[] box=details.getBoundingClientRect(); double scale=(double)field(mc.screen,"uiScale");
                    mc.screen.mouseScrolled((box[0]+20)*scale,(box[1]+10)*scale,0,-3);
                }
            }
            case 28 -> {
                var doc=jobs(mc,"JOBS");
                if (Boolean.getBoolean("twilight.smoke.largeJob") && doc.getElementById("details").scrollTop()<=0)
                    throw new AssertionError("Details wheel input failed");
                click(mc,doc.getElementById("SOCKETS"));
            }
            case 29 -> {
                var doc=jobs(mc,"SOCKETS"); capture(mc,"sockets");
                if (doc.querySelectorAll(".bag .square").size()!=36) throw new AssertionError("Missing bag");
                if (!doc.querySelector("[data-action='equip']").textContent().equals("装配")) throw new AssertionError("Missing equip label");
                if (Boolean.getBoolean("twilight.smoke.equipped")) {
                    int occupied = 0;
                    for (int i=0;i<36;i++) if (!mc.player.getInventory().getItem(i).isEmpty()) occupied++;
                    if (doc.querySelectorAll(".bag item").size()!=occupied) throw new AssertionError("Missing plain stack");
                }
                if (Boolean.getBoolean("twilight.smoke.equipped")) click(mc,doc.querySelector(".bag item"));
            }
            case 30 -> {
                if (Boolean.getBoolean("twilight.smoke.equipped")) {
                    var doc=jobs(mc,"SOCKETS");
                    if (!((HtmlSurface)field(mc.screen,"cursor")).ready() || !doc.querySelector(".notice").textContent().contains("已选材料"))
                        throw new AssertionError("Missing HTML material cursor");
                    click(mc,doc.querySelector(".bag item"));
                }
            }
            case 31 -> {
                var doc=jobs(mc,"SOCKETS");
                if((int)field(mc.screen,"material")!=-1) throw new AssertionError("Unable to cancel material cursor");
                click(mc,doc.querySelector(".gem .square"));
            }
            case 32 -> {
                var doc=jobs(mc,"SOCKETS"); capture(mc,"picker"); click(mc,doc.getElementById("return"));
            }
            case 33 -> {
                var doc=jobs(mc,"SOCKETS"); if(doc.querySelector(".picker")!=null)throw new AssertionError("Picker remained");
                click(mc,doc.getElementById("INSCRIPTIONS"));
            }
            case 34 -> {
                var doc=jobs(mc,"INSCRIPTIONS"); capture(mc,"inscriptions");
                if(doc.querySelectorAll(".binding").size()!=5) throw new AssertionError("Wrong sockets");
                click(mc,doc.getElementById("SKILLS"));
            }
            case 35 -> {
                var doc=jobs(mc,"SKILLS"); capture(mc,"abilities");
                // Local display fixture only. Never submit it or alter the real player's job / inventory.
                var original=(com.google.gson.JsonObject)field(mc.screen,"state");
                var fixture=original.deepCopy(); fixture.addProperty("rageEnabled",true);
                var gems=fixture.getAsJsonObject("gems");
                var offers=com.google.gson.JsonParser.parseString("""
                    [{"id":"probe","material":"book","name":"测试技能","minimum":1,"available":true,"lore":["仅测试确认框"]}]
                    """);
                gems.add("catalog",offers); gems.add("rageCatalog",offers.deepCopy());
                gems.add("levels",com.google.gson.JsonParser.parseString("[{\"level\":1,\"count\":1}]"));
                var row=com.google.gson.JsonParser.parseString("""
                    {"row":"demo","empty":false,"material":"emerald","name":"守护号令","level":1,"bindings":["R"],"slots":2,
                     "supports":[{"empty":false,"material":"diamond","name":"辅助宝石"},{"empty":true},{"empty":true},{"empty":true},{"empty":true}]}
                    """);
                gems.getAsJsonArray("socketRows").set(0,row); gems.getAsJsonArray("rows").add(row);
                saved=original;
                mc.screen.getClass().getMethod("update",com.google.gson.JsonObject.class).invoke(mc.screen,fixture);
            }
            case 36 -> click(mc,jobs(mc,"SKILLS").getElementById("SOCKETS"));
            case 37 -> {
                var doc=jobs(mc,"SOCKETS"); capture(mc,"support-fixture");
                if(doc.querySelectorAll(".sockets .locked").size()!=3)throw new AssertionError("Missing locked supports");
                var box=doc.querySelector(".sockets .locked").getBoundingClientRect();
                double scale=(double)field(mc.screen,"uiScale"), x=(box[0]+12)*scale, y=(box[1]+12)*scale;
                mc.screen.mouseClicked(x,y,1); mc.screen.mouseReleased(x,y,1);
            }
            case 38 -> {
                var doc=jobs(mc,"SOCKETS");
                if (!doc.querySelector(".notice").textContent().contains("尚未解锁"))throw new AssertionError("No right-click feedback");
                click(mc,doc.getElementById("EXCHANGE"));
            }
            case 39 -> {
                var doc=jobs(mc,"EXCHANGE");
                if(doc.querySelector(".offer")==null)throw new AssertionError("No exchange offer");
            }
            case 40 -> { var doc=jobs(mc,"EXCHANGE"); capture(mc,"exchange-fixture"); click(mc,doc.getElementById("rage")); }
            case 41 -> click(mc,jobs(mc,"RAGE").querySelector(".offer"));
            case 42 -> click(mc,jobs(mc,"RAGE").querySelector(".offer button"));
            case 43 -> {
                var doc=jobs(mc,"RAGE"); capture(mc,"confirm-fixture");
                if(!doc.querySelector(".caption").textContent().equals("确认购买"))throw new AssertionError("No modal");
                click(mc,doc.querySelector(".choices button"));
                mc.screen.getClass().getMethod("update",com.google.gson.JsonObject.class).invoke(mc.screen,saved); saved=null;
            }
            case 44 -> click(mc,jobs(mc,null).getElementById("attacks"));
            case 45 -> { var doc=jobs(mc,"ATTACK"); capture(mc,"attacks"); click(mc,doc.getElementById("back")); }
            case 46 -> click(mc,jobs(mc,"JOBS").getElementById("auto"));
            case 47 -> {
                if(mc.screen==null || !mc.screen.getClass().getSimpleName().equals("AutoAttackScreen"))return false;
                var menu=mc.player.containerMenu;
                if(!((HtmlSurface)field(mc.screen,"surface")).ready() || menu.getSlot(11).x!=44 || menu.getSlot(54).y!=143)
                    throw new AssertionError("Auto menu is not HTML");
                capture(mc,"auto");
                var slot=menu.getSlot(18); double x=(mc.screen.width-176)/2+slot.x+8, y=(mc.screen.height-168)/2+slot.y+8;
                mc.screen.mouseClicked(x,y,0); mc.screen.mouseReleased(x,y,0);
            }
            case 48 -> {
                if(mc.screen==null || !mc.screen.getClass().getSimpleName().equals("GemScreen"))return false;
                jobs(mc,"JOBS"); mc.getConnection().sendCommand("twui off");
            }
            case 49 -> {
                if (mc.screen != null || skillHud().has("slots") || surface("SkillHud","bar").ready() || surface("TargetHud","bars").ready())
                    throw new AssertionError("Module reset failed");
                finish(mc);
            }
        }
        return true;
    }

    private com.google.gson.JsonObject saved;
    private static dev.vellum.engine.dom.Document jobs(Minecraft mc,String page) throws Exception {
        var surface=(HtmlSurface)field(mc.screen,"jobSurface");
        if(!surface.ready())throw new AssertionError("No HTML: "+page);
        var driver=driver(surface); String current=driver.data().getAsJsonObject().get("page").getAsString();
        if(page!=null && !current.equals(page))throw new AssertionError("Expected "+page+", got "+current);
        return driver.document();
    }
    private static void workshopClick(Minecraft mc,String selector) throws Exception {
        var surface=(HtmlSurface)field(mc.screen,"workshop");
        var rect=driver(surface).document().querySelector(selector).getBoundingClientRect();
        double scale=(double)field(mc.screen,"uiScale");
        double x=((mc.screen.width-600)/2+rect[0]+rect[2]/2)*scale;
        double y=((mc.screen.height-(int)Math.floor((mc.getWindow().getGuiScaledHeight()-12)/scale))/2+rect[1]+rect[3]/2)*scale;
        mc.screen.mouseClicked(x,y,0);mc.screen.mouseReleased(x,y,0);
    }
    private static void clickFirstHotbar(Minecraft mc) throws Exception {
        double scale = (double) field(mc.screen,"uiScale");
        var slot = mc.player.containerMenu.getSlot(81);
        int left = (mc.screen.width - 600) / 2;
        int top = (mc.screen.height - (int)Math.floor((mc.getWindow().getGuiScaledHeight()-12)/scale)) / 2;
        double x = (left + slot.x + 8)*scale, y = (top + slot.y + 8)*scale;
        LOG.info("PROBE slot 81 at {},{}: {}", x,y,slot.getItem());
        mc.screen.mouseClicked(x,y,0);
        mc.screen.mouseReleased(x,y,0);
        LOG.info("PROBE predicted cursor: {}", mc.player.containerMenu.getCarried());
    }

    private static void click(Minecraft mc, dev.vellum.engine.dom.Element button) throws Exception {
        float[] rect = button.getBoundingClientRect();
        double x = rect[0] + rect[2]/2, y = rect[1] + rect[3]/2;
        double scale=(double)field(mc.screen,"uiScale"); x*=scale; y*=scale;
        LOG.info("PROBE click {} at {},{}", button.textContent(), x, y);
        mc.screen.mouseClicked(x,y,0);
        mc.screen.mouseReleased(x,y,0);
    }
    private static Object field(Object instance, String name) throws Exception {
        for(Class<?> type=instance.getClass();type!=null;type=type.getSuperclass()) {
            try { var field=type.getDeclaredField(name);field.setAccessible(true);return field.get(instance); }
            catch(NoSuchFieldException ignored) {}
        }
        throw new NoSuchFieldException(name);
    }
    private static HtmlSurface surface(String owner, String name) throws Exception {
        var field = Class.forName("cn.kr.krskillkeybind." + owner).getDeclaredField(name);
        field.setAccessible(true);
        return (HtmlSurface) field.get(null);
    }
    private static DocumentDriver driver(HtmlSurface surface) throws Exception { return (DocumentDriver) field(surface, "driver"); }

    private static com.google.gson.JsonObject skillHud() throws Exception {
        var state = Class.forName("cn.kr.krskillkeybind.SkillHud").getDeclaredField("state");
        state.setAccessible(true);
        return (com.google.gson.JsonObject) state.get(null);
    }

    private void finish(Minecraft mc) {
        LOG.info("PROBE PASSED");
        mc.stop();
    }

    private static void capture(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), msg -> LOG.info("{}", msg.getString()));
    }
}

