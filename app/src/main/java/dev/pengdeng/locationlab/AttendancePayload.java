package dev.pengdeng.locationlab;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Small structured view model; retains original record identifiers at the user's request. */
final class AttendancePayload {
    static String time(long at){SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.CHINA);f.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Shanghai"));return at>0?f.format(new Date(at)):"未记录";}
    static String stage(String stage){return "field_check".equals(stage)?"外勤检查":"punch_status_check".equals(stage)?"打卡状态检查":"server_clock_in".equals(stage)?"服务端打卡":stage.isEmpty()?"未记录":stage;}
    static String title(JSONObject r){
        if(r.optInt("attendanceCode",-1)==6&&!"SUCCESS".equals(r.optString("outcome")))return "查询卡片标记缺卡 · 非提交失败";
        if("CACHE_ONLY".equals(r.optString("evidence")))return "缓存显示已打卡 · 待服务端查询确认";
        if("SUCCESS".equals(r.optString("outcome"))){
            if(r.optBoolean("processMissing"))return r.optBoolean("attendanceIssue")?"已打卡 · 考勤状态需核对，过程日志不完整":"已打卡，过程日志不完整";
            if(r.optBoolean("updated")&&r.optString("clockText").isEmpty())return "更新成功流程已记录 · 保存时间待查询";
            return "ISSUE".equals(r.optString("status"))?"打卡成功 · 有异常证据":"打卡成功 · "+("FLOW_AND_QUERY".equals(r.optString("evidence"))?"查询已确认":"成功流程已记录");
        }
        return "FAIL".equals(r.optString("outcome"))?"打卡失败":"ISSUE".equals(r.optString("status"))?"有异常证据 · 最终结果缺失":"待确认 · 缺少最终结果";
    }
    static String encode(LocalRiskLogReader.Analysis a)throws org.json.JSONException {
        JSONObject out=new JSONObject().put("schema",3).put("files",a.files).put("events",a.records).put("malformed",a.malformed).put("duplicates",a.duplicates);
        int normal=0,issue=0,pending=0;for(AttendanceTimeline.Record r:a.attendance){if(r.status().equals("NORMAL"))normal++;else if(r.status().equals("ISSUE"))issue++;else pending++;}
        out.put("coverage",a.coverage);
        out.put("normal",normal).put("issue",issue).put("pending",pending).put("total",a.attendance.size());
        JSONArray rows=new JSONArray();
        for(int i=a.attendance.size()-1;i>=0&&rows.length()<100;i--){AttendanceTimeline.Record r=a.attendance.get(i);
            rows.put(new JSONObject().put("at",r.start).put("end",r.end).put("outcome",r.outcome).put("status",r.status())
                .put("stage",r.stage).put("code",r.code==null?JSONObject.NULL:r.code).put("user",r.user).put("tenant",r.tenant).put("device",r.device)
                .put("attendanceCode",r.attendanceCode).put("attendanceIssue",r.attendanceIssue).put("day",r.day).put("clockType",r.clockType).put("clockNo",r.clockNo).put("clockText",r.clockText).put("evidence",r.evidence).put("observedAt",r.observedAt).put("source",r.source).put("version",r.version).put("processMissing",r.processMissing).put("updated",r.updated).put("observations",new JSONArray(r.observations)).put("checks",new JSONArray(r.checks)).put("overlap",r.overlap).put("conflict",r.conflict).put("unknown",r.unknown));
        }
        out.put("displayLimit",100).put("omitted",Math.max(0,a.attendance.size()-rows.length()));
        out.put("rows",rows).put("summary",coverage(a)+"\n"+LocalRiskReport.format(a).replace("设备/账号仅用导入批次别名；不含原始标识、姓名、坐标或令牌。","关联线索使用批次别名；打卡详情显示日志中的原始账号与设备字段。"));
        String encoded=out.toString();if(encoded.length()>160000)throw new org.json.JSONException("记录过多，请缩小日志范围");return encoded;
    }
    static String detail(JSONObject r){
        StringBuilder s=new StringBuilder(title(r)).append("\n\n考勤日：").append(value(r,"day")).append(" · ").append(r.optInt("clockType")==1?"上班":r.optInt("clockType")==2?"下班":"类型未提供")
            .append("\n打卡时间文本：").append(value(r,"clockText")).append("\n证据类型：").append(value(r,"evidence"))
            .append("\n查询观测时间：").append(time(r.optLong("observedAt"))).append("\n来源：").append(value(r,"source")).append("\n小程序版本字段：").append(value(r,"version"))
            .append("\n\n过程开始/首次观测时间：").append(time(r.optLong("at")))
            .append("\n结束时间：").append(time(r.optLong("end"))).append("\n账号：").append(value(r,"user"))
            .append("\n租户：").append(value(r,"tenant")).append("\n设备 ID：").append(value(r,"device"))
            .append("\n失败/结束阶段：").append(stage(r.optString("stage")));
        if(!r.isNull("code"))s.append("\n日志代码：").append(r.optLong("code"));
        JSONArray observations=r.optJSONArray("observations");if(observations!=null)for(int i=0;i<observations.length();i++)s.append("\n• ").append(observations.optString(i));
        JSONArray checks=r.optJSONArray("checks");s.append("\n\n风险回包：");
        if(checks==null||checks.length()==0)s.append("没有关联到明确风险回包");else for(int i=0;i<checks.length();i++)s.append("\n• ").append(checks.optString(i));
        if(r.optBoolean("conflict"))s.append("\n设备标识字段不一致，需人工核对。");
        if(r.optBoolean("overlap"))s.append("\n同会话出现重叠开始记录，事件归属需人工核对。");
        if(r.optBoolean("unknown"))s.append("\n存在未知风险字段，未判为正常。");
        return s.append("\n\n旧日志按目录/会话关联；APM按账号、应用和biz_trace_id关联。证据不足不推断失败。卡片的打卡结果、考勤状态和环境风险分别核对；缺失成功事件不等于未打卡。枚举依据已核对的7.20.0样本，不盲套未知版本。时间为北京时间；观测时间不等于实打时间。").toString();
    }
    private static String coverage(LocalRiskLogReader.Analysis a){
        JSONObject c=a.coverage;if(c==null)return "未提供覆盖范围";
        StringBuilder s=new StringBuilder("读取覆盖范围（北京时间）\n").append(time(c.optLong("earliest"))).append(" 至 ").append(time(c.optLong("latest")));
        JSONObject files=c.optJSONObject("sources");if(files!=null){s.append("\n文件/目录（最多100项）：");for(java.util.Iterator<String> it=files.keys();it.hasNext();){String path=it.next();s.append("\n").append(path).append(" · ").append(files.opt(path));}}
        JSONObject events=c.optJSONObject("events");if(events!=null){s.append("\n\n事件统计（最多200类，未知事件保留名称，不推断含义）：");for(java.util.Iterator<String> it=events.keys();it.hasNext();){String event=it.next();s.append("\n").append(event).append("：").append(events.optInt(event));}}
        JSONArray diagnostics=c.optJSONArray("diagnostics");if(diagnostics!=null&&diagnostics.length()>0){s.append("\n\n其他失败事件（不等于打卡失败）：");for(int i=0;i<diagnostics.length();i++){JSONObject d=diagnostics.optJSONObject(i);s.append("\n").append(time(d.optLong("at"))).append(" ").append(d.optString("event")).append(" api=").append(d.optString("api")).append(" code=").append(d.opt("code")).append(" apiCode=").append(d.opt("apiCode"));}}
        return s.append("\n\n支持MJOLNIR、APM批次及APM二进制JSON恢复；恢复不代表已验证完整二进制协议。不可解析/截断数量另列。未读取的时间段不推断状态。更新操作与原打卡保留为独立历史证据。\n").toString();
    }
    private static String value(JSONObject r,String key){String v=r.optString(key);return v.isEmpty()?"日志未提供":v;}
}

