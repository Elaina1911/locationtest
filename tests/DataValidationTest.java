package dev.pengdeng.locationlab;

import java.nio.file.Files;
import java.nio.file.Paths;
import org.json.JSONArray;
import org.json.JSONObject;

/** Executes the actual report/snapshot parsers with JSON-java, not Android JSON stubs. */
public final class DataValidationTest {
    private static int count;
    private static void check(boolean v,String label) { count++; if (!v) throw new AssertionError(label); }
    private static void rejected(String json,boolean device) throws Exception {
        boolean thrown=false;
        try { if (device) new DeviceProfile(json); else SnapshotStore.imported(json); } catch (Exception e) { thrown=true; }
        check(thrown,"invalid input rejected");
    }
    public static void main(String[] args) throws Exception {
        String source=new String(Files.readAllBytes(Paths.get(args[0])),java.nio.charset.StandardCharsets.UTF_8);
        DeviceProfile actual=new DeviceProfile(source);
        check("2510DRK44C".equals(actual.value("device_model")),"uploaded report imported");
        check("not_collected".equals(actual.status("feishu_internal_did")),"missing DID retained");
        JSONObject credentials=new JSONObject(source); credentials.put("token","not-a-real-token");
        credentials.getJSONObject("fields").put("cookie",new JSONObject().put("status","collected").put("value","not-a-real-cookie"));
        DeviceProfile clean=new DeviceProfile(credentials.toString());
        check(!clean.report.has("token")&&!clean.fields.has("cookie"),"unknown credentials dropped");
        DeviceProfile roundTrip=new DeviceProfile(clean.report.toString());
        check(roundTrip.fields.getJSONObject("device_model").getString("note").equals(clean.fields.getJSONObject("device_model").getString("note")),"notes survive saving and reparsing");
        JSONObject invalid=new JSONObject(source); invalid.getJSONObject("fields").getJSONObject("density_dpi").put("value","420"); rejected(invalid.toString(),true);
        invalid=new JSONObject(source); invalid.put("schema","login-session/1"); rejected(invalid.toString(),true);
        invalid=new JSONObject(source); invalid.getJSONObject("fields").getJSONObject("device_model").put("value",JSONObject.NULL); rejected(invalid.toString(),true);
        rejected(new String(new char[131073]).replace('\0','x'),true);
        JSONObject seed=new JSONObject(new String(Files.readAllBytes(Paths.get(args[1])),java.nio.charset.StandardCharsets.UTF_8));
        check(!seed.getJSONObject("fields").has("collector_android_id"),"bundled profile excludes collector ID");
        check(!seed.getJSONObject("fields").has("active_network_transports"),"bundled profile excludes transient network state");
        JSONObject fix=new JSONObject().put("lat",22.5).put("lon",113.9).put("accuracy",0.7).put("provider","gps").put("mock",false).put("time_ms",10).put("elapsed_nanos",100);
        JSONObject record=new JSONObject().put("schema","location-lab-snapshot/1").put("name","sample").put("fixes",new JSONObject().put("gps",fix));
        record.put("network",new JSONObject().put("transports",new JSONArray().put("wifi").put("secret-value")).put("token","secret").put("wifi",new JSONObject().put("ssid","sample-wifi").put("password","secret")));
        record.put("radio",new JSONObject().put("status","sample").put("cells",new JSONArray().put(new JSONObject().put("type","CellInfoNr").put("identity",new JSONObject().put("Nci",12345678900L).put("token","secret")).put("signal",new JSONObject().put("Dbm",-95)))));
        JSONObject imported=SnapshotStore.imported(record.toString());
        check(imported.optBoolean("imported"),"import provenance explicit");
        check(imported.getJSONObject("fixes").getJSONObject("gps").getDouble("accuracy")==0.7,"recorded precision preserved");
        check(imported.getJSONObject("network").getJSONArray("transports").length()==1,"transport allowlist");
        check(!imported.getJSONObject("network").has("token"),"network unknown fields removed");
        check(!imported.getJSONObject("network").getJSONObject("wifi").has("password"),"WiFi credentials removed");
        JSONObject cell=imported.getJSONObject("radio").getJSONArray("cells").getJSONObject(0);
        check(cell.getJSONObject("identity").getLong("Nci")==12345678900L,"NR 36-bit identity not truncated");
        check(!cell.getJSONObject("identity").has("token"),"radio unknown fields removed");
        check("gps".equals(imported.getString("primary_provider")),"legacy snapshot gets canonical default automatically");
        JSONObject multi=new JSONObject(record.toString());
        multi.getJSONObject("fixes").put("network",new JSONObject(fix.toString()).put("accuracy",50).put("provider","network"));
        multi.getJSONObject("fixes").put("fused",new JSONObject(fix.toString()).put("accuracy",5).put("provider","fused"));
        check("gps".equals(SnapshotStore.imported(multi.toString()).getString("primary_provider")),"smallest accuracy chooses GPS automatically");
        multi.put("primary_provider","network");
        JSONObject explicit=SnapshotStore.imported(multi.toString());
        check("network".equals(explicit.getString("primary_provider")),"advanced default choice persists");
        check(explicit.getJSONObject("location").getDouble("accuracy")==50,"canonical location matches chosen default");
        multi.put("location",new JSONObject(fix.toString()).put("lat",55));
        check(SnapshotStore.imported(multi.toString()).getJSONObject("location").getDouble("lat")==22.5,"untrusted canonical field reconstructed from validated fix");
        multi.put("primary_provider","unknown");
        check("gps".equals(SnapshotStore.imported(multi.toString()).getString("primary_provider")),"invalid default repaired without prompting");
        multi.remove("primary_provider");
        multi.getJSONObject("fixes").getJSONObject("fused").put("accuracy",0.7).put("elapsed_nanos",200);
        check("fused".equals(SnapshotStore.imported(multi.toString()).getString("primary_provider")),"equal accuracy prefers newer measurement");
        multi.getJSONObject("fixes").getJSONObject("fused").put("elapsed_nanos",100);
        check("gps".equals(SnapshotStore.imported(multi.toString()).getString("primary_provider")),"identical accuracy and timestamp use deterministic priority");
        JSONObject onlyNetwork=new JSONObject(record.toString());
        onlyNetwork.put("fixes",new JSONObject().put("network",new JSONObject(fix.toString()).put("provider","network")));
        check("network".equals(SnapshotStore.imported(onlyNetwork.toString()).getString("primary_provider")),"single-source snapshot directly usable");
        JSONObject full=new JSONObject().put("fixes",new JSONObject()
            .put("gps",new JSONObject().put("lat",1).put("lon",2).put("accuracy",3).put("mock",false))
            .put("network",new JSONObject().put("lat",4).put("lon",5).put("accuracy",50).put("mock",false))
            .put("fused",new JSONObject().put("lat",6).put("lon",7).put("accuracy",10).put("mock",false)))
            .put("primary_provider","network").put("wifi",new JSONObject().put("password","never-copy"));
        SnapshotReplay replay=SnapshotReplay.fromRecord(full);
        check(replay.sources.size()==3,"all snapshot providers loaded simultaneously");
        check(replay.sources.get("gps").lat==1&&replay.sources.get("network").lat==4&&replay.sources.get("fused").lat==6,"three distinct provider coordinates preserved");
        check(replay.fallback.lat==4,"backup location retained independently of provider selection");
        SnapshotReplay transferred=new SnapshotReplay(replay.json());
        check(transferred.sources.size()==3&&transferred.sources.get("fused").accuracy==10,"replay transport round-trip");
        check(!replay.json().contains("wifi")&&!replay.json().contains("password"),"only coordinate payload transferred");
        JSONObject malformed=new JSONObject(replay.json());malformed.getJSONObject("sources").getJSONObject("gps").put("lat","not-a-coordinate");
        boolean blocked=false;try{new SnapshotReplay(malformed.toString());}catch(Exception e){blocked=true;}check(blocked,"malformed provider cannot silently become a coordinate");
        malformed=new JSONObject(replay.json()).put("sources",new JSONObject().put("wifi",new JSONObject()));blocked=false;try{new SnapshotReplay(malformed.toString());}catch(Exception e){blocked=true;}check(blocked,"environment-only payload rejected");
        JSONObject oldText=new JSONObject(record.toString());oldText.getJSONObject("fixes").getJSONObject("gps").put("lat","22.5");
        check(SnapshotReplay.fromRecord(SnapshotStore.imported(oldText.toString())).sources.get("gps").lat==22.5,"legacy numeric text normalised at snapshot import");
        invalid=new JSONObject(record.toString()); invalid.getJSONObject("fixes").getJSONObject("gps").put("mock",true); rejected(invalid.toString(),false);
        invalid=new JSONObject(record.toString()); invalid.getJSONObject("fixes").getJSONObject("gps").put("lon",181); rejected(invalid.toString(),false);
        invalid=new JSONObject(record.toString()); invalid.getJSONObject("fixes").getJSONObject("gps").remove("mock"); rejected(invalid.toString(),false);
        rejected(source,false);
        System.out.println("DataValidation: "+count+" checks passed (actual parsers; no phone hooks executed)");
    }
}
