import dev.pengdeng.locationlab.SnapshotPolicy;
public final class SnapshotPolicyTest {
    private static int count;
    private static void check(boolean v,String label) { count++; if (!v) throw new AssertionError(label); }
    public static void main(String[] args) {
        check(SnapshotPolicy.fresh(11000000000L,10000000000L,12000000000L,false),"fresh callback");
        check(!SnapshotPolicy.fresh(9000000000L,10000000000L,12000000000L,false),"cached prior fix rejected");
        check(!SnapshotPolicy.fresh(13000000000L,10000000000L,12000000000L,false),"future fix rejected");
        check(!SnapshotPolicy.fresh(11000000000L,10000000000L,12000000000L,true),"mock rejected");
        check(!SnapshotPolicy.fresh(11000000000L,10000000000L,27000000000L,false),"stale delivery rejected");
        check(!SnapshotPolicy.fresh(0,0,1000000000L,false),"zero timestamp rejected");
        check(SnapshotPolicy.usable(22.5,113.9,0.5),"sub-metre sample recordable; replay minimum one metre");
        check(!SnapshotPolicy.usable(Double.NaN,113.9,10),"NaN latitude");
        check(!SnapshotPolicy.usable(22.5,181,10),"longitude out of range");
        check(!SnapshotPolicy.usable(22.5,113.9,0),"invalid accuracy");
        check(!SnapshotPolicy.usable(22.5,113.9,10001),"precision outside replay range");
        System.out.println("SnapshotPolicy: "+count+" checks passed (freshness and replay validity only)");
    }
}
