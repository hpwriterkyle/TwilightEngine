package cn.kr.skill.scroll;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.data.PlayerSkillData;
import cn.kr.skill.gui.GuiHolder;
import cn.kr.skill.gui.GuiType;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class SkillScrollService {
    private static final int PAGE_SIZE = 45;
    private static final int PREV = 45, BACK = 49, NEXT = 53;
    private final KrSkillPlugin plugin;
    private SkillScrollRegistry registry;

    public SkillScrollService(KrSkillPlugin plugin) { this.plugin = plugin; reload(); }
    public void reload() { registry = new SkillScrollRegistry(plugin); }
    public SkillScrollRegistry registry() { return registry; }

    public void openScrollList(Player player) {
        openScrollList(player, 0);
    }

    public void openScrollList(Player player, int page) {
        int maxPage = Math.max(0, (registry.all().size() - 1) / PAGE_SIZE);
        int current = Math.max(0, Math.min(page, maxPage));
        Inventory inv = plugin.getServer().createInventory(new GuiHolder(GuiType.SCROLL_LIST, null, null, current, null), 54,
                plugin.color(plugin.getConfig().getString("scrolls.gui.title-list", "&0技能学习卷轴")));
        int slot = 0, start = current * PAGE_SIZE, end = Math.min(start + PAGE_SIZE, registry.all().size());
        PlayerSkillData data = plugin.data().get(player.getUniqueId());
        for (int i = start; i < end; i++) {
            SkillScrollDefinition scroll = registry.all().get(i);
            long done = scroll.tasks().stream().filter(t -> data.isScrollTaskCompleted(t.key(scroll.id()))).count();
            List<String> lore = List.of("&7开始等级: &f" + scroll.requiredLevel(),
                    "&7进度: &f" + done + "&7/&f" + scroll.tasks().size(), "&e点击打开卷轴");
            inv.setItem(slot++, item(scroll.icon(), scroll.display(), lore));
        }
        if (current > 0) inv.setItem(PREV, item(Material.ARROW, "&e上一页", List.of()));
        inv.setItem(BACK, item(Material.BARRIER, "&c返回", List.of()));
        if (current < maxPage) inv.setItem(NEXT, item(Material.ARROW, "&e下一页", List.of()));
        player.openInventory(inv);
    }

    public void openScroll(Player player, String id, int page) {
        SkillScrollDefinition scroll = registry.get(id).orElse(null);
        if (scroll == null) { player.sendMessage(plugin.color("&c未知技能卷轴: " + id)); return; }
        int maxPage = Math.max(0, (scroll.tasks().size() - 1) / PAGE_SIZE);
        int current = Math.max(0, Math.min(page, maxPage));
        String title = plugin.getConfig().getString("scrolls.gui.title-tree", "&0%scroll% &7(%page%)")
                .replace("%scroll%", strip(scroll.display())).replace("%page%", String.valueOf(current + 1));
        Inventory inv = plugin.getServer().createInventory(new GuiHolder(GuiType.SCROLL_TREE, null, scroll.id(), current, null), 54,
                plugin.color(title));
        PlayerSkillData data = plugin.data().get(player.getUniqueId());
        int start = current * PAGE_SIZE, end = Math.min(start + PAGE_SIZE, scroll.tasks().size());
        for (int index = start; index < end; index++) {
            ScrollTask task = scroll.tasks().get(index);
            String key = task.key(scroll.id());
            boolean completed = data.isScrollTaskCompleted(key);
            boolean active = data.isScrollTaskActive(key);
            boolean unlocked = index == 0 || data.isScrollTaskCompleted(scroll.tasks().get(index - 1).key(scroll.id()));
            List<String> lore = new ArrayList<>();
            lore.add("&7类型: &f" + task.type());
            lore.addAll(taskLore(task, data.scrollTaskProgress(key)));
            if (!unlocked) lore.add("&c需先完成上一个节点");
            else if (completed) lore.add("&a已获得技能: &f" + task.skillId());
            else if (active) lore.add("&e已接取，点击提交/查看");
            else lore.add("&e点击接取任务");
            int pathIndex = index - start;
            inv.setItem(snakeSlot(pathIndex), item(completed ? Material.LIME_STAINED_GLASS_PANE : active ? Material.YELLOW_STAINED_GLASS_PANE : unlocked ? Material.ENCHANTED_BOOK : Material.RED_STAINED_GLASS_PANE,
                    task.display(), lore));
        }
        if (current > 0) inv.setItem(PREV, item(Material.ARROW, "&e上一页", List.of()));
        inv.setItem(BACK, item(Material.BARRIER, "&c返回卷轴列表", List.of()));
        if (current < maxPage) inv.setItem(NEXT, item(Material.ARROW, "&e下一页", List.of()));
        player.openInventory(inv);
    }

    private List<String> taskLore(ScrollTask task, int progress) {
        return switch (task.type()) {
            case KILL_BOSS -> List.of("&7目标: &f" + task.target(), "&7击杀: &f" + progress + "&7/&f" + task.amount());
            case ITEM -> List.of("&7物品: &f" + task.itemMaterial(), "&7名称: &f" + (task.itemName().isBlank() ? "任意" : task.itemName()), "&7提交: &f" + progress + "&7/&f" + task.amount());
            case COINS -> List.of("&7需要金币: &f" + task.amount());
            case LEVEL -> List.of("&7需要等级: &f" + Math.max(task.requiredLevel(), task.amount()));
        };
    }

    public void clickTask(Player player, String scrollId, int page, int slot) {
        if (slot == PREV) { openScroll(player, scrollId, page - 1); return; }
        if (slot == NEXT) { openScroll(player, scrollId, page + 1); return; }
        if (slot == BACK) { openScrollList(player); return; }
        int local = slotToSnakeIndex(slot);
        if (local < 0) return;
        SkillScrollDefinition scroll = registry.get(scrollId).orElse(null);
        if (scroll == null) return;
        int index = page * PAGE_SIZE + local;
        if (index >= scroll.tasks().size()) return;
        ScrollTask task = scroll.tasks().get(index);
        PlayerSkillData data = plugin.data().get(player.getUniqueId());
        if (player.getLevel() < scroll.requiredLevel()) { player.sendMessage(plugin.color("&c需要等级 " + scroll.requiredLevel() + " 才能开始此卷轴。")); return; }
        if (index > 0 && !data.isScrollTaskCompleted(scroll.tasks().get(index - 1).key(scroll.id()))) { player.sendMessage(plugin.color("&c请先完成上一个任务。")); return; }
        String key = task.key(scroll.id());
        if (data.isScrollTaskCompleted(key)) { player.sendMessage(plugin.color("&a该技能已学习。")); return; }
        if (!data.isScrollTaskActive(key)) { data.activateScrollTask(key); data.setScrollTaskProgress(key, 0); plugin.data().save(player.getUniqueId()); player.sendMessage(plugin.color("&e已接取任务: " + strip(task.display()))); openScroll(player, scroll.id(), page); return; }
        attemptComplete(player, scroll, task);
        openScroll(player, scroll.id(), page);
    }

    public void recordBossKill(Player player, String bossId) {
        for (SkillScrollDefinition scroll : registry.all()) for (ScrollTask task : scroll.tasks()) {
            PlayerSkillData data = plugin.data().get(player.getUniqueId()); String key = task.key(scroll.id());
            if (task.type() != ScrollTaskType.KILL_BOSS || !data.isScrollTaskActive(key) || !task.target().equalsIgnoreCase(bossId)) continue;
            data.setScrollTaskProgress(key, data.scrollTaskProgress(key) + 1); if (data.scrollTaskProgress(key) >= task.amount()) complete(player, scroll, task);
        }
        plugin.data().save(player.getUniqueId());
    }

    private void attemptComplete(Player player, SkillScrollDefinition scroll, ScrollTask task) {
        String key = task.key(scroll.id());
        switch (task.type()) {
            case ITEM -> {
                int missing = task.amount() - dataProgress(player, key);
                int found = countItems(player, task);
                int submit = Math.min(found, missing);
                if (submit <= 0) { player.sendMessage(plugin.color("&c没有找到匹配的提交物品，还需要 " + missing)); return; }
                removeItems(player, task, submit); dataProgressSet(player, key, dataProgress(player, key) + submit);
                if (dataProgress(player, key) >= task.amount()) complete(player, scroll, task);
                else player.sendMessage(plugin.color("&e已提交 " + submit + " 个，还需要 " + (task.amount() - dataProgress(player, key))));
            }
            case COINS -> { if (!withdraw(player, task.amount())) { player.sendMessage(plugin.color("&c金币不足或未安装经济插件。")); return; } complete(player, scroll, task); }
            case LEVEL -> { int required = Math.max(task.requiredLevel(), task.amount()); if (player.getLevel() < required) { player.sendMessage(plugin.color("&c需要等级 " + required)); return; } complete(player, scroll, task); }
            case KILL_BOSS -> player.sendMessage(plugin.color("&e击杀进度会自动记录：" + dataProgress(player, key) + "/" + task.amount()));
        }
    }

    private void complete(Player player, SkillScrollDefinition scroll, ScrollTask task) {
        PlayerSkillData data = plugin.data().get(player.getUniqueId()); data.completeScrollTask(task.key(scroll.id()));
        if (!task.skillId().isBlank() && plugin.skills().get(task.skillId()).isPresent() && !data.learnedSkills().contains(task.skillId())) data.learnedSkills().add(task.skillId());
        plugin.data().save(player.getUniqueId()); player.sendMessage(plugin.color("&a完成任务！获得技能 &e" + task.skillId()));
    }

    private int dataProgress(Player p, String key) { return plugin.data().get(p.getUniqueId()).scrollTaskProgress(key); }
    private void dataProgressSet(Player p, String key, int value) { plugin.data().get(p.getUniqueId()).setScrollTaskProgress(key, value); }
    private int countItems(Player p, ScrollTask t) { int n=0; for (ItemStack s:p.getInventory().getContents()) if (matches(s,t)) n += s.getAmount(); return n; }
    private void removeItems(Player p, ScrollTask t, int amount) { for (int i=0;i<p.getInventory().getSize() && amount>0;i++){ ItemStack s=p.getInventory().getItem(i); if(!matches(s,t)) continue; int take=Math.min(amount,s.getAmount()); s.setAmount(s.getAmount()-take); amount-=take; if(s.getAmount()<=0)p.getInventory().setItem(i,null); } }
    private boolean matches(ItemStack s, ScrollTask t) { if(s==null||s.getType()!=t.itemMaterial()) return false; if(t.itemName().isBlank()) return true; ItemMeta m=s.getItemMeta(); return m!=null&&m.hasDisplayName()&&strip(m.getDisplayName()).equalsIgnoreCase(strip(t.itemName())); }

    private boolean withdraw(Player player, double amount) {
        try { Class<?> eco = Class.forName("net.milkbukkit.vault.economy.Economy"); Object reg=plugin.getServer().getServicesManager().getRegistration(eco); if(reg==null)return false; Object provider=reg.getClass().getMethod("getProvider").invoke(reg); Object response=provider.getClass().getMethod("withdrawPlayer", OfflinePlayer.class,double.class).invoke(provider,player,amount); return (boolean)response.getClass().getMethod("transactionSuccess").invoke(response); }
        catch (ReflectiveOperationException | RuntimeException ex) { return false; }
    }
    private int snakeSlot(int index) { int row=index/9,col=index%9; return row*9 + (row%2==0?col:8-col); }
    private int slotToSnakeIndex(int slot) { int row=slot/9,col=slot%9; if(row>=5)return -1; return row*9 + (row%2==0?col:8-col); }
    private ItemStack item(Material mat,String name,List<String> lore){ ItemStack s=new ItemStack(mat); ItemMeta m=s.getItemMeta(); if(m!=null){m.setDisplayName(plugin.color(name));m.setLore(lore.stream().map(plugin::color).toList());s.setItemMeta(m);} return s; }
    private String strip(String s){return ChatColor.stripColor(plugin.color(s));}
}
