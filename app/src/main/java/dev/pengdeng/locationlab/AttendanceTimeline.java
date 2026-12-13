package dev.pengdeng.locationlab;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONObject;
import org.json.JSONArray;

/** Groups explicit start/end events within the same directory/session; never joins by time alone. */
final class AttendanceTimeline {
    static final class Record {
        long start,end;
        String outcome="PENDING",stage="",user="",tenant="",device="";
        String day="",clockText="",evidence="",source="",version="";
        int clockType,clockNo,attendanceCode=-1;long observedAt;boolean processMissing,updated,attendanceIssue;
        final List<String> observations=new ArrayList<>();
        Long code;
        boolean risk,unknown,overlap,conflict;
        final List<String> checks=new ArrayList<>();
        String status(){return risk||conflict||attendanceIssue||outcome.equals("FAIL")?"ISSUE":outcome.equals("SUCCESS")&&!unknown&&!overlap?"NORMAL":"PENDING";}
    }
    private final List<Record> records=new ArrayList<>();
    private final Map<String,Record> active=new HashMap<>();
    private final Map<String,String[]> identity=new HashMap<>();
    private final Map<String,Record> apm=new HashMap<>();
    private final Map<String,Record> cardIndex=new HashMap<>();
    private static String str(JSONObject o,String key){Object v=o==null?null:o.opt(key);return v instanceof String&&((String)v).length()<=512?(String)v:"";}
    private static Long number(JSONObject o,String key){Object n=o==null?null:o.opt(key);if(!(n instanceof Number))return null;double d=((Number)n).doubleValue();return Double.isFinite(d)&&d==Math.rint(d)&&d>=0&&d<=9007199254740991L?((Number)n).longValue():null;}
    private Record make(String scope,long at){Record r=new Record();r.start=at;records.add(r);active.put(scope,r);return r;}
    void accept(String scope,long at,JSONObject json){
        JSONObject data=json.optJSONObject("data");if(data==null)return;
        String event=str(json,"event"),api=str(data,"apiName");
        if(event.startsWith("apm:")){acceptApm(scope,at,json,event.substring(4),data);return;}
        collectQueries(scope,at,json,data,event,api);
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
        if(start){boolean overlap=r!=null&&!r.outcome.equals("SUCCESS");if(overlap)r.overlap=true;r=make(scope,at);r.overlap=overlap;}
        else if(r==null&&(submit||end||risk!=null))r=make(scope,at);
        if(r==null)return;
        r.source=str(json,"source");
        JSONObject inputCard=data.optJSONObject("card");if(inputCard==null&&ctx!=null)inputCard=ctx.optJSONObject("card");
        fields(r,inputCard);r.updated|=data.optBoolean("isUpdate")||(ctx!=null&&ctx.optBoolean("isUpdate"));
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
        if(end){r.end=at;r.outcome=event.equals("punch_success")?"SUCCESS":"FAIL";r.processMissing=false;r.evidence=r.observedAt>0?"FLOW_AND_QUERY":"EXPLICIT_FLOW";
            JSONObject res=data.optJSONObject("result"),server=res==null?null:res.optJSONObject("server_clock_in");
            JSONObject card=server==null?null:server.optJSONObject("successCardInfo");if(card!=null){fields(r,card);r.clockText=str(card,"title");}
            r.stage=str(ctx,"nodeKey");r.code=number(ctx,"serverApiCode");
            JSONObject result=data.optJSONObject("result"),anti=result==null?null:result.optJSONObject("anti_cheating");
            String device=anti==null?"":str(anti.optJSONObject("data"),"device_id");
            JSONObject flags=anti==null?null:anti.optJSONObject("data");if(flags!=null)for(String flag:new String[]{"is_cracked","is_emulator","is_debug"})if(flags.has(flag))note(r,"日志环境字段 "+flag+"="+flags.opt(flag)+"（仅为上报值，非独立检测结论）");
            if(!device.isEmpty()){if(!r.device.isEmpty()&&!device.equals(r.device))r.conflict=true;else r.device=device;}
            active.remove(scope);
        }
    }
    private static void note(Record r,String value){if(!value.isEmpty()&&r.observations.size()<20&&!r.observations.contains(value))r.observations.add(value);}
    private static void fields(Record r,JSONObject card){if(card==null)return;
        if(card.has("day"))r.day=String.valueOf(card.opt("day"));
        if(card.has("clock_in_type"))r.clockType=card.optInt("clock_in_type");
        if(card.has("clock_in_no"))r.clockNo=card.optInt("clock_in_no");
    }
    private void acceptApm(String scope,long at,JSONObject json,String event,JSONObject d){
        String trace=str(d,"biz_trace_id");
        String owner=str(d,"tenant_id")+"/"+str(d,"user_id");
        if(event.equals("get_user_task_success"))query(owner,at,json,d.optJSONObject("task"),true);
        if(trace.isEmpty())return;
        boolean begin=event.equals("server_clockin_build_params")||event.equals("server_clockin_start");
        boolean success=event.equals("server_clockin_success");
        boolean failure=event.equals("server_clockin_fail")||event.equals("server_clockin_failed");
        Record r=apm.get(scope);
        if(r==null&&(begin||success||failure)){
            r=new Record();r.start=at;r.tenant=str(d,"tenant_id");r.user=str(d,"user_id");records.add(r);apm.put(scope,r);
        }
        if(r==null)return;
        if(begin||success||failure)r.source=str(json,"source");r.version=str(d,"app_version");
        if(begin){Long day=number(d,"day");if(day==null)day=number(d,"show_day");if(day!=null)r.day=String.valueOf(day);
            JSONObject detail=d.optJSONObject("detail");if(detail!=null){r.clockType=detail.optInt("clock_in_type");r.clockNo=detail.optInt("clock_in_no");r.updated|=detail.optBoolean("is_update");}}
        if(success||failure){r.end=at;r.outcome=success?"SUCCESS":"FAIL";r.evidence="APM_SERVER_NODE";r.stage="server_clock_in";
            note(r,"客户端服务端节点"+(success?"记录成功":"记录失败")+"；不是完整业务回包；来源 "+str(json,"source"));
            if(success&&d.has("failCount")&&d.optInt("failCount")!=0){r.unknown=true;note(r,"成功事件同时含非零 failCount，需核对");}
            if(r.updated)for(Record old:records)if(old!=r&&old.processMissing&&old.day.equals(r.day)&&old.clockType==r.clockType&&old.clockNo==r.clockNo&&old.tenant.equals(r.tenant)&&old.user.equals(r.user))note(old,"后续有更新操作；此处时间是更新前查询快照");
        }
        if(event.equals("show_success_card"))note(r,"已记录成功卡片展示");
        if(event.equals("serial_nodes_run_success"))note(r,"已记录串行操作流程完成");
        if(r.updated&&r.outcome.equals("SUCCESS")&&r.clockText.isEmpty())note(r,"更新成功流程已记录；缺少更新后卡片，最终保存时间待查询");
    }
    private void collectQueries(String scope,long at,JSONObject json,JSONObject d,String event,String api){
        JSONObject body=d.optJSONObject("data");
        if(event.equals("cache_process_task_use_cache"))query(scope,at,json,d.optJSONObject("todayTask"),false);
        if(!event.equals("request_success")||body==null)return;
        if(api.equals("getUserTask")||api.equals("clockIn"))query(scope,at,json,body.optJSONObject("user_task"),true);
        if(api.equals("getUserTaskList")){
            JSONObject list=body.optJSONObject("user_task_list");if(list!=null)for(java.util.Iterator<String> it=list.keys();it.hasNext();)query(scope,at,json,list.optJSONObject(it.next()),true);
        }
        if(api.equals("getUserDetails")){
            JSONObject details=body.optJSONObject("details");if(details!=null){String[] who=identity.get(scope);String owner=who==null?scope:who[0]+"/"+who[1];
                for(java.util.Iterator<String> it=details.keys();it.hasNext();){String day=it.next();queryCards(owner,who==null?"":who[0],who==null?"":who[1],day,details.optJSONArray(day),at,json,true);}}
        }
    }
    private void query(String scope,long at,JSONObject json,JSONObject task,boolean server){
        if(task==null)return;String tenant=str(task,"tenant_id"),user=str(task,"user_id");
        if(tenant.equals("0")||user.equals("0"))return;
        boolean apm=json.optString("event").startsWith("apm:");
        if(!apm&&!tenant.isEmpty()&&!user.isEmpty())identity.put(scope,new String[]{tenant,user});
        if(apm){JSONObject d=json.optJSONObject("data");tenant=str(d,"tenant_id");user=str(d,"user_id");}
        String owner=tenant.isEmpty()||user.isEmpty()?scope:tenant+"/"+user;
        JSONObject all=task.optJSONObject("attend_cards");if(all==null)return;
        for(java.util.Iterator<String> it=all.keys();it.hasNext();){String day=it.next();queryCards(owner,tenant,user,day,all.optJSONArray(day),at,json,server);
            if(task.has("is_rest_day")&&task.optBoolean("is_rest_day"))for(Record row:records)if(row.day.equals(day)&&row.tenant.equals(tenant)&&row.user.equals(user))note(row,"任务标记 is_rest_day=true（休息日）");}
    }
    private void queryCards(String owner,String tenant,String user,String day,JSONArray cards,long at,JSONObject json,boolean server){
        if(cards==null)return;
        for(int i=0;i<cards.length();i++){
            JSONObject card=cards.optJSONObject(i);if(card==null)continue;
            String text=str(card,"clock_in_time_description");
            // An untranslated/unknown card or NONEED by itself never proves a successful punch.
            boolean punched=text.startsWith("已打卡 ");int cardCode=card.optInt("status",-1);
            if(!punched&&cardCode!=6)continue;
            int type=card.optInt("clock_in_type"),no=card.optInt("clock_in_no");if(!day.matches("[0-9]{8}")||(type!=1&&type!=2))continue;
            String key=owner+"/"+day+"/"+type+"/"+no;Record r=cardIndex.get(key);
            // Reuse an explicit matching operation only with a known account and a later query.
            if(server&&punched&&!tenant.isEmpty()&&!user.isEmpty())for(int j=records.size()-1;j>=0;j--){Record flow=records.get(j);
                if(!flow.outcome.equals("FAIL")&&!flow.evidence.equals("CACHE_ONLY")&&!flow.processMissing&&flow.start<=at&&flow.end<=at&&(r==null||flow.start>=r.start)&&flow.day.equals(day)&&flow.clockType==type&&flow.clockNo==no&&flow.tenant.equals(tenant)&&flow.user.equals(user)){r=flow;break;}}
            if(r==null){r=new Record();r.start=at;r.day=day;r.clockType=type;r.clockNo=no;r.tenant=tenant;r.user=user;r.processMissing=true;r.unknown=tenant.isEmpty()||user.isEmpty();if(r.unknown)note(r,"查询卡片缺少可关联账号，保留为独立证据，不跨账号猜测合并");records.add(r);}
            cardIndex.put(key,r);
            // A stale cache cannot replace an already confirmed server query.
            if(!server&&(r.evidence.equals("SERVER_QUERY")||r.evidence.equals("FLOW_AND_QUERY")))continue;
            if(!r.clockText.isEmpty()&&!r.clockText.equals(text))note(r,"历史卡片："+r.clockText);
            r.clockText=text;r.observedAt=at;r.source=str(json,"source");
            r.evidence=server?(r.processMissing?"SERVER_QUERY":"FLOW_AND_QUERY"):"CACHE_ONLY";
            if(server&&punched){if(!r.outcome.equals("SUCCESS"))r.processMissing=true;r.outcome="SUCCESS";}
            r.attendanceCode=cardCode;r.attendanceIssue=cardCode>=3&&cardCode<=6;
            if(cardCode<0||cardCode>9)r.unknown=true;
            if(cardCode>=7)note(r,"考勤状态需审批或含义待核对，不能据此推断环境风险");
            note(r,"卡片 status="+card.optInt("status",-1)+"："+cardStatus(card.optInt("status",-1)));
            if(card.optInt("extra_type",0)!=0)note(r,"卡片 extra_type="+card.optInt("extra_type")+"，含义需按版本核对");
            String desc=str(card,"status_description");if(!desc.isEmpty())note(r,"状态说明："+desc);
        }
    }
    static String cardStatus(int code){String[] names={"INIT（初始）","NORMAL（正常）","NONEED（无需打卡）","LATE（迟到）","SERIOUS_LATE（严重迟到）","EARLY（早退）","LACK（缺卡）","UNDER_APPROVAL（审批中）","FIELD_NEED_APPROVAL（外勤待审批）","NEED_APPROVAL（需审批）"};
        return code>=0&&code<names.length?names[code]+"；枚举依据小程序7.20.0，其他版本需核对":"未知枚举，保留原值";}
    List<Record> records(){return java.util.Collections.unmodifiableList(records);}
}

