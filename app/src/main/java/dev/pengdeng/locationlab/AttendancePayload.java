package dev.pengdeng.locationlab;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Small structured view model; retains original record identifiers at the user's request. */
final class AttendancePayload {
    static String time(long at){return at>0?new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.CHINA).format(new Date(at)):"未记录";}
    static String stage(String stage){return "field_check".equals(stage)?"外勤检查":"punch_status_check".equals(stage)?"打卡状态检查":"server_clock_in".equals(stage)?"服务端打卡":stage.isEmpty()?"未记录":stage;}
    static String title(JSONObject r){String outcome=r.optString("outcome");return "SUCCESS".equals(outcome)?("ISSUE".equals(r.optString("status"))?"打卡成功 · 有异常记录":"PENDING".equals(r.optString("status"))?"打卡成功 · 信息待核对":"打卡成功 · 未见异常"):"FAIL".equals(outcome)?"打卡失败":"ISSUE".equals(r.optString("status"))?"检测到异常 · 最终结果缺失":"待确认 · 缺少最终结果";}
    static String encode(LocalRiskLogReader.Analysis a)throws org.json.JSONException {
        JSONObject out=new JSONObject().put("schema",2).put("files",a.files).put("events",a.records).put("malformed",a.malformed).put("duplicates",a.duplicates);
        int normal=0,issue=0,pending=0;for(AttendanceTimeline.Record r:a.attendance){if(r.status().equals("NORMAL"))normal++;else if(r.status().equals("ISSUE"))issue++;else pending++;}
        out.put("normal",normal).put("issue",issue).put("pending",pending).put("total",a.attendance.size());
        JSONArray rows=new JSONArray();
        for(int i=a.attendance.size()-1;i>=0&&rows.length()<100;i--){AttendanceTimeline.Record r=a.attendance.get(i);
            rows.put(new JSONObject().put("at",r.start).put("end",r.end).put("outcome",r.outcome).put("status",r.status())
                .put("stage",r.stage).put("code",r.code==null?JSONObject.NULL:r.code).put("user",r.user).put("tenant",r.tenant).put("device",r.device)
                .put("checks",new JSONArray(r.checks)).put("overlap",r.overlap).put("conflict",r.conflict).put("unknown",r.unknown));
        }
        out.put("rows",rows).put("summary",LocalRiskReport.format(a).replace("设备/账号仅用导入批次别名；不含原始标识、姓名、坐标或令牌。","关联线索使用批次别名；打卡详情显示日志中的原始账号与设备字段。"));
        String encoded=out.toString();if(encoded.length()>160000)throw new org.json.JSONException("记录过多，请缩小日志范围");return encoded;
    }
    static String detail(JSONObject r){
        StringBuilder s=new StringBuilder(title(r)).append("\n\n开始时间：").append(time(r.optLong("at")))
            .append("\n结束时间：").append(time(r.optLong("end"))).append("\n账号：").append(value(r,"user"))
            .append("\n租户：").append(value(r,"tenant")).append("\n设备 ID：").append(value(r,"device"))
            .append("\n失败/结束阶段：").append(stage(r.optString("stage")));
        if(!r.isNull("code"))s.append("\n日志代码：").append(r.optLong("code"));
        JSONArray checks=r.optJSONArray("checks");s.append("\n\n风险回包：");
        if(checks==null||checks.length()==0)s.append("没有关联到明确风险回包");else for(int i=0;i<checks.length();i++)s.append("\n• ").append(checks.optString(i));
        if(r.optBoolean("conflict"))s.append("\n设备标识字段不一致，需人工核对。");
        if(r.optBoolean("overlap"))s.append("\n同会话出现重叠开始记录，事件归属需人工核对。");
        if(r.optBoolean("unknown"))s.append("\n存在未知风险字段，未判为正常。");
        return s.append("\n\n按同目录/会话中的事件顺序关联，不能代替服务端打卡记录。代码 20006 可能来自客户端风险分支。时间使用本机时区。").toString();
    }
    private static String value(JSONObject r,String key){String v=r.optString(key);return v.isEmpty()?"日志未提供":v;}
}
