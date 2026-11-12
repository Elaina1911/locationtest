package dev.pengdeng.locationlab;

import android.content.SharedPreferences;
import android.location.Location;
import org.json.JSONArray;
import org.json.JSONObject;

final class SnapshotStore {
    static final String KEY = "locationSnapshots";
    static JSONArray list(SharedPreferences prefs) {
        try { return new JSONArray(prefs.getString(KEY,"[]")); } catch (Exception ignored) { return new JSONArray(); }
    }
    static JSONObject fix(Location location) throws Exception {
        JSONObject f = new JSONObject(); f.put("lat",location.getLatitude()); f.put("lon",location.getLongitude());
        f.put("accuracy",location.getAccuracy()); f.put("provider",location.getProvider());
        f.put("time_ms",location.getTime()); f.put("elapsed_nanos",location.getElapsedRealtimeNanos()); f.put("mock",location.isMock());
        if (location.hasAltitude()) f.put("altitude_m",location.getAltitude());
        if (location.hasSpeed()) f.put("speed_mps",location.getSpeed());
        if (location.hasBearing()) f.put("bearing_deg",location.getBearing());
        return f;
    }
    static boolean add(SharedPreferences prefs, JSONObject record) {
        try { canonical(record); } catch (Exception invalid) { return false; }
        JSONArray existing = list(prefs), result = new JSONArray(); result.put(record);
        for (int i=0;i<existing.length() && result.length()<30;i++) {
            JSONObject item=existing.optJSONObject(i);
            if (item!=null && !item.optString("id").equals(record.optString("id"))) result.put(item);
        }
        return prefs.edit().putString(KEY,result.toString()).commit();
    }
    static JSONObject canonical(JSONObject record) throws Exception {
        JSONObject fixes=record.optJSONObject("fixes");
        if (fixes==null) throw new IllegalArgumentException("快照没有定位数据");
        String chosen=record.optString("primary_provider","");
        JSONObject primary=fixes.optJSONObject(chosen);
        if (!usable(primary) || !("gps".equals(chosen)||"network".equals(chosen)||"fused".equals(chosen))) {
            chosen=""; double best=Double.POSITIVE_INFINITY; long time=Long.MIN_VALUE;
            for (String provider:new String[]{"gps","fused","network"}) {
                JSONObject f=fixes.optJSONObject(provider); if (!usable(f)) continue;
                double accuracy=f.optDouble("accuracy"); long stamp=f.optLong("elapsed_nanos",0);
                if (SnapshotPolicy.prefer(accuracy,stamp,best,time)) { chosen=provider;best=accuracy;time=stamp; }
            }
            if (chosen.isEmpty()) throw new IllegalArgumentException("快照没有可用的默认位置");
            primary=fixes.getJSONObject(chosen);record.put("primary_selection","auto_best_accuracy");
        }
        record.put("primary_provider",chosen); record.put("location",new JSONObject(primary.toString())); return record;
    }
    private static boolean usable(JSONObject fix) {
        return fix!=null&&!fix.optBoolean("mock",true)&&SnapshotPolicy.usable(fix.optDouble("lat",Double.NaN),fix.optDouble("lon",Double.NaN),fix.optDouble("accuracy",Double.NaN));
    }
    static boolean remove(SharedPreferences prefs,String id) {
        JSONArray existing = list(prefs), result = new JSONArray();
        for (int i=0;i<existing.length();i++) { JSONObject item=existing.optJSONObject(i); if (item!=null && !id.equals(item.optString("id"))) result.put(item); }
        return prefs.edit().putString(KEY,result.toString()).commit();
    }
    static JSONObject imported(String json) throws Exception {
        if (json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>128*1024) throw new IllegalArgumentException("快照最大 128 KB");
        JSONObject input = new JSONObject(json);
        if (!"location-lab-snapshot/1".equals(input.optString("schema"))) throw new IllegalArgumentException("不是定位快照 JSON");
        JSONObject rawFixes=input.optJSONObject("fixes"), fixes=new JSONObject();
        if (rawFixes==null) throw new IllegalArgumentException("没有定位数据");
        for (String name:new String[]{"gps","network","fused"}) {
            JSONObject raw=rawFixes.optJSONObject(name); if (raw==null) continue;
            double lat=raw.optDouble("lat",Double.NaN),lon=raw.optDouble("lon",Double.NaN),acc=raw.optDouble("accuracy",Double.NaN);
            if (!SnapshotPolicy.usable(lat,lon,acc) || raw.optBoolean("mock",true)) throw new IllegalArgumentException("坐标、精度或来源标志无效");
            JSONObject f=pick(raw,"lat","lon","accuracy","provider","time_ms","elapsed_nanos","mock","altitude_m","speed_mps","bearing_deg");
            f.put("lat",lat);f.put("lon",lon);f.put("accuracy",acc);fixes.put(name,f);
        }
        if (fixes.length()==0) throw new IllegalArgumentException("没有可用的位置来源");
        JSONObject result=new JSONObject(); result.put("schema","location-lab-snapshot/1"); result.put("id",java.util.UUID.randomUUID().toString());
        String name=input.optString("name","导入的快照"); if (name.length()>80 || name.matches("(?s).*\\p{Cntrl}.*")) throw new IllegalArgumentException("名称过长");
        result.put("name",name); result.put("captured_at_ms",input.optLong("captured_at_ms")); result.put("fixes",fixes); result.put("imported",true);
        String primary=input.optString("primary_provider","");
        if (("gps".equals(primary)||"network".equals(primary)||"fused".equals(primary))&&usable(fixes.optJSONObject(primary))) {
            result.put("primary_provider",primary);result.put("primary_selection","imported_default");
        }
        result.put("verification","用户导入，采集时环境和来源真实性未验证"); result.put("replay_support","coordinates_and_accuracy_only");
        JSONObject net=input.optJSONObject("network");
        if (net!=null) { JSONObject clean=pick(net,"observed_at_ms","validated","public_ip_status","replay_support");
            JSONArray transports=net.optJSONArray("transports"),out=new JSONArray();
            if (transports!=null) for (int i=0;i<transports.length()&&i<8;i++) {
                String t=transports.optString(i); if (t.matches("wifi|cellular|ethernet|vpn|bluetooth")) out.put(t);
            }
            clean.put("transports",out); JSONObject wifi=net.optJSONObject("wifi");
            if (wifi!=null) clean.put("wifi",pick(wifi,"status","ssid","bssid","rssi_dbm","frequency_mhz")); result.put("network",clean);
        }
        JSONObject radio=input.optJSONObject("radio");
        if (radio!=null) {
            JSONObject clean=pick(radio,"observed_at_ms","source","replay_support","network_operator","data_network_type","status");
            JSONArray raw=radio.optJSONArray("cells"),cells=new JSONArray();
            if (raw!=null) for (int i=0;i<raw.length()&&i<32;i++) {
                JSONObject cell=raw.optJSONObject(i); if (cell==null) continue;
                JSONObject c=pick(cell,"type","registered","timestamp_elapsed_ms","age_ms_at_observation");
                JSONObject id=cell.optJSONObject("identity"),signal=cell.optJSONObject("signal");
                if (id!=null) { JSONObject ident=pick(id,"MccString","MncString","Ci","Nci","Tac","Pci","Earfcn","Nrarfcn","Lac","Cid","Psc","Uarfcn","Arfcn","Bsic","NetworkId","SystemId","BasestationId","OperatorAlphaLong","OperatorAlphaShort");
                    JSONArray bands=id.optJSONArray("Bands"),copy=new JSONArray(); if (bands!=null) for (int j=0;j<bands.length()&&j<32;j++) if (bands.opt(j) instanceof Number) copy.put(bands.get(j));
                    ident.put("Bands",copy); c.put("identity",ident);
                }
                if (signal!=null) c.put("signal",pick(signal,"Dbm","AsuLevel","Level","Rsrp","Rsrq","Rssnr","SsRsrp","SsRsrq","SsSinr","CsiRsrp","CsiRsrq","CsiSinr"));
                cells.put(c);
            }
            clean.put("cells",cells); result.put("radio",clean);
        }
        return canonical(result);
    }
    private static JSONObject pick(JSONObject input,String...keys) throws Exception {
        JSONObject result=new JSONObject();
        for (String key:keys) {
            Object value=input.opt(key); if (value==null) continue;
            if (value instanceof String) { if (((String)value).length()>512 || ((String)value).matches("(?s).*\\p{Cntrl}.*")) throw new IllegalArgumentException("快照字段文本无效"); }
            else if (value instanceof Number) { if (!Double.isFinite(((Number)value).doubleValue())) throw new IllegalArgumentException("数值无效"); }
            else if (!(value instanceof Boolean) && value!=JSONObject.NULL) throw new IllegalArgumentException("快照字段类型无效");
            result.put(key,value);
        }
        return result;
    }
}
