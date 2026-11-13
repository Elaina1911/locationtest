package dev.pengdeng.locationlab;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.graphics.Color;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.Editable;
import java.util.Locale;

public final class MainActivity extends Activity {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private LabUi ui;
    private TextView stateTitle,stateNote,feedback,target,details;
    private EditText latitude,longitude,accuracy;
    private Button startButton;
    private CheckBox compatibility;
    private boolean programmatic;
    private String selectedId="",selectedName="手动坐标",pendingRevision="",pendingAction="";
    private long pendingAt;
    private String selectedReplay="";
    private final Runnable tick=new Runnable(){ @Override public void run(){ updateStatus();handler.postDelayed(this,1000); }};
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);prefs=getSharedPreferences(ControlProvider.PREFS,0);DeviceProfile.seed(this);ui=new LabUi(this);
        selectedId=prefs.getString("activeSnapshotId","");selectedName=prefs.getString("activeLocationName","手动坐标");
        if(state!=null){ selectedId=state.getString("selectedId",selectedId);selectedName=state.getString("selectedName",selectedName);pendingRevision=state.getString("pendingRevision","");pendingAction=state.getString("pendingAction","");pendingAt=state.getLong("pendingAt"); }
        selectedReplay=state==null?prefs.getString("snapshotReplay",""):state.getString("selectedReplay","");
        LinearLayout page=ui.page();ui.header(page,"定位实验室","定位 · 设备 · 打卡记录");
        ui.nav(page,"定位",()->{},()->startActivity(new Intent(this,DeviceProfileActivity.class)),()->startActivity(new Intent(this,DiagnosticActivity.class)));
        LinearLayout status=ui.card(page);stateTitle=ui.section(status,"正在检查连接");stateNote=ui.text(status,"",14,LabUi.MUTED);
        feedback=ui.notice(status);feedback.setVisibility(View.GONE);
        if(state!=null&&!state.getString("feedback","").isEmpty()){ feedback.setVisibility(View.VISIBLE);ui.message(feedback,"info","上次操作",state.getString("feedback")); }
        LinearLayout location=ui.card(page);ui.section(location,"当前位置配置");target=ui.text(location,"",16,LabUi.INK);
        ui.action(location,"选择已保存的快照","载入整份快照，GPS、网络、融合定位同时使用",false,v->startActivityForResult(new Intent(this,LocationSnapshotsActivity.class).putExtra("mode","library"),101));
        ui.action(location,"记录当前位置","采集真实定位及网络信息，保存为新快照",false,v->startActivityForResult(new Intent(this,LocationSnapshotsActivity.class).putExtra("mode","capture"),101));
        LinearLayout combined=ui.fold(location,"同时配置设备与 ID");
        ui.action(combined,"一键应用设备、定位和 ID","使用当前所选位置与内置设备档案，统一运行 30 分钟",true,v->{
            try{String rev=OneClickSettings.apply(this,Double.parseDouble(latitude.getText().toString().trim()),Double.parseDouble(longitude.getText().toString().trim()),Float.parseFloat(accuracy.getText().toString().trim()),selectedReplay,selectedId,selectedName);
                programmatic=true;compatibility.setChecked(true);programmatic=false;command(rev,"startAll");notice("info","一键设置已保存","定位、型号和小程序 ID 已统一下发；实际生效请查看设备页分项状态。档案未提供飞书 Android ID，已关闭该项。");updateStatus();
            }catch(Exception e){notice("error","一键设置未完成",e instanceof NumberFormatException?"请先选择位置或填写完整的纬度、经度与精度。":e instanceof IllegalArgumentException?e.getMessage():"配置读取或保存失败，请查看连接诊断。");}
        });
        ui.action(combined,"停止全部模拟","停止定位、设备参数、小程序 ID 和 Android ID 的后续替换",false,v->{
            if(OneClickSettings.stop(this)){command(prefs.getString("locationRevision",""),"stop");notice("info","停止设置已保存","等待各进程确认停止，应用已有缓存可能继续保留。");updateStatus();}
            else notice("error","停止设置未确认保存","请检查分项状态后重试。");
        });
        startButton=ui.action(location,"开始模拟","使用上面的位置，持续 30 分钟",true,v->enable());
        ui.action(location,"停止模拟","停止后续位置替换；目标应用缓存可能稍后更新",false,v->stop());
        LinearLayout manual=ui.fold(page,"地图与手动坐标");
        LinearLayout inputs=ui.column();inputs.setVisibility(View.GONE);
        ui.action(manual,"地图选点","在地图选好位置，返回后再按“开始模拟”",false,v->openMap());
        ui.action(manual,"手动填写坐标","展开纬度、经度与精度；坐标使用 WGS84",false,v->{inputs.setVisibility(inputs.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);});
        manual.addView(inputs);
        latitude=field(inputs,"纬度（−90 至 90）",state==null?saved("lat"):state.getString("lat",saved("lat")));
        longitude=field(inputs,"经度（−180 至 180）",state==null?saved("lon"):state.getString("lon",saved("lon")));
        accuracy=field(inputs,"精度 / 米（1 至 10000）",state==null?Float.toString(prefs.getFloat("accuracy",10)):state.getString("accuracy","10"));
        TextWatcher watcher=new TextWatcher(){ @Override public void beforeTextChanged(CharSequence s,int a,int c,int f){} @Override public void onTextChanged(CharSequence s,int a,int b,int c){ if(!programmatic){selectedId="";selectedName="手动坐标";selectedReplay="";renderTarget();}} @Override public void afterTextChanged(Editable e){} };
        latitude.addTextChangedListener(watcher);longitude.addTextChangedListener(watcher);accuracy.addTextChangedListener(watcher);
        LinearLayout options=ui.card(page);ui.section(options,"设备与检查");
        ui.action(options,"打卡记录","读取日志，点击查看打卡状态与异常详情",false,v->startActivity(new Intent(this,LocalRiskActivity.class)));
        ui.action(options,"飞书设备信息","管理原机档案，单独开启型号和名称等基础参数模拟",false,v->startActivity(new Intent(this,DeviceProfileActivity.class)));
        compatibility=new CheckBox(this);compatibility.setText("高德 / 飞书定位兼容");compatibility.setTextColor(LabUi.INK);compatibility.setChecked(prefs.getBoolean("appCompat",true));
        compatibility.setOnCheckedChangeListener((b,on)->{ if(programmatic)return;if(prefs.edit().putBoolean("appCompat",on).commit())notice("success",on?"应用定位兼容已打开":"应用定位兼容已关闭","此选项不负责启动或停止系统定位模拟。");else notice("error","设置保存失败","请重试。"); });options.addView(compatibility);
        ui.action(options,"检查定位是否被替换","打开诊断页，分别检查实时定位和缓存",false,v->startActivity(new Intent(this,DiagnosticActivity.class)));
        details=ui.text(options,"",12,LabUi.MUTED);details.setVisibility(View.GONE);details.setTextIsSelectable(true);
        ui.button(options,"显示 / 隐藏技术详情",false,v->details.setVisibility(details.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));
        ui.help(page,"使用说明","快照回放位置与精度。Wi-Fi 和基站数据只记录，不参与模拟。各项模拟状态请分别检查。");
        renderTarget();
    }
    private EditText field(LinearLayout parent,String label,String value){ui.text(parent,label,13,LabUi.MUTED);EditText e=new EditText(this);e.setSingleLine(true);e.setTextSize(18);e.setTextColor(LabUi.INK);e.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_SIGNED|InputType.TYPE_NUMBER_FLAG_DECIMAL);e.setText(value);e.setBackground(ui.background(Color.rgb(244,247,249),12));e.setPadding(ui.dp(12),ui.dp(10),ui.dp(12),ui.dp(10));parent.addView(e);return e;}
    private String saved(String key){return prefs.contains(key)?Double.toString(Double.longBitsToDouble(prefs.getLong(key,0))):"";}
    private Bundle status(){try{return getContentResolver().call(ControlProvider.URI,"status",null,null);}catch(RuntimeException e){return null;}}
    private boolean fresh(Bundle b){long age=b==null?-1:SystemClock.elapsedRealtime()-b.getLong("heartbeat",-100000);return age>=0&&age<8000;}
    private void notice(String kind,String title,String body){feedback.setVisibility(View.VISIBLE);ui.message(feedback,kind,title,body);}
    private void renderTarget(){if(target==null||latitude==null)return;try{double lat=Double.parseDouble(latitude.getText().toString()),lon=Double.parseDouble(longitude.getText().toString());float acc=Float.parseFloat(accuracy.getText().toString());if(!SessionPolicy.coordinatesValid(lat,lon,acc))throw new IllegalArgumentException();target.setText(selectedName+(selectedReplay.isEmpty()?String.format(Locale.US,"\n%.6f, %.6f\n精度 %.1f 米",lat,lon,acc):"\n全部定位来源一起回放\n"+new SnapshotReplay(selectedReplay).summary()+String.format(Locale.US,"\n备用位置 %.6f, %.6f",lat,lon)));}catch(Exception e){target.setText("尚未选择位置\n请选择快照、地图选点，或手动填写坐标。");}}
    private void openMap(){Intent i=new Intent(this,DomesticMapActivity.class);try{i.putExtra("lat",Double.parseDouble(latitude.getText().toString())).putExtra("lon",Double.parseDouble(longitude.getText().toString()));}catch(IllegalArgumentException ignored){}startActivityForResult(i,100);}
    private void enable(){
        Bundle b=status();if(!fresh(b)||b.getInt("backendVersion")<12||!("OBSERVE".equals(b.getString("state"))||"ARMED".equals(b.getString("state")))){notice("error","还不能开始模拟","请在 Vector 启用模块并重启手机，等待此页显示模块已连接。");return;}
        try{
            double lat=Double.parseDouble(latitude.getText().toString().trim()),lon=Double.parseDouble(longitude.getText().toString().trim());float acc=Float.parseFloat(accuracy.getText().toString().trim());
            if(!SessionPolicy.coordinatesValid(lat,lon,acc))throw new IllegalArgumentException();
            String replay="";
            if(!selectedReplay.isEmpty()){
                SnapshotReplay parsed=new SnapshotReplay(selectedReplay);
                if(Double.compare(parsed.fallback.lat,lat)!=0||Double.compare(parsed.fallback.lon,lon)!=0||Float.compare(parsed.fallback.accuracy,acc)!=0)throw new IllegalArgumentException();
                replay=parsed.json();
            }
            String revision=java.util.UUID.randomUUID().toString();
            if(!prefs.edit().putLong("lat",Double.doubleToRawLongBits(lat)).putLong("lon",Double.doubleToRawLongBits(lon)).putFloat("accuracy",acc)
                    .putLong("wall",System.currentTimeMillis()).putLong("elapsed",SystemClock.elapsedRealtime()).putLong("duration",SessionPolicy.MAX_LEASE_MS).putBoolean("enabled",true)
                    .putString("locationRevision",revision).putString("snapshotReplay",replay).putString("activeSnapshotId",selectedId).putString("activeLocationName",selectedName).commit()){notice("error","没有开始模拟","配置保存失败，原设置未确认改变。");return;}
            command(revision,"start");notice("info","正在开启模拟","已保存“"+selectedName+"”，等待模块确认。");updateStatus();
        }catch(Exception e){notice("error","没有更新模拟位置","请先选择快照或填写有效的纬度、经度与精度。");}
    }
    private void stop(){String revision=java.util.UUID.randomUUID().toString();if(!prefs.edit().putBoolean("enabled",false).putString("locationRevision",revision).commit()){notice("error","停止操作没有保存","请重试；必要时在 Vector 停用模块并重启。");return;}command(revision,"stop");notice("info","正在停止模拟","等待模块确认停止，当前应用的位置缓存可能稍后才更新。");updateStatus();}
    private void command(String revision,String action){pendingRevision=revision;pendingAction=action;pendingAt=SystemClock.elapsedRealtime();}
    private void updateStatus(){
        Bundle b=status();boolean connected=fresh(b);boolean lease=b!=null&&SessionPolicy.active(prefs.getBoolean("enabled",false),Double.longBitsToDouble(prefs.getLong("lat",0)),Double.longBitsToDouble(prefs.getLong("lon",0)),prefs.getFloat("accuracy",10),prefs.getLong("wall",0),prefs.getLong("elapsed",0),prefs.getLong("duration",0),b.getLong("hookStartWall"),b.getLong("hookStart"),System.currentTimeMillis(),SystemClock.elapsedRealtime());
        String revision=prefs.getString("locationRevision","");String state=RunStatePolicy.location(connected,b==null?0:b.getInt("backendVersion"),prefs.getBoolean("enabled",false),lease,revision,b==null?null:b.getString("appliedRevision"),b==null?null:b.getString("state"),b==null?null:b.getString("lastRewriteRevision"));
        boolean appsStopping=false;
        if("STOPPED".equals(state)&&b!=null){java.util.ArrayList<Bundle> apps=b.getParcelableArrayList("appProcesses",Bundle.class);if(apps!=null)for(Bundle app:apps)if(RunStatePolicy.appStopPending(app.getBoolean("active"),SystemClock.elapsedRealtime()-app.getLong("heartbeat")))appsStopping=true;}
        if(appsStopping)state="STOPPING";
        String activeName=prefs.getString("activeLocationName","手动坐标");
        switch(state){
            case "DISCONNECTED":stateTitle.setText("定位模块未连接");stateNote.setText("未 Root 原机仍可记录快照；模拟需要在目标机启用 Vector 模块并重启。");break;
            case "UPGRADE":stateTitle.setText("需要重启以完成升级");stateNote.setText("安装包已更新，但系统中还是旧模块。请重启手机。");break;
            case "FAULT":stateTitle.setText("模块异常，无法确认运行");stateNote.setText("请停止模拟，在 Vector 检查作用域和日志。");break;
            case "STARTING":stateTitle.setText(SystemClock.elapsedRealtime()-prefs.getLong("elapsed",0)>10000?"开启设置尚未被确认":"正在开启 / 更新模拟");stateNote.setText("等待模块接收当前位置设置，尚未确认开启。");break;
            case "STOPPING":stateTitle.setText(appsStopping?"系统已停止 · 等待应用同步":"正在停止模拟");stateNote.setText(appsStopping?"等待已打开的高德 / 飞书兼容层停止替换。":prefs.getBoolean("enabled",false)?"本次时间已到，等待模块更新关闭状态。":"停止设置已保存，等待模块确认。");break;
            case "EXPIRED":stateTitle.setText("本次模拟已到期");stateNote.setText("30 分钟已结束。需要继续时，请重新按“开始模拟”。");break;
            case "PROCESSED":case "RUNNING":
                stateTitle.setText("PROCESSED".equals(state)?"模拟运行中 · 已处理定位请求":"模拟已开启 · 等待定位请求");
                long left=Math.max(0,(SessionPolicy.MAX_LEASE_MS-(SystemClock.elapsedRealtime()-prefs.getLong("elapsed",0)))/1000);
                stateNote.setText(activeName+(b.getInt("replaySourceCount")>0?" · 全来源快照":"")+" · 剩余 "+left/60+"分"+left%60+"秒\n"+("PROCESSED".equals(state)?"模块已按本次设置处理定位；目标应用显示仍需实际检查。":"请打开地图或需要使用定位的应用。"));break;
            default:stateTitle.setText("模拟已停止");stateNote.setText("模块已连接。选择一个位置后，按“开始模拟”。");
        }
        boolean waiting=!pendingRevision.isEmpty()&&SystemClock.elapsedRealtime()-pendingAt<10000;
        boolean ready=connected&&b.getInt("backendVersion")>=12&&("OBSERVE".equals(b.getString("state"))||"ARMED".equals(b.getString("state")));
        if(!pendingRevision.isEmpty()){
            boolean acknowledged=connected&&pendingRevision.equals(b.getString("appliedRevision"));
            if(acknowledged&&("start".equals(pendingAction)||"startAll".equals(pendingAction))&&("RUNNING".equals(state)||"PROCESSED".equals(state))){boolean all="startAll".equals(pendingAction);pendingRevision="";notice("success",all?"定位已确认开启":"模块已确认开启定位模拟",all?"设备参数和小程序 ID 请到设备页分别查看确认与处理状态。":"正在使用“"+activeName+"”。可打开目标应用检查实际位置。");}
            else if(acknowledged&&"stop".equals(pendingAction)&&"STOPPED".equals(state)){pendingRevision="";notice("success","模块已确认停止模拟","后续定位不再替换；目标应用收到真实定位后才会更新缓存。");}
            else if(!waiting){pendingRevision="";notice("warning","尚未收到模块确认","设置已经保存，但不能确认执行结果。请检查连接后重试。");}
        }
        waiting=!pendingRevision.isEmpty()&&SystemClock.elapsedRealtime()-pendingAt<10000;
        startButton.setEnabled(ready&&!waiting);startButton.setAlpha(startButton.isEnabled()?1f:0.5f);
        ui.actionText(startButton,waiting?"正在等待模块确认…":!ready?"模块连接后才能开始":lease?"更新模拟位置":"开始模拟",!ready?"可先选择位置或记录快照":lease?"应用上面的位置，并重新计时 30 分钟":(selectedReplay.isEmpty()?"使用上面的位置，持续 30 分钟":"全部已采集定位来源同时回放，持续 30 分钟"),true);
        if(b!=null)details.setText("后端版本："+b.getInt("backendVersion")+"\n报告替换："+b.getLong("replaced")+" · 缓存读取覆盖："+b.getLong("cacheReplaced")+"\n回调覆盖："+b.getLong("deliveryReplaced")+"\n"+b.getString("appStats","尚无应用心跳"));
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if((request!=100&&request!=101)||result!=RESULT_OK||data==null)return;
        double lat=data.getDoubleExtra("lat",Double.NaN),lon=data.getDoubleExtra("lon",Double.NaN);float acc=request==101?data.getFloatExtra("accuracy",Float.NaN):10;
        if(!SessionPolicy.coordinatesValid(lat,lon,acc)){notice("error","未使用返回的位置","坐标或精度不正确，请重新选择。");return;}
        programmatic=true;latitude.setText(Double.toString(lat));longitude.setText(Double.toString(lon));accuracy.setText(Float.toString(acc));programmatic=false;
        selectedId=request==101?data.getStringExtra("snapshotId"):"";if(selectedId==null)selectedId="";
        selectedName=request==101?data.getStringExtra("snapshotName"):"地图选点";if(selectedName==null)selectedName="快照位置";selectedReplay=request==101?data.getStringExtra("snapshotReplay"):"";if(selectedReplay==null)selectedReplay="";renderTarget();
        notice("success","已选择“"+selectedName+"”","这是准备使用的位置；开始后才会替换定位。");if(request==101&&data.getBooleanExtra("activate",false))enable();
    }
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putString("lat",latitude.getText().toString());b.putString("lon",longitude.getText().toString());b.putString("accuracy",accuracy.getText().toString());b.putString("selectedId",selectedId);b.putString("selectedReplay",selectedReplay);b.putString("selectedName",selectedName);b.putString("pendingRevision",pendingRevision);b.putString("pendingAction",pendingAction);b.putLong("pendingAt",pendingAt);b.putString("feedback",feedback.getVisibility()==View.VISIBLE?feedback.getText().toString():"");}
    @Override protected void onResume(){super.onResume();handler.removeCallbacks(tick);handler.post(tick);}
    @Override protected void onPause(){handler.removeCallbacks(tick);super.onPause();}
}
