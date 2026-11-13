package dev.pengdeng.locationlab;

import android.os.Bundle;
import android.os.SystemClock;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/** Feishu-scoped terminal getters shared by the verified sync and async system-info handlers. */
final class MiniappSystemInfoAdapter {
    private final Supplier<Bundle> config;
    private final Predicate<Bundle> active;
    private final Consumer<String> applied;
    private final AtomicIntegerArray hooks=new AtomicIntegerArray(2);
    private final AtomicLongArray reads=new AtomicLongArray(2),writes=new AtomicLongArray(2),errors=new AtomicLongArray(2);
    private final Sample[] samples=new Sample[2];
    private static final class Sample{
        final long at;final String revision;final boolean matched;
        Sample(long at,String revision,boolean matched){this.at=at;this.revision=revision;this.matched=matched;}
    }
    MiniappSystemInfoAdapter(Supplier<Bundle> config,Predicate<Bundle> active,Consumer<String> applied){this.config=config;this.active=active;this.applied=applied;}
    int attach(Class<?> type){
        int count=0;
        for(Method method:type.getDeclaredMethods()){
            final int route=MiniappSystemInfoPolicy.route(method);if(route<0)continue;
            XposedBridge.hookMethod(method,new XC_MethodHook(){
                @Override protected void afterHookedMethod(MethodHookParam p){
                    reads.incrementAndGet(route);
                    if(p.hasThrowable())return;
                    Bundle c=config.get();if(!active.test(c))return;
                    try{
                        MiniappSystemInfoPolicy.Values values=new MiniappSystemInfoPolicy.Values(c.getString("device_model"),c.getString("device_brand"),c.getString("os_version"),c.getString("language"));
                        Object before=p.getResult(),after=MiniappSystemInfoPolicy.copy(before,values);
                        boolean match=MiniappSystemInfoPolicy.matches(after,values);
                        if(after!=before){p.setResult(after);writes.incrementAndGet(route);}
                        String revision=c.getString("deviceRevision","");
                        synchronized(samples){samples[route]=new Sample(SystemClock.elapsedRealtime(),revision,match);}
                        if(match)applied.accept(revision);
                    }catch(Throwable error){errors.incrementAndGet(route);}
                }
            });hooks.incrementAndGet(route);count++;
        }
        return count;
    }
    void append(Bundle out){
        for(int i=0;i<2;i++){
            String prefix=i==0?"systemLegacy":"systemOpen";
            out.putInt(prefix+"Hooks",hooks.get(i));out.putLong(prefix+"Reads",reads.get(i));
            out.putLong(prefix+"Writes",writes.get(i));out.putLong(prefix+"Errors",errors.get(i));
            Sample s;synchronized(samples){s=samples[i];}
            if(s!=null){out.putLong(prefix+"At",s.at);out.putString(prefix+"Revision",s.revision);out.putBoolean(prefix+"Matched",s.matched);}
        }
    }
}
