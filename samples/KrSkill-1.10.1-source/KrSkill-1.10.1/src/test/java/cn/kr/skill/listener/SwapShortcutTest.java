package cn.kr.skill.listener;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.job.JobUiService;
import cn.kr.skill.model.SkillTrigger;
import cn.kr.skill.service.SkillCastService;
import org.bukkit.entity.Player;
import org.bukkit.event.EventPriority;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SwapShortcutTest {
    KrSkillPlugin plugin;
    Player player;
    SkillCastService caster;
    SkillTriggerListener listener;
    PlayerInventory inventory;
    ItemStack main, off, mainCopy, offCopy;
    @BeforeEach void setup() {
        plugin = mock(KrSkillPlugin.class); player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        caster = mock(SkillCastService.class); when(plugin.caster()).thenReturn(caster);
        inventory = mock(PlayerInventory.class); when(player.getInventory()).thenReturn(inventory);
        main = mock(ItemStack.class); off = mock(ItemStack.class);
        mainCopy = mock(ItemStack.class); offCopy = mock(ItemStack.class);
        when(inventory.getItemInMainHand()).thenReturn(main); when(inventory.getItemInOffHand()).thenReturn(off);
        when(main.clone()).thenReturn(mainCopy); when(off.clone()).thenReturn(offCopy);
        listener = new SkillTriggerListener(plugin);
    }
    private PlayerSwapHandItemsEvent swap() { return new PlayerSwapHandItemsEvent(player, off, main); }
    @Test void menuCanSeeSneakSwapBeforeOrAfterKrSkillWithoutChangingHands() {
        when(player.isSneaking()).thenReturn(true);
        for (boolean menuFirst : new boolean[] {true, false}) {
            var event = swap();
            if (menuFirst) menuListener(event, false);
            listener.onSwapHand(event);
            if (!menuFirst) menuListener(event, false);
            assertFalse(event.isCancelled());
            assertSame(mainCopy, event.getMainHandItem()); assertSame(offCopy, event.getOffHandItem());
        }
        verifyNoInteractions(caster);
    }
    @Test void handledMenuCancellationIsNeverUndoneRegardlessOfOrder() {
        when(player.isSneaking()).thenReturn(true);
        for (boolean menuFirst : new boolean[] {true, false}) {
            var event = swap();
            if (menuFirst) menuListener(event, true);
            listener.onSwapHand(event);
            if (!menuFirst) menuListener(event, true);
            assertTrue(event.isCancelled());
        }
        verifyNoInteractions(caster);
    }
    private void menuListener(PlayerSwapHandItemsEvent event, boolean handled) {
        // Match the supplied TrMenu 3.12.5 listener: HIGHEST, ignoreCancelled=true.
        if (event.isCancelled()) return;
        assertTrue(event.getPlayer().isSneaking());
        event.setCancelled(handled);
    }
    @Test void plainVanillaFStillCancelsSwapAndCastsSkill() {
        var event = swap(); listener.onSwapHand(event);
        assertTrue(event.isCancelled()); verify(caster).trigger(player, SkillTrigger.F);
    }
    @Test void modClientDoesNotDoubleCastPlainF() {
        var ui = mock(JobUiService.class); when(plugin.jobUi()).thenReturn(ui); when(ui.clientReady(player)).thenReturn(true);
        var event = swap(); listener.onSwapHand(event);
        assertTrue(event.isCancelled()); verifyNoInteractions(caster);
    }
    @Test void cancelledRequestsAreIgnoredAndAnnotationSkipsThem() throws Exception {
        var event = swap(); event.setCancelled(true); listener.onSwapHand(event);
        assertTrue(event.isCancelled()); assertSame(off,event.getMainHandItem()); verifyNoInteractions(caster);
        var handler = SkillTriggerListener.class.getMethod("onSwapHand",PlayerSwapHandItemsEvent.class).getAnnotation(EventHandler.class);
        assertEquals(EventPriority.HIGHEST,handler.priority()); assertTrue(handler.ignoreCancelled());
    }
}
