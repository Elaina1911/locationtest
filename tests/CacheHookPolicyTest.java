import dev.pengdeng.locationlab.CacheHookPolicy;

public final class CacheHookPolicyTest {
    private static int count;
    private static void check(boolean v, String label) { count++; if (!v) throw new AssertionError(label); }
    public static void main(String[] args) {
        check(CacheHookPolicy.acceptsMethod("getLastLocation", "android.location.Location"), "accept Location return overload");
        check(!CacheHookPolicy.acceptsMethod("getLastLocation", "void"), "skip callback/void overload");
        check(!CacheHookPolicy.acceptsMethod("getCurrentLocation", "android.location.Location"), "do not broaden to other APIs");
        check(CacheHookPolicy.supportsProvider("fused"), "fused cache");
        check(CacheHookPolicy.supportsProvider("gps") && CacheHookPolicy.supportsProvider("network") && CacheHookPolicy.supportsProvider("passive"), "standard providers");
        check(!CacheHookPolicy.supportsProvider("emergency") && !CacheHookPolicy.supportsProvider("test"), "unknown providers untouched");
        check(!CacheHookPolicy.supportsProvider(null), "null provider untouched");
        System.out.println("CacheHookPolicy: " + count + " checks passed (selection policy, not device hook execution)");
    }
}
