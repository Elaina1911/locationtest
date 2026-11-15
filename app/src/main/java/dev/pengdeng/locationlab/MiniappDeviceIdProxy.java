package dev.pengdeng.locationlab;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.function.Supplier;
import java.util.function.Consumer;

/** Exact response delivery observer; diagnostics contain flags/revision, never raw IDs. */
public final class MiniappDeviceIdProxy {
    private MiniappDeviceIdProxy() {}
    public static boolean valid(String value) { return value != null && value.matches("[0-9a-fA-F]{64}"); }
    public static final class Target {
        public final String value,revision;
        public Target(String value,String revision){this.value=value;this.revision=revision==null?"":revision;}
    }
    public static final class Delivery {
        public final String revision,reason,error;
        public final boolean targetActive,rewritten,matchesTarget,forwarded;
        Delivery(Target target,String reason,String error,boolean rewritten,boolean matchesTarget,boolean forwarded) {
            this.revision=target==null?"":target.revision;this.targetActive=target!=null&&valid(target.value);
            this.reason=reason;this.error=error;this.rewritten=rewritten;this.matchesTarget=matchesTarget;this.forwarded=forwarded;
        }
    }
    public static Object wrap(Class<?> contract,Object delegate,String responseName,Supplier<String> target,Runnable rewritten) {
        return wrap(contract,delegate,responseName,target,rewritten,()->{},error->{});
    }
    public static Object wrap(Class<?> contract,Object delegate,String responseName,Supplier<String> target,
            Runnable rewritten,Runnable observed,Consumer<String> error) {
        return wrapObserved(contract,delegate,responseName,()->new Target(target.get(),""),event->{
            try{observed.run();}catch(RuntimeException ignored){}
            if(event.rewritten)try{rewritten.run();}catch(RuntimeException ignored){}
            if(!event.error.isEmpty())try{error.accept(event.error);}catch(RuntimeException ignored){}
        });
    }
    public static Object wrapObserved(Class<?> contract,Object delegate,String responseName,Supplier<Target> target,
            Consumer<Delivery> observer) {
        Method delivery=DeviceCompatibilityPolicy.deliveryMethod(contract);
        if(!contract.isInstance(delegate))throw new IllegalArgumentException("Unexpected callback contract");
        return Proxy.newProxyInstance(contract.getClassLoader(),new Class<?>[]{contract},(proxy,method,args)->{
            if(method.getDeclaringClass()==Object.class) {
                if("equals".equals(method.getName()))return proxy==args[0];
                if("hashCode".equals(method.getName()))return System.identityHashCode(proxy);
                if("toString".equals(method.getName()))return "LocationLab miniapp callback";
            }
            boolean candidate=delivery.equals(method)&&args!=null&&args.length==1&&args[0]!=null
                    &&responseName.equals(args[0].getClass().getName());
            if(!candidate) {
                try{return (delivery.equals(method)?delivery:method).invoke(delegate,args);}
                catch(InvocationTargetException original){throw original.getCause();}
            }
            Target selected=null;String reason="NO_ACTIVE_TARGET",error="";
            boolean rewritten=false,matches=false,forwarded=false;
            try {
                // Capture value and revision together before calling the host; live config can change during delivery.
                selected=target.get();
                if(selected!=null&&valid(selected.value)) {
                    Field field=args[0].getClass().getDeclaredField("mDeviceId");
                    if(field.getType()!=String.class)reason="RESPONSE_FIELD_MISMATCH";
                    else {
                        field.setAccessible(true);
                        if(valid((String)field.get(args[0]))) {
                            field.set(args[0],selected.value);rewritten=true;
                            matches=selected.value.equals(field.get(args[0]));reason=matches?"MATCHED_BEFORE_DELIVERY":"VALUE_MISMATCH";
                        }else reason="NO_VALID_ORIGINAL_ID";
                    }
                }
            }catch(ReflectiveOperationException|RuntimeException failure){reason="PROXY_ERROR";error=failure.getClass().getSimpleName();}
            try {
                Object result=delivery.invoke(delegate,args);forwarded=true;return result;
            }catch(InvocationTargetException original){
                reason="DELEGATE_ERROR";error=original.getCause().getClass().getSimpleName();throw original.getCause();
            }catch(ReflectiveOperationException failure){
                reason="DELIVERY_INVOKE_ERROR";error=failure.getClass().getSimpleName();throw failure;
            }finally {
                try{observer.accept(new Delivery(selected,reason,error,rewritten,matches,forwarded));}catch(RuntimeException ignored){}
            }
        });
    }
}
