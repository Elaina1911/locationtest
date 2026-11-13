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

/** Feishu-scoped adapters selected by runtime signatures, fields and observed values. */
final class DeviceProfileHook {
    private static final String PKG = "com.ss.android.lark";
    private static final String BUILDER = "com.ss.android.lark.passport.device.service.impl.deviceid.a";
    private static final String REGISTRATION = "com.bytedance.lark.pb.device.v1.SetDeviceRequest$Builder";
    private static final String ROM = "com.larksuite.framework.utils.RomUtils";
    private static final String LEGACY_CALLBACK = "com.larksuite.framework.lark.open.plugin.device.GetDeviceIdPlugin$1";
    private static final String OPEN_CALLBACK = "com.ss.android.lark.openplatform.openapi.api.plugin.passport.LarkApiGetDeviceIdCtrlPlugin$a";
    private static final String LEGACY_PLUGIN="com.larksuite.framework.lark.open.plugin.device.GetDeviceIdPlugin";
    private static final String OPEN_PLUGIN="com.ss.android.lark.openplatform.openapi.api.plugin.passport.LarkApiGetDeviceIdCtrlPlugin";
    private static boolean miniappCandidate(String name) {
        return (name.startsWith(LEGACY_PLUGIN+"$")||name.startsWith(OPEN_PLUGIN+"$"))&&!name.endsWith("$LarkApiGetDeviceIdCtrlResponse");
    }
    private static final String ID_MODE="RUNTIME_STRUCTURE_ONLY";
    private final AtomicLong idWrapped=new AtomicLong(),idCallbacks=new AtomicLong(),idErrors=new AtomicLong();
    private volatile String idLastError="";
    private final AtomicLong idForwarded=new AtomicLong(),idMatches=new AtomicLong();
    private volatile IdDeliverySample idDelivery;
    private static final class IdDeliverySample {
        final MiniappDeviceIdProxy.Delivery event;final long at;
        IdDeliverySample(MiniappDeviceIdProxy.Delivery event,long at){this.event=event;this.at=at;}
    }
    private final AtomicLong idReplaced = new AtomicLong();
    private volatile int idHooks;
    private boolean androidIdInstalled;
    private volatile int androidIdHooks;
    private final AtomicLong androidIdReads=new AtomicLong(),androidIdWrites=new AtomicLong();
    private volatile AndroidIdSample androidIdSample;
    private static final class AndroidIdSample {
        final String original,returned,revision; final long at; final boolean applied;
        AndroidIdSample(String original,String returned,String revision,long at,boolean applied) {
            this.original=AndroidIdPolicy.valid(original)?original:null;
            this.returned=AndroidIdPolicy.valid(returned)?returned:null;
            this.revision=revision;this.at=at;this.applied=applied;
        }
    }
    private volatile String idLastRevision = "";
    private final Set<Class<?>> installed = ConcurrentHashMap.newKeySet();
    private final AtomicLong replaced = new AtomicLong();
    private final AtomicLong registrationWrites = new AtomicLong(), nameReads = new AtomicLong();
    private volatile Bundle config;
    private volatile long readAt;
    private final AttendanceTraceObserver attendanceTrace=new AttendanceTraceObserver(()->{Bundle c=config;return new MiniappDeviceIdProxy.Target(idActive(c)?c.getString("miniappDeviceId"):null,c==null?"":c.getString("miniappIdRevision",""));});
    private volatile boolean fault, started;
    private volatile String installedVersion="UNKNOWN";
    private volatile long installedVersionCode;
    private volatile int hooks;
    private volatile String lastRewriteRevision="";
    private final MiniappSystemInfoAdapter systemInfo=new MiniappSystemInfoAdapter(()->config,this::active,revision->lastRewriteRevision=revision);
    private volatile Context pollingContext;
    private volatile String phase="PACKAGE_LOADED",configError="",heartbeatError="",versionError="",lastLogged="";
    private final java.util.Map<String,String> classErrors=new ConcurrentHashMap<>();

    void install(XC_LoadPackage.LoadPackageParam lp) {
        if (!PKG.equals(lp.packageName)) return;
        XposedBridge.log("LocationLab device v22: PACKAGE_LOADED process="+lp.processName);
        try {
            XposedHelpers.findAndHookMethod(ClassLoader.class, "loadClass", String.class, boolean.class, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if(!p.hasThrowable()&&p.getResult() instanceof Class){
                        String name=String.valueOf(p.args[0]);Class<?> type=(Class<?>)p.getResult();
                        if(AttendanceTraceObserver.candidate(name))attendanceTrace.attach(type);
                        if(BUILDER.equals(name)||REGISTRATION.equals(name)||ROM.equals(name)||miniappCandidate(name)||MiniappSystemInfoPolicy.candidate(name))attachSafe(type);
                    }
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
            try{android.content.pm.PackageInfo info=context.getPackageManager().getPackageInfo(PKG,0);installedVersion=info.versionName;installedVersionCode=info.getLongVersionCode();versionError="";}
            catch(Throwable e){versionError=e.getClass().getSimpleName();}
            XposedBridge.log("LocationLab device v22: "+stage+" process="+Application.getProcessName());
            Bundle probe=new Bundle();probe.putString("phase",stage);probe.putString("process",Application.getProcessName());probe.putString("error",versionError);
            try{context.getContentResolver().call(ControlProvider.URI,"deviceProbe",PKG,probe);}catch(Throwable e){logError("probe:"+e.getClass().getSimpleName());}
            start(context);
            installAndroidIdHook();
            attendanceTrace.installKnown(loader);
            for(String name:new String[]{BUILDER,REGISTRATION,ROM,LEGACY_CALLBACK,OPEN_CALLBACK,LEGACY_PLUGIN,OPEN_PLUGIN,MiniappSystemInfoPolicy.LEGACY,MiniappSystemInfoPolicy.OPEN}){
                try{Class<?> discovered=Class.forName(name,false,loader);
                    if(LEGACY_PLUGIN.equals(name)||OPEN_PLUGIN.equals(name)){for(Class<?> inner:discovered.getDeclaredClasses())if(miniappCandidate(inner.getName()))attachSafe(inner);}
                    else attachSafe(discovered);
                }
                catch(Throwable e){classErrors.put(name,e.getClass().getSimpleName());}
            }
        }catch(Throwable e){logError("initialize:"+e.getClass().getSimpleName());}
    }
    private void attachSafe(Class<?> type){
        int before=hooks+idHooks;
        try{
            if(miniappCandidate(type.getName())&&!DeviceCompatibilityPolicy.successCallback(type))return;
            boolean fresh=!installed.contains(type);attach(type);
            if(fresh&&hooks+idHooks==before)classErrors.put(type.getName(),"NO_MATCHING_SIGNATURE");
            else if(hooks+idHooks>before)classErrors.remove(type.getName());
        }catch(Throwable e){classErrors.put(type.getName(),compatError(e));logError("class:"+compatError(e));}
    }
    private static String compatError(Throwable error) {
        String message=error.getMessage();
        return error instanceof IllegalArgumentException && message!=null && message.matches("[A-Z_]{1,60}")?message:error.getClass().getSimpleName();
    }
    private void logError(String message){if(!message.equals(lastLogged)){lastLogged=message;XposedBridge.log("LocationLab device v22: "+message);}}
    private boolean active(Bundle c) {
        long now = SystemClock.elapsedRealtime();
        return !fault && c != null && now >= readAt && now - readAt < 6000 && DeviceProfilePolicy.lease(
                c.getBoolean("deviceEnabled"), c.getLong("deviceWall"), c.getLong("deviceElapsed"),
                c.getLong("hookWall"), c.getLong("hookElapsed"), System.currentTimeMillis(), now);
    }
    private void attach(Class<?> type) throws Exception {
        if (!installed.add(type)) return;
        if(MiniappSystemInfoPolicy.candidate(type.getName())){hooks+=systemInfo.attach(type);return;}
        if (miniappCandidate(type.getName())) { attachMiniapp(type); return; }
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
                    if(!DeviceRegistrationPolicy.romOriginalMatches(p.method.getName(),(String)p.getResult(),android.os.Build.MODEL,android.os.Build.BRAND,android.os.Build.VERSION.RELEASE))return;
                    String value=DeviceRegistrationPolicy.romValue(p.method.getName(),c.getString("device_model"),c.getString("device_brand"),c.getString("os_version"));
                    if (value!=null) { p.setResult(value); nameReads.incrementAndGet(); lastRewriteRevision=c.getString("deviceRevision",""); }
                }
            }); hooks++;
        }
    }
    private boolean androidIdActive(Bundle c) {
        return c!=null && AndroidIdPolicy.active(androidIdInstalled,fault,c.getBoolean("androidIdEnabled"),
                c.getString("androidIdTarget"),readAt,SystemClock.elapsedRealtime(),c.getLong("androidIdWall"),
                c.getLong("androidIdElapsed"),c.getLong("androidIdHookWall"),c.getLong("androidIdHookElapsed"),System.currentTimeMillis());
    }
    private synchronized void installAndroidIdHook() {
        if(androidIdInstalled)return;
        try {
            XposedHelpers.findAndHookMethod(android.provider.Settings.Secure.class,"getString",
                android.content.ContentResolver.class,String.class,new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if(p.hasThrowable() || !"android_id".equals(p.args[1]))return;
                    Object raw=p.getResult();if(raw!=null && !(raw instanceof String))return;
                    String original=(String)raw;Bundle c=config;
                    boolean active=androidIdActive(c);
                    String returned=AndroidIdPolicy.returned(active,"android_id",original,c==null?null:c.getString("androidIdTarget"));
                    boolean applied=active && AndroidIdPolicy.valid(original) && AndroidIdPolicy.valid(returned);
                    if(applied && !returned.equals(original)){p.setResult(returned);androidIdWrites.incrementAndGet();}
                    androidIdReads.incrementAndGet();
                    androidIdSample=new AndroidIdSample(original,returned,c==null?"":c.getString("androidIdRevision",""),SystemClock.elapsedRealtime(),applied);
                }
            });
            androidIdInstalled=true;androidIdHooks=1;classErrors.remove("Settings.Secure.getString");
        } catch(Throwable error) { classErrors.put("Settings.Secure.getString",error.getClass().getSimpleName()); }
    }
    private boolean idActive(Bundle c) {
        long now = SystemClock.elapsedRealtime();
        return !fault && c != null && now >= readAt && now - readAt < 6000
                && MiniappDeviceIdProxy.valid(c.getString("miniappDeviceId")) && DeviceProfilePolicy.lease(
                c.getBoolean("miniappIdEnabled"), c.getLong("miniappIdWall"), c.getLong("miniappIdElapsed"),
                c.getLong("miniappIdHookWall"), c.getLong("miniappIdHookElapsed"), System.currentTimeMillis(), now);
    }
    private void attachMiniapp(Class<?> type) throws Exception {
        boolean legacy=type.getName().startsWith(LEGACY_PLUGIN+"$");
        final java.lang.reflect.Field callback=DeviceCompatibilityPolicy.callbackField(type);
        final Class<?> contract=callback.getType();
        final String responseName=(legacy?LEGACY_PLUGIN:OPEN_PLUGIN)+"$LarkApiGetDeviceIdCtrlResponse";
        DeviceCompatibilityPolicy.response(Class.forName(responseName,false,type.getClassLoader()));
        // Wrap each instance once, without changing shared hash utilities or swapping fields during callbacks.
        int count = XposedBridge.hookAllConstructors(type, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                if (p.hasThrowable()) return;
                try {
                    Object delegate = callback.get(p.thisObject);
                    if (delegate == null) return;
                    Object wrapped = MiniappDeviceIdProxy.wrapObserved(contract,delegate,responseName,
                        () -> { Bundle c=config;return new MiniappDeviceIdProxy.Target(idActive(c)?c.getString("miniappDeviceId"):null,c==null?"":c.getString("miniappIdRevision","")); },
                        event -> {
                            idCallbacks.incrementAndGet();
                            if(event.rewritten){idReplaced.incrementAndGet();idLastRevision=event.revision;}
                            if(event.forwarded)idForwarded.incrementAndGet();
                            if(event.forwarded&&event.matchesTarget)idMatches.incrementAndGet();
                            if(!event.error.isEmpty()){idErrors.incrementAndGet();idLastError=event.error;}
                            idDelivery=new IdDeliverySample(event,SystemClock.elapsedRealtime());
                        });
                    callback.set(p.thisObject, wrapped);idWrapped.incrementAndGet();
                } catch (Throwable e) { classErrors.put(type.getName(), e.getClass().getSimpleName()); }
            }
        }).size();
        idHooks += count;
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
                    VectorLogBridge.poll(current);
                    Bundle stats = new Bundle(); stats.putString("process", Application.getProcessName());
                    attendanceTrace.append(stats);
                    systemInfo.append(stats);
                    stats.putBoolean("active", active(config)); stats.putBoolean("fault", fault);
                    stats.putString("installedVersion",installedVersion);stats.putLong("installedVersionCode",installedVersionCode);
                    stats.putBoolean("supportedVersion", hooks>0); stats.putInt("hooks", hooks); stats.putLong("replaced", replaced.get());
                    stats.putInt("deviceHookVersion",22); stats.putLong("registrationWrites",registrationWrites.get()); stats.putLong("nameReads",nameReads.get());
                    stats.putString("appliedRevision",config==null?"":config.getString("deviceRevision",""));
                    stats.putString("lastRewriteRevision",lastRewriteRevision);
                    stats.putBoolean("idEligible",true);stats.putString("idCompatibilityMode",ID_MODE);
                    stats.putLong("miniappIdWrapped",idWrapped.get());stats.putLong("miniappIdCallbacks",idCallbacks.get());
                    stats.putLong("miniappIdErrors",idErrors.get());stats.putString("miniappIdLastError",idLastError);
                    stats.putLong("miniappIdForwarded",idForwarded.get());stats.putLong("miniappIdMatches",idMatches.get());
                    IdDeliverySample delivered=idDelivery;
                    if(delivered!=null){
                        stats.putBoolean("miniappIdDeliveryObserved",true);stats.putLong("miniappIdDeliveryAt",delivered.at);
                        stats.putString("miniappIdDeliveryRevision",delivered.event.revision);stats.putString("miniappIdDeliveryReason",delivered.event.reason);
                        stats.putBoolean("miniappIdDeliveryTargetActive",delivered.event.targetActive);
                        stats.putBoolean("miniappIdDeliveryMatched",delivered.event.matchesTarget);stats.putBoolean("miniappIdDeliveryForwarded",delivered.event.forwarded);
                    }
                    stats.putInt("miniappIdHooks",idHooks); stats.putLong("miniappIdReplaced",idReplaced.get());
                    stats.putBoolean("miniappIdActive",idActive(config));
                    stats.putString("miniappIdRevision",config==null?"":config.getString("miniappIdRevision",""));
                    stats.putString("miniappIdLastRevision",idLastRevision);
                    stats.putInt("androidIdHooks",androidIdHooks);stats.putBoolean("androidIdActive",androidIdActive(config));
                    stats.putLong("androidIdReads",androidIdReads.get());stats.putLong("androidIdWrites",androidIdWrites.get());
                    stats.putString("androidIdRevision",config==null?"":config.getString("androidIdRevision",""));
                    AndroidIdSample sample=androidIdSample;
                    if(sample!=null){
                        stats.putBoolean("androidIdObserved",true);stats.putString("androidIdOriginal",sample.original);
                        stats.putString("androidIdReturned",sample.returned);stats.putString("androidIdSampleRevision",sample.revision);
                        stats.putLong("androidIdObservedAt",sample.at);stats.putBoolean("androidIdSampleApplied",sample.applied);
                    }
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
