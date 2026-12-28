package cn.kr.apmm;

import java.util.*;
import java.util.function.Function;
import java.util.regex.*;
import net.objecthunter.exp4j.ExpressionBuilder;

/** A placeholder is a numeric operand, never another expression. */
public final class Formulas {
    private static final Pattern TOKEN = Pattern.compile("<[^<>]+>|%[^%]+%");
    private Formulas() {}
    public static double evaluate(String input, Function<String,String> resolver) {
        if(input==null || input.isBlank() || input.length()>4096) throw new IllegalArgumentException("Invalid formula length");
        // Mythic configuration may preserve an escaped opening/closing angle bracket.
        String normalized=input.replace("\\<","<").replace("\\>",">");
        Matcher matcher=TOKEN.matcher(normalized);
        StringBuilder result=new StringBuilder();
        while(matcher.find()) {
            String token=matcher.group(), resolved=resolver.apply(token);
            final double value;
            try { value=Double.parseDouble(resolved); }
            catch(RuntimeException ex) { throw new IllegalArgumentException("Unresolved or nonnumeric placeholder: "+token+" -> "+resolved,ex); }
            if(!Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite placeholder: "+token);
            matcher.appendReplacement(result,Matcher.quoteReplacement("("+value+")"));
        }
        matcher.appendTail(result);
        double value=new ExpressionBuilder(result.toString()).build().evaluate();
        if(!Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite formula result: "+input);
        return value;
    }
    public static Map<String,String> attributes(String text) {
        if(text==null || text.isBlank()) return Map.of();
        String body=text.trim();
        if(body.startsWith("{") && body.endsWith("}")) body=body.substring(1,body.length()-1);
        Map<String,String> values=new LinkedHashMap<>();
        int start=0, parentheses=0; boolean angle=false,percent=false;
        for(int i=0;i<=body.length();i++) {
            char c=i==body.length()?';':body.charAt(i);
            if(c=='<'&&!percent)angle=true;
            else if(c=='>'&&!percent)angle=false;
            else if(c=='%'&&!angle)percent=!percent;
            else if(!angle&&!percent) {
                if(c=='(')parentheses++;
                else if(c==')')parentheses--;
                else if((c==';'||c==',')&&parentheses==0) {
                    String entry=body.substring(start,i).trim();start=i+1;
                    if(entry.isEmpty())continue;
                    int eq=entry.indexOf('=');
                    if(eq<1||eq==entry.length()-1)throw new IllegalArgumentException("Expected attribute=formula: "+entry);
                    String key=entry.substring(0,eq).trim(),value=entry.substring(eq+1).trim();
                    if(values.putIfAbsent(key,value)!=null)throw new IllegalArgumentException("Duplicate attribute: "+key);
                }
            }
        }
        if(angle||percent||parentheses!=0)throw new IllegalArgumentException("Unbalanced attribute list: "+text);
        return Collections.unmodifiableMap(values);
    }
    public static Map<String,Number[]> compose(Map<String,Number[]> baseline,Set<String> excludedBaseAttributes,double multiplier,
            Map<String,Double> multipliers,Map<String,Double> additions) {
        Map<String,Number[]> out=new LinkedHashMap<>();
        baseline.forEach((key,range)->{
            double factor=excludedBaseAttributes.contains(key)?0:multipliers.getOrDefault(key,multiplier);
            double min=range[0].doubleValue()*factor,max=range[1].doubleValue()*factor;
            if(!Double.isFinite(min)||!Double.isFinite(max))throw new IllegalArgumentException("Nonfinite attribute: "+key);
            out.put(key,new Number[]{Math.min(min,max),Math.max(min,max)});
        });
        additions.forEach((key,value)->{
            Number[] previous=out.getOrDefault(key,new Number[]{0d,0d});
            double min=previous[0].doubleValue()+value,max=previous[1].doubleValue()+value;
            if(!Double.isFinite(min)||!Double.isFinite(max))throw new IllegalArgumentException("Nonfinite attribute: "+key);
            out.put(key,new Number[]{min,max});
        });
        return out;
    }
}
