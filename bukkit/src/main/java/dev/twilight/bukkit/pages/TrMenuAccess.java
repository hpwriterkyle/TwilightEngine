package dev.twilight.bukkit.pages;

import com.google.gson.JsonObject;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.lang.reflect.Method;
import java.util.*;

/** Optional, read-only adapter for CoderKuo/TrMenu stable/v3 (2cb25e2). Never instantiate a TrMenu session. */
final class TrMenuAccess {
    record Snapshot(Object window, Template skin, JsonObject data) {}
    private final Map<?, ?> sessions;
    private final Method viewing, menu, page, receptacle, activeIcons, menuId, title, type, serial, element, iconId, position, slots;
    TrMenuAccess(ClassLoader loader) throws ReflectiveOperationException {
        // The published 3.12.6 JAR relocates trplugins.menu; development builds may not.
        String prefix = "me.arasple.mc.trmenu.";
        Class<?> session;
        try { session = loader.loadClass(prefix + "module.display.MenuSession"); }
        catch (ClassNotFoundException development) {
            prefix = "trplugins.menu.";
            session = loader.loadClass(prefix + "module.display.MenuSession");
        }
        var icon = loader.loadClass(prefix + "module.display.icon.Icon");
        sessions = (Map<?, ?>) session.getField("SESSIONS").get(null);
        viewing = loader.loadClass(prefix + "api.receptacle.ReceptacleAPIKt").getMethod("getViewingReceptacle", Player.class);
        menu = session.getMethod("getMenu");
        menuId = menu.getReturnType().getMethod("getId");
        page = session.getMethod("getPage");
        activeIcons = session.getMethod("getActiveIcons");
        receptacle = session.getMethod("getReceptacle");
        var window = receptacle.getReturnType();
        title = window.getMethod("getTitle");
        type = window.getMethod("getType");
        serial = type.getReturnType().getMethod("getSerialId");
        element = window.getMethod("getElement", int.class);
        iconId = icon.getMethod("getId");
        position = icon.getMethod("getPosition");
        slots = position.getReturnType().getMethod("currentPosition", session);
    }
    Snapshot read(Player player, int rows, Catalog catalog) throws ReflectiveOperationException {
        Object session = sessions.get(player.getUniqueId());
        if (session == null) return null;
        Object current = menu.invoke(session), window = receptacle.invoke(session);
        if (current == null || window == null || window != viewing.invoke(null, player)
                || (int)serial.invoke(type.invoke(window)) != rows - 1) return null;
        String id = (String) menuId.invoke(current);
        Template skin = catalog.skin(id);
        if (skin == null) return null;
        var active = new LinkedHashMap<Integer, String>();
        for (Object icon : List.copyOf((Collection<?>) activeIcons.invoke(session))) {
            for (Object pos : (Iterable<?>) slots.invoke(position.invoke(icon), session)) {
                int index = (int) pos;
                if (index < 0 || index >= rows * 9) continue;
                String key = (String) iconId.invoke(icon);
                String previous = active.putIfAbsent(index, key);
                if (previous != null && !previous.equals(key)) return null;
            }
        }
        var bindings = new JsonObject();
        var icons = new JsonObject();
        for (var entry : skin.targets().entrySet()) {
            Template.Target target = entry.getValue();
            int slot = resolve(active, target);
            if (slot < 0) return null; // never silently route to an empty, free or ambiguous slot
            ItemStack stack = (ItemStack) element.invoke(window, slot);
            if (stack == null || stack.getType().isAir()) return null;
            var item = new JsonObject();
            item.addProperty("slot", slot);
            item.addProperty("item", stack.getType().getKey().toString());
            item.addProperty("count", stack.getAmount());
            var meta = stack.getItemMeta();
            item.addProperty("name", meta != null && meta.hasDisplayName() ? meta.getDisplayName() : stack.getType().name());
            icons.add(active.get(slot), item);
            bindings.addProperty(entry.getKey(), slot);
        }
        var data = new JsonObject();
        data.addProperty("id", id);
        data.addProperty("page", (int)page.invoke(session));
        data.addProperty("title", (String) title.invoke(window));
        data.add("icons", icons);
        data.add("bindings", bindings);
        return new Snapshot(window, skin, data);
    }
    static int resolve(Map<Integer, String> active, Template.Target target) {
        if (target.slot() >= 0) return active.containsKey(target.slot()) ? target.slot() : -1;
        int found = -1;
        for (var entry : active.entrySet()) if (entry.getValue().equals(target.icon())) {
            if (found != -1) return -1;
            found = entry.getKey();
        }
        return found;
    }
}
