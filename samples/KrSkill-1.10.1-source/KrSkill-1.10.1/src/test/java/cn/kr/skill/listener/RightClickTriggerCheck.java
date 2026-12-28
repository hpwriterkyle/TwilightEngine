package cn.kr.skill.listener;

import cn.kr.skill.service.SkillBookService;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.event.EventHandler;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Regression checks using Bukkit's actual PlayerInteractEvent cancellation behavior. */
public final class RightClickTriggerCheck {
    public static void main(String[] args) throws Exception {
        PlayerInteractEvent air = event(Action.RIGHT_CLICK_AIR, EquipmentSlot.HAND);
        check(air.isCancelled(), "Bukkit air interaction starts cancelled");
        check(SkillTriggerListener.acceptsRightClick(air, false), "cancelled air click still triggers");
        air.setCancelled(false);
        check(SkillTriggerListener.acceptsRightClick(air, false), "uncancelled air click triggers");

        PlayerInteractEvent offhand = event(Action.RIGHT_CLICK_AIR, EquipmentSlot.OFF_HAND);
        check(SkillTriggerListener.acceptsRightClick(offhand, false), "offhand air click reaches hand/dedup routing");

        PlayerInteractEvent block = event(Action.RIGHT_CLICK_BLOCK, EquipmentSlot.HAND);
        block.setCancelled(false);
        check(SkillTriggerListener.acceptsRightClick(block, false), "normal block click triggers");
        block.setCancelled(true);
        check(!SkillTriggerListener.acceptsRightClick(block, false), "cancelled block interaction stays blocked");

        SkillBookService books = new SkillBookService(null);
        PlayerInteractEvent book = event(Action.RIGHT_CLICK_AIR, EquipmentSlot.HAND);
        books.markInteractionHandled(book);
        book.setCancelled(true);
        // Simulate learning consuming the last book before the MONITOR listener.
        book.getItem().setAmount(0);
        check(!SkillTriggerListener.acceptsRightClick(book, books.wasInteractionHandled(book)),
                "consumed book must not also cast RIGHT / SHIFT_RIGHT");
        book.setCancelled(false);
        check(!SkillTriggerListener.acceptsRightClick(book, books.wasInteractionHandled(book)),
                "book marker survives another listener changing cancellation");
        check(!books.wasInteractionHandled(air), "book marker does not suppress unrelated clicks");

        check(!SkillTriggerListener.acceptsRightClick(event(Action.LEFT_CLICK_AIR, EquipmentSlot.HAND), false),
                "left click does not become a right trigger");
        EventHandler handler = SkillTriggerListener.class.getMethod("onInteract", PlayerInteractEvent.class)
                .getAnnotation(EventHandler.class);
        check(!handler.ignoreCancelled(), "Bukkit must dispatch initially cancelled air clicks to the listener");
        System.out.println("PASS: native-cancelled air clicks, block clicks, offhand routing and consumed-book exclusion");
    }

    private static PlayerInteractEvent event(Action action, EquipmentSlot hand) {
        return new PlayerInteractEvent(null, action, new ItemStack(Material.BOOK), null, BlockFace.SELF, hand);
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
}
