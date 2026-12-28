package cn.krstrengthen.service;

import github.saukiya.sxitem.data.expression.ExpressionHandler;
import github.saukiya.sxitem.data.random.INode;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EmptyStackException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LockedExpressionHandler extends ExpressionHandler {
    public static final String MULTI_VALUE_SEPARATOR = "\u001f";
    private static final String DECIMAL_LOCK_PREFIX = "__kr_decimal__:";
    private static final String DECIMAL_NUMBER =
            "[+-]?(?:(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:[eE][+-]?\\d+)?)";
    private static final Pattern DECIMAL_RANGE_PATTERN = Pattern.compile(
            "<d:(" + DECIMAL_NUMBER + "\\s*_\\s*" + DECIMAL_NUMBER + ")>"
    );

    private final Map<String, Integer> randomOnlyIndex = new HashMap<>();
    private final Map<String, Integer> normalIndex = new HashMap<>();
    private final Map<String, Integer> inlineIndex = new HashMap<>();
    private final Map<String, Integer> decimalIndex = new HashMap<>();
    private final Map<String, Integer> expectedRandomOnlySlots;
    private final Map<String, Integer> activeRandomOnlySlots = new HashMap<>();
    /**
     * SX-Item can evaluate a replacement recursively. A single pending value
     * is therefore not enough: an inner expression with the same key may be
     * registered before the outer expression returns.
     */
    private final Map<String, Deque<String>> pendingNormalReplay = new HashMap<>();
    private final java.util.Set<String> migratedNumericTraces = new java.util.HashSet<>();
    public record SlotReplay(String key,int index,String expression,String text) {}
    private final List<SlotReplay> slotReplays=new ArrayList<>();
    public List<SlotReplay> slotReplays(){return List.copyOf(slotReplays);}
    private boolean replacingList;
    private boolean strict;
    private String scope="root";
    private String currentSlot="global";
    private int depth;
    private final Map<String,Integer> rngIndexes=new HashMap<>();
    public LockedExpressionHandler(Player p, Map<String, INode> m, Map<String,String> l, boolean expand) {
        this(p,m,l); this.strict = !expand;
    }

    public LockedExpressionHandler(Player player, Map<String, INode> localMap, Map<String, String> lockMap) {
        this(player, localMap, lockMap, new HashMap<>());
    }

    public LockedExpressionHandler(Player player, Map<String, INode> localMap, Map<String, String> lockMap,
                            Map<String, Integer> expectedRandomOnlySlots) {
        super(player, localMap, lockMap);
        this.expectedRandomOnlySlots = expectedRandomOnlySlots == null
                ? new HashMap<>()
                : new HashMap<>(expectedRandomOnlySlots);
    }

    @Override
    public String replace(String value) {
        if (!replacingList) {
            resetReplayState();
        }
        return replaceResolved(replayDecimalRanges(value));
    }

    @Override
    public List<String> replace(List<String> value) {
        resetReplayState();
        replacingList = true;
        try {
            List<String> prepared = new ArrayList<>(value.size());
            for (String line : value) {
                prepared.add(replayDecimalRanges(line));
            }
            return super.replace(prepared);
        } catch (EmptyStackException ex) {
            throw new CalculatorEvaluationException("<Lore list>", ex);
        } finally {
            replacingList = false;
        }
    }

    @Override
    public String randomOnly(String key) {
        String previous=scope,previousSlot=currentSlot;currentSlot=key+"#"+randomOnlyIndex.getOrDefault(key,0);scope=scope+"/slot:"+currentSlot;
        try{return replaySlot(key);}finally{scope=previous;currentSlot=previousSlot;}
    }

    private String replaySlot(String key) {
        int index = nextIndex(randomOnlyIndex, key);
        Integer expectedSlots = expectedRandomOnlySlots.get(key);
        if (expectedSlots != null && index >= expectedSlots) {
            return "<DeleteLore>";
        }

        List<String> lockedValues = splitValues(getLockMap().get(key));
        if (index < lockedValues.size() && hasUsableValue(lockedValues.get(index))) {
            String value = lockedValues.get(index);
            super.registerRandomValue(key, value);
            String resolved=replaceResolved(replayDecimalRanges(value));
            slotReplays.add(new SlotReplay(key,index,value,resolved));
            return resolved;
        }

        // A partially populated lock is possible on items created by older
        // versions. Let SX-Item fill the missing slot and keep the generated
        // value in the render-only map instead of deleting a real Lore line.
        if (strict && getLockMap().containsKey(key)) throw new IllegalStateException("Incomplete random slot: " + key + "#" + index);
        activeRandomOnlySlots.put(key, index);
        try {
            String generated = super.randomOnly(key);
            // Resolve before leaving the slot scope, exactly as the replay branch does.
            String resolved = replaceResolved(replayDecimalRanges(generated));
            slotReplays.add(new SlotReplay(key,index,generated,resolved));
            return hasUsableValue(resolved) ? resolved : "<DeleteLore>";
        } finally {
            activeRandomOnlySlots.remove(key);
        }
    }

    @Override
    public String random(String key) {
        List<String> lockedValues = splitValues(getLockMap().get(key));
        if (!lockedValues.isEmpty()) {
            int index = nextIndex(normalIndex, key);
            String value = valueAt(lockedValues, index);
            if (!hasUsableValue(value)) {
                value = firstUsableValue(lockedValues);
            }
            if (hasUsableValue(value)) {
                pendingNormalReplay.computeIfAbsent(key, ignored -> new ArrayDeque<>()).addLast(value);
                return replayDecimalRanges(value);
            }
        }
        String generated = super.random(key);
        return generated;
    }

    @Override
    public String registerRandomValue(String key, String value) {
        if (value == null) {
            return null;
        }

        Integer generatedSlot = activeRandomOnlySlots.get(key);
        if (generatedSlot != null) {
            String resolved = replayDecimalRanges(value);
            super.registerRandomValue(key, resolved);
            setGeneratedSlot(key, generatedSlot, resolved);
            return resolved;
        }

        Deque<String> pendingValues = pendingNormalReplay.get(key);
        String pending = pendingValues == null ? null : pendingValues.pollFirst();
        if (pendingValues != null && pendingValues.isEmpty()) {
            pendingNormalReplay.remove(key);
        }
        if (pending != null) {
            // StringRandomExpression calls random() immediately before this
            // method for ordinary <s:...> expressions.
            String resolved = replayDecimalRanges(pending);
            super.registerRandomValue(key, resolved);
            return resolved;
        }

        String inlineReplay = replayInlineValue(key);
        if (inlineReplay != null) {
            String resolved = replayDecimalRanges(inlineReplay);
            super.registerRandomValue(key, resolved);
            return resolved;
        }

        String resolved = replayDecimalRanges(value);
        super.registerRandomValue(key, resolved);
        storeGeneratedNormalValue(key, resolved);
        return resolved;
    }

    @Override
    public String lookup(String key) {
        if (++depth > 96) { depth--; throw new IllegalStateException("SX-Item expression recursion exceeds 96"); }
        String previous=scope;
        try {
            if (key.startsWith("d:") || key.startsWith("i:")) {
                String identity=scope+"/"+key;
                String trace=tracePrefix(currentSlot)+digest(identity);
                int index=nextIndex(rngIndexes,trace);
                List<String> values=splitValues(getLockMap().get(trace));
                if(index<values.size())return values.get(index);
                // Versions <= 1.3.2 resolved a newly selected s_only value only after
                // randomOnly() had restored the global scope. Move that exact trace;
                // never infer a random value from the displayed number or reroll it.
                String legacyIdentity=identity.replace("/slot:"+currentSlot, "");
                String legacyTrace=tracePrefix("global")+digest(legacyIdentity);
                List<String> legacyValues=splitValues(getLockMap().get(legacyTrace));
                int legacyIndex=legacyTrace.equals(trace)?-1:nextIndex(rngIndexes,"legacy:"+legacyTrace);
                if(!currentSlot.equals("global")&&legacyIndex>=0&&legacyIndex<legacyValues.size()) {
                    String replay=legacyValues.get(legacyIndex);
                    values.add(replay);getLockMap().put(trace,joinValues(values));
                    migratedNumericTraces.add(legacyTrace);return replay;
                }
                String generated=super.lookup(key);
                if(generated==null||generated.contains("<"))throw new IllegalStateException("Invalid numeric random value: "+key);
                values.add(generated);getLockMap().put(trace,joinValues(values));return generated;
            }
            scope=scope+"/"+key;
            String result=super.lookup(key);
            return result==null?null:replaceResolved(result);
        } finally {scope=previous;depth--;}
    }

    private static String digest(String value) {
        try{return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8))).substring(0,24);}
        catch(java.security.NoSuchAlgorithmException ex){throw new IllegalStateException(ex);}
    }
    /** Call after the entire SX generator finishes, so shared legacy sequences remain available. */
    public void finishReplay() {
        for(String key:migratedNumericTraces)getLockMap().remove(key);
        migratedNumericTraces.clear();
    }

    private static String tracePrefix(String slot) {
        try{return "__kr_rng__:"+java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(slot.getBytes(java.nio.charset.StandardCharsets.UTF_8))).substring(0,16)+":";}
        catch(java.security.NoSuchAlgorithmException ex){throw new IllegalStateException(ex);}
    }
    public static boolean hasSlotRandomness(Map<String,String> locks,String key,int index){String prefix=tracePrefix(key+"#"+index);return locks.keySet().stream().anyMatch(k->k.startsWith(prefix));}
    public static void forgetSlot(Map<String,String> locks,String key,int index){String prefix=tracePrefix(key+"#"+index);locks.keySet().removeIf(k->k.startsWith(prefix));}
    public String renderSlotValue(String key,int index,String value) {
        String previous=scope,previousSlot=currentSlot;currentSlot=key+"#"+index;scope="root/s_only:"+key+"/slot:"+currentSlot;
        try{return replaceResolved(value);}finally{scope=previous;currentSlot=previousSlot;}
    }

    private void storeGeneratedNormalValue(String key, String value) {
        if (!hasUsableValue(value) || getLockMap() == null) {
            return;
        }
        String existing = getLockMap().get(key);
        if (!hasUsableValue(existing)) {
            getLockMap().put(key, value);
        }
    }

    private void setGeneratedSlot(String key, int slot, String value) {
        if (!hasUsableValue(value) || getLockMap() == null) {
            return;
        }
        List<String> values = splitValues(getLockMap().get(key));
        while (values.size() <= slot) {
            values.add("");
        }
        values.set(slot, value);
        getLockMap().put(key, joinValues(values));
    }

    private void resetReplayState() {
        rngIndexes.clear();
        randomOnlyIndex.clear();
        normalIndex.clear();
        inlineIndex.clear();
        decimalIndex.clear();
        activeRandomOnlySlots.clear();
        pendingNormalReplay.clear();
    }

    /**
     * SX-Item's decimal expression bypasses registerRandomValue(). Keep those
     * values in the throwaway lock map so all comparison renders see the same
     * random decimal. The sequence index intentionally spans Name and Lore.
     */
    private String replayDecimalRanges(String input) { return input; }

    private String replayInlineValue(String key) {
        if (key == null || !key.contains(":") || getLockMap() == null) {
            return null;
        }
        List<String> lockedValues = splitValues(getLockMap().get(key));
        if (lockedValues.isEmpty()) {
            return null;
        }
        int index = nextIndex(inlineIndex, key);
        String value = valueAt(lockedValues, index);
        return hasUsableValue(value) ? value : firstUsableValue(lockedValues);
    }

    private String replaceResolved(String value) {
        try {
            return super.replace(value);
        } catch (EmptyStackException ex) {
            throw new CalculatorEvaluationException(value, ex);
        }
    }

    private int nextIndex(Map<String, Integer> indexes, String key) {
        int index = indexes.getOrDefault(key, 0);
        indexes.put(key, index + 1);
        return index;
    }

    private static String valueAt(List<String> values, int index) {
        if (index >= 0 && index < values.size()) {
            return values.get(index);
        }
        return null;
    }

    private static String firstUsableValue(List<String> values) {
        for (String value : values) {
            if (hasUsableValue(value)) {
                return value;
            }
        }
        return null;
    }

    private static boolean hasUsableValue(String value) {
        return value != null && !value.trim().isEmpty() && !"\u7a7a".equals(value.trim());
    }

    private static List<String> splitValues(String value) {
        List<String> values = new ArrayList<>();
        if (value == null || value.isEmpty()) {
            return values;
        }
        int from = 0;
        int next;
        while ((next = value.indexOf(MULTI_VALUE_SEPARATOR, from)) >= 0) {
            values.add(value.substring(from, next));
            from = next + MULTI_VALUE_SEPARATOR.length();
        }
        values.add(value.substring(from));
        return values;
    }

    private static String joinValues(List<String> values) {
        StringBuilder result = new StringBuilder();
        for (String value : values) {
            if (!hasUsableValue(value)) {
                continue;
            }
            if (result.length() > 0) {
                result.append(MULTI_VALUE_SEPARATOR);
            }
            result.append(value);
        }
        return result.toString();
    }

    static final class CalculatorEvaluationException extends RuntimeException {
        private CalculatorEvaluationException(String expression, EmptyStackException cause) {
            super("SX-Item calculator received an incomplete expression: " + compact(expression), cause);
        }

        private static String compact(String expression) {
            if (expression == null) {
                return "<null>";
            }
            String value = expression.replace(MULTI_VALUE_SEPARATOR, "|").replace('\n', ' ');
            return value.length() <= 800 ? value : value.substring(0, 800) + "...";
        }
    }
}
