package dev.pengdeng.locationlab;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.telephony.CellInfo;
import android.telephony.TelephonyManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/** Foreground recording only. Previously cached fixes are never promoted to fresh samples. */
public final class LocationSnapshotsActivity extends Activity {
    private static final String[] PROVIDERS = {"gps","network","fused"};
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String,Location> fixes = new LinkedHashMap<>();
    private final Map<String,String> states = new LinkedHashMap<>();
    private final Map<String,LocationListener> listeners = new LinkedHashMap<>();
    private SharedPreferences prefs;
    private LocationManager manager;
    private TextView live, feedback;
    private android.widget.Button captureButton, stopCaptureButton, saveButton;
    private String mode="library", lastNotice="", draftName="";
    private EditText name;
    private LabUi ui;
    private JSONObject radio = new JSONObject();
    private boolean running, waiting;
    private long startNanos, deadline, generation, capturedAt;
    private int ignoredOld;
    private String phase = "尚未采集。请先停止定位替换，再获取新的定位回调。";
    private String pendingExport;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            Bundle b = status();
            if (prefs.getBoolean("enabled",false) || (fresh(b) && "ARMED".equals(b.getString("state")))) {
                cancel(); fixes.clear(); phase="检测到定位替换重新开启，已中止并丢弃本次样本。"; render(); return;
            }
            if (SystemClock.elapsedRealtime() >= deadline) { finishCapture("30 秒采集结束。只保留本次开始后测得的新回调。没有结果可到室外重试。"); return; }
            render(); handler.postDelayed(this,1000);
        }
    };
    @Override public void onCreate(Bundle state) {
        super.onCreate(state); prefs=getSharedPreferences(ControlProvider.PREFS,0); manager=getSystemService(LocationManager.class);
        mode=getIntent().getStringExtra("mode"); if (!"capture".equals(mode)) mode="library";
        if (state!=null) { pendingExport=state.getString("pendingExport"); mode=state.getString("mode",mode); lastNotice=state.getString("lastNotice",""); draftName=state.getString("draftName",""); }
        draw();
    }
    private void draw() {
        if (name!=null) draftName=name.getText().toString();
        name=null;live=null;captureButton=null;stopCaptureButton=null;saveButton=null;
        ui=new LabUi(this); LinearLayout page=ui.page();
        ui.header(page,"capture".equals(mode)?"记录当前位置":"我的位置快照","capture".equals(mode)?"采集后保存，下次可以直接使用":"一份快照，GPS / 网络 / 融合定位一起回放");
        ui.button(page,"返回定位首页",false,v->finish());
        feedback=ui.notice(page);
        ui.message(feedback,"info",lastNotice.isEmpty()?"capture".equals(mode)?"准备记录当前位置":"快照使用方式":"操作结果",
                lastNotice.isEmpty()?"capture".equals(mode)?"先按“开始采集”，收到新定位后再按“保存快照”。":"整份快照会同时使用所有已采集的定位来源，不用三选一。":lastNotice);
        if ("capture".equals(mode)) {
            LinearLayout capture=ui.card(page);ui.section(capture,"新快照");
            ui.text(capture,"名称",13,LabUi.MUTED);
            name=new EditText(this);name.setSingleLine(true);name.setTextSize(18);name.setHint("例如：公司门口");
            name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});
            name.setText(draftName.isEmpty()?new SimpleDateFormat("MM-dd HH:mm",Locale.CHINA).format(new java.util.Date()):draftName);capture.addView(name);
            ui.text(capture,"会申请定位权限；电话状态用于可选的基站记录，拒绝也能保存定位。",13,LabUi.MUTED);
            captureButton=ui.action(capture,"开始采集 · 最多 30 秒","请先恢复真实定位，尽量在室外或窗边采集",true,v->requestStart());
            live=ui.notice(capture);
            saveButton=ui.action(capture,"保存快照","结束采集，保留所有新定位，并自动设置备用位置",true,v->save());
            stopCaptureButton=ui.action(capture,"暂停采集","不再接收新数据；已收到的位置仍可以保存",false,v->finishCapture("采集已暂停。可以保存已收到的位置，也可以重新开始。"));
            ui.text(capture,"权限不足或没有新定位的来源不会补造数据。Wi-Fi、基站、海拔和速度等记录只供查看，目前回放位置与精度。",13,LabUi.MUTED);
            ui.button(page,"查看已保存的快照",false,v->{ if(running||waiting)finishCapture("已退出采集，尚未保存的数据不会自动加入快照。");mode="library";draw(); });
        } else {
            LinearLayout tools=ui.card(page);
            ui.action(tools,"记录新位置","采集当前定位与可读取的网络信息，保存一份快照",false,v->{mode="capture";draw();});
            ui.action(tools,"导入快照文件","读取另一台手机导出的快照；只保存，不自动开始模拟",false,v->{
                Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
                try{startActivityForResult(intent,12);}catch(RuntimeException e){toast("无法打开文件选择器，请重试。");}
            });
            JSONArray saved=SnapshotStore.list(prefs);
            ui.text(page,"已保存 "+saved.length()+" / 30 份",13,LabUi.MUTED);
            if(saved.length()==0){LinearLayout empty=ui.card(page);ui.section(empty,"还没有位置快照");ui.text(empty,"按上面的“记录新位置”采集，或导入已有快照文件。",15,LabUi.MUTED);}
            for(int i=0;i<saved.length();i++){
                JSONObject record=saved.optJSONObject(i);if(record==null)continue;
                LinearLayout card=ui.card(page);ui.section(card,record.optString("name","未命名快照"));
                try{
                    SnapshotStore.canonical(record);JSONObject fix=record.getJSONObject("location");
                    long stamp=record.optLong("captured_at_ms",0);
                    ui.text(card,stamp>0?new SimpleDateFormat("MM-dd HH:mm",Locale.CHINA).format(new java.util.Date(stamp)):"采集时间未记录",12,LabUi.MUTED);
                    ui.text(card,String.format(Locale.US,"%.6f, %.6f",fix.getDouble("lat"),fix.getDouble("lon")),18,LabUi.INK);
                    ui.text(card,SnapshotReplay.fromRecord(record).summary(),13,LabUi.MUTED);
                    ui.action(card,"使用全部定位来源","整份载入，返回首页按“开始模拟”",true,v->choose(record));
                }catch(Exception invalid){ui.text(card,"这份快照没有可用位置，请重新采集。",14,LabUi.MUTED);}
                LinearLayout moreTools=ui.fold(card,"更多操作");
                ui.action(moreTools,"查看详情","查看记录内容、导出文件或调整默认位置",false,v->show(record));
                ui.button(moreTools,"删除",false,v->new AlertDialog.Builder(this).setTitle("删除“"+record.optString("name")+"”？").setMessage("只删除这份快照，不会停止已经运行的模拟。")
                    .setPositiveButton("删除",(d,w)->{if(SnapshotStore.remove(prefs,record.optString("id"))){lastNotice="快照已删除。";draw();}else toast("删除失败，快照仍保留。");}).setNegativeButton("取消",null).show());
            }
        }
        render();
    }
    private static String providerLabel(String provider){return "gps".equals(provider)?"卫星定位":"network".equals(provider)?"网络定位":"fused".equals(provider)?"融合定位":provider;}
    private void toast(String message){lastNotice=message;if(feedback!=null)ui.message(feedback,message.contains("失败")||message.contains("不能")?"error":"info","操作结果",message);}
    private Bundle status() { try { return getContentResolver().call(ControlProvider.URI,"status",null,null); } catch (RuntimeException e) { return null; } }
    private boolean fresh(Bundle b) { long age=b==null?-1:SystemClock.elapsedRealtime()-b.getLong("heartbeat",-100000); return age>=0&&age<8000; }
    private void requestStart() {
        if (running || waiting) { toast("正在采集或等待模块停止"); return; }
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.READ_PHONE_STATE)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.READ_PHONE_STATE},22); return;
        }
        guardStart();
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] granted) {
        super.onRequestPermissionsResult(request,permissions,granted);
        if (request!=22) return;
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED
                ||checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED) guardStart();
        else { phase="未授权定位，无法采集。电话状态权限可选，拒绝时部分基站信息不可用。"; render(); }
    }
    private void guardStart() {
        Bundle b=status();
        if (prefs.getBoolean("enabled",false)||(fresh(b)&&"ARMED".equals(b.getString("state")))) {
            new AlertDialog.Builder(this).setTitle("先停止定位替换？").setMessage("录制真实环境前，需停止本模块替换并等待系统确认。旧缓存仍会被排除。")
                    .setPositiveButton("停止并等待",(d,w) -> {
                        if (!prefs.edit().putBoolean("enabled",false).putString("locationRevision",java.util.UUID.randomUUID().toString()).commit()) { toast("停止配置保存失败"); return; }
                        waiting=true; phase="正在等待系统确认替换已停止…"; render(); waitOff(SystemClock.elapsedRealtime()+10000);
                    }).setNegativeButton("取消",null).show(); return;
        }
        if (fresh(b)&&!"OBSERVE".equals(b.getString("state"))) { toast("模块状态异常，请先停用模块再记录真实位置"); return; }
        start();
    }
    private void waitOff(long deadline) {
        handler.postDelayed(() -> {
            if (!waiting) return;
            Bundle b=status();
            if (fresh(b)&&"OBSERVE".equals(b.getString("state"))) { waiting=false; start(); }
            else if (SystemClock.elapsedRealtime()>=deadline) { waiting=false; phase="未能确认模块停止，未开始采集。请停用模块后重试。"; render(); }
            else waitOff(deadline);
        },1000);
    }
    private void start() {
        cancel(); fixes.clear(); states.clear(); ignoredOld=0;
        if (manager==null||!manager.isLocationEnabled()) { phase="请先打开系统位置开关"; render(); return; }
        running=true; startNanos=SystemClock.elapsedRealtimeNanos(); capturedAt=System.currentTimeMillis(); deadline=SystemClock.elapsedRealtime()+30000;
        long token=++generation; phase="正在采集新回调，GPS 建议在室外获取。";
        for (String provider:PROVIDERS) {
            try {
                if (!manager.getAllProviders().contains(provider)) { states.put(provider,"系统未提供"); continue; }
                if (!manager.isProviderEnabled(provider)) { states.put(provider,"来源已关闭"); continue; }
                LocationListener listener=new LocationListener() {
                    @Override public void onLocationChanged(Location fix) {
                        if (!running||token!=generation) return;
                        if (prefs.getBoolean("enabled",false)) { cancel(); fixes.clear(); phase="定位替换已开启，本次样本已丢弃"; render(); return; }
                        if (!SnapshotPolicy.fresh(fix.getElapsedRealtimeNanos(),startNanos,SystemClock.elapsedRealtimeNanos(),fix.isMock())) { ignoredOld++; render(); return; }
                        if (!fix.hasAccuracy()||!SnapshotPolicy.usable(fix.getLatitude(),fix.getLongitude(),fix.getAccuracy())) { states.put(provider,"收到无效坐标或不支持的精度"); render(); return; }
                        fixes.put(provider,new Location(fix)); states.put(provider,"已收到本次新回调"); render();
                    }
                };
                listeners.put(provider,listener); manager.requestLocationUpdates(provider,1000,0,listener,Looper.getMainLooper()); states.put(provider,"等待新回调");
            } catch (RuntimeException e) { states.put(provider,"无权限或系统暂不可用"); }
        }
        radio=new JSONObject();
        try {
            TelephonyManager tm=getSystemService(TelephonyManager.class);
            if (tm==null) throw new IllegalStateException();
            radio=NetworkSnapshot.radio(this,tm.getAllCellInfo(),"cached_or_unspecified");
            tm.requestCellInfoUpdate(getMainExecutor(),new TelephonyManager.CellInfoCallback() {
                @Override public void onCellInfo(List<CellInfo> cells) { if (running&&token==generation) { radio=NetworkSnapshot.radio(LocationSnapshotsActivity.this,cells,"request_callback_not_guaranteed_fresh"); render(); } }
                @Override public void onError(int code,Throwable detail) { if (running&&token==generation) { try { radio.put("refresh_status","unavailable_or_rate_limited"); } catch (Exception ignored) {} render(); } }
            });
        } catch (RuntimeException e) {
            try { radio.put("status","permission_or_system_restriction"); radio.put("cells",new JSONArray()); } catch (Exception ignored) {}
        }
        handler.post(tick); render();
    }
    private void cancel() {
        running=false; waiting=false; generation++; handler.removeCallbacks(tick);
        if (manager!=null) for (LocationListener listener:listeners.values()) try { manager.removeUpdates(listener); } catch (RuntimeException ignored) {}
        listeners.clear();
    }
    private void finishCapture(String message) { cancel(); phase=message; render(); }
    private void render() {
        if(captureButton!=null){captureButton.setEnabled(!running&&!waiting);captureButton.setAlpha(captureButton.isEnabled()?1f:0.45f);}
        if(stopCaptureButton!=null){stopCaptureButton.setEnabled(running||waiting);stopCaptureButton.setAlpha(stopCaptureButton.isEnabled()?1f:0.45f);}
        if(saveButton!=null){saveButton.setEnabled(!fixes.isEmpty()&&!waiting);saveButton.setAlpha(saveButton.isEnabled()?1f:0.45f);}
        if(live==null)return;
        StringBuilder text=new StringBuilder(phase);
        if(running)text.append("\n剩余 ").append(Math.max(0,(deadline-SystemClock.elapsedRealtime()+999)/1000)).append(" 秒");
        for(String provider:PROVIDERS){String state=states.getOrDefault(provider,"未开始");Location fix=fixes.get(provider);text.append("\n").append(providerLabel(provider)).append("：").append(fix!=null?"已收到新定位":state);}
        JSONArray cells=radio.optJSONArray("cells");text.append("\n基站：").append(cells==null?0:cells.length()).append(" 条可用记录（不回放）");
        if(ignoredOld>0)text.append("\n已忽略 ").append(ignoredOld).append(" 次旧数据或模拟标记回调");
        String heading=waiting?"等待恢复真实定位":running?fixes.isEmpty()?"正在获取位置":"已收到位置，可以保存":fixes.isEmpty()?"尚无可保存的位置":"已暂停，可以保存";
        ui.message(live,fixes.isEmpty()?"info":"success",heading,text.toString());
    }
    private void save() {
        if (fixes.isEmpty()) { toast("尚无本次新定位，不能将旧缓存保存为正常位置"); return; }
        Bundle b=status();
        if (prefs.getBoolean("enabled",false)||(fresh(b)&&"ARMED".equals(b.getString("state")))) { toast("定位替换正在运行，请重新停止并采集"); return; }
        finishCapture("采集已停止，正在准备保存。");
        boolean near=false;
        if (prefs.contains("lat")&&prefs.contains("lon")) for (Location fix:fixes.values()) {
            float[] d=new float[1]; Location.distanceBetween(fix.getLatitude(),fix.getLongitude(),Double.longBitsToDouble(prefs.getLong("lat",0)),Double.longBitsToDouble(prefs.getLong("lon",0)),d);
            if (d[0]<Math.max(30,fix.getAccuracy())) near=true;
        }
        if (near) new AlertDialog.Builder(this).setTitle("位置接近上次模拟点").setMessage("无法排除先前模拟缓存的影响。请确认已恢复真实定位；保存记录本身不证明位置真实。")
                .setPositiveButton("仍然保存",(d,w) -> persist(true)).setNegativeButton("重新采集",(d,w) -> guardStart()).show();
        else persist(false);
    }
    private void persist(boolean cacheWarning) {
        try {
            JSONObject record=new JSONObject(),savedFixes=new JSONObject();
            for (Map.Entry<String,Location> f:fixes.entrySet()) savedFixes.put(f.getKey(),SnapshotStore.fix(f.getValue()));
            String label=name.getText().toString().trim(); if (label.isEmpty()) label="未命名快照";
            record.put("schema","location-lab-snapshot/1"); record.put("id",java.util.UUID.randomUUID().toString()); record.put("name",label);
            record.put("captured_at_ms",capturedAt); record.put("saved_at_ms",System.currentTimeMillis()); record.put("fixes",savedFixes);
            record.put("network",NetworkSnapshot.network(this)); record.put("radio",radio); record.put("possible_previous_cache_influence",cacheWarning);
            record.put("verification","new_callbacks_after_capture_start_only_not_proof_of_real_location"); record.put("replay_support","coordinates_and_accuracy_only");
            if (SnapshotStore.add(prefs,record)) { lastNotice="已保存“"+label+"”。所有定位来源已保存，备用位置也已设置。"; mode="library"; draw(); } else toast("保存失败");
        } catch (Exception e) { toast("保存失败："+e.getClass().getSimpleName()); }
    }
    private void choose(JSONObject record) {
        if(running||waiting){toast("请先暂停采集。");return;}
        try{
            SnapshotStore.canonical(record);JSONObject fix=record.getJSONObject("location");
            Intent result=new Intent().putExtra("lat",fix.getDouble("lat")).putExtra("lon",fix.getDouble("lon"))
                .putExtra("accuracy",(float)Math.max(1,fix.getDouble("accuracy"))).putExtra("activate",false)
                .putExtra("snapshotId",record.optString("id")).putExtra("snapshotName",record.optString("name","快照位置"));
            result.putExtra("snapshotReplay",SnapshotReplay.fromRecord(record).json());setResult(RESULT_OK,result);finish();
        }catch(Exception e){toast("此快照没有可用的位置数据，请重新采集。");}
    }
    private void show(JSONObject record) {
        try{
            SnapshotStore.canonical(record);final AlertDialog[] opened=new AlertDialog[1];JSONObject fix=record.getJSONObject("location");LinearLayout panel=ui.column();panel.setPadding(ui.dp(20),ui.dp(10),ui.dp(20),ui.dp(20));
            ui.text(panel,"备用位置："+providerLabel(record.optString("primary_provider"))+String.format(Locale.US,"\n%.7f, %.7f\n精度 %.1f 米",fix.getDouble("lat"),fix.getDouble("lon"),fix.getDouble("accuracy")),16,LabUi.INK);
            JSONObject radioData=record.optJSONObject("radio"),network=record.optJSONObject("network");JSONArray cells=radioData==null?null:radioData.optJSONArray("cells");
            ui.text(panel,"网络记录："+(network==null?"未记录":network.optJSONArray("transports"))+"\n基站记录："+(cells==null?0:cells.length())+" 条\n这些环境信息仅保存查看，不参与位置回放。",14,LabUi.MUTED);
            ui.action(panel,"设置缺失来源的备用位置","只用于未采集或未知来源，不会关闭其他来源",false,v->{if(opened[0]!=null)opened[0].dismiss();editPrimary(record);});
            ui.button(panel,"查看完整技术数据",false,v->{TextView text=new TextView(this);text.setText(record.toString());text.setTextIsSelectable(true);text.setPadding(ui.dp(16),ui.dp(16),ui.dp(16),ui.dp(16));text.setTextSize(12);android.widget.ScrollView scroll=new android.widget.ScrollView(this);scroll.addView(text);new AlertDialog.Builder(this).setTitle("技术数据").setView(scroll).setPositiveButton("关闭",null).show();});
            android.widget.ScrollView scroll=new android.widget.ScrollView(this);scroll.addView(panel);
            opened[0]=new AlertDialog.Builder(this).setTitle(record.optString("name")).setView(scroll).setPositiveButton("导出快照文件",(d,w)->{
                pendingExport=record.toString();Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"location-snapshot-"+record.optLong("captured_at_ms")+".json");
                try{startActivityForResult(intent,11);}catch(RuntimeException e){pendingExport=null;toast("无法打开文件选择器。");}
            }).setNegativeButton("关闭",null).show();
        }catch(Exception e){toast("这份快照无法读取，请重新导入或采集。");}
    }
    private void editPrimary(JSONObject record){
        JSONObject available=record.optJSONObject("fixes");if(available==null)return;
        java.util.ArrayList<String> keys=new java.util.ArrayList<>(),labels=new java.util.ArrayList<>();
        for(String provider:PROVIDERS){JSONObject fix=available.optJSONObject(provider);if(fix==null||!SnapshotPolicy.usable(fix.optDouble("lat",Double.NaN),fix.optDouble("lon",Double.NaN),fix.optDouble("accuracy",Double.NaN)))continue;keys.add(provider);labels.add(providerLabel(provider)+String.format(Locale.US," · 精度 %.1f 米",fix.optDouble("accuracy")));}
        new AlertDialog.Builder(this).setTitle("选择备用位置（其他来源仍全部启用）").setItems(labels.toArray(new String[0]),(d,index)->{
            try{record.put("primary_provider",keys.get(index));record.put("primary_selection","manual");if(SnapshotStore.add(prefs,record)){lastNotice="备用位置已更新。GPS、网络、融合定位仍全部启用。";draw();}else toast("默认位置保存失败。");}catch(Exception e){toast("默认位置保存失败。");}
        }).setNegativeButton("取消",null).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (result!=RESULT_OK||data==null||data.getData()==null) { if (request==11) pendingExport=null; return; }
        if (request==11) {
            String json=pendingExport; pendingExport=null; if (json==null) { toast("导出已过期，请重试"); return; }
            try (OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")) { if (out==null) throw new java.io.IOException(); out.write(json.getBytes(StandardCharsets.UTF_8)); toast("已导出；文件包含坐标和网络环境，请按需分享"); }
            catch (Exception e) { toast("导出失败"); }
        } else if (request==12) {
            android.net.Uri uri=data.getData();
            new Thread(() -> {
                try (InputStream in=getContentResolver().openInputStream(uri); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                    if (in==null) throw new java.io.IOException(); byte[] bytes=new byte[4096]; int n;
                    while ((n=in.read(bytes))!=-1) { if (out.size()+n>128*1024) throw new IllegalArgumentException("快照最大 128 KB"); out.write(bytes,0,n); }
                    JSONObject imported=SnapshotStore.imported(new String(out.toByteArray(),StandardCharsets.UTF_8));
                    runOnUiThread(() -> { if (isFinishing()||isDestroyed()) return;
                        new AlertDialog.Builder(this).setTitle("导入 "+imported.optString("name")+"？").setMessage("只保存快照，不立即开启模拟。外部文件的原始采集环境无法验证。")
                                .setPositiveButton("导入",(d,w) -> { if (SnapshotStore.add(prefs,imported)) { draw(); toast("快照已导入"); } else toast("保存失败"); }).setNegativeButton("取消",null).show();
                    });
                } catch (Exception e) { runOnUiThread(() -> { if (!isFinishing()&&!isDestroyed()) toast("导入失败："+(e instanceof IllegalArgumentException?e.getMessage():e.getClass().getSimpleName())); }); }
            },"location-snapshot-import").start();
        }
    }
    @Override protected void onSaveInstanceState(Bundle state) { super.onSaveInstanceState(state); state.putString("pendingExport",pendingExport); state.putString("mode",mode); state.putString("lastNotice",lastNotice); state.putString("draftName",name==null?draftName:name.getText().toString()); }
    @Override protected void onPause() { if (running||waiting) finishCapture("已离开采集页面，前台采集自动停止。"); super.onPause(); }
    @Override protected void onDestroy() { cancel(); handler.removeCallbacksAndMessages(null); super.onDestroy(); }
}
