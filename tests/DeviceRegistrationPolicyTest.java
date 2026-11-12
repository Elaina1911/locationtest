import dev.pengdeng.locationlab.DeviceRegistrationPolicy;
public final class DeviceRegistrationPolicyTest {
    private static int n;
    private static void check(boolean v,String s) { n++; if (!v) throw new AssertionError(s); }
    public static void main(String[] args) {
        check("device_model".equals(DeviceRegistrationPolicy.registrationKey("device_type")),"model setter");
        check("os_version".equals(DeviceRegistrationPolicy.registrationKey("os_version")),"OS setter");
        check(DeviceRegistrationPolicy.registrationKey("device_id")==null,"device ID excluded");
        check(DeviceRegistrationPolicy.registrationKey("install_id")==null,"install ID excluded");
        check(DeviceRegistrationPolicy.registrationKey("settings_queries")==null,"settings excluded");
        check(DeviceRegistrationPolicy.registrationKey("device_platform")==null,"platform excluded");
        check(DeviceRegistrationPolicy.registrationKey(null)==null,"null method");
        check("2510DRK44C".equals(DeviceRegistrationPolicy.romValue("d","2510DRK44C","Redmi","16")),"model formatting");
        check("Redmi 2510DRK44C".equals(DeviceRegistrationPolicy.romValue("e","2510DRK44C","Redmi","16")),"device name formatting");
        check("Android 16".equals(DeviceRegistrationPolicy.romValue("f","2510DRK44C","Redmi","16")),"OS formatting");
        check(DeviceRegistrationPolicy.romValue("e","2510DRK44C",null,"16")==null,"missing brand does not retain target brand");
        check(DeviceRegistrationPolicy.romValue("f","2510DRK44C","Redmi","invalid")==null,"invalid OS");
        check(DeviceRegistrationPolicy.romValue("d",null,"Redmi","16")==null,"missing model");
        check(DeviceRegistrationPolicy.romValue("e","2510DRK44C","Redmi\ninvalid","16")==null,"invalid brand");
        check(DeviceRegistrationPolicy.romValue("v","2510DRK44C","Redmi","16")==null,"ROM detection unchanged");
        System.out.println("DeviceRegistrationPolicy: "+n+" checks passed (metadata only, no login verification)");
    }
}
