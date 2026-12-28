package cn.kr.skill.mechanism;
/** AP adds temporary attribute values to the sampled base range. */
final class CriticalOffsets {
    private CriticalOffsets() {}
    static double[] force(Number[] crit,Number[] resist,Number[] dodge){
        double[] c=range(crit),r=range(resist),d=range(dodge);
        return new double[]{Math.max(100,100-c[0]),-Math.max(0,r[1]),-Math.max(0,d[1])};
    }
    private static double[] range(Number[] values){
        if(values==null||values.length==0)return new double[]{0,0};
        double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
        for(Number value:values){if(value==null||!Double.isFinite(value.doubleValue()))throw new IllegalArgumentException("non-finite AP critical attribute");min=Math.min(min,value.doubleValue());max=Math.max(max,value.doubleValue());}
        return new double[]{min,max};
    }
}
