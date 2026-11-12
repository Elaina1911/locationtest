import dev.pengdeng.locationlab.CompatPolicy;
public final class CompatPolicyTest {
    private static int count;
    private static void check(boolean v, String label) { count++; if (!v) throw new AssertionError(label); }
    public static void main(String[] args) {
        check(CompatPolicy.supportedApp("com.autonavi.minimap"), "AMap allowlist");
        check(CompatPolicy.supportedApp("com.ss.android.lark"), "Feishu allowlist");
        check(!CompatPolicy.supportedApp("dev.pengdeng.locationlab") && !CompatPolicy.supportedApp(null), "self and null excluded");
        check(!CompatPolicy.supportedApp("com.autonavi.minimap.fake"), "package prefix impersonation excluded");
        check(CompatPolicy.amapClass("com.amap.api.location.AMapLocation"), "AMap SDK class");
        check(!CompatPolicy.amapClass("com.amap.api.maps.model.LatLng"), "map POIs are not location fixes");
        check(CompatPolicy.coordinateGetter("getLatitude","double",0), "latitude getter");
        check(CompatPolicy.coordinateGetter("getLongitude","double",0), "longitude getter");
        check(!CompatPolicy.coordinateGetter("hasAccuracy","boolean",0), "do not change parcel presence flags");
        check(!CompatPolicy.coordinateGetter("getLatitude","double",1), "skip other signatures");
        System.out.println("CompatPolicy: " + count + " checks passed (policy only; device hooks untested)");
    }
}
