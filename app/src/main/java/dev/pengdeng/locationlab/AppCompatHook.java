package dev.pengdeng.locationlab;

import android.app.Application;
import android.content.Context;
import android.location.Location;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** Extra compatibility layer, only in explicitly scoped supported app processes. */
final class AppCompatHook {
    private volatile Bundle config;
    private volatile long configReadMs;
    private volatile boolean fault;
    private final AtomicLong systemReads = new AtomicLong(), sdkReads = new AtomicLong();
    private final AtomicLong internalCallbacks = new AtomicLong();
    private int nativeHooks;
    private final AtomicLong feishuReads=new AtomicLong(),feishuCallbacks=new AtomicLong();
    private int feishuHooks;
    private final Set<Class<?>> installed = ConcurrentHashMap.newKeySet();
    private final Set<String> sdkNames = ConcurrentHashMap.newKeySet();
    private volatile boolean started;
    private String lastIpcError = "";

    static boolean supported(String pkg) {
        return CompatPolicy.supportedApp(pkg);
    }
    private boolean active(Bundle c) {
        long age = SystemClock.elapsedRealtime() - configReadMs;
        return !fault && age >= 0 && age < 6000 && c != null && SessionPolicy.active(
                c.getBoolean("enabled"), c.getDouble("lat"), c.getDouble("lon"), c.getFloat("accuracy"),
                c.getLong("wall"), c.getLong("elapsed"), c.getLong("duration"),
                0, 0, System.currentTimeMillis(), SystemClock.elapsedRealtime());
    }
    void install(XC_LoadPackage.LoadPackageParam lp) {
        if (!supported(lp.packageName)) return;
        try {
            installGetters(Location.class, false);
            // A class may live in a secondary Dex and load after Application.attach.
            XposedHelpers.findAndHookMethod(ClassLoader.class, "loadClass", String.class, boolean.class, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!p.hasThrowable() && p.args[0] instanceof String
                            && CompatPolicy.watchedClass((String) p.args[0]) && p.getResult() instanceof Class) {
                        installSdk((Class<?>) p.getResult());
                    }
                }
            });
            XposedHelpers.findAndHookMethod(Application.class, "attach", Context.class, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (p.hasThrowable() || !(p.args[0] instanceof Context)) return;
                    Context context = (Context) p.args[0];
                    startPolling(context, lp.packageName);
                    for (String name : new String[]{"com.amap.api.location.AMapLocation", "com.autonavi.aps.amapapi.model.AMapLocationServer",
                            "com.amap.location.type.location.Location", "com.amap.location.sdkh.base.type.location.AmapLocation",
                            "com.amap.location.sdkh.AmapLocationService$NativeLocationCallback",
                            "com.ss.android.lark.location.dto.LarkLocation","com.ss.android.lark.location.service.a"}) {
                        try { installSdk(Class.forName(name, false, lp.classLoader)); } catch (Throwable ignored) {}
                    }
                }
            });
            XposedBridge.log("LocationLab v0.6: scoped app hooks installed in " + lp.packageName);
        } catch (Throwable error) {
            fault = true;
            XposedBridge.log("LocationLab v0.6: app compatibility disabled: " + error.getClass().getSimpleName());
        }
    }
    private void installSdk(Class<?> type) {
        if (CompatPolicy.feishuLocation(type.getName())) {
            sdkNames.add(type.getName());
        } else if (CompatPolicy.feishuDispatcher(type.getName())) {
            installFeishuDispatcher(type);
        } else if (CompatPolicy.nativeCallbackClass(type.getName())) {
            installNativeCallbacks(type);
        } else if (CompatPolicy.internalClass(type.getName())) {
            sdkNames.add(type.getName()); installInternalGetters(type);
        } else if (Location.class.isAssignableFrom(type)) {
            sdkNames.add(type.getName()); installGetters(type, true);
        }
    }
    private Boolean feishuGcj(Object location) {
        Object status=XposedHelpers.callMethod(location,"h");
        if (!(status instanceof Number)||((Number)status).intValue()!=0) return null;
        Object crs=XposedHelpers.callMethod(location,"f");
        if (crs==null) return null;
        if ("GCJ".equals(crs.toString())) return true;
        if ("WGS".equals(crs.toString())) return false;
        return null;
    }
    private void installFeishuDispatcher(Class<?> type) {
        if (!installed.add(type)) return;
        sdkNames.add(type.getName());
        for (Method m:type.getDeclaredMethods()) {
            Class<?>[] params=m.getParameterTypes();
            if (m.getReturnType()!=void.class||params.length!=2||!Modifier.isProtected(m.getModifiers())
                    ||!CompatPolicy.feishuLocation(params[0].getName())||params[1]!=java.util.List.class) continue;
            XposedBridge.hookMethod(m,new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    Bundle c=config;
                    if (!active(c)||!(p.args[0] instanceof Location)) return;
                    try {
                        Location original=(Location)p.args[0];
                        Bundle point=ReplayBundle.point(c,original.getProvider());
                        Boolean gcj=feishuGcj(original);
                        if (gcj==null||!original.hasAccuracy()||original.getAccuracy()<=0) return;
                        p.args[0]=WrappedLocationAdapter.copy(original,Location.class,
                                point.getDouble(gcj?"gcjLat":"lat"),point.getDouble(gcj?"gcjLon":"lon"),point.getFloat("accuracy"));
                        feishuCallbacks.incrementAndGet();
                    } catch (Throwable error) {
                        fault=true;config=null;
                        XposedBridge.log("LocationLab: Feishu callback adapter disabled: "+error.getClass().getSimpleName());
                    }
                }
            });feishuHooks++;
        }
        XposedBridge.log("LocationLab v0.8: verified Feishu dispatch hooks="+feishuHooks);
    }
    private void installInternalGetters(Class<?> type) {
        if (!installed.add(type)) return;
        for (Method method:type.getDeclaredMethods()) {
            if (!CompatPolicy.coordinateGetter(method.getName(),method.getReturnType().getName(),method.getParameterTypes().length)) continue;
            XposedBridge.hookMethod(method,new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    Bundle c=config;
                    if (!active(c) || p.hasThrowable() || !(p.getResult() instanceof Double)) return;
                    double original=(Double)p.getResult();
                    boolean latitude="getLatitude".equals(p.method.getName());
                    if (!Double.isFinite(original) || Math.abs(original)>(latitude?90:180)) return;
                    try {
                        boolean mapReady=(Boolean)XposedHelpers.callMethod(p.thisObject,"isCoorCanUseInMap");
                        String key=mapReady?(latitude?"gcjLat":"gcjLon"):(latitude?"lat":"lon");
                        p.setResult(c.getDouble(key)); sdkReads.incrementAndGet();
                    } catch (Throwable error) {
                        fault=true;config=null;
                        XposedBridge.log("LocationLab: internal coordinate reader disabled: "+error.getClass().getSimpleName());
                    }
                }
            });
        }
    }
    private void installNativeCallbacks(Class<?> type) {
        if (!installed.add(type)) return;
        sdkNames.add(type.getName());
        for (Method method:type.getDeclaredMethods()) {
            String name=method.getName();
            if (!("onBaseLocationChanged".equals(name)||"onNetworkLocationChanged".equals(name))
                    || method.getParameterTypes().length!=1
                    || !"com.amap.location.sdkh.base.type.location.AmapLocation".equals(method.getParameterTypes()[0].getName())) continue;
            XposedBridge.hookMethod(method,new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    Bundle c=config;
                    if (!active(c)||p.args[0]==null) return;
                    try {
                        Object copy=InternalLocationAdapter.copyRaw(p.args[0],c.getDouble("lat"),c.getDouble("lon"),
                                c.getDouble("gcjLat"),c.getDouble("gcjLon"),c.getFloat("accuracy"));
                        if (copy==null) return;
                        p.args[0]=copy; internalCallbacks.incrementAndGet();
                    } catch (Throwable error) {
                        fault=true;config=null;
                        XposedBridge.log("LocationLab: internal callback adapter disabled: "+error.getClass().getSimpleName());
                    }
                }
            }); nativeHooks++;
        }
        XposedBridge.log("LocationLab v0.7: verified AMap native callback hooks="+nativeHooks);
    }
    private void installGetters(Class<?> type, boolean sdk) {
        if (!installed.add(type)) return;
        for (Method method : type.getDeclaredMethods()) {
            String name = method.getName();
            if (!CompatPolicy.coordinateGetter(name, method.getReturnType().getName(), method.getParameterTypes().length)
                    || Modifier.isAbstract(method.getModifiers()) || Modifier.isStatic(method.getModifiers())) continue;
            XposedBridge.hookMethod(method, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    Bundle c = config;
                    if (!active(c) || p.hasThrowable() || !(p.thisObject instanceof Location)) return;
                    try {
                        Location source = (Location) p.thisObject;
                        Bundle point=ReplayBundle.point(c,source.getProvider());
                        if (CompatPolicy.feishuLocation(source.getClass().getName())) {
                            Boolean gcj=feishuGcj(source);
                            if (gcj==null||!source.hasAccuracy()||source.getAccuracy()<=0) return;
                            boolean latitude="getLatitude".equals(p.method.getName());
                            p.setResult(point.getDouble(gcj?(latitude?"gcjLat":"gcjLon"):(latitude?"lat":"lon")));
                            feishuReads.incrementAndGet();return;
                        }
                        boolean amap = sdk || isAmapObject(source.getClass());
                        if (!amap && !CacheHookPolicy.supportsProvider(source.getProvider())) return;
                        boolean latitude = "getLatitude".equals(p.method.getName());
                        boolean gcj = amap;
                        if (amap) {
                            try {
                                Object coord = XposedHelpers.callMethod(source, "getCoordType");
                                if (coord != null && coord.toString().toUpperCase(java.util.Locale.ROOT).contains("WGS")) gcj = false;
                            } catch (Throwable ignored) {}
                        }
                        String key = gcj ? (latitude ? "gcjLat" : "gcjLon") : (latitude ? "lat" : "lon");
                        if (!point.containsKey(key)) return;
                        p.setResult(point.getDouble(key));
                        if (amap) sdkReads.incrementAndGet(); else systemReads.incrementAndGet();
                    } catch (Throwable error) {
                        fault = true; config = null;
                        XposedBridge.log("LocationLab: app getter replacement disabled after " + error.getClass().getSimpleName());
                    }
                }
            });
        }
    }
    private boolean isAmapObject(Class<?> type) {
        for (Class<?> c = type; c != null && c != Location.class; c = c.getSuperclass()) {
            if (CompatPolicy.amapClass(c.getName())) return true;
        }
        return false;
    }
    private synchronized void startPolling(Context context, String pkg) {
        if (started) return; started = true;
        HandlerThread thread = new HandlerThread("LocationLab-app-config"); thread.start();
        Handler handler = new Handler(thread.getLooper());
        handler.post(new Runnable() {
            @Override public void run() {
                try {
                    Bundle b = context.getContentResolver().call(ControlProvider.URI, "appConfig", pkg, null);
                    config = b == null ? null : new Bundle(b); configReadMs = SystemClock.elapsedRealtime();
                    Bundle stats = new Bundle();
                    stats.putString("process", android.app.Application.getProcessName());
                    stats.putBoolean("active", active(config)); stats.putBoolean("fault", fault);
                    stats.putString("appliedRevision",config==null?"":config.getString("revision",""));
                    stats.putLong("systemReads", systemReads.get()); stats.putLong("sdkReads", sdkReads.get());
                    stats.putInt("nativeHooks",nativeHooks);stats.putLong("internalCallbacks",internalCallbacks.get());
                    stats.putInt("feishuHooks",feishuHooks);stats.putLong("feishuCallbacks",feishuCallbacks.get());stats.putLong("feishuReads",feishuReads.get());
                    stats.putString("sdkClasses", String.join(",", sdkNames));
                    context.getContentResolver().call(ControlProvider.URI, "appHeartbeat", pkg, stats);
                    lastIpcError = "";
                } catch (Throwable error) {
                    config = null;
                    String type = error.getClass().getSimpleName();
                    if (!type.equals(lastIpcError)) {
                        XposedBridge.log("LocationLab: app control IPC unavailable in " + pkg + ": " + type);
                        lastIpcError = type;
                    }
                    // Do not log every poll or put coordinates/configuration into logs.
                } finally { handler.postDelayed(this, 2000); }
            }
        });
    }
}
