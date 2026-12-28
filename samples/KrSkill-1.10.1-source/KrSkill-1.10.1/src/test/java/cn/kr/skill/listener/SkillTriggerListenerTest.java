package cn.kr.skill.listener;

import org.bukkit.Material;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SkillTriggerListenerTest {
    @Test void onlyLeftWindowBorderClickWithCursorItemAuthorizesDrop() {
        var event = mock(InventoryClickEvent.class);
        when(event.getRawSlot()).thenReturn(-999); when(event.getClick()).thenReturn(ClickType.WINDOW_BORDER_LEFT);
        when(event.getCursor()).thenReturn(new ItemStack(Material.STONE));
        assertTrue(SkillTriggerListener.allowsInventoryDrop(event));
    }
    @Test void QOrRightBorderOrEmptyCursorDoesNotAuthorizeDrop() {
        var event = mock(InventoryClickEvent.class); when(event.getRawSlot()).thenReturn(-999);
        when(event.getClick()).thenReturn(ClickType.WINDOW_BORDER_RIGHT); when(event.getCursor()).thenReturn(new ItemStack(Material.STONE));
        assertFalse(SkillTriggerListener.allowsInventoryDrop(event));
        when(event.getClick()).thenReturn(ClickType.WINDOW_BORDER_LEFT); when(event.getCursor()).thenReturn(null);
        assertFalse(SkillTriggerListener.allowsInventoryDrop(event));
        when(event.getRawSlot()).thenReturn(0); when(event.getCursor()).thenReturn(new ItemStack(Material.STONE));
        assertFalse(SkillTriggerListener.allowsInventoryDrop(event));
    }
}
