package dev.pengdeng.locationlab;

import android.os.Bundle;
import android.os.SystemClock;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import org.json.JSONArray;
import org.json.JSONObject;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/** Observes two known attendance routes; never writes host arguments, results or errors. */
final class AttendanceTraceObserver {
    private static final String ROOT="com.ss.android.lark.appstrategy.clockin.";
    private static final String SENDER="com.ss.android.lark.sdk.SdkSender";
    private static final String CONFIG=ROOT+"state.SpeedClockInModel$requestConfig$$inlined$sendHttpRequest$1";
    private static final String PUNCH=ROOT+"state.SpeedClockInModel$requestSpeedClockIn$$inlined$sendHttpRequest$1";
    private static final String DATA=ROOT+"entity.SpeedClockInConfigData";
    private final Set<Class<?>> installed=ConcurrentHashMap.newKeySet();
    private final AtomicLong sequence=new AtomicLong(),errors=new AtomicLong();
    private final Map<Object,Request> pending=Collections.synchronizedMap(new WeakHashMap<>());
    private final AttendanceTracePolicy.Buffer buffer=new AttendanceTracePolicy.Buffer();
    private final Supplier<MiniappDeviceIdProxy.Target> target;
    private final java.util.concurrent.atomic.AtomicInteger hooks=new java.util.concurrent.atomic.AtomicInteger();
    private volatile String lastError="UNKNOWN";
    private static final class Request { final long id;final String route;Request(long id,String route){this.id=id;this.route=route;} }
    AttendanceTraceObserver(Supplier<MiniappDeviceIdProxy.Target> target){this.target=target;}
    static boolean candidate(String name){return SENDER.equals(name)||CONFIG.equals(name)||PUNCH.equals(name)||DATA.equals(name);}
    void installKnown(ClassLoader loader){for(String name:new String[]{SENDER,CONFIG,PUNCH,DATA})try{attach(Class.forName(name,false,loader));}catch(Throwable error){failure(error);}}
    private void failure(Throwable error){errors.incrementAndGet();lastError=AttendanceTracePolicy.enumCode(error.getClass().getSimpleName());}
    void attach(Class<?> type) {
        if(!candidate(type.getName())||!installed.add(type))return;
        try {
            for(Method method:type.getDeclaredMethods()) {
                Class<?>[] p=method.getParameterTypes();
                if(SENDER.equals(type.getName())&&Modifier.isStatic(method.getModifiers())&&method.getReturnType()==void.class
                        &&"asynSendRequestNonWrap".equals(method.getName())&&p.length==4
                        &&"com.bytedance.lark.pb.basic.v1.Command".equals(p[0].getName())&&"com.squareup.wire.Message$Builder".equals(p[1].getName())
                        &&"com.larksuite.framework.callback.IGetDataCallback".equals(p[2].getName())&&"com.ss.android.lark.sdk.SdkSender$IParser".equals(p[3].getName())) {
                    XposedBridge.hookMethod(method,new XC_MethodHook(){
                        @Override protected void beforeHookedMethod(MethodHookParam p){try{observeRequest(p);}catch(Throwable error){failure(error);}}
                        @Override protected void afterHookedMethod(MethodHookParam p){try{if(p.hasThrowable()){Request r=(Request)p.getObjectExtra("attendanceReadOnly");if(r!=null)record(r,"SEND_THROW",null,"UNKNOWN");}}catch(Throwable error){failure(error);}}
                    });hooks.incrementAndGet();
                } else if((CONFIG.equals(type.getName())||PUNCH.equals(type.getName()))&&!Modifier.isStatic(method.getModifiers())
                        &&method.getReturnType()==void.class&&p.length==1&&(("onSuccess".equals(method.getName())&&p[0]==String.class)
                        ||("onError".equals(method.getName())&&"com.larksuite.framework.callback.Entity.ErrorResult".equals(p[0].getName())))) {
                    final String route=CONFIG.equals(type.getName())?"CONFIG":"PUNCH";
                    final boolean success="onSuccess".equals(method.getName());
                    XposedBridge.hookMethod(method,new XC_MethodHook(){
                        @Override protected void beforeHookedMethod(MethodHookParam p){try{
                            Request r=pending.get(p.thisObject);if(r==null)r=new Request(0,route);p.setObjectExtra("attendanceReadOnly",r);
                            if(success)record(r,"RESPONSE",parse((String)p.args[0]),"UNKNOWN");
                            else {Object error=p.args[0];Object code=error==null?null:error.getClass().getMethod("getCode").invoke(error);recordCode(r,"ERROR",AttendanceTracePolicy.number(code));}
                        }catch(Throwable error){failure(error);}}
                        @Override protected void afterHookedMethod(MethodHookParam p){try{
                            Request r=(Request)p.getObjectExtra("attendanceReadOnly");if(r!=null)record(r,p.hasThrowable()?"CALLBACK_THROW":"DELIVERED",null,"UNKNOWN");
                            pending.remove(p.thisObject);
                        }catch(Throwable error){failure(error);}}
                    });hooks.incrementAndGet();
                } else if(DATA.equals(type.getName())&&"getNeedRiskInfo".equals(method.getName())&&!Modifier.isStatic(method.getModifiers())
                        &&p.length==0&&method.getReturnType()==boolean.class) {
                    XposedBridge.hookMethod(method,new XC_MethodHook(){@Override protected void afterHookedMethod(MethodHookParam p){try{
                        if(!p.hasThrowable())buffer.add(0,SystemClock.elapsedRealtime(),"CONFIG_READ","CONFIG","UNKNOWN","UNKNOWN",AttendanceTracePolicy.flag(p.getResult()),"UNKNOWN","UNKNOWN","UNKNOWN","UNKNOWN","UNKNOWN");
                    }catch(Throwable error){failure(error);}}});hooks.incrementAndGet();
                }
            }
        }catch(Throwable error){failure(error);}
    }
    private static Object field(Object object,String... names)throws Exception {
        Field match=null;
        for(String name:names)try{Field f=object.getClass().getDeclaredField(name);if(f.getType()!=String.class)continue;if(match!=null)throw new IllegalArgumentException("AMBIGUOUS_FIELD");match=f;}catch(NoSuchFieldException ignored){}
        if(match==null)throw new NoSuchFieldException();match.setAccessible(true);return match.get(object);
    }
    private void observeRequest(XC_MethodHook.MethodHookParam p)throws Exception {
        Object builder=p.args[1];if(builder==null||!"com.bytedance.lark.pb.basic.v1.SendHttpRequest$Builder".equals(builder.getClass().getName()))return;
        String route=AttendanceTracePolicy.route((String)field(builder,"url","murl"));if(route==null)return;
        Request r=new Request(sequence.incrementAndGet(),route);p.setObjectExtra("attendanceReadOnly",r);
        Object callback=p.args[2];if(callback!=null&&(CONFIG.equals(callback.getClass().getName())||PUNCH.equals(callback.getClass().getName()))){synchronized(pending){if(pending.size()>=32){java.util.Iterator<Object> old=pending.keySet().iterator();if(old.hasNext())pending.remove(old.next());}pending.put(callback,r);}}
        JSONObject json=parse((String)field(builder,"json_body","mjson_body"));String match="UNKNOWN";
        if("PUNCH".equals(route)&&json!=null) {
            MiniappDeviceIdProxy.Target selected=target.get();Object id=json.opt("device_id");
            if(selected!=null&&MiniappDeviceIdProxy.valid(selected.value)&&id instanceof String)match=AttendanceTracePolicy.flag(selected.value.equals(id));
        }
        record(r,"REQUEST",json,match);
    }
    private JSONObject parse(String json){
        if(json==null||json.length()>131072)return null;
        try{return new JSONObject(json);}catch(Exception error){failure(error);return null;}
    }
    private void recordCode(Request r,String phase,String code){buffer.add(r.id,SystemClock.elapsedRealtime(),phase,r.route,code,"UNKNOWN","UNKNOWN","UNKNOWN","UNKNOWN","UNKNOWN","UNKNOWN","UNKNOWN");}
    private void record(Request r,String phase,JSONObject json,String match) {
        if(json==null){recordCode(r,"RESPONSE".equals(phase)||"REQUEST".equals(phase)?"PARSE_ERROR":phase,"UNKNOWN");return;}
        Flags f=new Flags();f.walk(json,0);
        Object fail=lookup(json,"clock_in_fail_code_name","clockInFailCodeName");
        JSONObject data=json.optJSONObject("data");if(fail==null&&data!=null)fail=lookup(data,"clock_in_fail_code_name","clockInFailCodeName");
        buffer.add(r.id,SystemClock.elapsedRealtime(),phase,r.route,AttendanceTracePolicy.number(json.opt("code")),f.result(0),f.result(1),f.result(2),AttendanceTracePolicy.enumCode(fail),presence(json,"device_id"),presence(json,"risk_info"),match);
    }
    private static Object lookup(JSONObject object,String... keys){for(String k:keys)if(object.has(k)&&!object.isNull(k))return object.opt(k);return null;}
    private static String presence(JSONObject object,String key){return AttendanceTracePolicy.flag(object.has(key)&&!object.isNull(key));}
    private static final class Flags {
        final String[] values={"MISSING","MISSING","MISSING"};int visited;boolean limited;
        void collect(int index,Object value){String next=AttendanceTracePolicy.flag(value);if("MISSING".equals(values[index]))values[index]=next;else if(!values[index].equals(next))values[index]="CONFLICT";}
        void walk(Object value,int depth) {
            if(depth>8||++visited>512){limited=true;return;}
            if(value instanceof JSONObject){JSONObject j=(JSONObject)value;java.util.Iterator<String> keys=j.keys();while(keys.hasNext()){
                if(++visited>512){limited=true;return;}String k=keys.next();Object child=j.opt(k);
                if("check_buddy_punch".equals(k)||"checkBuddyPunch".equals(k))collect(0,child);
                if("need_risk_info".equals(k)||"needRiskInfo".equals(k))collect(1,child);
                if("is_clock_in_succeed".equals(k)||"isClockInSucceed".equals(k))collect(2,child);
                if(child instanceof JSONObject||child instanceof JSONArray)walk(child,depth+1);
            }}else if(value instanceof JSONArray){JSONArray a=(JSONArray)value;for(int i=0;i<a.length();i++){if(visited>512){limited=true;return;}walk(a.opt(i),depth+1);}}
        }
        String result(int index){return limited?"LIMIT":values[index];}
    }
    void append(Bundle b){b.putInt("attendanceTraceVersion",1);b.putInt("attendanceTraceHooks",hooks.get());b.putLong("attendanceTraceErrors",errors.get());b.putLong("attendanceTraceEvents",buffer.count());b.putString("attendanceTraceLastError",lastError);b.putString("attendanceTraceLog",buffer.export());}
}
