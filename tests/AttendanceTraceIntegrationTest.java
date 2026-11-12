package dev.pengdeng.locationlab;

import android.os.Bundle;
import java.lang.reflect.Method;
import com.bytedance.lark.pb.basic.v1.Command;
import com.bytedance.lark.pb.basic.v1.SendHttpRequest;
import com.squareup.wire.Message;
import com.larksuite.framework.callback.IGetDataCallback;
import com.larksuite.framework.callback.Entity.ErrorResult;
import com.ss.android.lark.sdk.SdkSender;
import com.ss.android.lark.appstrategy.clockin.state.SpeedClockInModel;
import com.ss.android.lark.appstrategy.clockin.entity.SpeedClockInConfigData;
import de.robv.android.xposed.XposedBridge;

public final class AttendanceTraceIntegrationTest {
    private static int checks;
    private static void check(boolean value){checks++;if(!value)throw new AssertionError("check "+checks);}
    private static String log(AttendanceTraceObserver o){Bundle b=new Bundle();o.append(b);return b.getString("attendanceTraceLog");}
    public static void main(String[] args)throws Throwable {
        String target="a".repeat(64),secret="not_to_export_auth_token";
        AttendanceTraceObserver o=new AttendanceTraceObserver(()->new MiniappDeviceIdProxy.Target(target,"setting-A"));
        o.installKnown(AttendanceTraceIntegrationTest.class.getClassLoader());
        Bundle initial=new Bundle();o.append(initial);check(initial.getInt("attendanceTraceHooks")==6);check(initial.getLong("attendanceTraceErrors")==0);
        Method send=SdkSender.class.getMethod("asynSendRequestNonWrap",Command.class,Message.Builder.class,IGetDataCallback.class,SdkSender.IParser.class);
        SpeedClockInModel.requestConfig$$inlined$sendHttpRequest$1 config=new SpeedClockInModel.requestConfig$$inlined$sendHttpRequest$1();
        SendHttpRequest.Builder b=new SendHttpRequest.Builder("https://example.test"+AttendanceTracePolicy.CONFIG_PATH+"?token="+secret,"{\"user_id\":\"1234567890\"}");
        String originalBody=b.json_body,originalUrl=b.url;
        XposedBridge.invoke(send,null,Command.SEND_HTTP,b,config,null);check(SdkSender.calls==1);check(SdkSender.lastBuilder==b&&SdkSender.lastCallback==config);check(b.json_body==originalBody&&b.url==originalUrl);
        String response="{\"code\":0,\"data\":{\"need_risk_info\":true,\"anti_cheat_punch_config\":{\"check_buddy_punch\":false},\"session\":\""+secret+"\"}}";
        Method success=config.getClass().getMethod("onSuccess",String.class);
        XposedBridge.invoke(success,config,response);check(config.calls==1&&config.last==response);
        String text=log(o);check(text.contains("req=1")&&text.contains("phase=REQUEST route=CONFIG"));check(text.contains("phase=RESPONSE route=CONFIG code=0 buddy=FALSE needRisk=TRUE"));check(text.contains("phase=DELIVERED route=CONFIG"));check(!text.contains(secret)&&!text.contains("1234567890"));
        SpeedClockInConfigData data=new SpeedClockInConfigData();data.value=false;
        Object returned=XposedBridge.invoke(SpeedClockInConfigData.class.getMethod("getNeedRiskInfo"),data);check(Boolean.FALSE.equals(returned));check(log(o).contains("phase=CONFIG_READ route=CONFIG code=UNKNOWN buddy=UNKNOWN needRisk=FALSE"));
        SpeedClockInModel.requestSpeedClockIn$$inlined$sendHttpRequest$1 punch=new SpeedClockInModel.requestSpeedClockIn$$inlined$sendHttpRequest$1();
        SendHttpRequest.Builder pb=new SendHttpRequest.Builder("https://example.test"+AttendanceTracePolicy.PUNCH_PATH,"{\"device_id\":\""+target+"\",\"risk_info\":{\"device_id\":\""+target+"\"},\"authorization\":\""+secret+"\"}");
        String punchBody=pb.json_body;XposedBridge.invoke(send,null,Command.SEND_HTTP,pb,punch,null);check(pb.json_body==punchBody);check(log(o).contains("device=TRUE risk=TRUE matchAtSend=TRUE"));check(!log(o).contains(target));
        String failed="{\"code\":0,\"data\":{\"is_clock_in_succeed\":false,\"clock_in_fail_code_name\":\"BUDDY_PUNCH\"}}";
        Method punchSuccess=punch.getClass().getMethod("onSuccess",String.class);XposedBridge.invoke(punchSuccess,punch,failed);check(punch.last==failed&&punch.calls==1);check(log(o).contains("succeed=FALSE fail=BUDDY_PUNCH"));
        RuntimeException original=new IllegalStateException(secret);punch.failure=original;
        try{XposedBridge.invoke(punchSuccess,punch,failed);throw new AssertionError();}catch(IllegalStateException e){check(e==original);}
        check(log(o).contains("phase=CALLBACK_THROW"));check(!log(o).contains(secret));punch.failure=null;
        XposedBridge.invoke(punchSuccess,punch,"{malformed");check(punch.last.equals("{malformed"));check(log(o).contains("phase=PARSE_ERROR"));
        XposedBridge.invoke(punchSuccess,punch,"{\"data\":{\"check_buddy_punch\":true,\"nested\":{\"checkBuddyPunch\":false}}}");check(log(o).contains("buddy=CONFLICT"));
        XposedBridge.invoke(punchSuccess,punch,"{\"data\":{\"check_buddy_punch\":\"true\"}}");check(log(o).contains("buddy=INVALID"));
        XposedBridge.invoke(punchSuccess,punch,"{\"data\":{\"check_buddy_punch\":null}}");check(log(o).contains("buddy=INVALID"));
        StringBuilder many=new StringBuilder("{\"data\":{");for(int i=0;i<550;i++){if(i>0)many.append(',');many.append('\"').append("key").append(i).append("\":0");}many.append("}}");
        XposedBridge.invoke(punchSuccess,punch,many.toString());check(log(o).contains("buddy=LIMIT needRisk=LIMIT succeed=LIMIT"));
        XposedBridge.invoke(punch.getClass().getMethod("onError",ErrorResult.class),punch,new ErrorResult(-3));check(log(o).contains("phase=ERROR route=PUNCH code=-3"));
        XposedBridge.invoke(punchSuccess,punch,"x".repeat(131073));check(punch.last.length()==131073);check(log(o).contains("phase=PARSE_ERROR"));
        String before=log(o);SendHttpRequest.Builder other=new SendHttpRequest.Builder("https://example.test/unrelated",secret);XposedBridge.invoke(send,null,Command.SEND_HTTP,other,punch,null);check(log(o).equals(before));
        SdkSender.failure=original;try{XposedBridge.invoke(send,null,Command.SEND_HTTP,pb,punch,null);throw new AssertionError();}catch(IllegalStateException e){check(e==original);}SdkSender.failure=null;
        check(log(o).contains("phase=SEND_THROW"));check(XposedBridge.hostMutations==0);check(AttendanceTracePolicy.cleanExport(log(o)).equals(log(o)));
        check(log(o).split("\n").length<=24);check(!log(o).contains(secret)&&!log(o).contains(target));
        System.out.println("AttendanceTraceIntegrationTest: "+checks+" checks passed (authored host fixtures; no ART or live account execution)");
    }
}
