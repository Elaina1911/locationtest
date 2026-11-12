package dev.pengdeng.locationlab;

import android.app.Application;
import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.json.JSONObject;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** Feishu 8.5.4 verified metadata paths; no ID, Build or system-wide changes. */
final class DeviceProfileHook {
    private static final String PKG = "com.ss.android.lark";
    private static final String BUILDER = "com.ss.android.lark.passport.device.service.impl.deviceid.a";
    private static final String REGISTRATION = "com.bytedance.lark.pb.device.v1.SetDeviceRequest$Builder";
    private static final String ROM = "com.larksuite.framework.utils.RomUtils";
    private final Set<Class<?>> installed = ConcurrentHashMap.newKeySet();
    private final AtomicLong replaced = new AtomicLong();
    private final AtomicLong registrationWrites = new AtomicLong(), nameReads = new AtomicLong();
    private volatile Bundle config;
    private volatile long readAt;
    private volatile boolean fault, started, supportedVersion;
    private volatile int hooks;
    private volatile String lastRewriteRevision="";
    private volatile Context pollingContext;
    private volatile String phase="PACKAGE_LOADED",configError="",heartbeatError="",versionError="",lastLogged="";
    private final java.util.Map<String,String> classErrors=new ConcurrentHashMap<>();

    void install(XC_LoadPackage.LoadPackageParam lp) {
        if (!PKG.equals(lp.packageName)) return;
        XposedBridge.log("LocationLab device v13: PACKAGE_LOADED process="+lp.processName);
        try {
            XposedHelpers.findAndHookMethod(ClassLoader.class, "loadClass", String.class, boolean.class, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!p.hasThrowable() && (BUILDER.equals(p.args[0]) || REGISTRATION.equals(p.args[0]) || ROM.equals(p.args[0]))
                            && p.getResult() instanceof Class) attachSafe((Class<?>)p.getResult());
                }
            });
            XposedHelpers.findAndHookMethod(Application.class, "attach", Context.class, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (!(p.args[0] instanceof Context)) return;
                    initialize((Context)p.args[0],lp.classLoader,"APPLICATION_ATTACH");
                }
            });
            // This second lifecycle point can start telemetry when the attach hook was missed.
            XposedHelpers.findAndHookMethod(Instrumentation.class,"callApplicationOnCreate",Application.class,new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p){
                    if(p.args[0] instanceof Application){Application app=(Application)p.args[0];initialize(app.getBaseContext(),lp.classLoader,"INSTRUMENTATION_CREATE");}
                }
            });
        } catch (Throwable e) { fault = true; XposedBridge.log("LocationLab: metadata hooks unavailable: " + e.getClass().getSimpleName()); }
    }
    private void initialize(Context context,ClassLoader loader,String stage){
        if(context==null)return;
        try{
            if(!PKG.equals(context.getPackageName()))return;
            phase=stage;pollingContext=context;
            try{supportedVersion="8.5.4".equals(context.getPackageManager().getPackageInfo(PKG,0).versionName);versionError="";}
            catch(Throwable e){supportedVersion=false;versionError=e.getClass().getSimpleName();}
            XposedBridge.log("LocationLab device v13: "+stage+" process="+Application.getProcessName());
            Bundle probe=new Bundle();probe.putString("phase",stage);probe.putString("process",Application.getProcessName());probe.putString("error",versionError);
            try{context.getContentResolver().call(ControlProvider.URI,"deviceProbe",PKG,probe);}catch(Throwable e){logError("probe:"+e.getClass().getSimpleName());}
            start(context);
            for(String name:new String[]{BUILDER,REGISTRATION,ROM}){
                try{attachSafe(Class.forName(name,false,loader));}
                catch(Throwable e){classErrors.put(name,e.getClass().getSimpleName());}
            }
        }catch(Throwable e){logError("initialize:"+e.getClass().getSimpleName());}
    }
    private void attachSafe(Class<?> type){
        int before=hooks;
        try{
            boolean fresh=!installed.contains(type);attach(type);
            if(fresh&&hooks==before)classErrors.put(type.getName(),"NO_MATCHING_SIGNATURE");
            else if(hooks>before)classErrors.remove(type.getName());
        }catch(Throwable e){classErrors.put(type.getName(),e.getClass().getSimpleName());logError("class:"+e.getClass().getSimpleName());}
    }
    private void logError(String message){if(!message.equals(lastLogged)){lastLogged=message;XposedBridge.log("LocationLab device v13: "+message);}}
    private boolean active(Bundle c) {
        long now = SystemClock.elapsedRealtime();
        return supportedVersion && !fault && c != null && now >= readAt && now - readAt < 6000 && DeviceProfilePolicy.lease(
                c.getBoolean("deviceEnabled"), c.getLong("deviceWall"), c.getLong("deviceElapsed"),
                c.getLong("hookWall"), c.getLong("hookElapsed"), System.currentTimeMillis(), now);
    }
    private void attach(Class<?> type) {
        if (!installed.add(type)) return;
        if (REGISTRATION.equals(type.getName())) { attachRegistration(type); return; }
        if (ROM.equals(type.getName())) { attachRom(type); return; }
        for (Method method : type.getDeclaredMethods()) {
            Class<?>[] params = method.getParameterTypes();
            if (!"a".equals(method.getName()) || !Modifier.isStatic(method.getModifiers()) || method.getReturnType() != JSONObject.class
                    || params.length != 1 || params[0] != Context.class) continue;
            XposedBridge.hookMethod(method, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    Bundle c = config;
                    if (!active(c) || p.hasThrowable() || !(p.getResult() instanceof JSONObject)) return;
                    try {
                        JSONObject original = (JSONObject)p.getResult();
                        if (!"lark".equals(original.optString("appkey")) || !PKG.equals(original.optString("package"))
                                || !original.has("device_model") || !original.has("os_version")) return;
                        JSONObject result = new JSONObject(original.toString());
                        boolean changed = false;
                        for (String key : DeviceProfilePolicy.SIMULATED) {
                            if (!c.containsKey(key)) continue;
                            Object value = ("density_dpi".equals(key) || "timezone_raw_offset_hours".equals(key)) ? Integer.valueOf(c.getInt(key)) : c.getString(key);
                            if (!DeviceProfilePolicy.validValue(key, value)) continue;
                            String outputKey = "timezone_raw_offset_hours".equals(key) ? "timezone" : key;
                            if (original.has(outputKey)) { result.put(outputKey, value); changed = true; }
                        }
                        if (changed) { p.setResult(result); replaced.incrementAndGet(); lastRewriteRevision=c.getString("deviceRevision",""); }
                    } catch (Throwable error) {
                        config = null; fault = true;
                        XposedBridge.log("LocationLab: metadata override stopped: " + error.getClass().getSimpleName());
                    }
                }
            }); hooks++;
        }
    }
    private void attachRegistration(Class<?> type) {
        for (Method method : type.getDeclaredMethods()) {
            final String key=DeviceRegistrationPolicy.registrationKey(method.getName());
            Class<?>[] parameters=method.getParameterTypes();
            if (key==null || Modifier.isStatic(method.getModifiers()) || method.getReturnType()!=type
                    || parameters.length!=1 || parameters[0]!=String.class) continue;
            XposedBridge.hookMethod(method,new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    Bundle c=config;
                    if (!active(c) || !(p.args[0] instanceof String)) return;
                    String value=c.getString(key);
                    if (!DeviceProfilePolicy.validValue(key,value)) return;
                    p.args[0]=value; registrationWrites.incrementAndGet(); lastRewriteRevision=c.getString("deviceRevision","");
                }
            }); hooks++;
        }
    }
    private void attachRom(Class<?> type) {
        for (Method method : type.getDeclaredMethods()) {
            String name=method.getName();
            if (!("d".equals(name)||"e".equals(name)||"f".equals(name)) || !Modifier.isStatic(method.getModifiers())
                    || method.getReturnType()!=String.class || method.getParameterTypes().length!=0) continue;
            XposedBridge.hookMethod(method,new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    Bundle c=config;
                    if (!active(c)||p.hasThrowable()||!(p.getResult() instanceof String)) return;
                    String value=DeviceRegistrationPolicy.romValue(p.method.getName(),c.getString("device_model"),c.getString("device_brand"),c.getString("os_version"));
                    if (value!=null) { p.setResult(value); nameReads.incrementAndGet(); lastRewriteRevision=c.getString("deviceRevision",""); }
                }
            }); hooks++;
        }
    }
    private void readConfig(Context c) {
        try {
            Bundle fresh=c.getContentResolver().call(ControlProvider.URI,"deviceConfig",PKG,null);
            config=fresh==null?null:new Bundle(fresh); readAt=SystemClock.elapsedRealtime();configError=fresh==null?"NULL_RESPONSE":"";
        } catch (Throwable error) { config=null;configError=error.getClass().getSimpleName();logError("config:"+configError); }
    }
    private synchronized void start(Context c) {
        pollingContext=c;if (started) return; started = true;
        readConfig(c); // Fetch before Application.attach runs to cover normal early metadata initialization.
        HandlerThread thread = new HandlerThread("LocationLab-device-profile"); thread.start();
        Handler handler = new Handler(thread.getLooper());
        handler.post(new Runnable() {
            @Override public void run() {
                try {
                    Context current=pollingContext;readConfig(current);
                    Bundle stats = new Bundle(); stats.putString("process", Application.getProcessName());
                    stats.putBoolean("active", active(config)); stats.putBoolean("fault", fault);
                    stats.putBoolean("supportedVersion", supportedVersion); stats.putInt("hooks", hooks); stats.putLong("replaced", replaced.get());
                    stats.putInt("deviceHookVersion",13); stats.putLong("registrationWrites",registrationWrites.get()); stats.putLong("nameReads",nameReads.get());
                    stats.putString("appliedRevision",config==null?"":config.getString("deviceRevision",""));
                    stats.putString("lastRewriteRevision",lastRewriteRevision);
                    stats.putString("phase",phase);stats.putString("configReason",config==null?"":config.getString("deviceReason","REASON_NOT_AVAILABLE"));
                    stats.putString("configError",configError);stats.putString("heartbeatError",heartbeatError);stats.putString("versionError",versionError);
                    stats.putString("classStatus",classErrors.toString());
                    current.getContentResolver().call(ControlProvider.URI, "deviceHeartbeat", PKG, stats);heartbeatError="";
                } catch (Throwable error) { config = null;heartbeatError=error.getClass().getSimpleName();logError("heartbeat:"+heartbeatError); }
                finally { handler.postDelayed(this, 2000); }
            }
        });
    }
}
