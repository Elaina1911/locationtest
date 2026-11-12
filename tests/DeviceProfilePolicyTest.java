import dev.pengdeng.locationlab.DeviceProfilePolicy;
public final class DeviceProfilePolicyTest {
    private static int count;
    private static void check(boolean v,String label) { count++; if (!v) throw new AssertionError(label); }
    public static void main(String[] args) {
        check(DeviceProfilePolicy.validValue("device_model","2510DRK44C"),"provided model");
        check(DeviceProfilePolicy.validValue("density_dpi",420),"420 DPI");
        check(DeviceProfilePolicy.validValue("timezone_raw_offset_hours",8),"GMT+8");
        check(DeviceProfilePolicy.validValue("resolution","2510x1156"),"resource size");
        check(!DeviceProfilePolicy.validValue("collector_android_id","abc"),"own Android ID never used");
        check(!DeviceProfilePolicy.validValue("feishu_internal_did","123"),"DID never used");
        check(!DeviceProfilePolicy.validValue("ssid","office"),"network identities never used");
        check(!DeviceProfilePolicy.validValue("density_dpi","420"),"wrong numeric type");
        check(!DeviceProfilePolicy.validValue("density_dpi",Double.NaN),"NaN");
        check(!DeviceProfilePolicy.validValue("density_dpi",420.2),"fractional DPI");
        check(!DeviceProfilePolicy.validValue("device_model","model\nsecret"),"controls");
        check(!DeviceProfilePolicy.validValue("timezone_raw_offset_hours",5.5),"fractional input not silently truncated");
        check(!DeviceProfilePolicy.validValue("resolution","-1x0"),"bad size");
        check(!DeviceProfilePolicy.validValue("device_model",null),"null");
        check(DeviceProfilePolicy.lease(true,10000,1000,9000,500,11000,2000),"active lease");
        check(!DeviceProfilePolicy.lease(false,10000,1000,9000,500,11000,2000),"off");
        check(!DeviceProfilePolicy.lease(true,10000,1000,10500,1500,11000,2000),"prior boot lease rejected");
        check(!DeviceProfilePolicy.lease(true,10000,1000,9000,500,1810000,1801000),"expiry");
        System.out.println("DeviceProfilePolicy: "+count+" checks passed (metadata policy only)");
    }
}
