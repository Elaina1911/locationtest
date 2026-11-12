package dev.pengdeng.locationlab;

/** Only documented metadata fields are eligible; IDs and network identities are excluded. */
public final class DeviceProfilePolicy {
    public static final String[] SIMULATED = {"device_model", "os_version", "language", "timezone_raw_offset_hours", "density_dpi", "display_density", "resolution"};
    private DeviceProfilePolicy() {}
    public static boolean validValue(String key, Object value) {
        if ("timezone_raw_offset_hours".equals(key)) {
            if (!(value instanceof Number)) return false;
            double n = ((Number)value).doubleValue();
            return Double.isFinite(n) && n >= -12 && n <= 12 && n == Math.rint(n);
        }
        if ("density_dpi".equals(key)) {
            if (!(value instanceof Number)) return false;
            double n = ((Number)value).doubleValue();
            return Double.isFinite(n) && n >= 72 && n <= 2000 && n == Math.rint(n);
        }
        if (!(value instanceof String)) return false;
        String text = (String)value;
        if (text.isEmpty() || text.length() > 120 || text.matches("(?s).*\\p{Cntrl}.*")) return false;
        if ("device_model".equals(key)) return true;
        if ("os_version".equals(key)) return text.matches("[0-9]{1,2}(\\.[0-9]{1,3}){0,2}");
        if ("language".equals(key)) return text.matches("[a-zA-Z]{2,8}");
        if ("resolution".equals(key)) return text.matches("[1-9][0-9]{1,4}x[1-9][0-9]{1,4}");
        if ("display_density".equals(key)) return text.matches("ldpi|mdpi|hdpi|xhdpi|xxhdpi|xxxhdpi");
        return false;
    }
    public static boolean lease(boolean enabled, long wall, long elapsed, long hookWall, long hookElapsed, long nowWall, long nowElapsed) {
        return SessionPolicy.active(enabled, 0, 0, 10, wall, elapsed, SessionPolicy.MAX_LEASE_MS,
                hookWall, hookElapsed, nowWall, nowElapsed);
    }
}
