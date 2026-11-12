package dev.pengdeng.locationlab;

import android.content.Context;
import android.location.Location;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class LocationHook implements IXposedHookLoadPackage {
    private volatile Bundle config;
    private volatile boolean circuitOpen;
    private volatile boolean attached;
    private volatile long lastReplace;
    private volatile String lastRewriteRevision="";
    private final AtomicLong replaced = new AtomicLong();
    private final AtomicLong cacheReplaced = new AtomicLong();
    private volatile long lastCacheReplace;
    private int cacheHooks;
    private int deliveryHooks;
    private final AtomicLong deliveryReplaced = new AtomicLong();
    private long startWall, startElapsed;
    private Method asList, create;

    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam p) {
        if (!"android".equals(p.packageName) || !"android".equals(p.processName)) {
            if (AppCompatHook.supported(p.packageName)) new AppCompatHook().install(p);
            if ("com.ss.android.lark".equals(p.packageName)) new DeviceProfileHook().install(p);
            return;
        }
        startWall = System.currentTimeMillis();
        startElapsed = SystemClock.elapsedRealtime();
        try {
            Class<?> result = XposedHelpers.findClass("android.location.LocationResult", p.classLoader);
            asList = result.getDeclaredMethod("asList");
            create = result.getDeclaredMethod("create", List.class);
            asList.setAccessible(true);
            create.setAccessible(true);
            Class<?> manager = XposedHelpers.findClass(
                    "com.android.server.location.provider.LocationProviderManager", p.classLoader);
            XposedHelpers.findAndHookMethod(manager, "onReportLocation", result, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    Bundle current = config;
                    if (circuitOpen || !isActive(current)) return;
                    try {
                        @SuppressWarnings("unchecked")
                        List<Location> input = (List<Location>) asList.invoke(param.args[0]);
                        if (input == null || input.isEmpty()) return;
                        List<Location> output = new ArrayList<>(input.size());
                        for (Location source : input) output.add(rewrite(source,current));
                        Object replacement = create.invoke(null, output);
                        param.args[0] = replacement; // Publish only after the whole batch succeeds.
                        replaced.addAndGet(output.size());
                        if (!output.isEmpty()) lastRewriteRevision=current.getString("revision","");
                        lastReplace = SystemClock.elapsedRealtime();
                    } catch (Throwable error) {
                        circuitOpen = true;
                        config = null;
                        XposedBridge.log("LocationLab: replacement disabled after " + error.getClass().getSimpleName());
                    }
                }
            });
            attached = true;
            XposedBridge.log("LocationLab: report hook attached; replacement defaults to OFF");
        } catch (Throwable error) {
            circuitOpen = true;
            XposedBridge.log("LocationLab: unsupported framework signature: " + error.getClass().getSimpleName());
        }
        installCacheHooks(p.classLoader);
        installDeliveryHooks(p.classLoader);
        startPolling();
    }

    private void installDeliveryHooks(ClassLoader loader) {
        try {
            Class<?> manager = XposedHelpers.findClass("com.android.server.location.provider.LocationProviderManager", loader);
            for (Class<?> nested : manager.getDeclaredClasses()) for (Method method : nested.getDeclaredMethods()) {
                if (!"acceptLocationChange".equals(method.getName()) || Modifier.isAbstract(method.getModifiers())
                        || method.getParameterTypes().length != 1
                        || !"android.location.LocationResult".equals(method.getParameterTypes()[0].getName())) continue;
                XposedBridge.hookMethod(method, new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam p) {
                        Bundle c = config;
                        if (circuitOpen || !isActive(c) || p.args[0] == null || asList == null || create == null) return;
                        try {
                            @SuppressWarnings("unchecked") List<Location> original = (List<Location>) asList.invoke(p.args[0]);
                            if (original == null || original.isEmpty()) return;
                            List<Location> output = new ArrayList<>(original.size());
                            for (Location fix : original) output.add(rewrite(fix,c));
                            p.args[0] = create.invoke(null,output);
                            deliveryReplaced.addAndGet(output.size());
                            if (!output.isEmpty()) lastRewriteRevision=c.getString("revision","");
                        } catch (Throwable error) {
                            circuitOpen = true; config = null;
                            XposedBridge.log("LocationLab: callback replacement disabled after " + error.getClass().getSimpleName());
                        }
                    }
                }); deliveryHooks++;
            }
            XposedBridge.log("LocationLab v0.6: callback delivery hooks=" + deliveryHooks);
        } catch (Throwable error) {
            XposedBridge.log("LocationLab v0.6: callback hook unavailable: " + error.getClass().getSimpleName());
        }
    }

    private Location rewrite(Location source, Bundle current) {
        Bundle point=ReplayBundle.point(current,source.getProvider());
        Location loc = new Location(source);
        loc.setLatitude(point.getDouble("lat")); loc.setLongitude(point.getDouble("lon"));
        loc.setAccuracy(point.getFloat("accuracy"));
        loc.removeAltitude(); loc.removeVerticalAccuracy(); loc.setSpeed(0); loc.removeSpeedAccuracy();
        loc.removeBearing(); loc.removeBearingAccuracy(); loc.removeMslAltitude(); loc.removeMslAltitudeAccuracy();
        loc.setExtras(null);
        // The cache read does not turn an old fix into a fresh fix, or change its mock indication.
        return loc;
    }

    private void installCacheHooks(ClassLoader loader) {
        try {
            Class<?> service = XposedHelpers.findClass("com.android.server.location.LocationManagerService", loader);
            for (Method method : service.getDeclaredMethods()) {
                if (!CacheHookPolicy.acceptsMethod(method.getName(), method.getReturnType().getName())) continue;
                XposedBridge.hookMethod(method, new XC_MethodHook() {
                    @Override protected void afterHookedMethod(MethodHookParam param) {
                        Bundle current = config;
                        if (circuitOpen || !isActive(current) || param.hasThrowable()) return;
                        Object returned = param.getResult();
                        if (!(returned instanceof Location)) return;
                        Location source = (Location) returned;
                        if (!CacheHookPolicy.supportsProvider(source.getProvider())) return;
                        try {
                            // Execute the original service first: preserve permissions, AppOps and null results.
                            // Modify a private copy only, never the shared system cache object.
                            param.setResult(rewrite(source, current));
                            cacheReplaced.incrementAndGet(); lastCacheReplace = SystemClock.elapsedRealtime();
                            lastRewriteRevision=current.getString("revision","");
                        } catch (Throwable error) {
                            circuitOpen = true; config = null;
                            XposedBridge.log("LocationLab: cache replacement disabled after " + error.getClass().getSimpleName());
                        }
                    }
                });
                cacheHooks++;
            }
            XposedBridge.log("LocationLab v0.5: getLastLocation hooks=" + cacheHooks);
        } catch (Throwable error) {
            XposedBridge.log("LocationLab v0.5: cache hook unavailable: " + error.getClass().getSimpleName());
        }
    }

    private boolean isActive(Bundle c) {
        return c != null && SessionPolicy.active(c.getBoolean("enabled"), c.getDouble("lat"),
                c.getDouble("lon"), c.getFloat("accuracy"), c.getLong("wall"),
                c.getLong("elapsed"), c.getLong("duration"), startWall, startElapsed,
                System.currentTimeMillis(), SystemClock.elapsedRealtime());
    }

    private void startPolling() {
        HandlerThread thread = new HandlerThread("LocationLab-config");
        thread.start();
        Handler handler = new Handler(thread.getLooper());
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                try {
                    // Binder IPC is restricted to this worker, never the location delivery thread.
                    Object at = XposedHelpers.callStaticMethod(
                            XposedHelpers.findClass("android.app.ActivityThread", null), "currentActivityThread");
                    Context ctx = (Context) XposedHelpers.callMethod(at, "getSystemContext");
                    Bundle next = ctx.getContentResolver().call(ControlProvider.URI, "config", null, null);
                    config = next == null ? null : new Bundle(next);
                    Bundle report = new Bundle();
                    report.putString("state", circuitOpen ? "FAULT" : !attached ? "NO_HOOK"
                            : isActive(config) ? "ARMED" : "OBSERVE");
                    report.putLong("replaced", replaced.get());
                    report.putLong("lastReplace", lastReplace);
                    report.putLong("hookStart", startElapsed);
                    report.putLong("hookStartWall", startWall);
                    report.putInt("backendVersion", 13);
                    Bundle sources=config==null?null:config.getBundle("sourceFixes");report.putInt("replaySourceCount",sources==null?0:sources.size());
                    report.putString("appliedRevision",config==null?"":config.getString("revision",""));
                    report.putString("lastRewriteRevision",lastRewriteRevision);
                    report.putInt("deliveryHooks", deliveryHooks);
                    report.putLong("deliveryReplaced", deliveryReplaced.get());
                    report.putInt("cacheHooks", cacheHooks);
                    report.putLong("cacheReplaced", cacheReplaced.get());
                    report.putLong("lastCacheReplace", lastCacheReplace);
                    ctx.getContentResolver().call(ControlProvider.URI, "heartbeat", null, report);
                } catch (Throwable ignored) {
                    config = null; // Missing/locked/unreachable control app: pass real locations through.
                } finally {
                    handler.postDelayed(this, 2000);
                }
            }
        }, 10000);
    }
}
