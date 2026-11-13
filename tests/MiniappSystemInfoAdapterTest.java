package dev.pengdeng.locationlab;
import android.os.Bundle;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import de.robv.android.xposed.XposedBridge;
import com.larksuite.framework.lark.open.plugin.device.GetSystemInfoPlugin;
import com.larksuite.framework.lark.open.plugin.device.GetSystemInfoResponse;

public final class MiniappSystemInfoAdapterTest {
    static int checks;
    static void check(boolean value){checks++;if(!value)throw new AssertionError("check "+checks);}
    public static void main(String[] args)throws Throwable{
        Bundle config=new Bundle();config.putString("device_model","TARGET");config.putString("device_brand","BRAND");
        config.putString("os_version","15");config.putString("language","zh");config.putString("deviceRevision","r1");
        AtomicBoolean enabled=new AtomicBoolean(false);AtomicReference<String> applied=new AtomicReference<>("");
        MiniappSystemInfoAdapter adapter=new MiniappSystemInfoAdapter(()->config,c->enabled.get(),applied::set);
        check(adapter.attach(GetSystemInfoPlugin.class)==1);
        GetSystemInfoPlugin host=new GetSystemInfoPlugin();Method method=GetSystemInfoPlugin.class.getMethod("getSystemInfoSync");
        Object original=XposedBridge.invoke(method,host);check(original==host.cached);check(XposedBridge.hostMutations==0);
        enabled.set(true);GetSystemInfoResponse rewritten=(GetSystemInfoResponse)XposedBridge.invoke(method,host);
        check(rewritten!=host.cached);check(rewritten.model.equals("TARGET"));check(host.cached.model.equals("REAL_MODEL"));
        check(rewritten.safeArea==host.cached.safeArea);check(applied.get().equals("r1"));
        Bundle stats=new Bundle();adapter.append(stats);check(stats.getInt("systemLegacyHooks")==1);check(stats.getLong("systemLegacyReads")==2);
        check(stats.getLong("systemLegacyWrites")==1);check(stats.getBoolean("systemLegacyMatched"));check(stats.getString("systemLegacyRevision").equals("r1"));
        enabled.set(false);check(XposedBridge.invoke(method,host)==host.cached);check(host.cached.model.equals("REAL_MODEL"));
        RuntimeException failure=new RuntimeException("original");host.failure=failure;
        try{XposedBridge.invoke(method,host);throw new AssertionError();}catch(RuntimeException e){check(e==failure);}
        enabled.set(true);host.failure=null;config.putString("device_model","BAD\nMODEL");
        check(XposedBridge.invoke(method,host)==host.cached);stats=new Bundle();adapter.append(stats);check(!stats.getBoolean("systemLegacyMatched"));
        config.putString("device_model","TARGET2");config.putString("deviceRevision","r2");
        Class<?> open=com.ss.android.lark.openplatform.openapi.api.plugin.infra.GetSystemInfoPlugin.class;
        check(adapter.attach(open)==1);Object openHost=open.newInstance(),request=new Object();
        Object result=XposedBridge.invoke(open.getMethod("getSystemInfoSyncHandlerAsync",Object.class),openHost,request);
        check(open.getField("lastRequest").get(openHost)==request);check(result.getClass().getField("model").get(result).equals("TARGET2"));
        stats=new Bundle();adapter.append(stats);check(stats.getInt("systemOpenHooks")==1);check(stats.getLong("systemOpenReads")==1);
        check(stats.getBoolean("systemOpenMatched"));check(stats.getString("systemOpenRevision").equals("r2"));check(stats.getLong("systemOpenErrors")==0);
        System.out.println("MiniappSystemInfoAdapterTest: "+checks+" checks passed (authored fixtures, not ART)");
    }
}
