package dev.twilight.bukkit;

import dev.twilight.protocol.Frame;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import java.util.*;
import java.util.function.Consumer;

/** Bukkit owns multiplayer commands. A client capability is never an admin grant. */
final class UiCommand implements TabExecutor {
    private static final String PERMISSION = "twilight.admin";
    private static final List<String> SWITCHES = List.of("on", "off");
    private final Map<UUID, Peer> connections;
    private final Consumer<Boolean> save;
    private boolean enabled;

    UiCommand(Map<UUID, Peer> connections, boolean enabled, Consumer<Boolean> save) {
        this.connections = connections;
        this.enabled = enabled;
        this.save = save;
    }

    boolean enabled() { return enabled; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            sender.sendMessage("你没有管理 Twilight 界面的权限。");
            return true;
        }
        if (args.length == 0) return false;
        String op = args[0].toLowerCase(Locale.ROOT);
        if (op.equals("server")) {
            if (args.length != 2 || !isSwitch(args[1])) return false;
            boolean on = args[1].equalsIgnoreCase("on");
            if (enabled != on) {
                enabled = on;
                save.accept(on);
                for (Peer peer : List.copyOf(connections.values())) peer.setEnabled(on);
            }
            sender.sendMessage(on ? "服务器 UI 已开启，兼容客户端将自动连接。" : "服务器 UI 已关闭。");
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("控制台请使用 /twui server on 或 /twui server off。");
            return true;
        }
        Peer peer = connections.get(player.getUniqueId());
        if (peer == null) {
            player.sendMessage("未检测到 Twilight 客户端。");
            return true;
        }
        if (args.length == 1 && isSwitch(op)) {
            if (!enabled) { player.sendMessage("服务器 UI 已关闭，请先使用 /twui server on。"); return true; }
            boolean on = op.equals("on");
            peer.setEnabled(on);
            player.sendMessage(on ? "已为你启用服务器 UI。" : "已为你关闭本次连接的服务器 UI。");
        } else if (op.equals("xp") && args.length == 1) {
            peer.hud("xp", "toggle");
        } else if (op.equals("hud") && (args.length == 2 || args.length == 3)) {
            String target = args[1].toLowerCase(Locale.ROOT);
            if (!Frame.HUD_TARGETS.contains(target) || args.length == 3 && !isSwitch(args[2])) return false;
            peer.hud(target, args.length == 3 ? args[2].toLowerCase(Locale.ROOT) : "toggle");
        } else return false;
        return true;
    }

    private static boolean isSwitch(String arg) { return SWITCHES.contains(arg.toLowerCase(Locale.ROOT)); }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION) || args.length == 0) return List.of();
        List<String> options;
        if (args.length == 1) options = sender instanceof Player ? List.of("on", "off", "hud", "xp", "server") : List.of("server");
        else if (args.length == 2 && args[0].equalsIgnoreCase("server")) options = SWITCHES;
        else if (sender instanceof Player && args[0].equalsIgnoreCase("hud") && args.length <= 3)
            options = args.length == 2 ? Frame.HUD_TARGETS : SWITCHES;
        else return List.of();
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(option -> option.startsWith(prefix)).toList();
    }
}
