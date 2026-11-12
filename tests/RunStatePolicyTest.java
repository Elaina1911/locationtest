import dev.pengdeng.locationlab.RunStatePolicy;
public final class RunStatePolicyTest {
    private static int count;
    private static void check(String expected,boolean fresh,int version,boolean requested,boolean lease,String wanted,String applied,String state,String processed){count++;String actual=RunStatePolicy.location(fresh,version,requested,lease,wanted,applied,state,processed);if(!expected.equals(actual))throw new AssertionError(expected+" != "+actual);}
    public static void main(String[] args){
        check("DISCONNECTED",false,12,true,true,"new","new","ARMED","new");
        check("UPGRADE",true,11,true,true,"new","new","ARMED","new");
        check("STARTING",true,12,true,true,"new","old","ARMED","old");
        check("RUNNING",true,12,true,true,"new","new","ARMED","old");
        check("PROCESSED",true,12,true,true,"new","new","ARMED","new");
        check("STOPPING",true,12,false,false,"stop","old","ARMED","old");
        check("STOPPING",true,12,false,false,"stop","old","OBSERVE","old");
        check("STOPPING",true,12,false,false,"stop","stop","ARMED","old");
        check("STOPPED",true,12,false,false,"stop","stop","OBSERVE","old");
        check("EXPIRED",true,12,true,false,"new","new","OBSERVE","new");
        check("STOPPING",true,12,true,false,"new","new","ARMED","new");
        check("FAULT",true,12,true,true,"new","new","FAULT","new");
        check("RUNNING",true,12,true,true,"","","ARMED","");
        check("STARTING",true,12,true,true,"new",null,"ARMED","new");
        count++;if(!RunStatePolicy.appStopPending(true,0))throw new AssertionError("active app blocks premature stop confirmation");
        count++;if(!RunStatePolicy.appStopPending(true,5999))throw new AssertionError("app configuration TTL");
        count++;if(RunStatePolicy.appStopPending(true,6000))throw new AssertionError("expired app configuration no longer blocks");
        count++;if(RunStatePolicy.appStopPending(false,0))throw new AssertionError("inactive app does not block");
        count++;if(RunStatePolicy.appStopPending(true,-1))throw new AssertionError("invalid heartbeat ignored");
        System.out.println("RunStatePolicy: "+count+" checks passed (exact command acknowledgements)");
    }
}
