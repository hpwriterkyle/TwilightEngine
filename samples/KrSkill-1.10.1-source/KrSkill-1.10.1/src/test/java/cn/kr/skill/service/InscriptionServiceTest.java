package cn.kr.skill.service;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.data.*;
import cn.kr.skill.model.*;
import cn.kr.skill.config.SkillRegistry;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InscriptionServiceTest {
    KrSkillPlugin plugin; Player player; PlayerSkillData data; InscriptionService service; PlayerDataStore store;
    @BeforeEach void setup() {
        plugin=mock(KrSkillPlugin.class); player=mock(Player.class); when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.hasPermission("krskill.use")).thenReturn(true); when(player.getLevel()).thenReturn(30);
        when(player.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        when(plugin.getConfig()).thenReturn(new YamlConfiguration());
        store=mock(PlayerDataStore.class); when(plugin.data()).thenReturn(store); data=new PlayerSkillData(); when(store.get(player.getUniqueId())).thenReturn(data);
        service=spy(new InscriptionService(plugin));
    }
    @Test void levelAndPaymentAreBothRequiredAndDoublePurchaseDoesNotCharge() {
        when(player.getLevel()).thenReturn(9); assertFalse(service.unlock(player,2).isEmpty()); verify(service,never()).withdraw(any(),anyDouble());
        when(player.getLevel()).thenReturn(10); doReturn(false).when(service).withdraw(player,1000); assertFalse(service.unlock(player,2).isEmpty()); assertFalse(data.inscriptionUnlocked(2));
        doReturn(true).when(service).withdraw(player,1000); assertEquals("",service.unlock(player,2)); assertTrue(data.inscriptionUnlocked(2));
        assertFalse(service.unlock(player,2).isEmpty()); verify(service,times(2)).withdraw(player,1000); verify(store,times(1)).save(player.getUniqueId());
    }
    @Test void forgedSlotAndUnownedSkillsDoNotMutateData() {
        assertFalse(service.unlock(player,5).isEmpty()); assertFalse(service.unlock(player,-1).isEmpty());
        doReturn(List.of()).when(service).available(player);
        assertFalse(service.equip(player,0,"missing").isEmpty()); assertFalse(service.equip(player,2,"missing").isEmpty());
        assertTrue(data.equippedPassiveSkillIds().isEmpty()); verify(store,never()).save(any());
    }
    @Test void equipmentPassiveIsListedEvenThoughActiveScannerExcludesIt() {
        var registry=mock(SkillRegistry.class); when(plugin.skills()).thenReturn(registry);
        var passive=mock(SkillDefinition.class); when(passive.id()).thenReturn("weapon_aura"); when(passive.mode()).thenReturn(SkillMode.PASSIVE);
        when(registry.get("weapon_aura")).thenReturn(Optional.of(passive));
        try (var scanner=mockStatic(EquipmentSkillScanner.class)) {
            scanner.when(()->EquipmentSkillScanner.scan(plugin,player)).thenReturn(Set.of());
            scanner.when(()->EquipmentSkillScanner.scanMatches(plugin,player)).thenReturn(List.of(new SkillMatch("weapon_aura",SkillMode.PASSIVE,"HAND")));
            assertEquals(List.of(passive),service.available(player));
        }
    }
    @Test void availablePassiveCanMoveBetweenFreeSlots() {
        var skill=mock(SkillDefinition.class); when(skill.id()).thenReturn("swordwave"); doReturn(List.of(skill)).when(service).available(player);
        assertEquals("",service.equip(player,0,"swordwave")); assertEquals("",service.equip(player,1,"swordwave"));
        assertNull(data.inscription(0)); assertEquals("swordwave",data.inscription(1));
        assertEquals("",service.unequip(player,1)); assertTrue(data.equippedPassiveSkillIds().isEmpty());
    }
    @Test void inscriptionTypeLimitRejectsSecondTypeMember() {
        var registry=mock(SkillRegistry.class); when(plugin.skills()).thenReturn(registry);
        plugin.getConfig().set("inscriptions.type-limits.ultimate", 1);
        var first=mock(SkillDefinition.class); when(first.id()).thenReturn("first"); when(first.inscriptionType()).thenReturn("ultimate");
        var second=mock(SkillDefinition.class); when(second.id()).thenReturn("second"); when(second.inscriptionType()).thenReturn("ultimate");
        when(registry.get("first")).thenReturn(Optional.of(first)); when(registry.get("second")).thenReturn(Optional.of(second));
        doReturn(List.of(first,second)).when(service).available(player);
        assertEquals("",service.equip(player,0,"first"));
        assertTrue(service.equip(player,1,"second").contains("最多装配 1 个"));
        assertEquals("first",data.inscription(0)); assertNull(data.inscription(1));
    }
}
