package cn.kr.skill.command;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.model.SkillDefinition;
import cn.kr.skill.model.SkillMode;
import cn.kr.skill.model.SkillSource;
import cn.kr.skill.model.SkillTrigger;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class KrSkillCommand implements CommandExecutor, TabCompleter {
    private final KrSkillPlugin plugin;

    public KrSkillCommand(KrSkillPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("open")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(plugin.prefixed("player-only"));
                return true;
            }
            if (!sender.hasPermission("krskill.use")) {
                sender.sendMessage(plugin.prefixed("no-permission"));
                return true;
            }
            plugin.gui().openMain(player);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        return switch (sub) {
            case "job" -> job(sender);
            case "choosejob", "jobs" -> chooseJob(sender);
            case "attack", "attacks" -> attack(sender, args);
            case "points" -> points(sender, args);
            case "learn" -> learn(sender, args, true);
            case "unlearn" -> learn(sender, args, false);
            case "set" -> set(sender, args);
            case "setmain", "set-main" -> setMain(sender, args);
            case "setjob", "set-job" -> setJob(sender, args);
            case "press", "trigger" -> press(sender, args);
            case "cast" -> cast(sender, args);
            case "roll" -> roll(sender, args);
            case "msg", "message", "messages" -> messageToggle(sender, args);
            case "scroll", "scrolls", "learn-scroll" -> scroll(sender, args);
            case "reload", "hotreload", "roguereload" -> reload(sender);
            default -> {
                sendHelp(sender, label);
                yield true;
            }
        };
    }

    private boolean job(CommandSender sender) {
        if (!(sender instanceof Player player)) { sender.sendMessage(plugin.prefixed("player-only")); return true; }
        if (!sender.hasPermission("krskill.use")) { sender.sendMessage(plugin.prefixed("no-permission")); return true; }
        plugin.jobs().open(player); return true;
    }
    private boolean chooseJob(CommandSender sender) {
        if (!(sender instanceof Player player)) { sender.sendMessage(plugin.prefixed("player-only")); return true; }
        if (!sender.hasPermission("krskill.use")) { sender.sendMessage(plugin.prefixed("no-permission")); return true; }
        if (plugin.jobUi() == null || !plugin.jobUi().openJobs(player)) plugin.jobs().openSelection(player);
        return true;
    }
    private boolean attack(CommandSender sender, String[] args) {
        if (args.length == 1 || args.length == 2 && args[1].equalsIgnoreCase("open")) {
            if (!(sender instanceof Player player)) { sender.sendMessage(plugin.prefixed("player-only")); return true; }
            if (!sender.hasPermission("krskill.use")) { sender.sendMessage(plugin.prefixed("no-permission")); return true; }
            plugin.basicAttacks().open(player); return true;
        }
        if (!sender.hasPermission("krskill.admin")) { sender.sendMessage(plugin.prefixed("no-permission")); return true; }
        String action = args[1].toLowerCase(Locale.ROOT);
        if (args.length != 4 || !List.of("give", "remove").contains(action)) {
            sender.sendMessage("§e/krskill attack <give|remove> <玩家> <普攻ID>"); return true;
        }
        Player target = Bukkit.getPlayerExact(args[2]);
        if (target == null) { sender.sendMessage("§c玩家不在线。"); return true; }
        String result = action.equals("give") ? plugin.basicAttacks().grant(target,args[3]) : plugin.basicAttacks().revoke(target,args[3]);
        sender.sendMessage("§e" + target.getName() + "：" + result);
        if (sender != target) target.sendMessage("§e" + result);
        return true;
    }
    private boolean points(CommandSender sender, String[] args) {
        if (!sender.hasPermission("krskill.admin")) { sender.sendMessage(plugin.prefixed("no-permission")); return true; }
        if (args.length < 3 || !List.of("give", "set", "get").contains(args[1].toLowerCase(Locale.ROOT))) {
            sender.sendMessage("§e/krskill points <give|set|get> <玩家> [数量]"); return true;
        }
        Player target = Bukkit.getPlayerExact(args[2]);
        if (target == null) { sender.sendMessage("§c玩家不在线。"); return true; }
        if (cn.kr.skill.KrRogueGuard.blocked(target)) { sender.sendMessage("§c目标档案尚未加载。"); return true; }
        var data = plugin.data().get(target.getUniqueId()); String action = args[1].toLowerCase(Locale.ROOT);
        if (!action.equals("get")) {
            try {
                if (args.length != 4) throw new NumberFormatException();
                int amount = Integer.parseInt(args[3]);
                if (amount < 0 || (action.equals("give") && amount == 0)) throw new NumberFormatException();
                int result = action.equals("give") ? Math.addExact(data.skillPoints(), amount) : amount;
                data.skillPoints(result); plugin.data().save(target.getUniqueId());
                target.sendMessage("§a剩余技能点：" + result);
            } catch (IllegalArgumentException | ArithmeticException ex) { sender.sendMessage("§c数量无效或技能点溢出。"); return true; }
        }
        sender.sendMessage("§e" + target.getName() + " 的技能点：" + data.skillPoints()); return true;
    }
    private boolean learn(CommandSender sender, String[] args, boolean add) {
        if (!sender.hasPermission("krskill.admin")) {
            sender.sendMessage(plugin.prefixed("no-permission"));
            return true;
        }
        if (args.length < 3) {
            sender.sendMessage("§e/krskill " + (add ? "learn" : "unlearn") + " <玩家> <技能ID>");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage("§c玩家不在线。");
            return true;
        }
        String skillId = args[2];
        SkillDefinition skill = plugin.skills().get(skillId).orElse(null);
        if (skill == null) {
            sender.sendMessage(plugin.prefixed("unknown-skill").replace("%skill%", skillId));
            return true;
        }
        if (add) {
            plugin.data().get(target.getUniqueId()).learnedSkills().add(skill.id());
            target.sendMessage(plugin.prefixed("learned").replace("%skill%", plugin.color(skill.display())));
        } else {
            plugin.data().get(target.getUniqueId()).removeSkill(skill.id());
            target.sendMessage(plugin.prefixed("unlearned").replace("%skill%", plugin.color(skill.display())));
        }
        plugin.data().save(target.getUniqueId());
        return true;
    }

    private boolean set(CommandSender sender, String[] args) {
        if (!sender.hasPermission("krskill.admin")) {
            sender.sendMessage(plugin.prefixed("no-permission"));
            return true;
        }
        if (args.length < 4) {
            sender.sendMessage("§e/krskill set <玩家> <main|job> <技能ID|职业ID>");
            return true;
        }
        if (args[2].equalsIgnoreCase("main") || args[2].equalsIgnoreCase("talent")) {
            return setMain(sender, new String[]{"setmain", args[1], args[3]});
        }
        if (args[2].equalsIgnoreCase("job") || args[2].equalsIgnoreCase("class")) {
            return setJob(sender, new String[]{"setjob", args[1], args[3]});
        }
        sender.sendMessage("§e用法：/krskill set <玩家> <main|job> <技能ID|职业ID>");
        return true;
    }

    private boolean setMain(CommandSender sender, String[] args) {
        if (!sender.hasPermission("krskill.admin")) {
            sender.sendMessage(plugin.prefixed("no-permission"));
            return true;
        }
        if (args.length < 3) {
            sender.sendMessage("§e/krskill setmain <玩家> <主天赋技能ID>");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage("§c玩家不在线。");
            return true;
        }
        SkillDefinition skill = plugin.skills().get(args[2]).orElse(null);
        if (skill == null) {
            sender.sendMessage(plugin.prefixed("unknown-skill").replace("%skill%", args[2]));
            return true;
        }
        boolean main = skill.mode() == SkillMode.PASSIVE && skill.passiveCategory() == cn.kr.skill.model.PassiveCategory.MAIN;
        boolean owned = plugin.data().get(target.getUniqueId()).learnedSkills().stream()
                .anyMatch(id -> id.equalsIgnoreCase(skill.id()));
        if (!main) {
            sender.sendMessage("§c该技能不是主天赋被动技能，不能装配到主天赋槽。");
            return true;
        }
        if (cn.kr.skill.KrRogueGuard.blocked(target)) {
            sender.sendMessage("§c玩家当前处于隔离状态，无法修改天赋。");
            return true;
        }
        if (!owned && !(skill.defaultConfigured() && skill.defaultOwned())) {
            sender.sendMessage("§c玩家未拥有该技能，且该技能没有配置 default: true。");
            return true;
        }
        // Defaults must be present in learnedSkills as well: the passive tick
        // discovers learned/equipment skills before checking the installed slot.
        if (!owned) plugin.data().get(target.getUniqueId()).learnedSkills().add(skill.id());
        plugin.data().get(target.getUniqueId()).mainPassive(skill.id());
        plugin.data().get(target.getUniqueId()).inscription(0, skill.id());
        plugin.data().save(target.getUniqueId());
        target.sendMessage(plugin.color("&a已装配主天赋：&f" + skill.display()));
        sender.sendMessage("§a已为 " + target.getName() + " 装配主天赋：" + plugin.color(skill.display()));
        return true;
    }

    private boolean setJob(CommandSender sender, String[] args) {
        if (!sender.hasPermission("krskill.admin")) {
            sender.sendMessage(plugin.prefixed("no-permission"));
            return true;
        }
        if (args.length < 3) {
            sender.sendMessage("§e/krskill setjob <玩家> <职业ID>");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage("§c玩家不在线。");
            return true;
        }
        if (plugin.jobs() == null || plugin.jobs().get(args[2]).isEmpty()) {
            sender.sendMessage("§c未知职业：" + args[2]);
            return true;
        }
        if (!plugin.jobs().set(target, args[2])) {
            sender.sendMessage("§c玩家处于隔离状态，无法设置职业。");
            return true;
        }
        var job = plugin.jobs().current(target);
        target.sendMessage(plugin.color("&a已选择职业：&f" + job.name()));
        sender.sendMessage("§a已为 " + target.getName() + " 设置职业：" + plugin.color(job.name()));
        return true;
    }

    private boolean roll(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage(plugin.prefixed("player-only")); return true; }
        if (!player.hasPermission("krskill.use")) { player.sendMessage(plugin.prefixed("no-permission")); return true; }
        if (plugin.combat() != null) plugin.combat().roll(player, args.length > 1 ? args[1] : "forward");
        return true;
    }

    private boolean press(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.prefixed("player-only"));
            return true;
        }
        if (!sender.hasPermission("krskill.use")) {
            sender.sendMessage(plugin.prefixed("no-permission"));
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage("§e/krskill press <R|T|G|H|V|Q|F>");
            return true;
        }
        SkillTrigger trigger = SkillTrigger.parse(args[1]).orElse(null);
        if (trigger == null || !trigger.isCustom()) {
            sender.sendMessage(plugin.prefixed("invalid-trigger"));
            return true;
        }
        if (plugin.jobUi() != null) plugin.jobUi().press(player, trigger);
        else plugin.caster().trigger(player, trigger);
        return true;
    }

    private boolean cast(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.prefixed("player-only"));
            return true;
        }
        if (!sender.hasPermission("krskill.use")) {
            sender.sendMessage(plugin.prefixed("no-permission"));
            return true;
        }
        if (args.length < 3) {
            sender.sendMessage("§e/krskill cast <equipment|learned> <技能ID>");
            return true;
        }
        SkillSource source = args[1].equalsIgnoreCase("equipment") ? SkillSource.EQUIPMENT : SkillSource.LEARNED;
        plugin.caster().cast(player, source, args[2]);
        return true;
    }

    private boolean messageToggle(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.prefixed("player-only"));
            return true;
        }
        if (!sender.hasPermission("krskill.use")) {
            sender.sendMessage(plugin.prefixed("no-permission"));
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage("§e/krskill msg <cast|cooldown|all> [on|off|toggle]");
            return true;
        }
        String scope = args[1].toLowerCase(Locale.ROOT);
        String action = args.length >= 3 ? args[2].toLowerCase(Locale.ROOT) : "toggle";
        boolean changed;
        switch (scope) {
            case "cast", "release", "skill" -> changed = updateMessageToggle(player, true, action);
            case "cooldown", "cd" -> changed = updateMessageToggle(player, false, action);
            case "all", "both" -> {
                boolean first = updateMessageToggle(player, true, action);
                boolean second = updateMessageToggle(player, false, action);
                changed = first || second;
            }
            default -> {
                sender.sendMessage(plugin.prefixed("invalid-message-toggle"));
                return true;
            }
        }
        if (changed) {
            plugin.data().save(player.getUniqueId());
        }
        return true;
    }

    private boolean updateMessageToggle(Player player, boolean castMessages, String action) {
        var data = plugin.data().get(player.getUniqueId());
        boolean current = castMessages ? data.showCastMessages() : data.showCooldownMessages();
        boolean next = switch (action) {
            case "on", "enable", "true", "show", "open" -> true;
            case "off", "disable", "false", "hide", "close" -> false;
            default -> !current;
        };
        if (castMessages) {
            data.showCastMessages(next);
        } else {
            data.showCooldownMessages(next);
        }
        player.sendMessage(plugin.prefixed("message-toggle-result")
                .replace("%type%", plugin.msg(castMessages ? "message-toggle-cast" : "message-toggle-cooldown"))
                .replace("%state%", plugin.msg(next ? "message-on" : "message-off")));
        return current != next;
    }

    private boolean reload(CommandSender sender) {
        if (!sender.hasPermission("krskill.admin")) {
            sender.sendMessage(plugin.prefixed("no-permission"));
            return true;
        }
        plugin.reloadServices();
        sender.sendMessage(plugin.prefixed("reloaded") + " §7KrRogue bridge checked.");
        return true;
    }

    private boolean scroll(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.prefixed("player-only"));
            return true;
        }
        if (!sender.hasPermission("krskill.use")) {
            sender.sendMessage(plugin.prefixed("no-permission"));
            return true;
        }
        if (args.length < 2 || args[1].equalsIgnoreCase("list")) {
            plugin.scrolls().openScrollList(player);
        } else {
            plugin.scrolls().openScroll(player, args[1], 0);
        }
        return true;
    }

    private void sendHelp(CommandSender sender, String label) {
        sender.sendMessage("§6KrSkill 指令:");
        sender.sendMessage("§e/" + label + " open §7打开技能 GUI");
        sender.sendMessage("§e/" + label + " job §7打开技能镶嵌页面");
        sender.sendMessage("§e/" + label + " choosejob §7单独打开职业选择页面");
        sender.sendMessage("§e/" + label + " attack §7打开普攻替换");
        sender.sendMessage("§e/" + label + " scroll [卷轴ID] §7打开技能学习卷轴");
        sender.sendMessage("§e/" + label + " press <R|T|G|H|V|Q|F> §7触发自定义按键");
        sender.sendMessage("§e/" + label + " roll [forward|back|left|right] §7默认翻滚");
        sender.sendMessage("§e/" + label + " msg <cast|cooldown|all> [on|off|toggle] §7切换技能提示");
        if (sender.hasPermission("krskill.admin")) {
            sender.sendMessage("§e/" + label + " attack <give|remove> <玩家> <普攻ID> §7授予或收回普攻");
            sender.sendMessage("§e/" + label + " points <give|set|get> <玩家> [数量] §7管理当前档案技能点");
            sender.sendMessage("§e/" + label + " learn <玩家> <技能ID> §7学习技能");
            sender.sendMessage("§e/" + label + " unlearn <玩家> <技能ID> §7遗忘技能");
            sender.sendMessage("§e/" + label + " set <玩家> <main|job> <ID> §7直接装配主天赋或设置职业");
            sender.sendMessage("§e/" + label + " setmain <玩家> <技能ID> §7直接装配主天赋");
            sender.sendMessage("§e/" + label + " setjob <玩家> <职业ID> §7直接设置职业");
            sender.sendMessage("§e/" + label + " reload §7重载配置并重连 KrRogue");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> base = new ArrayList<>(List.of("open", "job", "choosejob", "attack", "scroll", "press", "trigger", "cast", "roll", "msg"));
            if (sender.hasPermission("krskill.admin")) {
                base.addAll(List.of("learn", "unlearn", "set", "setmain", "setjob", "points", "reload"));
            }
            return filter(base, args[0]);
        }
        if (List.of("attack", "attacks").contains(args[0].toLowerCase(Locale.ROOT))) {
            if (args.length == 2) return filter(sender.hasPermission("krskill.admin") ? List.of("open", "give", "remove") : List.of("open"), args[1]);
            if (!sender.hasPermission("krskill.admin")) return List.of();
            if (args.length == 3 && List.of("give", "remove").contains(args[1].toLowerCase(Locale.ROOT))) return null;
            if (args.length == 4 && List.of("give", "remove").contains(args[1].toLowerCase(Locale.ROOT))) return filter(plugin.basicAttacks().ids(), args[3]);
            return List.of();
        }
        if (args[0].equalsIgnoreCase("points")) {
            if (!sender.hasPermission("krskill.admin")) return List.of();
            if (args.length == 2) return filter(List.of("give", "set", "get"), args[1]);
            if (args.length == 3) return null;
            if (args.length == 4 && !args[1].equalsIgnoreCase("get")) return filter(List.of("1", "5", "10"), args[3]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("roll")) return filter(List.of("forward", "back", "left", "right"), args[1]);
        if (args.length == 2 && List.of("learn", "unlearn").contains(args[0].toLowerCase(Locale.ROOT))) {
            return null;
        }
        if (args.length == 2 && List.of("setmain", "set-main", "setjob", "set-job").contains(args[0].toLowerCase(Locale.ROOT))) {
            return null;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("set")) {
            return null;
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("set")) {
            return filter(List.of("main", "job"), args[2]);
        }
        if (args.length == 2 && List.of("press", "trigger").contains(args[0].toLowerCase(Locale.ROOT))) {
            return filter(Arrays.stream(SkillTrigger.values())
                    .filter(SkillTrigger::isCustom)
                    .map(Enum::name)
                    .toList(), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("cast")) {
            return filter(List.of("equipment", "learned"), args[1]);
        }
        if (args.length == 2 && List.of("scroll", "scrolls", "learn-scroll").contains(args[0].toLowerCase(Locale.ROOT))) {
            return filter(plugin.scrolls().registry().all().stream().map(cn.kr.skill.scroll.SkillScrollDefinition::id).toList(), args[1]);
        }
        if (args.length == 2 && List.of("msg", "message", "messages").contains(args[0].toLowerCase(Locale.ROOT))) {
            return filter(List.of("cast", "cooldown", "all"), args[1]);
        }
        if (args.length == 3 && List.of("msg", "message", "messages").contains(args[0].toLowerCase(Locale.ROOT))) {
            return filter(List.of("on", "off", "toggle"), args[2]);
        }
        if (args.length == 3 && List.of("learn", "unlearn", "cast").contains(args[0].toLowerCase(Locale.ROOT))) {
            return filter(plugin.skills().all().stream().map(SkillDefinition::id).toList(), args[2]);
        }
        if (args.length == 3 && List.of("setmain", "set-main").contains(args[0].toLowerCase(Locale.ROOT))) {
            return filter(plugin.skills().all().stream()
                    .filter(skill -> skill.mode() == SkillMode.PASSIVE && skill.passiveCategory() == cn.kr.skill.model.PassiveCategory.MAIN)
                    .map(SkillDefinition::id).toList(), args[2]);
        }
        if (args.length == 3 && List.of("setjob", "set-job").contains(args[0].toLowerCase(Locale.ROOT))) {
            return filter(plugin.jobs() == null ? List.of() : plugin.jobs().ids(), args[2]);
        }
        if (args.length == 4 && args[0].equalsIgnoreCase("set")) {
            return args[2].equalsIgnoreCase("main")
                    ? filter(plugin.skills().all().stream()
                    .filter(skill -> skill.mode() == SkillMode.PASSIVE && skill.passiveCategory() == cn.kr.skill.model.PassiveCategory.MAIN)
                    .map(SkillDefinition::id).toList(), args[3])
                    : filter(plugin.jobs() == null ? List.of() : plugin.jobs().ids(), args[3]);
        }
        return List.of();
    }

    private List<String> filter(List<String> values, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        return values.stream().filter(value -> value.toLowerCase(Locale.ROOT).startsWith(lower)).toList();
    }
}
