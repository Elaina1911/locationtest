package dev.pengdeng.locationlab;

public final class CacheHookPolicy {
    private CacheHookPolicy() {}
    public static boolean acceptsMethod(String method, String returnType) {
        return "getLastLocation".equals(method) && "android.location.Location".equals(returnType);
    }
    public static boolean supportsProvider(String provider) {
        return "gps".equals(provider) || "network".equals(provider)
                || "fused".equals(provider) || "passive".equals(provider);
    }
}
