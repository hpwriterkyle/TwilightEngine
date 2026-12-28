package cn.krforge;

import cn.krstrengthen.service.LockedExpressionHandler;
import com.github.ginirohikocha.reforge.manager.ReforgeManager;
import github.saukiya.sxitem.SXItem;
import github.saukiya.sxitem.data.expression.ExpressionManager;
import github.saukiya.sxitem.data.expression.impl.*;
import github.saukiya.sxitem.data.item.IGenerator;
import github.saukiya.sxitem.data.item.ItemManager;
import github.saukiya.sxitem.data.random.INode;
import github.saukiya.sxitem.data.random.RandomManager;
import github.saukiya.sxitem.data.random.nodes.SingletonNode;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import java.io.File;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

/** Real SX expressions and StableRenderer; Bukkit/NBT persistence are in-memory substitutes. */
public final class UpgradeReplayRegression {
    private static final Map<ItemStack, State> states = new IdentityHashMap<>();
    private static int checks;
    public static class Generator extends IGenerator {
        private final Map<String, INode> randoms;
        public Generator(String key, ConfigurationSection config, Map<String, INode> randoms) {
            super(key, config, config.toString()); this.randoms=randoms;
        }
        public Map<String,INode> getRandomMap(){return randoms;}
        public String getType(){return "Default";}
        public String getName(){return getKey();}
        protected ItemStack getItem(Player p,Object... args){throw new UnsupportedOperationException();}
    }
    // Reproduce <=1.3.2's first-generation branch: raw output is resolved
    // after randomOnly returns, outside the slot scope.
    private static final class LegacyHandler extends LockedExpressionHandler {
        private final Map<String,INode> randoms;
        LegacyHandler(Map<String,INode> randoms,Map<String,String> locks){super(null,randoms,locks);this.randoms=randoms;}
        @Override public String randomOnly(String key){
            if(getLockMap().containsKey(key))return super.randomOnly(key);
            String raw=RandomManager.random(key,randoms);getLockMap().put(key,raw);return raw;
        }
    }
    private static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    private static final class State {
        String name; List<String> lore; Map<String,String> locks;
        State(String name,List<String> lore,Map<String,String> locks){this.name=name;this.lore=new ArrayList<>(lore);this.locks=new LinkedHashMap<>(locks);}
    }
    private static ItemStack item(State state) {
        ItemStack item=mock(ItemStack.class); ItemMeta meta=mock(ItemMeta.class);
        states.put(item,state);
        Material material=mock(Material.class);when(material.name()).thenReturn("BOOK");when(item.getType()).thenReturn(material);when(item.getAmount()).thenReturn(1);when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(meta);when(item.setItemMeta(any())).thenReturn(true);
        when(item.clone()).thenAnswer(i->item(new State(state.name,state.lore,state.locks)));
        when(meta.hasDisplayName()).thenReturn(true);when(meta.getDisplayName()).thenAnswer(i->state.name);
        when(meta.hasLore()).thenReturn(true);when(meta.getLore()).thenAnswer(i->new ArrayList<>(state.lore));
        doAnswer(i->{state.name=i.getArgument(0);return null;}).when(meta).setDisplayName(any());
        doAnswer(i->{state.lore=new ArrayList<>(i.getArgument(0));return null;}).when(meta).setLore(any());
        when(meta.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        return item;
    }
    private static ItemStack generate(Generator g,LockedExpressionHandler h){
        String name=h.replace(g.getConfig().getString("Name")).replace('&','§');
        List<String> lore=h.replace(g.getConfig().getStringList("Lore")).stream().map(s->s.replace('&','§')).toList();
        return item(new State(name,lore,h.getLockMap()));
    }
    public static void main(String[] args)throws Exception {
        ExpressionManager.register(new LockStringExpression(),'l');ExpressionManager.register(new CalculatorExpression(),'c');
        ExpressionManager.register(new StringRandomExpression(),'s');ExpressionManager.register(new StringRandomExpression(true),"s_only");
        ExpressionManager.register(new BooleanExpression(),'b');ExpressionManager.register(new DecimalExpression(),'d');
        ExpressionManager.register(new IntExpression(),'i');
        var globals=new LinkedHashMap<String,INode>();
        var random=mock(RandomManager.class,CALLS_REAL_METHODS);
        random.loadRandom(globals,YamlConfiguration.loadConfiguration(new File("examples/原始参考配置/SX-Item/RandomString.yml")));
        when(random.getMap()).thenReturn(globals);
        doAnswer(i->RandomManager.random(i.getArgument(0),globals)).when(random).random(anyString());
        var templates=YamlConfiguration.loadConfiguration(new File("examples/原始参考配置/SX-Item/装备.yml"));
        try(var bukkit=mockStatic(org.bukkit.Bukkit.class)){
        var unsafe=mock(org.bukkit.UnsafeValues.class);when(unsafe.createEmptyStack()).thenReturn(mock(ItemStack.class));
        bukkit.when(org.bukkit.Bukkit::getUnsafe).thenReturn(unsafe);
        var manager=mock(ItemManager.class);
        try(var sx=mockStatic(SXItem.class);var nbt=mockStatic(ReforgeManager.class,CALLS_REAL_METHODS)){
            sx.when(SXItem::getRandom).thenReturn(new Random(731));sx.when(SXItem::getItemManager).thenReturn(manager);sx.when(SXItem::getRandomManager).thenReturn(random);
            nbt.when(()->ReforgeManager.readLockData(any())).thenAnswer(i->new LinkedHashMap<>(states.get(i.<ItemStack>getArgument(0)).locks));
            nbt.when(()->ReforgeManager.writeLockData(any(),anyMap())).thenAnswer(i->{states.get(i.<ItemStack>getArgument(0)).locks=new LinkedHashMap<>(i.getArgument(1));return null;});
            nbt.when(()->ReforgeManager.restoreAffixLore(any(),any())).thenAnswer(i->null);
            {
            var config=new YamlConfiguration();config.set("Name","升阶测试 +<l:强化系数>");
            config.set("Lore",List.of("物品等级: <l:等级区间>","<s_only:pool<l:等级区间>>"));
            Map<String,INode> pools=Map.of("pool20",new SingletonNode("攻击: 10"),"pool50",new SingletonNode("攻击: <d:3.0_8.0>"));
            var g=new Generator("level-dependent-test",config,pools);
            when(manager.getGenerator(any(ItemStack.class))).thenReturn(g);when(manager.getItemKey(any())).thenReturn(g.getKey());
            doAnswer(i->generate(g,i.getArgument(2))).when(manager).getItem(eq(g),nullable(Player.class),any(Object[].class));
            var source=generate(g,new LegacyHandler(pools,new LinkedHashMap<>(Map.of("等级区间","20","强化系数","6"))));
            var upgraded=StableRenderer.change(null,source,Map.of("等级区间","50"));
            var replay=StableRenderer.prepare(null,upgraded);
            check(states.get(replay).lore.equals(states.get(upgraded).lore),"new slot after 20 -> 50 is stable");
            var legacy=generate(g,new LegacyHandler(pools,new LinkedHashMap<>(Map.of("等级区间","50","强化系数","6"))));
            var repaired=StableRenderer.prepare(null,legacy);
            check(states.get(legacy).lore.equals(states.get(repaired).lore),"legacy first-generation random trace migrates without changing lore");
            check(!states.get(repaired).locks.equals(states.get(legacy).locks),"legacy trace moved into its canonical slot");
            var next=StableRenderer.change(null,repaired,Map.of("强化系数","7"));
            check(states.get(next).lore.equals(states.get(legacy).lore),"legacy upgraded item can strengthen without rerolling");
            var rerollLocks=new LinkedHashMap<>(states.get(repaired).locks);LockedExpressionHandler.forgetSlot(rerollLocks,"pool50",0);
            check(rerollLocks.keySet().stream().noneMatch(k->k.startsWith("__kr_rng__:")),"old trace removed so it cannot restore a rerolled value");
            var damaged=item(new State("changed",states.get(legacy).lore,states.get(legacy).locks));boolean rejected=false;
            try{StableRenderer.prepare(null,damaged);}catch(IllegalArgumentException expected){rejected=true;}
            check(rejected,"unrelated display mismatch remains blocked");
            }
            {
                var config=new YamlConfiguration();config.set("Name","寒晶寻猎弓 +<l:强化系数>");
                config.set("Lore",List.of("物品等级: <l:等级区间>","<s_only:武器_前缀>","基础伤害: <c:10 * <l:强化系数>>"));
                Map<String,INode> pools=Map.of("武器_前缀",new SingletonNode("<s:投射物>"),"投射物",new SingletonNode("§7投射物伤害加成: §f5%"));
                var g=new Generator("寒晶寻猎弓",config,pools);
                when(manager.getGenerator(any(ItemStack.class))).thenReturn(g);when(manager.getItemKey(any())).thenReturn(g.getKey());
                doAnswer(i->generate(g,i.getArgument(2))).when(manager).getItem(eq(g),nullable(Player.class),any(Object[].class));
                var source=generate(g,new LockedExpressionHandler(null,pools,new LinkedHashMap<>(Map.of("等级区间","50","强化系数","6"))));
                states.get(source).lore.set(1,"§7投射物伤害加成:  §f3%");
                var repaired=StableRenderer.prepare(null,source);
                check(states.get(repaired).lore.equals(states.get(source).lore),"old 3% snapshot and exact spacing preserved rather than replaying 5%");
                var next=StableRenderer.change(null,repaired,Map.of("强化系数","7"));
                check(states.get(next).lore.get(1).equals("§7投射物伤害加成:  §f3%"),"strengthening preserves old affix value");
                check(states.get(next).lore.get(2).equals("基础伤害: 70.0"),"strengthening still recalculates base formula");
                var damaged=item(new State(states.get(source).name,List.of("物品等级: 50","§7攻击速度: 3%","基础伤害: 60.0"),states.get(source).locks));
                boolean rejected=false;try{StableRenderer.prepare(null,damaged);}catch(IllegalArgumentException expected){rejected=true;}
                check(rejected,"different affix type cannot be matched by numeric guessing");
                var brokenBase=item(new State(states.get(source).name,List.of("物品等级: 50","§7投射物伤害加成:  §f3%","基础伤害: 1.0"),states.get(source).locks));
                rejected=false;try{StableRenderer.prepare(null,brokenBase);}catch(IllegalArgumentException expected){rejected=true;}
                check(rejected,"base differences prevent partial affix migration");
            }
            for(String key:List.of("竹节刺","硬木头盔","略磨法书")){
                var local=new LinkedHashMap<String,INode>(globals);random.loadRandom(local,templates.getConfigurationSection(key+".Random"));
                var g=new Generator(key,templates.getConfigurationSection(key),local);
                when(manager.getGenerator(any(ItemStack.class))).thenReturn(g);when(manager.getItemKey(any())).thenReturn(key);
                doAnswer(i->generate(g,i.getArgument(2))).when(manager).getItem(eq(g),nullable(Player.class),any(Object[].class));
                for(String quality:List.of("奥术","以太","染噬")){
                    for(int trial=0;trial<2;trial++){
                    Map<String,String> locks=new LinkedHashMap<>();locks.put("等级区间","20");locks.put("强化系数","6");locks.put("品质",quality);locks.put("暗金判断","StatTrak*");
                    
                    var original=generate(g,new LockedExpressionHandler(null,local,locks));
                    try{
                        var stable=StableRenderer.prepare(null,original);checks++;
                        var upgraded=StableRenderer.change(null,stable,Map.of("等级区间","50","升阶石使用次数_test","1"));checks++;
                        var replay=StableRenderer.prepare(null,upgraded);checks++;
                        var strengthened=StableRenderer.change(null,replay,Map.of("强化系数","7"));checks++;
                        StableRenderer.prepare(null,strengthened);checks++;
                        check(states.get(upgraded).locks.get("等级区间").equals("50"),"upgrade level persisted");
                        check(states.get(strengthened).locks.get("强化系数").equals("7"),"strength coefficient persisted");
                        for(var e:states.get(stable).locks.entrySet())if(e.getKey().contains("前缀")||e.getKey().contains("后缀"))
                            check(Objects.equals(e.getValue(),states.get(strengthened).locks.get(e.getKey())),"affix selection preserved: "+e.getKey());
                    }catch(Exception ex){throw new AssertionError(key+" / "+quality+" trial="+trial+" checks="+checks,ex);}
                    }
                }
            }
        }
        }
        System.out.println("PASS "+checks+" upgrade/replay checks (real SX expressions; simulated Bukkit/NBT)");
    }
}

