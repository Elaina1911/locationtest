package dev.pengdeng.locationlab;

import java.util.LinkedHashMap;
import java.util.Map;
import org.json.JSONObject;

/** Narrow coordinate-only transport. Radio data and credentials never enter replay configuration. */
final class SnapshotReplay {
    final ReplayPolicy.Target fallback;
    final Map<String,ReplayPolicy.Target> sources=new LinkedHashMap<>();
    SnapshotReplay(String json) throws Exception {
        if(json==null||json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>16384)throw new IllegalArgumentException("定位回放数据过大");
        JSONObject input=new JSONObject(json);
        if(!"location-lab-replay/1".equals(input.optString("schema")))throw new IllegalArgumentException("定位回放格式不正确");
        fallback=read(input.getJSONObject("default"));
        JSONObject raw=input.getJSONObject("sources");
        for(String provider:ReplayPolicy.PROVIDERS){JSONObject f=raw.optJSONObject(provider);if(f!=null)sources.put(provider,read(f));}
        if(sources.isEmpty())throw new IllegalArgumentException("快照没有可用定位来源");
    }
    private static ReplayPolicy.Target read(JSONObject value) throws Exception {
        for(String key:new String[]{"lat","lon","accuracy"})if(!(value.opt(key) instanceof Number))throw new IllegalArgumentException("定位字段需要数值");
        return new ReplayPolicy.Target(value.getDouble("lat"),value.getDouble("lon"),value.getDouble("accuracy"));
    }
    private static JSONObject write(ReplayPolicy.Target point) throws Exception {return new JSONObject().put("lat",point.lat).put("lon",point.lon).put("accuracy",point.accuracy);}
    String json() throws Exception {
        JSONObject all=new JSONObject();for(Map.Entry<String,ReplayPolicy.Target> e:sources.entrySet())all.put(e.getKey(),write(e.getValue()));
        return new JSONObject().put("schema","location-lab-replay/1").put("default",write(fallback)).put("sources",all).toString();
    }
    static SnapshotReplay fromRecord(JSONObject record) throws Exception {
        SnapshotStore.canonical(record);JSONObject all=new JSONObject(),fixes=record.getJSONObject("fixes");
        for(String provider:ReplayPolicy.PROVIDERS){JSONObject fix=fixes.optJSONObject(provider);if(fix==null||fix.optBoolean("mock",true))continue;
            try{all.put(provider,write(read(fix)));}catch(IllegalArgumentException invalid){/* Unusable source falls back; never fabricate its recorded value. */}
        }
        return new SnapshotReplay(new JSONObject().put("schema","location-lab-replay/1").put("default",write(read(record.getJSONObject("location")))).put("sources",all).toString());
    }
    String summary() {return (sources.containsKey("gps")?"GPS 已载入":"GPS 用备用位置")+" · "+(sources.containsKey("network")?"网络 已载入":"网络用备用位置")+"\n"+(sources.containsKey("fused")?"融合 已载入":"融合用备用位置");}
}
