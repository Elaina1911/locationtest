import dev.pengdeng.locationlab.ReplayPolicy;
import java.util.LinkedHashMap;
import java.util.Map;
public final class ReplayPolicyTest {
    private static int n;
    private static void check(boolean value,String label){n++;if(!value)throw new AssertionError(label);}
    public static void main(String[] args){
        ReplayPolicy.Target fallback=new ReplayPolicy.Target(10,20,5),gps=new ReplayPolicy.Target(1,2,0.7),network=new ReplayPolicy.Target(3,4,50),fused=new ReplayPolicy.Target(5,6,10);
        Map<String,ReplayPolicy.Target> all=new LinkedHashMap<>();all.put("gps",gps);all.put("network",network);all.put("fused",fused);
        check(ReplayPolicy.select("gps",fallback,all)==gps,"GPS uses its own sample");
        check(ReplayPolicy.select("network",fallback,all)==network,"network uses its own sample");
        check(ReplayPolicy.select("fused",fallback,all)==fused,"fused uses its own sample");
        check(ReplayPolicy.select("amap",fallback,all)==fallback,"unverified SDK provider uses backup");
        check(ReplayPolicy.select("passive",fallback,all)==fallback,"passive uses backup");
        check(ReplayPolicy.select(null,fallback,all)==fallback,"null provider uses backup");
        all.remove("fused");check(ReplayPolicy.select("fused",fallback,all)==fallback,"missing provider filled from backup");
        check(ReplayPolicy.select("gps",fallback,null)==fallback,"manual mode remains uniform");
        check(gps.accuracy==1,"one metre replay lower bound");
        boolean failed=false;try{new ReplayPolicy.Target(91,20,10);}catch(IllegalArgumentException e){failed=true;}check(failed,"invalid latitude rejected");
        failed=false;try{new ReplayPolicy.Target(1,2,0);}catch(IllegalArgumentException e){failed=true;}check(failed,"invalid precision rejected");
        check(!ReplayPolicy.known("wifi")&&!ReplayPolicy.known("cellular"),"network environment not treated as location provider");
        System.out.println("ReplayPolicy: "+n+" checks passed (per-provider coordinates, not phone hooks)");
    }
}
