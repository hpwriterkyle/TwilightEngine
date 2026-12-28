package cn.kr.apmm;
import java.util.function.DoubleConsumer;
final class DamageCommit {
    static boolean apply(KrDamageAPEvent event,DoubleConsumer commit) {
        if(event.isCancelled())return false;
        double damage=event.getFinalDamage();
        if(!Double.isFinite(damage)||damage<0)throw new IllegalArgumentException("Invalid event damage: "+damage);
        if(damage>0)commit.accept(damage);
        return true;
    }
}
