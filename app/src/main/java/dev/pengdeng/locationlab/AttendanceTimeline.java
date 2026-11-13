package dev.pengdeng.locationlab;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONObject;

/** Groups explicit start/end events within the same directory/session; never joins by time alone. */
final class AttendanceTimeline {
    static final class Record {
        long start,end;
        String outcome="PENDING",stage="",user="",tenant="",device="";
        Long code;
        boolean risk,unknown,overlap,conflict;
        final List<String> checks=new ArrayList<>();
        String status(){return risk||conflict||outcome.equals("FAIL")?"ISSUE":outcome.equals("SUCCESS")&&!unknown&&!overlap?"NORMAL":"PENDING";}
    }
    private final List<Record> records=new ArrayList<>();
    private final Map<String,Record> active=new HashMap<>();
    private final Map<String,String[]> identity=new HashMap<>();
    private static String str(JSONObject o,String key){Object v=o==null?null:o.opt(key);return v instanceof String&&((String)v).length()<=512?(String)v:"";}
    private static Long number(JSONObject o,String key){Object n=o==null?null:o.opt(key);if(!(n instanceof Number))return null;double d=((Number)n).doubleValue();return Double.isFinite(d)&&d==Math.rint(d)&&d>=0&&d<=9007199254740991L?((Number)n).longValue():null;}
    private Record make(String scope,long at){Record r=new Record();r.start=at;records.add(r);active.put(scope,r);return r;}
    void accept(String scope,long at,JSONObject json){
        JSONObject data=json.optJSONObject("data");if(data==null)return;
        String event=str(json,"event"),api=str(data,"apiName");
        JSONObject body=data.optJSONObject("data"),ctx=data.optJSONObject("punchContext");
        if(event.equals("request_success")&&api.equals("getUserInfo")){identity.remove(scope);active.remove(scope);}
        JSONObject task=data.optJSONObject("task");if(task==null&&ctx!=null)task=ctx.optJSONObject("task");
        if(event.equals("request_success")&&(api.equals("getUserTask")||api.equals("clockIn"))&&body!=null&&body.optJSONObject("user_task")!=null)task=body.optJSONObject("user_task");
        if(task!=null){String tenant=str(task,"tenant_id"),user=str(task,"user_id");
            if(tenant.isEmpty()||user.isEmpty()||tenant.equals("0")||user.equals("0")){
                // Risk responses use a zero-filled default user_task; it is not an account switch.
                if(!(event.equals("request_success")&&api.equals("clockIn")))identity.remove(scope);
            }
            else{
                String[] old=identity.get(scope);
                if(old!=null&&(!old[0].equals(tenant)||!old[1].equals(user)))active.remove(scope);
                identity.put(scope,new String[]{tenant,user});
            }
        }
        boolean submit=event.equals("request_start")&&body!=null&&body.has("day")&&body.optJSONObject("risk")!=null&&body.optJSONObject("detail")!=null;
        boolean start=event.equals("punch_start"),end=event.equals("punch_success")||event.equals("punch_fail");
        JSONObject risk=event.equals("request_success")&&api.equals("clockIn")&&body!=null?body.optJSONObject("risk_check_result"):null;
        Record r=active.get(scope);
        if(start){boolean overlap=r!=null;if(r!=null)r.overlap=true;r=make(scope,at);r.overlap=overlap;}
        else if(r==null&&(submit||end||risk!=null))r=make(scope,at);
        if(r==null)return;
        String[] who=identity.get(scope);if(who!=null){r.tenant=who[0];r.user=who[1];}
        if(submit){String a=str(body.optJSONObject("risk"),"device_id"),b=str(body.optJSONObject("detail"),"device_id");
            if(!a.isEmpty()&&!b.isEmpty()&&!a.equals(b))r.conflict=true;
            r.device=a.isEmpty()?b:a;
        }
        if(risk!=null){Long result=number(risk,"check_result"),reason=number(risk,"fail_reason");
            if(reason==null&&!risk.has("fail_reason"))reason=0L;
            if(result==null||reason==null||result>5||reason>5){r.unknown=true;if(r.checks.size()<20)r.checks.add("风险回包含未知或缺失枚举，待核对");}
            else {if(result!=0||reason!=0)r.risk=true;
                if(r.checks.size()<20)r.checks.add(LocalRiskPolicy.resultName(result.intValue())+"（"+result+"） · "+LocalRiskPolicy.reasonName(reason.intValue())+"（"+reason+"）");}
        }
        if(end){r.end=at;r.outcome=event.equals("punch_success")?"SUCCESS":"FAIL";
            r.stage=str(ctx,"nodeKey");r.code=number(ctx,"serverApiCode");
            JSONObject result=data.optJSONObject("result"),anti=result==null?null:result.optJSONObject("anti_cheating");
            String device=anti==null?"":str(anti.optJSONObject("data"),"device_id");
            if(!device.isEmpty()){if(!r.device.isEmpty()&&!device.equals(r.device))r.conflict=true;else r.device=device;}
            active.remove(scope);
        }
    }
    List<Record> records(){return java.util.Collections.unmodifiableList(records);}
}
