package cn.kr.skill.api.mechanism;
import java.util.*;
import java.util.function.*;
/** Expiring, memory-only state. All times are server ticks. Main thread only. */
public final class MechanismStateStore {
    public record Key(UUID player, UUID target, String equipment, String mechanism) {}
    public record State(int stacks, long expiresAt) {}
    private final LongSupplier clock;
    private final Map<Key,State> states = new HashMap<>();
    private final Map<Key,Long> cooldowns = new HashMap<>();
    public MechanismStateStore(LongSupplier clock){this.clock=clock;}
    public int stacks(Key key){State s=states.get(key);if(s==null)return 0;if(s.expiresAt()<=clock.getAsLong()){states.remove(key);return 0;}return s.stacks();}
    public int add(Key key,int amount,int maximum,long duration){
        if(maximum<1||duration<1)throw new IllegalArgumentException("positive maximum/duration required");
        int value=(int)Math.max(0,Math.min(maximum,(long)stacks(key)+amount));
        if(value==0)states.remove(key);else states.put(key,new State(value,expiry(duration)));
        return value;
    }
    public int consume(Key key){int value=stacks(key);states.remove(key);return value;}
    public boolean ready(Key key){return cooldowns.getOrDefault(key,Long.MIN_VALUE)<=clock.getAsLong();}
    public void cooldown(Key key,long duration){if(duration>0)cooldowns.put(key,expiry(duration));}
    public Map<Key,State> snapshot(){prune();return Map.copyOf(states);}
    public void removeIf(Predicate<Key> predicate){states.keySet().removeIf(predicate);}
    public void clearPlayer(UUID id){removeIf(k->k.player().equals(id)||id.equals(k.target()));}
    public void clearStates(){states.clear();}
    public void clear(){states.clear();cooldowns.clear();}
    public void prune(){long now=clock.getAsLong();states.values().removeIf(s->s.expiresAt()<=now);cooldowns.values().removeIf(until->until<=now);}
    private long expiry(long duration){long now=clock.getAsLong();return duration>Long.MAX_VALUE-now?Long.MAX_VALUE:now+duration;}
}
