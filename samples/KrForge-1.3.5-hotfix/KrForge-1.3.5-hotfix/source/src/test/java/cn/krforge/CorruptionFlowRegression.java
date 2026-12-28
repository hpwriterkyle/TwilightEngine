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
public final class CorruptionFlowRegression {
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
    private static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    private static final class State {
        String name; List<String> lore; Map<String,String> locks;
        final Map<org.bukkit.NamespacedKey,Object> persistent=new HashMap<>();
        State(String name,List<String> lore,Map<String,String> locks){this.name=name;this.lore=new ArrayList<>(lore);this.locks=new LinkedHashMap<>(locks);}
    }
    private static ItemStack item(State state) {
        ItemStack item=mock(ItemStack.class); ItemMeta meta=mock(ItemMeta.class);
        states.put(item,state);
        Material material=mock(Material.class);when(material.name()).thenReturn("BOOK");when(item.getType()).thenReturn(material);when(item.getAmount()).thenReturn(1);when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(meta);when(item.setItemMeta(any())).thenReturn(true);
        when(item.clone()).thenAnswer(i->{var copy=new State(state.name,state.lore,state.locks);copy.persistent.putAll(state.persistent);return item(copy);});
        when(meta.hasDisplayName()).thenReturn(true);when(meta.getDisplayName()).thenAnswer(i->state.name);
        when(meta.hasLore()).thenReturn(true);when(meta.getLore()).thenAnswer(i->new ArrayList<>(state.lore));
        doAnswer(i->{state.name=i.getArgument(0);return null;}).when(meta).setDisplayName(any());
        doAnswer(i->{state.lore=new ArrayList<>(i.getArgument(0));return null;}).when(meta).setLore(any());
        var pdc=mock(PersistentDataContainer.class);var data=state.persistent;
        when(meta.getPersistentDataContainer()).thenReturn(pdc);
        doAnswer(i->{data.put(i.getArgument(0),i.getArgument(2));return null;}).when(pdc).set(any(),any(),any());
        when(pdc.get(any(),any())).thenAnswer(i->data.get(i.getArgument(0)));
        doAnswer(i->{data.remove(i.getArgument(0));return null;}).when(pdc).remove(any());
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
        var accessory=templates.createSection("饰品测试");
        var offhand=templates.getConfigurationSection("略磨法书");
        accessory.set("Name","饰品测试 +<l:强化系数>");accessory.createSection("Random").set("等级区间","20");
        accessory.set("Lore",offhand.getStringList("Lore").stream().map(line->line.replace("副手","饰品")).toList());
        try(var bukkit=mockStatic(org.bukkit.Bukkit.class)){
        var unsafe=mock(org.bukkit.UnsafeValues.class);when(unsafe.createEmptyStack()).thenReturn(mock(ItemStack.class));
        bukkit.when(org.bukkit.Bukkit::getUnsafe).thenReturn(unsafe);
        var manager=mock(ItemManager.class);
        try(var sx=mockStatic(SXItem.class);var nbt=mockStatic(ReforgeManager.class,CALLS_REAL_METHODS)){
            sx.when(SXItem::getRandom).thenReturn(new Random(731));sx.when(SXItem::getItemManager).thenReturn(manager);sx.when(SXItem::getRandomManager).thenReturn(random);
            nbt.when(()->ReforgeManager.readLockData(any())).thenAnswer(i->new LinkedHashMap<>(states.get(i.<ItemStack>getArgument(0)).locks));
            nbt.when(()->ReforgeManager.writeLockData(any(),anyMap())).thenAnswer(i->{states.get(i.<ItemStack>getArgument(0)).locks=new LinkedHashMap<>(i.getArgument(1));return null;});
            nbt.when(()->ReforgeManager.restoreAffixLore(any(),any())).thenAnswer(i->null);
            var snapshot=ForgeConfiguration.compose(ForgeConfiguration.bundled(name->CorruptionFlowRegression.class.getClassLoader().getResourceAsStream(name)));
            var plugin=mock(com.github.ginirohikocha.reforge.ChaReforge.class);
            when(plugin.runtimeConfig()).thenReturn(snapshot.runtime());when(plugin.pluginConfig()).thenReturn(snapshot.strengthening());
            when(plugin.getName()).thenReturn("KrForge");when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getLogger("corruption-test"));
            var view=mock(com.github.ginirohikocha.reforge.ChaReforge.PluginConfig.class);when(view.getConfig()).thenReturn(snapshot.runtime());
            try(var main=mockStatic(com.github.ginirohikocha.reforge.ChaReforge.class)){
                main.when(com.github.ginirohikocha.reforge.ChaReforge::getConfigYaml).thenReturn(view);
                var player=mock(Player.class);var service=new ForgeService(plugin);
                for(String key:List.of("竹节刺","硬木头盔","略磨法书","饰品测试")){
                    var local=new LinkedHashMap<String,INode>();random.loadRandom(local,templates.getConfigurationSection(key+".Random"));
                    // The bundled excerpt omits ordinary armor affix pools. Supply
                    // explicit test nodes so preservation/locking is actually exercised.
                    if(key.equals("硬木头盔"))for(String kind:List.of("前缀","后缀")){
                        var pool=new github.saukiya.sxitem.data.random.nodes.MultipleNode();
                        for(int i=1;i<=4;i++)pool.add(1D,"护甲测试"+kind+i+": "+i+"%");
                        local.put("盔甲_"+kind,pool);
                    }
                    var g=new Generator(key,templates.getConfigurationSection(key),local);
                    when(manager.getGenerator(any(ItemStack.class))).thenReturn(g);when(manager.getItemKey(any())).thenReturn(key);
                    doAnswer(i->generate(g,i.getArgument(2))).when(manager).getItem(eq(g),nullable(Player.class),any(Object[].class));
                    for(String quality:List.of("平凡","奥术","以太")){
                        var locks=new LinkedHashMap<String,String>(Map.of("等级区间","20","强化系数","6","品质",quality,"暗金判断","StatTrak*"));
                        String suffix=key.equals("略磨法书")?"副手_染噬后缀":key.equals("硬木头盔")?"盔甲_染噬后缀":key.equals("饰品测试")?"饰品_染噬后缀":"武器_染噬后缀";
                        var globalPool=globals.remove(suffix);local.put(suffix,globalPool);
                        var source=generate(g,new LockedExpressionHandler(null,local,locks));
                        var oldSlots=service.affixes(source);
                        boolean rejected=false;
                        try{service.roll(player,source,item(new State("染噬余烬",List.of(),Map.of())));}catch(IllegalArgumentException expected){rejected=expected.getMessage().contains("品质条件");}
                        check(rejected,"dormant corruption locks cannot enable ember on uncorrupted quality");
                        var stone=item(new State("染噬石",List.of(),Map.of()));
                        System.out.println("CASE "+key+" / "+quality+" -> corrupt");
                        var roll=service.roll(player,source,stone);
                        check(states.get(roll.candidate()).locks.get("品质").equals("染噬"),"quality corrupted");
                        StableRenderer.prepare(player,roll.candidate());checks++;
                        boolean already=false;try{service.roll(player,roll.candidate(),stone);}catch(IllegalArgumentException expected){already=expected.getMessage().contains("品质条件");}
                        check(already,"corruption stone does not corrupt an already corrupted item twice");
                        var afterSlots=service.affixes(roll.candidate());
                        for(var old:oldSlots)check(afterSlots.stream().anyMatch(a->a.id().equals(old.id())&&a.value().equals(old.value())),"corruption preserves existing visible affix "+old.id());
                        check(states.get(roll.candidate()).locks.get("强化系数").equals("6"),"corruption preserves strength coefficient");
                        var ember=item(new State("染噬余烬",List.of(),Map.of()));
                        System.out.println("CASE "+key+" / corrupted -> ember");
                        var rerolled=service.roll(player,roll.candidate(),ember);
                        StableRenderer.prepare(player,rerolled.candidate());checks++;
                        check(!Objects.equals(states.get(roll.candidate()).locks.get(suffix),states.get(rerolled.candidate()).locks.get(suffix)),"corrupt suffix changed");
                        for(var a:service.affixes(roll.candidate()))if(!a.key().equals(suffix))
                            check(service.affixes(rerolled.candidate()).stream().anyMatch(v->v.id().equals(a.id())&&v.value().equals(a.value())),"ember preserves other affix "+a.id());
                        check(states.get(source).locks.get("品质").equals(quality),"candidate generation never mutates source");
                        check(states.get(rerolled.candidate()).locks.get("强化系数").equals("6"),"ember preserves coefficient");
                        var comparisons=rerolled.comparisons().stream().filter(c->c.id().startsWith(suffix+"#")).toList();
                        check(comparisons.size()==1&&comparisons.get(0).changed(),"preview aligns corruption suffix before and after");
                        int corruptionIndex=-1;var visible=service.affixes(roll.candidate());
                        for(int i=0;i<visible.size();i++)if(visible.get(i).key().equals(suffix))corruptionIndex=i;
                        check(corruptionIndex>=0,"corruption suffix is visible");
                        var protectedItem=service.lock(roll.candidate(),corruptionIndex);boolean denied=false;
                        try{service.roll(player,protectedItem,ember);}catch(IllegalArgumentException expected){denied=true;}
                        check(denied,"locked corruption suffix prevents ember commit");
                        check(!service.locked(protectedItem).isEmpty(),"failed action preserves lock protection");
                        var section=snapshot.runtime().getConfigurationSection("reforge.染噬余烬");
                        section.set("corrupt-pool","missing-test-pool");boolean missing=false;
                        try{service.roll(player,roll.candidate(),ember);}catch(IllegalArgumentException expected){missing=expected.getMessage().contains("missing-test-pool");}
                        finally{section.set("corrupt-pool",null);}
                        check(missing,"missing pool reports the exact configured pool");
                        globals.put(suffix,globalPool);local.remove(suffix);
                    }
                }
            }
        }
        }
        System.out.println("PASS "+checks+" full corruption service checks");
    }
}
