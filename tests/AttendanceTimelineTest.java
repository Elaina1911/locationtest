package dev.pengdeng.locationlab;

import java.io.ByteArrayInputStream;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

public final class AttendanceTimelineTest {
    private static int checks;
    private static void check(boolean value){checks++;if(!value)throw new AssertionError("check "+checks);}
    private static JSONObject event(String event,JSONObject data){return new JSONObject().put("event",event).put("data",data);}
    private static JSONObject start(String user){return event("punch_start",new JSONObject().put("task",new JSONObject().put("tenant_id","real-tenant").put("user_id",user)));}
    private static JSONObject end(String event){return event(event,new JSONObject().put("punchContext",new JSONObject().put("nodeKey","server_clock_in").put("serverApiCode",20006)));}
    private static JSONObject risk(int result,int reason){return event("request_success",new JSONObject().put("apiName","clockIn").put("data",new JSONObject().put("risk_check_result",new JSONObject().put("check_result",result).put("fail_reason",reason))));}
    public static void main(String[] args)throws Exception{
        AttendanceTimeline t=new AttendanceTimeline();t.accept("session-a",1,start("real-user"));
        check(t.records().size()==1);check(t.records().get(0).status().equals("PENDING"));
        t.accept("session-b",2,start("other-user"));t.accept("session-a",3,risk(2,4));t.accept("session-b",4,end("punch_success"));t.accept("session-a",5,end("punch_fail"));
        check(t.records().size()==2);check(t.records().get(0).status().equals("ISSUE"));check(t.records().get(1).status().equals("NORMAL"));check(t.records().get(0).user.equals("real-user"));check(t.records().get(1).user.equals("other-user"));
        t=new AttendanceTimeline();t.accept("a",1,start("u"));t.accept("a",2,risk(2,4));t.accept("a",3,end("punch_success"));check(t.records().get(0).status().equals("ISSUE"));check(t.records().get(0).outcome.equals("SUCCESS"));
        t=new AttendanceTimeline();t.accept("a",1,start("u"));t.accept("a",2,risk(99,4));t.accept("a",3,end("punch_success"));check(t.records().get(0).status().equals("PENDING"));
        t=new AttendanceTimeline();t.accept("a",1,start("u"));t.accept("a",2,start("u"));t.accept("a",3,end("punch_success"));check(t.records().size()==2);check(t.records().get(1).status().equals("PENDING"));
        t=new AttendanceTimeline();t.accept("a",1,start("u"));t.accept("a",2,risk(0,0));t.accept("a",3,end("punch_success"));check(t.records().get(0).status().equals("NORMAL"));
        t=new AttendanceTimeline();t.accept("a",1,start("real-u"));
        JSONObject defaults=risk(2,4);defaults.getJSONObject("data").getJSONObject("data").put("user_task",new JSONObject().put("tenant_id","0").put("user_id","0"));
        t.accept("a",2,defaults);t.accept("a",3,end("punch_success"));check(t.records().size()==1);check(t.records().get(0).user.equals("real-u"));check(t.records().get(0).status().equals("ISSUE"));
        t=new AttendanceTimeline();t.accept("a",1,risk(2,4));check(t.records().get(0).status().equals("ISSUE"));check(t.records().get(0).outcome.equals("PENDING"));
        t=new AttendanceTimeline();t.accept("a",1,start("u1"));t.accept("a",2,start("u2"));t.accept("a",3,end("punch_success"));check(t.records().get(0).user.equals("u1"));check(t.records().get(1).user.equals("u2"));
        LocalRiskLogReader reader=new LocalRiskLogReader();String text=start("actual-user-id").put("timestamp",1).put("sessionId","s").put("logId","1").toString()+"_%line%_"+end("punch_success").put("timestamp",2).put("sessionId","s").put("logId","2").toString();
        reader.add(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)),false);
        JSONObject payload=new JSONObject(AttendancePayload.encode(reader.analyze()));check(payload.optInt("schema")==3);check(payload.optInt("normal")==1);
        JSONObject row=payload.getJSONArray("rows").getJSONObject(0);check(row.getString("user").equals("actual-user-id"));check(AttendancePayload.detail(row).contains("actual-user-id"));check(row.getString("status").equals("NORMAL"));
        reader=new LocalRiskLogReader();reader.add(new ByteArrayInputStream("not-json".getBytes(StandardCharsets.UTF_8)),false);payload=new JSONObject(AttendancePayload.encode(reader.analyze()));check(payload.getInt("total")==0);check(payload.getInt("malformed")==1);
        if(args.length==1){
            reader=new LocalRiskLogReader();try(FileInputStream in=new FileInputStream(args[0])){reader.add(in,true);}payload=new JSONObject(AttendancePayload.encode(reader.analyze()));
            System.out.println("Sample timeline: total="+payload.getInt("total")+", normal="+payload.getInt("normal")+", issue="+payload.getInt("issue")+", pending="+payload.getInt("pending"));
            check(payload.getInt("normal")==2);check(payload.getInt("issue")==9);check(payload.getInt("total")==11);check(payload.getInt("pending")==0);
            check(payload.toString().length()<=160000);check(!payload.toString().contains("risk_check_token"));
        }
        System.out.println("AttendanceTimelineTest: "+checks+" checks passed (evidence grouping, color states and payload; no device UI)");
    }
}

