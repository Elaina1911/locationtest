package dev.pengdeng.locationlab;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Process;
import android.os.SystemClock;
import java.util.LinkedHashMap;
import java.util.Map;

/** Exported only for system_server IPC; every entry point authenticates the caller. */
public final class ControlProvider extends ContentProvider {
    static final String AUTHORITY = "dev.pengdeng.locationlab.control";
    static final Uri URI = Uri.parse("content://" + AUTHORITY);
    static final String PREFS = "control";
    private SharedPreferences prefs;
    private final VectorLogJob logJob=new VectorLogJob();
    private static volatile Bundle status = new Bundle();
    private static final Map<String, String> appStats = new LinkedHashMap<>();
    private static final Map<String, Long> appHeartbeatTimes = new LinkedHashMap<>();
    private static final Map<String, Bundle> appStates = new LinkedHashMap<>();
    private static final Map<String, Bundle> deviceStats = new LinkedHashMap<>();
    private static final Map<String, Bundle> androidIdObservations = new LinkedHashMap<>();
    private static final Map<String, Bundle> deviceProbes = new LinkedHashMap<>();
    private static volatile String deviceDenied="";
    private static volatile long deviceDeniedAt;
    @Override public boolean onCreate() {
        prefs = getContext().getSharedPreferences(PREFS, 0);
        return true;
    }
    private void authorize() {
        int uid = Binder.getCallingUid();
        if (uid != Process.SYSTEM_UID && uid != Process.myUid()) {
            throw new SecurityException("Only system_server and the control app may access this provider");
        }
    }
    @Override public Bundle call(String method, String arg, Bundle extras) {
        if("logStart".equals(method)||"logStatus".equals(method)||"logCancel".equals(method)){
            if(Binder.getCallingUid()!=Process.myUid())throw new SecurityException("Control app only");
            Bundle out=new Bundle();long now=SystemClock.elapsedRealtime();
            if("logStart".equals(method))out.putString("job",logJob.start(now));
            else if("logCancel".equals(method))logJob.cancel(arg);
            else{out.putString("state",logJob.state(arg,now));out.putString("report",logJob.report(arg,now));}
            return out;
        }
        if("logClaim".equals(method)||"logComplete".equals(method)){
            if(!"com.ss.android.lark".equals(arg))throw new SecurityException("Feishu only");authorizeApp(arg);
            Bundle out=new Bundle();long now=SystemClock.elapsedRealtime();
            if("logClaim".equals(method))out.putString("job",logJob.claim(now));
            else if(extras!=null)logJob.finish(extras.getString("job",""),extras.getBoolean("ok"),extras.getString("report",""),now);
            return out;
        }
        if ("deviceConfig".equals(method) || "deviceHeartbeat".equals(method) || "deviceProbe".equals(method)) {
            try { authorizeApp(arg); } catch (SecurityException denied) { deviceDenied=method+": UID/package 校验未通过";deviceDeniedAt=SystemClock.elapsedRealtime();throw denied; }
            if (!"com.ss.android.lark".equals(arg)) throw new SecurityException("Device metadata is Feishu scoped");
            if("deviceProbe".equals(method)) {
                if(extras!=null)synchronized(deviceProbes){
                    String process=extras.getString("process",arg);if(!process.equals(arg)&&!process.startsWith(arg+":"))process=arg;
                    if(process.length()>150)process=arg;
                    Bundle probe=new Bundle();probe.putString("process",process);probe.putLong("heartbeat",SystemClock.elapsedRealtime());
                    probe.putString("phase",limited(extras.getString("phase",""),100));
                    probe.putString("error",limited(extras.getString("error",""),160));
                    if(deviceProbes.size()>=12&&!deviceProbes.containsKey(process))deviceProbes.remove(deviceProbes.keySet().iterator().next());
                    deviceProbes.put(process,probe);
                }return new Bundle();
            }
            if ("deviceHeartbeat".equals(method)) {
                if (extras != null) synchronized (deviceStats) {
                    String name = extras.getString("process", arg);
                    if (!name.equals(arg) && !name.startsWith(arg + ":")) name = arg;
                    if (name.length() > 150) name = arg;
                    Bundle clean = new Bundle(); clean.putLong("heartbeat", SystemClock.elapsedRealtime());
                    clean.putBoolean("active", extras.getBoolean("active")); clean.putBoolean("fault", extras.getBoolean("fault"));
                    clean.putBoolean("supportedVersion", extras.getBoolean("supportedVersion"));
                    clean.putBoolean("idEligible",extras.getBoolean("idEligible"));clean.putString("idCompatibilityMode",limited(extras.getString("idCompatibilityMode","UNSUPPORTED"),40));
                    clean.putLong("miniappIdWrapped",extras.getLong("miniappIdWrapped"));clean.putLong("miniappIdCallbacks",extras.getLong("miniappIdCallbacks"));
                    clean.putLong("miniappIdErrors",extras.getLong("miniappIdErrors"));clean.putString("miniappIdLastError",limited(extras.getString("miniappIdLastError",""),80));
                    for(String key:new String[]{"miniappIdForwarded","miniappIdMatches","miniappIdDeliveryAt"})clean.putLong(key,extras.getLong(key));
                    for(String key:new String[]{"miniappIdDeliveryObserved","miniappIdDeliveryTargetActive","miniappIdDeliveryMatched","miniappIdDeliveryForwarded"})clean.putBoolean(key,extras.getBoolean(key));
                    for(String key:new String[]{"miniappIdDeliveryRevision","miniappIdDeliveryReason"})clean.putString(key,limited(extras.getString(key,""),80));
                    clean.putString("installedVersion",limited(extras.getString("installedVersion","UNKNOWN"),60));
                    clean.putLong("installedVersionCode",extras.getLong("installedVersionCode"));
                    clean.putInt("hooks", extras.getInt("hooks")); clean.putLong("replaced", extras.getLong("replaced"));
                    for(String prefix:new String[]{"systemLegacy","systemOpen"}){
                        clean.putInt(prefix+"Hooks",extras.getInt(prefix+"Hooks"));
                        for(String suffix:new String[]{"Reads","Writes","Errors","At"})clean.putLong(prefix+suffix,extras.getLong(prefix+suffix));
                        clean.putString(prefix+"Revision",limited(extras.getString(prefix+"Revision",""),80));
                        clean.putBoolean(prefix+"Matched",extras.getBoolean(prefix+"Matched"));
                    }
                    clean.putInt("deviceHookVersion",extras.getInt("deviceHookVersion"));
                    clean.putInt("attendanceTraceVersion",extras.getInt("attendanceTraceVersion"));clean.putInt("attendanceTraceHooks",extras.getInt("attendanceTraceHooks"));
                    clean.putLong("attendanceTraceErrors",extras.getLong("attendanceTraceErrors"));clean.putLong("attendanceTraceEvents",extras.getLong("attendanceTraceEvents"));
                    clean.putString("attendanceTraceLastError",AttendanceTracePolicy.enumCode(extras.getString("attendanceTraceLastError")));
                    clean.putString("attendanceTraceLog",AttendanceTracePolicy.cleanExport(extras.getString("attendanceTraceLog")));
                    clean.putLong("registrationWrites",extras.getLong("registrationWrites")); clean.putLong("nameReads",extras.getLong("nameReads"));
                    clean.putString("appliedRevision",extras.getString("appliedRevision",""));
                    clean.putString("lastRewriteRevision",extras.getString("lastRewriteRevision",""));
                    clean.putInt("miniappIdHooks",extras.getInt("miniappIdHooks"));
                    clean.putLong("miniappIdReplaced",extras.getLong("miniappIdReplaced"));
                    clean.putBoolean("miniappIdActive",extras.getBoolean("miniappIdActive"));
                    clean.putString("miniappIdRevision",limited(extras.getString("miniappIdRevision",""),80));
                    clean.putString("miniappIdLastRevision",limited(extras.getString("miniappIdLastRevision",""),80));
                    clean.putInt("androidIdHooks",extras.getInt("androidIdHooks"));clean.putBoolean("androidIdActive",extras.getBoolean("androidIdActive"));
                    clean.putLong("androidIdReads",extras.getLong("androidIdReads"));clean.putLong("androidIdWrites",extras.getLong("androidIdWrites"));
                    clean.putString("androidIdRevision",limited(extras.getString("androidIdRevision",""),80));
                    // Raw observations stay separate from exportable process diagnostics and are never persisted.
                    synchronized(androidIdObservations) {
                        Bundle observation=new Bundle(clean);observation.putString("process",name);
                        observation.putBoolean("androidIdObserved",extras.getBoolean("androidIdObserved"));
                        for(String key:new String[]{"androidIdOriginal","androidIdReturned"}) {
                            String value=extras.getString(key);if(AndroidIdPolicy.valid(value))observation.putString(key,value);
                        }
                        observation.putString("androidIdSampleRevision",limited(extras.getString("androidIdSampleRevision",""),80));
                        observation.putLong("androidIdObservedAt",extras.getLong("androidIdObservedAt"));
                        observation.putBoolean("androidIdSampleApplied",extras.getBoolean("androidIdSampleApplied"));
                        if(androidIdObservations.size()>=12&&!androidIdObservations.containsKey(name))androidIdObservations.remove(androidIdObservations.keySet().iterator().next());
                        androidIdObservations.put(name,observation);
                    }
                    for(String key:new String[]{"phase","configReason","configError","heartbeatError","classStatus","versionError"})clean.putString(key,limited(extras.getString(key,""),400));
                    if (deviceStats.size() >= 12 && !deviceStats.containsKey(name)) deviceStats.remove(deviceStats.keySet().iterator().next());
                    deviceStats.put(name, clean);
                }
                return new Bundle();
            }
            return deviceConfiguration();
        }
        if ("appConfig".equals(method) || "appHeartbeat".equals(method)) {
            authorizeApp(arg);
            if ("appConfig".equals(method)) {
                Bundle b = configuration();
                Bundle s = status;
                long age = SystemClock.elapsedRealtime()-s.getLong("heartbeat", -100000);
                b.putBoolean("enabled", b.getBoolean("enabled") && prefs.getBoolean("appCompat", true)
                        && s.getInt("backendVersion") >= 8 && age >= 0 && age < 8000
                        && "ARMED".equals(s.getString("state")));
                if (!b.getBoolean("enabled")) { Bundle off=new Bundle();off.putString("revision",b.getString("revision",""));return off; }
                double[] gcj = CoordinateTransform.toGcj(b.getDouble("lat"),b.getDouble("lon"));
                b.putDouble("gcjLat",gcj[0]); b.putDouble("gcjLon",gcj[1]);
                return b;
            }
            if (extras != null) {
                String process = extras.getString("process",arg);
                if (!process.equals(arg) && !process.startsWith(arg+":")) process = arg;
                if (process.length()>150) process = process.substring(0,150);
                String sdk = extras.getString("sdkClasses", ""); if (sdk.length()>200) sdk=sdk.substring(0,200);
                String stats = process + "：" + (extras.getBoolean("fault") ? "故障" : extras.getBoolean("active") ? "已启用" : "已连接/未替换")
                        + "，系统读取=" + extras.getLong("systemReads") + "，SDK读取=" + extras.getLong("sdkReads")
                        + "，内部回调接口=" + extras.getInt("nativeHooks") + "，内部回调覆盖=" + extras.getLong("internalCallbacks")
                        + "，SDK类=" + (sdk.isEmpty() ? "尚未发现" : sdk);
                if ("com.ss.android.lark".equals(arg)) stats += "，飞书分发接口="+extras.getInt("feishuHooks")
                        +"，飞书读取="+extras.getLong("feishuReads")+"，飞书分发覆盖="+extras.getLong("feishuCallbacks");
                synchronized (appStats) {
                    if (appStats.size() >= 12 && !appStats.containsKey(process)) {
                        String oldest = appStats.keySet().iterator().next(); appStats.remove(oldest); appHeartbeatTimes.remove(oldest);appStates.remove(oldest);
                    }
                    appStats.put(process, stats); appHeartbeatTimes.put(process,SystemClock.elapsedRealtime());
                    Bundle app=new Bundle();app.putString("process",process);app.putLong("heartbeat",SystemClock.elapsedRealtime());
                    app.putBoolean("active",extras.getBoolean("active"));app.putString("appliedRevision",extras.getString("appliedRevision",""));
                    appStates.put(process,app);
                }
            }
            return new Bundle();
        }
        authorize();
        if ("config".equals(method)) {
            return configuration();
        }
        if ("heartbeat".equals(method) && Binder.getCallingUid() == Process.SYSTEM_UID) {
            Bundle b = new Bundle();
            if (extras != null) {
                b.putString("state", extras.getString("state", "unknown"));
                b.putLong("replaced", extras.getLong("replaced"));
                b.putLong("lastReplace", extras.getLong("lastReplace"));
                b.putString("appliedRevision",extras.getString("appliedRevision",""));
                b.putString("lastRewriteRevision",extras.getString("lastRewriteRevision",""));
                b.putInt("replaySourceCount",extras.getInt("replaySourceCount"));
                b.putLong("hookStart", extras.getLong("hookStart"));
                b.putLong("hookStartWall", extras.getLong("hookStartWall"));
                b.putInt("backendVersion", extras.getInt("backendVersion"));
                b.putInt("cacheHooks", extras.getInt("cacheHooks"));
                b.putLong("cacheReplaced", extras.getLong("cacheReplaced"));
                b.putLong("lastCacheReplace", extras.getLong("lastCacheReplace"));
                b.putInt("deliveryHooks", extras.getInt("deliveryHooks"));
                b.putLong("deliveryReplaced", extras.getLong("deliveryReplaced"));
            }
            b.putLong("heartbeat", SystemClock.elapsedRealtime());
            status = b;
            return new Bundle();
        }
        if ("status".equals(method)) {
            Bundle b = new Bundle(status);
            try {
                android.content.pm.PackageInfo target=getContext().getPackageManager().getPackageInfo("com.ss.android.lark",0);
                b.putString("targetVersionName",target.versionName);b.putLong("targetVersionCode",target.getLongVersionCode());
            }catch(android.content.pm.PackageManager.NameNotFoundException missing){b.putString("targetVersionName","NOT_INSTALLED");}
            b.putString("deviceConfigReason",deviceConfiguration().getString("deviceReason","UNKNOWN"));
            b.putString("deviceDenied",deviceDenied);b.putLong("deviceDeniedAt",deviceDeniedAt);
            synchronized(deviceProbes){java.util.ArrayList<Bundle> probes=new java.util.ArrayList<>();for(Bundle probe:deviceProbes.values())probes.add(new Bundle(probe));b.putParcelableArrayList("deviceProbes",probes);}
            synchronized (appStats) {
                StringBuilder apps = new StringBuilder();
                for (Map.Entry<String,String> entry : appStats.entrySet()) {
                    long age = Math.max(0,(SystemClock.elapsedRealtime()-appHeartbeatTimes.get(entry.getKey()))/1000);
                    if (apps.length()>0) apps.append('\n');
                    apps.append(entry.getValue()).append(" [心跳 ").append(age).append(" 秒前]");
                }
                b.putString("appStats",apps.toString());
                java.util.ArrayList<Bundle> appProcesses=new java.util.ArrayList<>();for(Bundle app:appStates.values())appProcesses.add(new Bundle(app));
                b.putParcelableArrayList("appProcesses",appProcesses);
            }
            synchronized (deviceStats) {
                StringBuilder devices = new StringBuilder();
                java.util.ArrayList<Bundle> processes = new java.util.ArrayList<>();
                for (Map.Entry<String,Bundle> entry : deviceStats.entrySet()) {
                    Bundle d = entry.getValue();
                    Bundle process = new Bundle(d); process.putString("process",entry.getKey()); processes.add(process);
                    long age = Math.max(0, (SystemClock.elapsedRealtime() - d.getLong("heartbeat")) / 1000);
                    if (devices.length() > 0) devices.append('\n');
                    devices.append(entry.getKey()).append("\n");
                    devices.append(age >= 8 ? "连接已过期，当前状态未知" : d.getBoolean("fault") ? "接口故障，已停止" : !d.getBoolean("supportedVersion") ? "尚未匹配基础参数接口" : d.getBoolean("active") ? "基础参数覆盖已启用" : "基础参数覆盖关闭");
                    devices.append(" · 接口 ").append(d.getInt("hooks")).append(" · 改写 ").append(d.getLong("replaced"));
                    devices.append("\n设备适配版本 ").append(d.getInt("deviceHookVersion"));
                    devices.append(" · 注册字段写入 ").append(d.getLong("registrationWrites"));
                    devices.append(" · 型号/名称读取 ").append(d.getLong("nameReads"));
                    devices.append("\n小程序 ID 接口 ").append(d.getInt("miniappIdHooks")).append(" · 返回值替换 ").append(d.getLong("miniappIdReplaced"));
                    devices.append(d.getBoolean("miniappIdActive")?" · 已开启":" · 已关闭");
                    devices.append(" · 心跳 ").append(age).append(" 秒前");
                    for(String key:new String[]{"phase","configReason","configError","heartbeatError","classStatus","versionError"})if(!d.getString(key,"").isEmpty())devices.append("\n").append(key).append(": ").append(d.getString(key));
                }
                b.putString("deviceStats", devices.toString());
                b.putParcelableArrayList("deviceProcesses",processes);
            }
            // status is already restricted to the control app/system UID above.
            synchronized(androidIdObservations) {
                java.util.ArrayList<Bundle> observations=new java.util.ArrayList<>();
                for(Bundle observation:androidIdObservations.values())observations.add(new Bundle(observation));
                b.putParcelableArrayList("androidIdObservations",observations);
            }
            return b;
        }
        throw new IllegalArgumentException("Unsupported method");
    }
    private static String limited(String text,int max){return text==null?"":text.length()>max?text.substring(0,max):text;}
    private Bundle deviceConfiguration(){
        Bundle result=metadataConfiguration();
        result.putString("miniappIdRevision",prefs.getString("miniappIdRevision",""));
        Bundle system=status;
        long now=SystemClock.elapsedRealtime(),age=now-system.getLong("heartbeat",-100000);
        String target=prefs.getString("miniappDeviceId","");
        long wall=prefs.getLong("miniappIdWall",0),elapsed=prefs.getLong("miniappIdElapsed",0);
        long hookWall=system.getLong("hookStartWall"),hookElapsed=system.getLong("hookStart");
        if(prefs.getBoolean("miniappIdEnabled",false) && MiniappDeviceIdProxy.valid(target)
                && system.getInt("backendVersion")>=12 && age>=0 && age<8000
                && ("OBSERVE".equals(system.getString("state")) || "ARMED".equals(system.getString("state")))
                && DeviceProfilePolicy.lease(true,wall,elapsed,hookWall,hookElapsed,System.currentTimeMillis(),now)) {
            result.putBoolean("miniappIdEnabled",true);result.putString("miniappDeviceId",target);
            result.putLong("miniappIdWall",wall);result.putLong("miniappIdElapsed",elapsed);
            result.putLong("miniappIdHookWall",hookWall);result.putLong("miniappIdHookElapsed",hookElapsed);
        }
        result.putString("androidIdRevision",prefs.getString("androidIdRevision",""));
        long aidWall=prefs.getLong("androidIdWall",0),aidElapsed=prefs.getLong("androidIdElapsed",0);
        String aid=prefs.getString("androidIdTarget","");
        if(prefs.getBoolean("androidIdEnabled",false) && AndroidIdPolicy.valid(aid)
                && system.getInt("backendVersion")>=12 && age>=0 && age<8000
                && ("OBSERVE".equals(system.getString("state"))||"ARMED".equals(system.getString("state")))
                && DeviceProfilePolicy.lease(true,aidWall,aidElapsed,hookWall,hookElapsed,System.currentTimeMillis(),now)) {
            result.putBoolean("androidIdEnabled",true);result.putString("androidIdTarget",aid);
            result.putLong("androidIdWall",aidWall);result.putLong("androidIdElapsed",aidElapsed);
            result.putLong("androidIdHookWall",hookWall);result.putLong("androidIdHookElapsed",hookElapsed);
        }
        return result;
    }
    private Bundle metadataConfiguration(){
        Bundle system=status,off=new Bundle();off.putString("deviceRevision",prefs.getString("deviceRevision",""));
        if(!prefs.getBoolean("deviceEnabled",false)){off.putString("deviceReason","SWITCH_OFF");return off;}
        long age=SystemClock.elapsedRealtime()-system.getLong("heartbeat",-100000);
        if(system.getInt("backendVersion")<9||age<0||age>=8000||!("OBSERVE".equals(system.getString("state"))||"ARMED".equals(system.getString("state")))){off.putString("deviceReason","BACKEND_NOT_READY");return off;}
        long wall=prefs.getLong("deviceWall",0),elapsed=prefs.getLong("deviceElapsed",0),hookWall=system.getLong("hookStartWall"),hookElapsed=system.getLong("hookStart");
        if(!DeviceProfilePolicy.lease(true,wall,elapsed,hookWall,hookElapsed,System.currentTimeMillis(),SystemClock.elapsedRealtime())){off.putString("deviceReason","LEASE_EXPIRED");return off;}
        try{
            Bundle result=new DeviceProfile(prefs.getString(DeviceProfile.PREF,"")).metadata();
            if(!result.containsKey("device_model")){off.putString("deviceReason","MODEL_MISSING");return off;}
            result.putString("deviceRevision",prefs.getString("deviceRevision",""));result.putString("deviceReason","ACTIVE");
            result.putBoolean("deviceEnabled",true);result.putLong("deviceWall",wall);result.putLong("deviceElapsed",elapsed);result.putLong("hookWall",hookWall);result.putLong("hookElapsed",hookElapsed);return result;
        }catch(Exception invalid){off.putString("deviceReason","PROFILE_INVALID");return off;}
    }
    private Bundle configuration() {
        Bundle b = new Bundle();
        b.putBoolean("enabled", prefs.getBoolean("enabled", false));
        b.putString("revision",prefs.getString("locationRevision",""));
        b.putDouble("lat", Double.longBitsToDouble(prefs.getLong("lat", 0)));
        b.putDouble("lon", Double.longBitsToDouble(prefs.getLong("lon", 0)));
        b.putFloat("accuracy", prefs.getFloat("accuracy", 10));
        b.putLong("wall", prefs.getLong("wall", 0)); b.putLong("elapsed",prefs.getLong("elapsed",0));
        b.putLong("duration", prefs.getLong("duration",0));
        ReplayBundle.attach(b,prefs.getString("snapshotReplay",""));return b;
    }
    private void authorizeApp(String pkg) {
        if (!CompatPolicy.supportedApp(pkg)) throw new SecurityException("Unsupported app");
        String[] actual = getContext().getPackageManager().getPackagesForUid(Binder.getCallingUid());
        if (actual != null) for (String name : actual) if (pkg.equals(name)) return;
        throw new SecurityException("Caller UID/package mismatch");
    }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String order) { authorize(); throw new UnsupportedOperationException(); }
    @Override public String getType(Uri u) { authorize(); return null; }
    @Override public Uri insert(Uri u, ContentValues v) { authorize(); throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u, String s, String[] a) { authorize(); throw new UnsupportedOperationException(); }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { authorize(); throw new UnsupportedOperationException(); }
}
