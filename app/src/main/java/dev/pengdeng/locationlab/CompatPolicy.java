package dev.pengdeng.locationlab;

public final class CompatPolicy {
    private CompatPolicy() {}
    public static boolean feishuLocation(String name) {
        return "com.ss.android.lark.location.dto.LarkLocation".equals(name);
    }
    public static boolean feishuDispatcher(String name) {
        return "com.ss.android.lark.location.service.a".equals(name);
    }
    public static boolean watchedClass(String name) {
        return amapClass(name)||feishuLocation(name)||feishuDispatcher(name);
    }
    public static boolean supportedApp(String pkg) {
        return "com.autonavi.minimap".equals(pkg) || "com.ss.android.lark".equals(pkg);
    }
    public static boolean amapClass(String name) {
        return "com.amap.api.location.AMapLocation".equals(name)
                || "com.autonavi.aps.amapapi.model.AMapLocationServer".equals(name)
                || internalClass(name) || nativeCallbackClass(name);
    }
    public static boolean internalClass(String name) {
        return "com.amap.location.type.location.Location".equals(name)
                || "com.amap.location.sdkh.base.type.location.AmapLocation".equals(name);
    }
    public static boolean nativeCallbackClass(String name) {
        return "com.amap.location.sdkh.AmapLocationService$NativeLocationCallback".equals(name);
    }
    public static boolean coordinateGetter(String method, String returnType, int params) {
        return params == 0 && "double".equals(returnType)
                && ("getLatitude".equals(method) || "getLongitude".equals(method));
    }
}
