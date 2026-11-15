package dev.pengdeng.locationlab;

/** Metadata only: identifier setters and authorization fields are deliberately ineligible. */
public final class DeviceRegistrationPolicy {
    private DeviceRegistrationPolicy() {}
    public static String registrationKey(String method) {
        if ("device_type".equals(method)) return "device_model";
        if ("os_version".equals(method)) return "os_version";
        return null;
    }
    public static boolean brandValid(Object value) {
        if (!(value instanceof String)) return false;
        String brand=(String)value;
        return !brand.trim().isEmpty() && brand.length()<=80 && !brand.matches("(?s).*\\p{Cntrl}.*");
    }
    public static boolean romOriginalMatches(String method,String original,String model,String brand,String os) {
        String expected=romValue(method,model,brand,os);
        return expected!=null&&expected.equals(original);
    }
    public static String romValue(String method,String model,String brand,String os) {
        if ("d".equals(method) && DeviceProfilePolicy.validValue("device_model",model)) return model.trim();
        if ("e".equals(method) && DeviceProfilePolicy.validValue("device_model",model) && brandValid(brand)) return brand+" "+model;
        if ("f".equals(method) && DeviceProfilePolicy.validValue("os_version",os)) return "Android "+os;
        return null;
    }
}

