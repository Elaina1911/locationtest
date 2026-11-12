package dev.pengdeng.locationlab;

import java.util.Map;

/** A snapshot is a set of targets, not a choice of one enabled provider. */
public final class ReplayPolicy {
    private ReplayPolicy() {}
    public static final String[] PROVIDERS={"gps","network","fused"};
    public static final class Target {
        public final double lat,lon;
        public final float accuracy;
        public Target(double lat,double lon,double accuracy) {
            if(!SnapshotPolicy.usable(lat,lon,accuracy))throw new IllegalArgumentException("Invalid replay location");
            this.lat=lat;this.lon=lon;this.accuracy=(float)Math.max(1,accuracy);
        }
    }
    public static boolean known(String provider) { return "gps".equals(provider)||"network".equals(provider)||"fused".equals(provider); }
    public static String sourceKey(String provider,java.util.Set<String> available) {return known(provider)&&available!=null&&available.contains(provider)?provider:null;}
    public static Target select(String provider,Target fallback,Map<String,Target> sources) {
        String key=sourceKey(provider,sources==null?null:sources.keySet());
        Target point=key==null?null:sources.get(key);
        return point==null?fallback:point;
    }
}
