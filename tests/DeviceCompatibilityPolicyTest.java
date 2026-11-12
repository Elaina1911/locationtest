import dev.pengdeng.locationlab.DeviceCompatibilityPolicy;
import dev.pengdeng.locationlab.MiniappDeviceIdProxy;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class DeviceCompatibilityPolicyTest {
    public interface Renamed { void deliver(Object value); }
    public interface Wrong { void deliver(String value); }
    public interface Multiple { void one(Object value); void two(Object value); }
    public static class Callback {
        Renamed renamedField;
        public void onSuccess(String value) {}
    }
    public static class Ambiguous {
        Renamed first,second;
        public void onSuccess(String value) {}
    }
    public static class NotCallback { Renamed field; }
    public static class WrongCallback { Wrong field; public void onSuccess(String value) {} }
    public static class LarkApiGetDeviceIdCtrlResponse { public String mDeviceId; }
    public static class Bad {
        public static class LarkApiGetDeviceIdCtrlResponse { public int mDeviceId; }
    }
    public static class Constant {
        public static class LarkApiGetDeviceIdCtrlResponse { public final String mDeviceId=""; }
    }
    private static int n;
    private static void check(boolean b){n++;if(!b)throw new AssertionError("check "+n);}
    private static void rejects(Runnable action){try{action.run();throw new AssertionError("accepted invalid structure");}catch(IllegalArgumentException expected){n++;}}
    public static void main(String[] args) throws Exception {
        check(DeviceCompatibilityPolicy.metadata("8.5.4",8050450));
        check(!DeviceCompatibilityPolicy.metadata("8.6.9",8060950));
        check(!DeviceCompatibilityPolicy.metadata("8.5.4",1));
        check(DeviceCompatibilityPolicy.metadataEligible("8.6.9",8060950));
        check(DeviceCompatibilityPolicy.metadataEligible("8.5.4",8050450));
        check(!DeviceCompatibilityPolicy.metadataEligible("8.6.9",8060951));
        check(!DeviceCompatibilityPolicy.metadataEligible("8.6.8",8060850));
        check(DeviceCompatibilityPolicy.idEligible("8.6.9",8060950));
        check(!DeviceCompatibilityPolicy.idEligible("8.6.9",0));
        check(!DeviceCompatibilityPolicy.idEligible("8.7.0",8070050));
        check(DeviceCompatibilityPolicy.idMode("8.6.9",8060950).equals("RUNTIME_STRUCTURE_ONLY"));
        check(DeviceCompatibilityPolicy.idMode("8.5.4",8050450).equals("STATIC_CHECKED"));
        check(DeviceCompatibilityPolicy.idMode("8.6.8",8060850).equals("UNSUPPORTED"));
        check(DeviceCompatibilityPolicy.deliveryMethod(Renamed.class).getName().equals("deliver"));
        rejects(()->DeviceCompatibilityPolicy.deliveryMethod(Wrong.class));
        rejects(()->DeviceCompatibilityPolicy.deliveryMethod(Multiple.class));
        rejects(()->DeviceCompatibilityPolicy.deliveryMethod(Callback.class));
        check(DeviceCompatibilityPolicy.callbackField(Callback.class).getName().equals("renamedField"));
        rejects(()->DeviceCompatibilityPolicy.callbackField(Ambiguous.class));
        rejects(()->DeviceCompatibilityPolicy.callbackField(NotCallback.class));
        rejects(()->DeviceCompatibilityPolicy.callbackField(WrongCallback.class));
        DeviceCompatibilityPolicy.response(LarkApiGetDeviceIdCtrlResponse.class);n++;
        rejects(()->{try{DeviceCompatibilityPolicy.response(Bad.LarkApiGetDeviceIdCtrlResponse.class);}catch(NoSuchFieldException e){throw new AssertionError(e);}});
        rejects(()->{try{DeviceCompatibilityPolicy.response(Constant.LarkApiGetDeviceIdCtrlResponse.class);}catch(NoSuchFieldException e){throw new AssertionError(e);}});
        AtomicReference<Object> delivered=new AtomicReference<>();AtomicInteger calls=new AtomicInteger(),writes=new AtomicInteger(),errors=new AtomicInteger();
        Renamed delegate=delivered::set;
        Renamed proxy=(Renamed)MiniappDeviceIdProxy.wrap(Renamed.class,delegate,LarkApiGetDeviceIdCtrlResponse.class.getName(),()->"a".repeat(64),writes::incrementAndGet,calls::incrementAndGet,e->errors.incrementAndGet());
        LarkApiGetDeviceIdCtrlResponse response=new LarkApiGetDeviceIdCtrlResponse();response.mDeviceId="0".repeat(64);proxy.deliver(response);
        check(response.mDeviceId.equals("a".repeat(64)));check(delivered.get()==response);check(calls.get()==1&&writes.get()==1&&errors.get()==0);
        Renamed badConfig=(Renamed)MiniappDeviceIdProxy.wrap(Renamed.class,delegate,LarkApiGetDeviceIdCtrlResponse.class.getName(),()->{throw new IllegalStateException();},()->{},calls::incrementAndGet,e->errors.incrementAndGet());
        LarkApiGetDeviceIdCtrlResponse original=new LarkApiGetDeviceIdCtrlResponse();original.mDeviceId="0".repeat(64);badConfig.deliver(original);
        check(original.mDeviceId.equals("0".repeat(64)));check(delivered.get()==original);check(errors.get()==1&&calls.get()==2);
        System.out.println("DeviceCompatibilityPolicyTest: "+n+" checks passed (authored structures; no 8.6.9 APK or device execution)");
    }
}

