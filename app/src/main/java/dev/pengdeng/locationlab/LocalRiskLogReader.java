package dev.pengdeng.locationlab;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.json.JSONObject;
import org.json.JSONArray;

/** Reads explicitly selected diagnostic logs in memory. No network or host-data access. */
public final class LocalRiskLogReader {
    private static final long MAX_BYTES = 64L * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 8 * 1024 * 1024, MAX_FILES = 10000;
    private final byte[] salt = new byte[32];
    private final List<Row> rows = new ArrayList<>();
    private final Set<String> seen = new HashSet<>();
    private long bytes;
    private int entries, files, duplicates, malformed, incomplete;
    private final JSONObject coverage=new JSONObject();
    private final Map<String,Integer> eventCounts=new java.util.TreeMap<>();
    private long earliest=Long.MAX_VALUE,latest;
    private final JSONArray diagnostics=new JSONArray();
    private static final class Row {
        final JSONObject json;
        final long at;
        final String context;
        Row(JSONObject json, long at, String context) { this.json=json; this.at=at; this.context=context; }
    }
    private static final class Identity {
        final String tenant, user;
        Identity(String tenant, String user) { this.tenant=tenant; this.user=user; }
    }
    public static final class Analysis {
        public final LocalRiskPolicy.Report report;
        public final List<PunchEvent> punches;
        final List<AttendanceTimeline.Record> attendance;
        public final int files, records, duplicates, malformed, unassociated;
        public JSONObject coverage;
        Analysis(LocalRiskPolicy.Report report, int files, int records, int duplicates,
                 int malformed, int unassociated, List<PunchEvent> punches, List<AttendanceTimeline.Record> attendance) {
            this.attendance=attendance; this.punches=java.util.Collections.unmodifiableList(punches); this.report=report; this.files=files; this.records=records; this.duplicates=duplicates;
            this.malformed=malformed; this.unassociated=unassociated;
        }
    }
    public static final class PunchEvent {
        public final long at;
        public final String event, stage;
        public final Long code;
        PunchEvent(long at,String event,String stage,Long code){this.at=at;this.event=event;this.stage=stage;this.code=code;}
    }
    /** Scope separates loose files from different account directories, matching ZIP handling. */
    public void addText(InputStream input,String scope) throws IOException {
        if(++entries>MAX_FILES)throw new IOException("文件条目过多，请仅导出日志目录");
        addText(read(input,true),scope);
    }
    public LocalRiskLogReader() { new SecureRandom().nextBytes(salt); }
    public void add(InputStream input, boolean zip) throws IOException {
        if (input == null) throw new IOException("无法打开所选文件");
        if (!zip) { addText(read(input, true), "text"); return; }
        try (ZipInputStream stream = new ZipInputStream(input)) {
        ZipEntry entry;
        while ((entry = stream.getNextEntry()) != null) {
            if (++entries > MAX_FILES) throw new IOException("文件条目过多，请仅导出日志目录");
            if (entry.isDirectory()) { stream.closeEntry(); continue; }
            String name = entry.getName();
            boolean text = AttendanceLogDecoder.supported(name);
            byte[] content = read(stream, text);
            if (text) {
                int slash = name.lastIndexOf('/');
                String directory = slash < 0 ? "text" : name.substring(0, slash);
                addText(content, directory+"|file="+name);
            }
            stream.closeEntry();
        }
        }
    }
    void sourceStatus(String path,String state){try{if(coverage.length()<100)coverage.put(path,state);}catch(org.json.JSONException e){throw new IllegalStateException(e);}}
    private byte[] read(InputStream input, boolean keep) throws IOException {
        ByteArrayOutputStream out = keep ? new ByteArrayOutputStream() : null;
        byte[] buffer = new byte[8192]; int count;
        while ((count = input.read(buffer)) != -1) {
            bytes += count;
            if (bytes > MAX_BYTES) throw new IOException("解压数据超过 64 MB，请仅选择打卡日志");
            if (keep) {
                if (out.size() + count > MAX_TEXT_BYTES) throw new IOException("单个日志超过 8 MB，请拆分导出");
                out.write(buffer, 0, count);
            }
        }
        return keep ? out.toByteArray() : new byte[0];
    }
    private void addText(byte[] content, String scope) throws IOException {
        files++;
        final String source=scope;
        try{if(coverage.length()<100)coverage.put(source,content.length);}catch(org.json.JSONException error){throw new IOException("日志来源记录失败",error);}
        AttendanceLogDecoder.decode(content,new AttendanceLogDecoder.Sink(){
            public void malformed()throws IOException{if(rows.size()+LocalRiskLogReader.this.malformed+duplicates>=LocalRiskPolicy.MAX_OBSERVATIONS)throw new IOException("日志超过10000条，请缩小时间范围");LocalRiskLogReader.this.malformed++;}
            public void record(JSONObject raw,String position,String format)throws IOException {
                if(Thread.currentThread().isInterrupted())throw new IOException("读取已取消");
                if(rows.size()+malformed+duplicates>=LocalRiskPolicy.MAX_OBSERVATIONS)throw new IOException("日志超过 10000 条，请缩小时间范围");
                JSONObject json;try{json=AttendanceLogDecoder.normalize(raw);}catch(org.json.JSONException error){malformed();return;}
                Long at=integer(json.opt("timestamp"));String event=string(json,"event"),session=string(json,"sessionId");
                if(at==null||at<=0||event==null||!(json.opt("data") instanceof JSONObject)){malformed();return;}
                String log=string(json,"logId");
                String dedupe=log==null||log.isEmpty()||session==null||session.isEmpty()?digest(raw.toString()):digest(session+"\n"+log);
                if(!seen.add(dedupe)){duplicates++;return;}
                String directory=source.split("\\|file=",2)[0];
                JSONObject data=json.optJSONObject("data");String trace=data.optString("biz_trace_id","");
                try{if(diagnostics.length()<60&&event.startsWith("apm:")&&(event.endsWith("_fail")||event.endsWith("_failed")))diagnostics.put(new JSONObject().put("event",event).put("at",at).put("api",data.optString("apiName")).put("code",data.opt("code")).put("apiCode",data.opt("apiCode")));}catch(org.json.JSONException error){malformed();}
                String context=event.startsWith("apm:")&&!trace.isEmpty()?digest("APM\n"+data.optString("app_id")+"\n"+data.optString("tenant_id")+"\n"+data.optString("user_id")+"\n"+trace):digest(directory+"\n"+(session==null?"unknown":session));
                JSONObject reduced;try{reduced=slim(json);reduced.put("source",source+" @ "+position).put("format",format);}catch(org.json.JSONException error){malformed();return;}
                rows.add(new Row(reduced,at,context));earliest=Math.min(earliest,at);latest=Math.max(latest,at);
                if(eventCounts.size()<200||eventCounts.containsKey(event))eventCounts.put(event,eventCounts.getOrDefault(event,0)+1);
            }
        });
    }
    private static JSONObject slim(JSONObject json) throws org.json.JSONException {
        JSONObject original=json.optJSONObject("data"), data=pick(original,"apiName","day","show_day","isUpdate","is_update","failCount","code","apiCode","nodeKey","serverApiCode","tenant_id","user_id","app_id","biz_trace_id","app_version","js_version");
        data.put("task",task(original.optJSONObject("task")));
        data.put("card",card(original.optJSONObject("card")));
        data.put("detail",pick(original.optJSONObject("detail"),"clock_in_type","clock_in_no","is_update"));
        JSONObject ctx=original.optJSONObject("punchContext");
        if(ctx!=null)data.put("punchContext",pick(ctx,"nodeKey","serverApiCode","isUpdate").put("task",task(ctx.optJSONObject("task"))).put("card",card(ctx.optJSONObject("card"))));
        JSONObject body=original.optJSONObject("data");
        if(body!=null){
            JSONObject reduced=pick(body,"day");reduced.put("user_task",task(body.optJSONObject("user_task")));
            for(String container:new String[]{"user_task_list","details"})if(body.optJSONObject(container)!=null){
                JSONObject values=new JSONObject(),from=body.getJSONObject(container);int count=0;
                for(java.util.Iterator<String> it=from.keys();it.hasNext();){String day=it.next();if(++count>100)break;if(!day.matches("[0-9]{8}"))continue;
                    if(container.equals("details"))values.put(day,cards(from.optJSONArray(day)));else values.put(day,task(from.optJSONObject(day)));}
                reduced.put(container,values);
            }
            reduced.put("common_card",pick(body.optJSONObject("common_card"),"title","day","clock_in_no","clock_in_type"));
            reduced.put("risk",pick(body.optJSONObject("risk"),"device_id"));
            reduced.put("detail",pick(body.optJSONObject("detail"),"device_id","clock_in_type","clock_in_no","is_update"));
            reduced.put("risk_check_result",pick(body.optJSONObject("risk_check_result"),"check_result","fail_reason"));data.put("data",reduced);
        }
        data.put("todayTask",task(original.optJSONObject("todayTask")));
        JSONObject result=original.optJSONObject("result"),anti=result==null?null:result.optJSONObject("anti_cheating");
        if(result!=null){JSONObject selected=new JSONObject();
            if(anti!=null)selected.put("anti_cheating",new JSONObject().put("data",pick(anti.optJSONObject("data"),"device_id","is_cracked","is_emulator","is_debug")));
            JSONObject server=result.optJSONObject("server_clock_in");if(server!=null)selected.put("server_clock_in",new JSONObject().put("successCardInfo",pick(server.optJSONObject("successCardInfo"),"title","day","clock_in_no","clock_in_type")));
            data.put("result",selected);
        }
        return new JSONObject().put("event",json.opt("event")).put("data",data);
    }
    private static JSONObject task(JSONObject t)throws org.json.JSONException {
        if(t==null)return null;
        JSONObject out=pick(t,"tenant_id","user_id","day","is_rest_day","schedule_type");JSONObject from=t.optJSONObject("attend_cards");
        if(from!=null){JSONObject all=new JSONObject();int count=0;for(java.util.Iterator<String> it=from.keys();it.hasNext();){String day=it.next();if(++count>100)break;if(day.matches("[0-9]{8}"))all.put(day,cards(from.optJSONArray(day)));}out.put("attend_cards",all);}return out;
    }
    private static JSONArray cards(JSONArray from)throws org.json.JSONException {JSONArray out=new JSONArray();if(from!=null)for(int i=0;i<Math.min(from.length(),30);i++)out.put(card(from.optJSONObject(i)));return out;}
    private static JSONObject card(JSONObject c)throws org.json.JSONException {return pick(c,"day","clock_in_day","clock_in_type","clock_in_no","status","clock_in_time_description","status_description","work_time_description","personal_time_type","no_need_clock","extra_type");}
    private static JSONObject pick(JSONObject from, String... keys) throws org.json.JSONException {
        if(from==null)return null;
        JSONObject out=new JSONObject();
        for(String key:keys)if(from.has(key)){
            Object value=from.opt(key);
            out.put(key,value instanceof String?((String)value).substring(0,Math.min(((String)value).length(),1024)):value instanceof Number||value instanceof Boolean?value:JSONObject.NULL);
        }
        return out;
    }
    public Analysis analyze() {
        List<LocalRiskPolicy.Observation> observations = new ArrayList<>();
        List<LocalRiskPolicy.ServerRisk> risks = new ArrayList<>();
        List<PunchEvent> punches = new ArrayList<>();
        AttendanceTimeline timeline=new AttendanceTimeline();
        Map<String, Identity> identities = new HashMap<>();
        List<Row> ordered = new ArrayList<>(rows);
        ordered.sort(Comparator.comparingLong(r -> r.at));
        incomplete=0;
        for (Row row : ordered) {
            timeline.accept(row.context,row.at,row.json);
            JSONObject data=row.json.optJSONObject("data");
            String event=string(row.json,"event"), api=string(data,"apiName");
            JSONObject body=data.optJSONObject("data");
            if ("request_success".equals(event) && "getUserInfo".equals(api))
                identities.remove(row.context); // Require task identity again after user-info refresh.
            JSONObject task=data.optJSONObject("task");
            JSONObject context=data.optJSONObject("punchContext");
            if("punch_start".equals(event)||"punch_success".equals(event)||"punch_fail".equals(event))
                punches.add(new PunchEvent(row.at,event,context==null?null:string(context,"nodeKey"),
                        context==null?null:integer(context.opt("serverApiCode"))));
            if (task == null && context != null) task=context.optJSONObject("task");
            if ("request_success".equals(event) && ("getUserTask".equals(api) || "clockIn".equals(api))
                    && body != null) task=body.optJSONObject("user_task");
            if (task != null) {
                Identity identity=identity(task);
                // An incomplete explicit task invalidates stale identity context.
                if (identity == null) identities.remove(row.context); else identities.put(row.context,identity);
            }
            if ("request_start".equals(event) && body != null && body.has("day")
                    && body.optJSONObject("detail") != null && body.optJSONObject("risk") != null) {
                JSONObject risk=body.optJSONObject("risk"), detail=body.optJSONObject("detail");
                String a=string(risk,"device_id"), b=string(detail,"device_id");
                if (a != null && b != null && !a.equals(b)) { incomplete++; continue; }
                observe(observations,row,identities.get(row.context),a == null ? b : a);
            }
            if ("punch_success".equals(event)) {
                JSONObject result=data.optJSONObject("result");
                JSONObject anti=result == null ? null : result.optJSONObject("anti_cheating");
                JSONObject risk=anti == null ? null : anti.optJSONObject("data");
                if (risk != null) observe(observations,row,identities.get(row.context),string(risk,"device_id"));
            }
            if ("request_success".equals(event) && "clockIn".equals(api) && body != null) {
                JSONObject risk=body.optJSONObject("risk_check_result");
                if (risk == null) continue;
                Long result=integer(risk.opt("check_result"));
                Long reason=risk.has("fail_reason") ? integer(risk.opt("fail_reason")) : Long.valueOf(0);
                if (result == null || reason == null || result < 0 || result > 5 || reason < 0 || reason > 5)
                    incomplete++;
                else risks.add(new LocalRiskPolicy.ServerRisk(row.at,result.intValue(),reason.intValue()));
            }
        }
        Analysis analysis=new Analysis(LocalRiskPolicy.analyze(observations,risks,LocalRiskPolicy.DEFAULT_WINDOW_MS),
                files,rows.size(),duplicates,malformed,incomplete,punches,timeline.records());
        try{analysis.coverage=new JSONObject().put("sources",coverage).put("events",new JSONObject(eventCounts)).put("diagnostics",diagnostics).put("earliest",earliest==Long.MAX_VALUE?0:earliest).put("latest",latest);}catch(org.json.JSONException error){throw new IllegalStateException(error);}return analysis;
    }
    private Identity identity(JSONObject task) {
        String tenant=string(task,"tenant_id"), user=string(task,"user_id");
        return tenant == null || user == null ? null : new Identity(digest(tenant),digest(user));
    }
    private void observe(List<LocalRiskPolicy.Observation> observations, Row row, Identity identity, String device) {
        if (identity == null || device == null) { incomplete++; return; }
        observations.add(new LocalRiskPolicy.Observation(row.at,identity.tenant,identity.user,digest(device)));
    }
    private String digest(String value) {
        try {
            MessageDigest hash=MessageDigest.getInstance("SHA-256"); hash.update(salt);
            byte[] digest=hash.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder out=new StringBuilder();
            final String hex="0123456789abcdef";
            for (byte b : digest) { out.append(hex.charAt((b & 255) >>> 4)); out.append(hex.charAt(b & 15)); }
            return out.toString();
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    static boolean boundedDepth(String text) {
        int depth=0; boolean quoted=false, escaped=false;
        for(int i=0;i<text.length();i++) {
            char c=text.charAt(i);
            if(quoted){if(escaped)escaped=false;else if(c=='\\')escaped=true;else if(c=='"')quoted=false;}
            else if(c=='"')quoted=true;
            else if(c=='{'||c=='['){if(++depth>48)return false;}
            else if(c=='}'||c==']'){if(--depth<0)return false;}
        }
        return depth==0&&!quoted;
    }
    private static String string(JSONObject object, String key) {
        Object value=object.opt(key);
        return value instanceof String && !((String)value).isEmpty() && ((String)value).length() <= 512
                ? (String)value : null;
    }
    private static Long integer(Object value) {
        if (!(value instanceof Number)) return null;
        double number=((Number)value).doubleValue();
        return Double.isFinite(number) && number == Math.rint(number) && number >= 0 && number <= 9007199254740991L
                ? Long.valueOf(((Number)value).longValue()) : null;
    }
}

