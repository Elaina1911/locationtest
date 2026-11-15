import dev.pengdeng.locationlab.MiniappDeviceIdProxy;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class MiniappDeviceIdProxyTest {
    public interface Callback { void a(Object response); }
    public static final class Response { public String mDeviceId; Response(String id) { mDeviceId=id; } }
    public static final class Other { public String mDeviceId; Other(String id) { mDeviceId=id; } }
    public static final class WrongType { public int mDeviceId=1; }
    private static int checks;
    private static void check(boolean value) { checks++; if(!value)throw new AssertionError("check "+checks); }
    public static void main(String[] args) {
        String original="0".repeat(64), desired="aB".repeat(32);
        check(MiniappDeviceIdProxy.valid(desired));
        check(!MiniappDeviceIdProxy.valid(null));
        check(!MiniappDeviceIdProxy.valid("a".repeat(63)));
        check(!MiniappDeviceIdProxy.valid("a".repeat(65)));
        check(!MiniappDeviceIdProxy.valid("g".repeat(64)));
        check(!MiniappDeviceIdProxy.valid(" "+original));
        check(!MiniappDeviceIdProxy.valid(original+"\n"));
        AtomicInteger calls=new AtomicInteger(),writes=new AtomicInteger();
        AtomicReference<Object> delivered=new AtomicReference<>();
        AtomicReference<String> target=new AtomicReference<>(desired);
        Callback delegate=r->{calls.incrementAndGet();delivered.set(r);};
        Callback wrapped=(Callback)MiniappDeviceIdProxy.wrap(Callback.class,delegate,Response.class.getName(),target::get,writes::incrementAndGet);
        Response success=new Response(original);wrapped.a(success);
        check(success.mDeviceId.equals(desired));check(delivered.get()==success);check(calls.get()==1&&writes.get()==1);
        for(String invalid:new String[]{null,"","not-a-hash"}) {
            Response error=new Response(invalid);wrapped.a(error);check(error.mDeviceId==invalid);
        }
        check(writes.get()==1&&calls.get()==4);
        Other other=new Other(original);wrapped.a(other);check(other.mDeviceId.equals(original));
        wrapped.a(null);check(delivered.get()==null);
        target.set(null);Response off=new Response(original);wrapped.a(off);check(off.mDeviceId.equals(original));
        target.set("invalid");wrapped.a(off);check(off.mDeviceId.equals(original));
        target.set(desired);wrapped.a(off);check(off.mDeviceId.equals(desired));check(writes.get()==2);
        RuntimeException expected=new IllegalStateException("callback failure");
        Callback failing=(Callback)MiniappDeviceIdProxy.wrap(Callback.class,(Callback)r->{throw expected;},Response.class.getName(),target::get,()->{});
        try { failing.a(new Response(original));throw new AssertionError(); } catch(RuntimeException e) { check(e==expected); }
        Callback brokenConfig=(Callback)MiniappDeviceIdProxy.wrap(Callback.class,delegate,Response.class.getName(),()->{throw new IllegalStateException();},()->{});
        Response unchanged=new Response(original);brokenConfig.a(unchanged);check(unchanged.mDeviceId.equals(original));check(delivered.get()==unchanged);
        Callback wrongType=(Callback)MiniappDeviceIdProxy.wrap(Callback.class,delegate,WrongType.class.getName(),target::get,()->{});
        WrongType wt=new WrongType();wrongType.a(wt);check(wt.mDeviceId==1&&delivered.get()==wt);
        check(wrapped.equals(wrapped));check(!wrapped.equals(delegate));check(wrapped.hashCode()==System.identityHashCode(wrapped));
        check(!wrapped.toString().contains(desired));
        System.out.println("MiniappDeviceIdProxyTest: "+checks+" checks passed");
    }
}
