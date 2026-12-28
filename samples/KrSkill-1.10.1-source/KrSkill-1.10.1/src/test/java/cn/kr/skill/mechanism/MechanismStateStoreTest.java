package cn.kr.skill.mechanism;
import cn.kr.skill.api.mechanism.*;
import org.junit.jupiter.api.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.jupiter.api.Assertions.*;
class MechanismStateStoreTest {
    final AtomicLong now=new AtomicLong(100);
    final MechanismStateStore store=new MechanismStateStore(now::get);
    final UUID owner=UUID.randomUUID(),target=UUID.randomUUID();
    MechanismStateStore.Key key(String eq){return new MechanismStateStore.Key(owner,target,eq,"mark");}
    @Test void capRenewsExpiryAndTimeoutClearsAllStacks(){
        var k=key("blade");assertEquals(1,store.add(k,1,5,10));now.addAndGet(9);assertEquals(5,store.add(k,8,5,10));
        now.addAndGet(9);assertEquals(5,store.stacks(k));now.incrementAndGet();assertEquals(0,store.stacks(k));
        assertEquals(1,store.add(k,1,5,10));
    }
    @Test void ownerTargetEquipmentAndMechanismAreIndependent(){
        var a=key("blade");var b=key("bow");var other=new MechanismStateStore.Key(UUID.randomUUID(),target,"blade","mark");
        var mark2=new MechanismStateStore.Key(owner,target,"blade","other");
        for(var k:List.of(a,b,other,mark2))store.add(k,2,5,100);
        assertEquals(2,store.consume(a));assertEquals(0,store.stacks(a));assertEquals(2,store.stacks(b));assertEquals(2,store.stacks(other));assertEquals(2,store.stacks(mark2));
        store.clearPlayer(owner);assertEquals(0,store.stacks(b));assertEquals(2,store.stacks(other));
        store.clearPlayer(target);assertTrue(store.snapshot().isEmpty());
    }
    @Test void stateCleanupDoesNotResetProtectionCooldown(){
        var k=key("shield");store.add(k,1,1,20);store.cooldown(k,100);store.clearPlayer(owner);
        assertFalse(store.ready(k));now.addAndGet(99);assertFalse(store.ready(k));now.incrementAndGet();assertTrue(store.ready(k));
    }
    @Test void cannotCreatePermanentOrInvalidStacks(){assertThrows(IllegalArgumentException.class,()->store.add(key("x"),1,5,0));assertThrows(IllegalArgumentException.class,()->store.add(key("x"),1,0,20));}
}
