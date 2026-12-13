package dev.pengdeng.locationlab;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;
import org.json.*;
public final class AttendanceApmTest {
    static int checks;
    static void check(boolean v,String message){checks++;if(!v)throw new AssertionError(message);}
    static JSONObject apm(String event,long at,String trace,JSONObject biz){
        biz.put("biz_trace_id",trace);
        return new JSONObject().put("timestamp",at).put("log_type","service_monitor").put("session_id","s")
            .put("_debug_self",new JSONObject().put("_debug_uuid",event+at))
            .put("value",new JSONObject().put("monitor_message",event).put("biz_data",biz).put("tenant_id","t").put("user_id","u").put("app_id","a").put("app_version","7.21.0"));
    }
    static JSONObject card(int type,String text){return new JSONObject().put("day",20261212).put("clock_in_type",type).put("clock_in_no",0).put("status",2).put("clock_in_time_description",text);}
    static JSONObject task(){return new JSONObject().put("tenant_id","masked").put("user_id","masked").put("attend_cards",new JSONObject().put("20261212",new JSONArray().put(card(1,"已打卡 13:31")).put(card(2,"已打卡 21:47"))));}
    static JSONObject batch(JSONObject... records){return new JSONObject().put("list",new JSONArray().put(new JSONObject().put("data",new JSONArray(records))));}
    static byte[] framed(JSONObject... records)throws Exception {ByteArrayOutputStream b=new ByteArrayOutputStream();for(JSONObject r:records){b.write(new byte[]{0,9,34,1,0});JSONObject copy=new JSONObject(r.toString());Object timestamp=copy.remove("timestamp");String encoded="{\"timestamp\":"+timestamp+","+copy.toString().substring(1);b.write(encoded.getBytes(StandardCharsets.UTF_8));}return b.toByteArray();}
    static void add(LocalRiskLogReader r,byte[] bytes,String scope)throws Exception {r.addText(new ByteArrayInputStream(bytes),scope);}
    static void zipped(LocalRiskLogReader r,String name,byte[] bytes)throws Exception {ByteArrayOutputStream b=new ByteArrayOutputStream();try(ZipOutputStream z=new ZipOutputStream(b)){z.putNextEntry(new ZipEntry(name));z.write(bytes);z.closeEntry();}r.add(new ByteArrayInputStream(b.toByteArray()),true);}
    static JSONObject payload(LocalRiskLogReader r)throws Exception{return new JSONObject(AttendancePayload.encode(r.analyze()));}
    public static void main(String[] args)throws Exception {
        JSONObject begin=apm("server_clockin_build_params",100,"on",new JSONObject().put("day",20261212).put("detail",new JSONObject().put("clock_in_type",1).put("clock_in_no",0)));
        JSONObject success=apm("server_clockin_success",110,"on",new JSONObject().put("failCount",0));
        JSONObject show=apm("show_success_card",112,"on",new JSONObject());
        LocalRiskLogReader r=new LocalRiskLogReader();
        zipped(r,"files/apm6/log/a.log",batch(begin,success,show).toString().getBytes(StandardCharsets.UTF_8));
        check(r.analyze().records==3,"APM batch recognized");check(r.analyze().attendance.size()==1,"one trace is one flow");
        check(r.analyze().attendance.get(0).outcome.equals("SUCCESS"),"server node proves logged success");
        add(r,framed(apm("get_user_task_success",200,"query",new JSONObject().put("task",task()))),"internal/apm6/flush|file=b.log");
        JSONObject p=payload(r);check(p.getInt("total")==2,"up/down clock_no=0 don't collide");
        int queries=0;for(int i=0;i<p.getJSONArray("rows").length();i++){JSONObject row=p.getJSONArray("rows").getJSONObject(i);
            if(row.getString("evidence").equals("FLOW_AND_QUERY")){queries++;check(row.getString("clockText").equals("已打卡 13:31"),"later query confirms flow");}
            if(row.optInt("clockType")==2){check(row.getBoolean("processMissing"),"off record lacks flow");check(AttendancePayload.title(row).equals("已打卡，过程日志不完整"),"missing flow not pending result");}}
        check(queries==1,"one matching query");check(p.toString().contains("NONEED"),"known card enum explained");
        // New update flow must never inherit old query's 21:47 as its final saved timestamp.
        JSONObject update=apm("server_clockin_build_params",300,"update",new JSONObject().put("day",20261212).put("detail",new JSONObject().put("clock_in_type",2).put("clock_in_no",0).put("is_update",true)));
        add(r,framed(update,apm("server_clockin_success",310,"update",new JSONObject().put("failCount",0)),apm("show_success_card",312,"update",new JSONObject())),"internal/apm6/flush|file=c.log");
        p=payload(r);JSONObject row=p.getJSONArray("rows").getJSONObject(0);check(row.getBoolean("updated"),"update recognized");check(row.getString("clockText").isEmpty(),"no inferred 22:31 or stale 21:47");check(AttendancePayload.title(row).contains("保存时间待查询"),"flow/time distinguished");
        // A later query attaches to the latest update rather than overwriting the original snapshot.
        JSONObject later=task();later.getJSONObject("attend_cards").getJSONArray("20261212").getJSONObject(1).put("clock_in_time_description","已打卡 22:31");
        add(r,framed(apm("get_user_task_success",400,"q2",new JSONObject().put("task",later))),"internal/apm6/flush");
        p=payload(r);row=p.getJSONArray("rows").getJSONObject(0);check(row.getString("clockText").equals("已打卡 22:31"),"update final query");check(row.getString("evidence").equals("FLOW_AND_QUERY"),"both evidence types");
        r=new LocalRiskLogReader();add(r,framed(success),"x");add(r,framed(success),"y");check(r.analyze().duplicates==1,"duplicate files not duplicate events");
        r=new LocalRiskLogReader();add(r,new byte[]{0,1,123,34,116,105,109,101,115,116,97,109,112,34,58,49},"x");check(r.analyze().malformed>0,"truncated binary candidate reported");
        r=new LocalRiskLogReader();JSONObject bad=apm("get_user_task_success",500,"q",new JSONObject().put("task",new JSONObject().put("attend_cards",new JSONObject().put("20261212",new JSONArray().put(card(1,"未打卡"))))));
        add(r,framed(bad),"x");check(r.analyze().attendance.isEmpty(),"NONEED alone never proves success");
        check(AttendanceTimeline.cardStatus(99).contains("未知"),"unknown enum not guessed");
        check(FeishuLogPaths.internal(0)[1].equals("/data/data/com.ss.android.lark/files/apm6"),"user0 alias included");
        check(!java.util.Arrays.toString(FeishuLogPaths.internal(10)).contains("/data/data/"),"other users never read user0");
        ByteArrayOutputStream wire=new ByteArrayOutputStream();DataOutputStream framedOut=new DataOutputStream(wire);
        framedOut.writeInt(RootLogProtocol.MAGIC);framedOut.writeByte(2);framedOut.writeUTF("external");framedOut.writeBoolean(false);
        byte[] apm=framed(success);framedOut.writeByte(1);framedOut.writeUTF("internal/apm6/flush/a.log");framedOut.writeInt(apm.length);framedOut.write(apm);framedOut.writeByte(0);
        LocalRiskLogReader.Analysis root=RootLogProtocol.read(new ByteArrayInputStream(wire.toByteArray()));
        check(root.records==1,"root .log decoded");check(root.coverage.getJSONObject("sources").optString("external").contains("无权限"),"missing source visible");
        r=new LocalRiskLogReader();add(r,"{\"timestamp\":1,\"event\":\"punch_success\",\"data\":{}}garbage".getBytes(StandardCharsets.UTF_8),"x");check(r.analyze().malformed>0&&r.analyze().records==0,"trailing data rejected");
        for(int code:new int[]{3,6,99}){
            r=new LocalRiskLogReader();JSONObject state=task();JSONObject c=state.getJSONObject("attend_cards").getJSONArray("20261212").getJSONObject(0);c.put("status",code);if(code==6)c.put("clock_in_time_description","未打卡");
            add(r,framed(apm("get_user_task_success",600+code,"",new JSONObject().put("task",state))),"state");
            p=payload(r);JSONObject on=null;for(int i=0;i<p.getJSONArray("rows").length();i++)if(p.getJSONArray("rows").getJSONObject(i).optInt("clockType")==1)on=p.getJSONArray("rows").getJSONObject(i);
            check(on!=null,"query without trace still parsed");check(!on.optString("outcome").equals("FAIL"),"attendance state is not submit failure");
            if(code==3)check(on.optString("status").equals("ISSUE"),"late is separate attendance issue");
            if(code==6)check(AttendancePayload.title(on).contains("非提交失败"),"lack distinct from submit failure");
            if(code==99)check(on.optString("status").equals("PENDING"),"unknown state never green");
        }
        for(String file:args){r=new LocalRiskLogReader();try(InputStream in=new FileInputStream(file)){r.add(in,true);}p=payload(r);
            check(r.analyze().malformed==0,"real fixture parsed");check(r.analyze().attendance.size()>0,"real attendance recovered");
            if(file.endsWith("attendance_minimal_logs.zip")){check(r.analyze().records==1531,"all1531APM records");check(p.getInt("total")==4,"four real evidence records");check(p.getInt("issue")==0,"NONEED is not risk");}
            if(file.endsWith("mjolnir_logs_cn(1).zip"))check(r.analyze().records==283,"all283legacy records");
            System.out.println("Fixture "+new File(file).getName()+": files="+r.analyze().files+" events="+r.analyze().records+" records="+p.getInt("total"));
            for(int i=0;i<p.getJSONArray("rows").length();i++){row=p.getJSONArray("rows").getJSONObject(i);System.out.println(row.optString("day")+" type="+row.optInt("clockType")+" "+row.optString("clockText")+" "+AttendancePayload.title(row));}
            check(!p.toString().contains("risk_check_token"),"no token exported");
        }
        System.out.println("AttendanceApmTest: "+checks+" checks passed");
    }
}
