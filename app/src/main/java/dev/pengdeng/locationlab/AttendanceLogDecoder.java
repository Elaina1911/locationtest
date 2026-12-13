package dev.pengdeng.locationlab;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.json.JSONArray;
import org.json.JSONObject;

/** Static log decoding only. Binary recovery never executes payloads or treats garbage as success. */
final class AttendanceLogDecoder {
    interface Sink { void record(JSONObject json,String position,String format)throws IOException; void malformed()throws IOException; }
    static boolean supported(String name){String n=name.toLowerCase(java.util.Locale.ROOT);return n.endsWith(".txt")||n.endsWith(".log");}
    static void decode(byte[] bytes,Sink sink)throws IOException {
        String text=null;
        try{text=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();}catch(CharacterCodingException ignored){}
        if(text!=null){
            if(text.startsWith("\ufeff"))text=text.substring(1);
            String trimmed=text.trim();
            // Whole APM batches can exceed the per-record bound; validate depth before constructing JSON.
            if(trimmed.startsWith("{")&&LocalRiskLogReader.boundedDepth(trimmed))try{
                JSONObject root=object(trimmed);
                if(root.has("list")){batch(root,sink);return;}
                if(!text.contains("_%line%_")){sink.record(root,"record:1","JSON");return;}
            }catch(org.json.JSONException ignored){}
            if(text.contains("_%line%_")||trimmed.startsWith("{")){
                int index=0;
                for(String part:text.split("_%line%_",-1)){
                    index++;if(part.trim().isEmpty())continue;
                    try{if(part.length()>262144||!LocalRiskLogReader.boundedDepth(part))throw new org.json.JSONException("bounds");
                        sink.record(object(part),"record:"+index,"MJOLNIR");
                    }catch(org.json.JSONException error){sink.malformed();}
                }return;
            }
        }
        // apm6/flush framing is not public. Recover only balanced, valid timestamp/log_type objects;
        // report unfinished candidates. Offsets refer to original bytes, not lossy UTF-8 strings.
        byte[] marker="{\"timestamp\":".getBytes(StandardCharsets.US_ASCII);boolean found=false;
        for(int start=0;start<=bytes.length-marker.length;start++){
            if((start&1023)==0&&Thread.currentThread().isInterrupted())throw new IOException("读取已取消");
            boolean match=true;for(int k=0;k<marker.length;k++)if(bytes[start+k]!=marker[k]){match=false;break;}
            if(!match)continue;found=true;int depth=0,end=-1;boolean quoted=false,escape=false;
            for(int i=start;i<bytes.length&&i-start<=262144;i++){
                int c=bytes[i]&255;
                if(quoted){if(escape)escape=false;else if(c==92)escape=true;else if(c==34)quoted=false;}
                else if(c==34)quoted=true;
                else if(c==123||c==91){if(++depth>48)break;}
                else if(c==125||c==93){if(--depth==0){end=i+1;break;}if(depth<0)break;}
            }
            if(end<0){sink.malformed();continue;}
            try{
                String object=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(Arrays.copyOfRange(bytes,start,end))).toString();
                JSONObject json=object(object);
                if(!json.has("log_type"))throw new org.json.JSONException("not apm");
                sink.record(json,"byte:"+start,"APM_BINARY_RECOVERED");start=end-1;
            }catch(CharacterCodingException|org.json.JSONException error){sink.malformed();}
        }
        if(!found)sink.malformed();
    }
    private static JSONObject object(String text)throws org.json.JSONException {
        org.json.JSONTokener input=new org.json.JSONTokener(text);Object value=input.nextValue();
        if(!(value instanceof JSONObject)||input.nextClean()!=0)throw new org.json.JSONException("trailing or non-object JSON");return (JSONObject)value;
    }
    private static void batch(JSONObject root,Sink sink)throws IOException {
        JSONArray list=root.optJSONArray("list");if(list==null){sink.malformed();return;}
        for(int i=0;i<list.length();i++){
            JSONObject group=list.optJSONObject(i);JSONArray data=group==null?null:group.optJSONArray("data");
            if(data==null){sink.malformed();continue;}
            for(int j=0;j<data.length();j++){
                JSONObject row=data.optJSONObject(j);
                if(row==null||!row.has("log_type")){sink.malformed();continue;}
                sink.record(row,"$.list["+i+"].data["+j+"]","APM_BATCH");
            }
        }
    }
    static JSONObject normalize(JSONObject r)throws org.json.JSONException {
        if(r.has("event"))return r;
        JSONObject value=r.optJSONObject("value");String message=value==null?"":value.optString("monitor_message","");
        JSONObject biz=value==null?null:value.optJSONObject("biz_data");if(biz==null)biz=new JSONObject();
        JSONObject data=new JSONObject();
        for(String key:new String[]{"task","card","detail","day","show_day","isUpdate","is_update","failCount","apiName","code","apiCode","errMsg","nodeKey","serverApiCode","timecost","version"})
            if(biz.has(key))data.put(key,biz.opt(key));
        // category identities are common to the trace. Task identities can be masked in diagnostics.
        data.put("tenant_id",value==null?"":value.optString("tenant_id","")).put("user_id",value==null?"":value.optString("user_id",""));
        data.put("biz_trace_id",biz.optString("biz_trace_id","")).put("app_id",value==null?"":value.optString("app_id",""));
        data.put("app_version",value==null?"":value.optString("app_version","")).put("js_version",value==null?"":value.optString("js_version",""));
        return new JSONObject().put("event","apm:"+(message.isEmpty()?"unclassified":message)).put("data",data)
            .put("timestamp",r.opt("timestamp")).put("sessionId",r.optString("session_id",""))
            .put("logId",r.optJSONObject("_debug_self")==null?"":r.optJSONObject("_debug_self").optString("_debug_uuid",""));
    }
}
