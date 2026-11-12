import dev.pengdeng.locationlab.MiniappDeviceIdProxy;
import dev.pengdeng.locationlab.ConnectionCheckPolicy;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;

public final class DeliveryObservationTest {
    public interface Callback{void send(Object response);}
    public static class Response{public String mDeviceId;Response(String id){mDeviceId=id;}}
    public static class Missing{}
    private static int n;
    private static void check(boolean b){n++;if(!b)throw new AssertionError("check "+n);}
    public static void main(String[] args){
        String original="0".repeat(64),expected="a".repeat(64);
        AtomicReference<MiniappDeviceIdProxy.Target> target=new AtomicReference<>(new MiniappDeviceIdProxy.Target(expected,"rev-A"));
        AtomicReference<MiniappDeviceIdProxy.Delivery> observed=new AtomicReference<>();
        AtomicInteger calls=new AtomicInteger();
        Callback delegate=r->{calls.incrementAndGet();check(((Response)r).mDeviceId.equals(expected));};
        Callback proxy=(Callback)MiniappDeviceIdProxy.wrapObserved(Callback.class,delegate,Response.class.getName(),target::get,observed::set);
        proxy.send(new Response(original));MiniappDeviceIdProxy.Delivery event=observed.get();
        check(calls.get()==1);check(event.rewritten&&event.matchesTarget&&event.forwarded&&event.targetActive);
        check(event.revision.equals("rev-A"));check(event.error.isEmpty());
        Callback configChanges=r->target.set(new MiniappDeviceIdProxy.Target("b".repeat(64),"rev-B"));
        Callback race=(Callback)MiniappDeviceIdProxy.wrapObserved(Callback.class,configChanges,Response.class.getName(),target::get,observed::set);
        race.send(new Response(original));event=observed.get();check(event.revision.equals("rev-A"));
        check(ConnectionCheckPolicy.miniapp(true,true,"rev-B","rev-B",true,event.revision,event.targetActive,event.matchesTarget,event.forwarded).equals("WAIT_CURRENT_RESPONSE"));
        RuntimeException failure=new IllegalStateException("sensitive error details");
        Callback failing=(Callback)MiniappDeviceIdProxy.wrapObserved(Callback.class,(Callback)r->{throw failure;},Response.class.getName(),target::get,observed::set);
        try{failing.send(new Response(original));throw new AssertionError();}catch(RuntimeException e){check(e==failure);}
        event=observed.get();check(event.matchesTarget&&!event.forwarded);check(event.reason.equals("DELEGATE_ERROR"));
        check(event.error.equals("IllegalStateException")&&!event.error.contains("sensitive"));
        check(ConnectionCheckPolicy.miniapp(true,true,"rev-B","rev-B",true,event.revision,event.targetActive,event.matchesTarget,event.forwarded).equals("DELIVERY_FAILED"));
        AtomicReference<Object> forwarded=new AtomicReference<>();
        target.set(new MiniappDeviceIdProxy.Target(null,"rev-C"));
        Callback off=(Callback)MiniappDeviceIdProxy.wrapObserved(Callback.class,(Callback)forwarded::set,Response.class.getName(),target::get,observed::set);
        Response unchanged=new Response(original);off.send(unchanged);event=observed.get();
        check(unchanged.mDeviceId.equals(original)&&forwarded.get()==unchanged);check(!event.targetActive&&event.forwarded&&!event.matchesTarget);
        check(event.reason.equals("NO_ACTIVE_TARGET"));
        target.set(new MiniappDeviceIdProxy.Target(expected,"rev-D"));
        Response invalid=new Response("");off.send(invalid);event=observed.get();check(invalid.mDeviceId.isEmpty());check(event.reason.equals("NO_VALID_ORIGINAL_ID")&&event.forwarded);
        Callback missing=(Callback)MiniappDeviceIdProxy.wrapObserved(Callback.class,(Callback)forwarded::set,Missing.class.getName(),target::get,observed::set);
        Missing object=new Missing();missing.send(object);event=observed.get();check(forwarded.get()==object);check(event.reason.equals("PROXY_ERROR")&&event.error.equals("NoSuchFieldException"));
        Callback badObserver=(Callback)MiniappDeviceIdProxy.wrapObserved(Callback.class,(Callback)forwarded::set,Response.class.getName(),target::get,d->{throw new IllegalStateException();});
        Response delivered=new Response(original);badObserver.send(delivered);check(forwarded.get()==delivered&&delivered.mDeviceId.equals(expected));
        observed.set(null);off.send(object);check(observed.get()==null&&forwarded.get()==object);
        check(ConnectionCheckPolicy.miniapp(false,true,"r","r",true,"r",true,true,true).equals("SWITCH_OFF"));
        check(ConnectionCheckPolicy.miniapp(true,false,"r","r",true,"r",true,true,true).equals("STALE_PROCESS"));
        check(ConnectionCheckPolicy.miniapp(true,true,"r","old",true,"r",true,true,true).equals("WAIT_CONFIG"));
        check(ConnectionCheckPolicy.miniapp(true,true,"r","r",false,"r",true,true,true).equals("WAIT_CURRENT_RESPONSE"));
        check(ConnectionCheckPolicy.miniapp(true,true,"r","r",true,"r",false,true,true).equals("INACTIVE_AT_RESPONSE"));
        check(ConnectionCheckPolicy.miniapp(true,true,"r","r",true,"r",true,false,true).equals("RESPONSE_NOT_MATCHED"));
        check(ConnectionCheckPolicy.miniapp(true,true,"r","r",true,"r",true,true,true).equals("MATCHED_AND_FORWARDED"));
        check(ConnectionCheckPolicy.locationLease(false,1000,1000,10000,900,900,2000,2000).equals("SWITCH_OFF"));
        check(ConnectionCheckPolicy.locationLease(true,1000,1000,0,900,900,2000,2000).equals("DURATION_INVALID"));
        check(ConnectionCheckPolicy.locationLease(true,1000,1000,10000,1500,1500,2000,2000).equals("RESTART_REENABLE_REQUIRED"));
        check(ConnectionCheckPolicy.locationLease(true,1000,1000,10000,900,900,999,2000).equals("CLOCK_INVALID"));
        check(ConnectionCheckPolicy.locationLease(true,1000,1000,10000,900,900,11000,11000).equals("LEASE_EXPIRED"));
        check(ConnectionCheckPolicy.locationLease(true,1000,1000,10000,900,900,8000,2000).equals("CLOCK_CHANGED"));
        check(ConnectionCheckPolicy.locationLease(true,1000,1000,10000,900,900,2000,2000).equals("VALID"));
        System.out.println("DeliveryObservationTest: "+n+" checks passed (callback completion and diagnostic policy; no business request execution)");
    }
}
