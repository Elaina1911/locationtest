package dev.pengdeng.locationlab;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public final class DeviceProfileActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView runtime, stateTitle, stateNote, feedback, connectionSummary, miniappStatus, androidIdStatus, oneClickLocationStatus, systemInfoCoverage;
    private String pendingReport;
    private String lastMessage="", pendingRevision="", pendingAction="";
    private long pendingAt;

    private SharedPreferences prefs;
    private LabUi ui;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            updateStatus();
            handler.postDelayed(this, 2000);
        }
    };
    @Override public void onCreate(Bundle state) { super.onCreate(state); DeviceProfile.seed(this); prefs = getSharedPreferences(ControlProvider.PREFS, 0); if(state!=null){lastMessage=state.getString("lastMessage","");pendingRevision=state.getString("pendingRevision","");pendingAction=state.getString("pendingAction","");pendingAt=state.getLong("pendingAt");pendingReport=state.getString("pendingReport");} draw(); }
    private void draw() {
        ui = new LabUi(this); LinearLayout page = ui.page();
        ui.header(page, "设备配置", "设备档案与运行状态");
        ui.nav(page, "设备", () -> finish(), () -> {}, () -> startActivity(new Intent(this, DiagnosticActivity.class)));
        LinearLayout running=ui.card(page);stateTitle=ui.section(running,"正在检查运行状态");stateNote=ui.text(running,"",14,LabUi.MUTED);
        LinearLayout connectionTools=ui.fold(running,"连接详情与导出");
        connectionSummary=ui.notice(connectionTools);ui.message(connectionSummary,"info","连接诊断","正在读取；没有回报时也会显示明确说明。");
        ui.text(connectionTools,"连接诊断包含只读考勤配置、打卡请求与回包轨迹；不导出账号、设备 ID、定位或认证信息。",13,LabUi.MUTED);
        ui.action(connectionTools,"导出连接诊断","把当前连接、启动阶段和错误保存为文本文件",false,v->exportReport());
        ui.button(connectionTools,"复制诊断内容",false,v->{getSystemService(android.content.ClipboardManager.class).setPrimaryClip(android.content.ClipData.newPlainText("连接诊断",ConnectionReport.build(this)));toast("连接诊断已复制，不包含设备ID、坐标或登录凭证。");});
        feedback=ui.notice(running);if(lastMessage.isEmpty())feedback.setVisibility(android.view.View.GONE);else ui.message(feedback,"info","操作结果",lastMessage);
        LinearLayout combined=ui.card(page);ui.section(combined,"一键测试配置");
        ui.text(combined,"Redmi 2510DRK44C · Android 16 · 使用已保存定位和内置小程序 ID。统一运行 30 分钟。档案未提供飞书 Android ID，该项保持关闭。",14,LabUi.MUTED);
        oneClickLocationStatus=ui.text(combined,"正在读取定位状态…",14,LabUi.INK);
        ui.action(combined,"一键应用","同时开启定位、设备档案和小程序 ID；下方分别确认实际状态",true,v->{
            try{String rev=OneClickSettings.applySaved(this);pendingRevision=rev;pendingAction="startAll";pendingAt=SystemClock.elapsedRealtime();draw();toast("一键设置已保存，等待各进程确认。型号和 ID 实际改写分别显示。");updateStatus();}
            catch(Exception e){toast(e instanceof IllegalArgumentException?e.getMessage():"一键配置读取或保存失败，请查看连接诊断。");}
        });
        ui.action(combined,"一键停止全部模拟","停止所有四项后续替换，保留已保存配置",false,v->{
            if(OneClickSettings.stop(this)){pendingRevision=prefs.getString("deviceRevision","");pendingAction="stopAll";pendingAt=SystemClock.elapsedRealtime();toast("全部停止设置已保存，等待各进程确认。");updateStatus();}
            else toast("停止设置保存失败，请检查各项状态。");
        });
        DeviceProfile profile = null;
        try { profile = new DeviceProfile(prefs.getString(DeviceProfile.PREF, "")); } catch (Exception ignored) {}
        LinearLayout summary = ui.card(page);
        ui.section(summary, profile == null ? "尚无原机档案" : profile.value("device_model"));
        ui.text(summary, profile == null ? "导入设备采集 JSON，或在本机采集一份报告。" : "Android " + profile.value("os_version") + " · " + profile.available() + " 项已有数据\n当前手机：" + android.os.Build.MODEL, 14, LabUi.MUTED);
        ui.action(summary, "导入原机设备档案", "选择设备采集报告；导入后不会自动开启模拟", false, v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
            try { startActivityForResult(intent, 10); } catch (RuntimeException e) { toast("无法打开文件选择器"); }
        });
        ui.action(summary, "采集这台手机的信息", "查看当前手机参数，或导出给另一台手机使用", false, v -> startActivity(new Intent(this, DeviceCaptureActivity.class)));
        LinearLayout simulation = ui.card(page); ui.section(simulation, "准备模拟的设备");
        ui.help(simulation,"设备模拟说明","不限制飞书版本号，按运行时接口匹配。基础参数单独控制，持续 30 分钟，不复制完整设备身份。");
        if (profile != null) { ui.text(simulation, "手机型号  " + profile.value("device_model") + "\n系统版本  Android " + profile.value("os_version"),16,LabUi.INK); }
        if (profile != null) {
            Bundle display = profile.metadata();
            String displayName = DeviceRegistrationPolicy.romValue("e", display.getString("device_model"), display.getString("device_brand"), display.getString("os_version"));
            ui.text(simulation,"设备名称目标  " + (displayName == null ? "品牌/型号不完整，不覆盖名称" : displayName),14,LabUi.INK);
        }
        ui.action(simulation, "开始设备信息模拟", "使用上面的设备档案，持续 30 分钟；不启动定位模拟", true, v -> enable());
        ui.action(simulation, "停止设备信息模拟", "停止后续设备参数改写，不停止定位模拟", false, v -> {
            String revision=java.util.UUID.randomUUID().toString();
            if (prefs.edit().putBoolean("deviceEnabled", false).putString("deviceRevision",revision).commit()) { pendingRevision=revision; pendingAction="stop";pendingAt=SystemClock.elapsedRealtime();toast("停止设置已保存，正在等待飞书进程确认。");updateStatus(); }
            else toast("停止配置保存失败");
        });
        runtime = ui.text(simulation, "正在检查接口状态…", 12, LabUi.MUTED); runtime.setTextIsSelectable(true);runtime.setVisibility(android.view.View.GONE);
        LinearLayout coverageDetails=ui.fold(simulation,"接口状态与覆盖");
        systemInfoCoverage=ui.text(coverageDetails,"正在检查小程序系统信息接口…",14,LabUi.INK);
        ui.help(coverageDetails,"接口覆盖说明","覆盖型号、品牌、系统版本和语言。分项匹配表示已有调用证据；更新后重开采集页刷新缓存。服务端绑定名称另行显示。");
        ui.action(simulation,"打开飞书应用设置","需要重启旧进程时，在系统页面按“强行停止”，再重新打开飞书",false,v->{try{startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:com.ss.android.lark")));}catch(RuntimeException e){toast("无法打开应用设置，请手动进入系统设置。");}});
        ui.button(simulation,"显示 / 隐藏技术详情",false,v->runtime.setVisibility(runtime.getVisibility()==android.view.View.VISIBLE?android.view.View.GONE:android.view.View.VISIBLE));
        LinearLayout advanced=ui.fold(page,"标识与高级测试");
        LinearLayout androidIdentity=ui.card(advanced);ui.section(androidIdentity,"飞书 Android ID 测试");
        ui.text(androidIdentity,"仅改变飞书进程调用系统 Android ID 接口时的返回值。目标为 16 位十六进制，与你提供的 64 位小程序 ID 不同。",14,LabUi.MUTED);
        androidIdStatus=ui.text(androidIdentity,"正在读取 Android ID 状态…",14,LabUi.INK);androidIdStatus.setTextIsSelectable(true);
        ui.action(androidIdentity,"填写 Android ID 并开始","独立运行 30 分钟；不启动型号、定位或小程序 ID 模拟",true,v->startAndroidId());
        ui.action(androidIdentity,"停止 Android ID 模拟","恢复后续接口读取；应用内已有缓存可能继续保留",false,v->{
            if(prefs.edit().putBoolean("androidIdEnabled",false).putString("androidIdRevision",java.util.UUID.randomUUID().toString()).commit()) {
                toast("停止 Android ID 设置已保存，等待飞书进程确认。");updateStatus();
            }else toast("Android ID 停止配置保存失败");
        });
        ui.text(androidIdentity,"下方原值是飞书进程中该方法的原返回值；最近读取值带有时间，不代表 SDK 已刷新缓存或注册 DID 已改变。完整值只在本地页面展示。",13,LabUi.MUTED);
        LinearLayout identity = ui.card(advanced); ui.section(identity, "小程序 deviceID 返回值测试");
        ui.text(identity,"在结构匹配的小程序成功回调中返回你填写的 64 位十六进制 ID。单独控制，持续 30 分钟。",14,LabUi.MUTED);
        miniappStatus=ui.text(identity,"正在读取小程序 ID 状态…",14,LabUi.INK);
        ui.action(identity,"使用内置模拟 ID 开始","使用你指定的 a4c7…a5a3，持续 30 分钟",true,v->beginMiniappId(MiniappIdPreset.ID));
        ui.action(identity,"自定义目标 ID","查看或调整完整值，再手动开始",false,v->startMiniappId());
        ui.action(identity,"停止小程序 ID 模拟","停止后续返回值替换；已打开的小程序可能缓存了旧值",false,v->{
            if(prefs.edit().putBoolean("miniappIdEnabled",false).putString("miniappIdRevision",java.util.UUID.randomUUID().toString()).commit()) {
                toast("停止设置已保存，正在等待飞书同步。");updateStatus();
            } else toast("停止配置保存失败");
        });
        ui.text(identity,"下方 DID、IID、Android ID 和 OAID 仍只作档案记录；本功能不改变宿主登录标识。",13,LabUi.MUTED);
        for (String key : new String[]{"feishu_internal_did", "feishu_internal_iid", "feishu_android_id", "oaid"}) {
            String state = profile == null ? "not_collected" : profile.status(key);
            ui.text(identity, label(key) + " · " + ("manual_unverified".equals(state) ? "手动提供，未验证" : "collected".equals(state) ? "报告有值，未用于模拟" : "未获取"), 14, LabUi.MUTED);
        }
        ui.text(identity, "采集工具的 Android ID 不会被当作飞书 Android ID。DID、IID、OAID、登录凭证、系统 Build、Wi-Fi 和基站信息不在本版改写范围；Android ID 仅由上方独立测试项控制。", 13, LabUi.MUTED);
        if (profile != null) {
            final DeviceProfile current = profile;
            ui.button(identity, "查看已保存档案", false, v -> {
                android.widget.TextView text = new android.widget.TextView(this); text.setText(current.report.toString()); text.setTextIsSelectable(true); text.setTextSize(12); text.setPadding(ui.dp(16),ui.dp(16),ui.dp(16),ui.dp(16));
                android.widget.ScrollView scroll = new android.widget.ScrollView(this); scroll.addView(text);
                new AlertDialog.Builder(this).setTitle("设备档案（本地）").setView(scroll).setPositiveButton("关闭", null).show();
            });
            ui.button(identity, "移除档案并停止模拟", false, v -> new AlertDialog.Builder(this).setTitle("移除原机档案？")
                    .setMessage("会停止基础参数模拟，不影响定位配置。")
                    .setPositiveButton("移除", (d,w) -> {
                        if (prefs.edit().remove(DeviceProfile.PREF).putBoolean("deviceEnabled",false).putString("deviceRevision",java.util.UUID.randomUUID().toString()).putBoolean("deviceProfileSeeded",true).commit()) draw();
                        else toast("移除失败");
                    }).setNegativeButton("取消", null).show());
        }
    }
    private void startAndroidId() {
        android.widget.EditText input=new android.widget.EditText(this);input.setSingleLine(true);
        input.setHint("16 位十六进制 Android ID");input.setText(prefs.getString("androidIdTarget",""));
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("设置飞书读取的 Android ID")
                .setView(input).setPositiveButton("开始 30 分钟",null).setNegativeButton("取消",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String target=input.getText().toString().trim();
            if(!AndroidIdPolicy.valid(target)){input.setError("请输入 16 位十六进制值，不能填写 64 位小程序 ID");return;}
            try {
                Bundle b=getContentResolver().call(ControlProvider.URI,"status",null,null);
                long age=b==null?-1:SystemClock.elapsedRealtime()-b.getLong("heartbeat",-100000);
                if(b==null||b.getInt("backendVersion")<12||age<0||age>=8000
                        ||!("OBSERVE".equals(b.getString("state"))||"ARMED".equals(b.getString("state")))) {
                    toast("系统模块尚未就绪，请检查作用域并重启。");return;
                }
                if(prefs.edit().putString("androidIdTarget",target).putBoolean("androidIdEnabled",true)
                        .putLong("androidIdWall",System.currentTimeMillis()).putLong("androidIdElapsed",SystemClock.elapsedRealtime())
                        .putString("androidIdRevision",java.util.UUID.randomUUID().toString()).commit()) {
                    dialog.dismiss();toast("Android ID 设置已保存，等待飞书确认和新的接口读取。");updateStatus();
                }else toast("Android ID 配置保存失败");
            }catch(RuntimeException error){toast("无法读取模块状态，请检查连接后重试。");}
        }));dialog.show();
    }
    private void updateAndroidIdStatus(Bundle b) {
        if(androidIdStatus==null)return;
        String target=prefs.getString("androidIdTarget",""),revision=prefs.getString("androidIdRevision","");
        boolean requested=prefs.getBoolean("androidIdEnabled",false),active=false,processed=false,allOff=true,old=false,fault=false;
        int seen=0,hooks=0;long reads=0,writes=0;
        StringBuilder samples=new StringBuilder();
        java.util.ArrayList<Bundle> all=b==null?null:b.getParcelableArrayList("androidIdObservations",Bundle.class);
        if(all!=null)for(Bundle p:all) {
            long age=SystemClock.elapsedRealtime()-p.getLong("heartbeat");if(age<0||age>=8000)continue;
            seen++;hooks+=p.getInt("androidIdHooks");reads+=p.getLong("androidIdReads");writes+=p.getLong("androidIdWrites");
            old|=p.getInt("deviceHookVersion")<20;fault|=p.getBoolean("fault");
            boolean same=revision.equals(p.getString("androidIdRevision",""));
            if(!same||p.getBoolean("androidIdActive"))allOff=false;
            if(same&&p.getBoolean("androidIdActive")&&p.getInt("androidIdHooks")>0) {
                active=true;
                if(p.getBoolean("androidIdSampleApplied")&&revision.equals(p.getString("androidIdSampleRevision",""))
                        &&target.equals(p.getString("androidIdReturned","")))processed=true;
            }
            samples.append("\n\n").append(p.getString("process","")).append("：");
            if(p.getBoolean("androidIdObserved")) {
                long sampleAge=SystemClock.elapsedRealtime()-p.getLong("androidIdObservedAt");
                samples.append("\n上次读取 ").append(sampleAge<0?"时间未知":sampleAge/1000+" 秒前");
                samples.append("\n原方法返回：").append(p.getString("androidIdOriginal","未取得有效值"));
                samples.append("\n实际读取值：").append(p.getString("androidIdReturned","未取得有效值"));
                samples.append(revision.equals(p.getString("androidIdSampleRevision",""))?"\n属于本次设置":"\n历史读取，不能证明本次设置已生效");
            }else samples.append("尚无 Android ID 接口读取");
        }
        boolean lease=b!=null&&DeviceProfilePolicy.lease(requested,prefs.getLong("androidIdWall",0),prefs.getLong("androidIdElapsed",0),
                b.getLong("hookStartWall"),b.getLong("hookStart"),System.currentTimeMillis(),SystemClock.elapsedRealtime());
        String state;
        if(!requested)state=seen>0&&allOff?"已确认停止 Android ID 模拟":seen>0?"正在等待停止确认":"Android ID 模拟未开启，尚无进程确认";
        else if(!lease)state="已到期或系统已重启，请重新开启";
        else if(old)state="请强行停止飞书后重新打开，加载新版模块";
        else if(fault)state="飞书端报告故障，请查看连接诊断";
        else if(active)state=processed?"本次读取已返回目标 Android ID":"已确认开启，等待新的 Android ID 读取";
        else state=seen==0?"等待飞书进程回报":"尚未确认开启，请检查接口和连接";
        androidIdStatus.setText(state+"\n不限制飞书版本；接口读取不等于宿主 DID 更新"+"\n目标值："+(AndroidIdPolicy.valid(target)?target:"未设置")
                +"\n接口 "+hooks+" · 累计读取 "+reads+" · 累计替换 "+writes+samples);
    }
    private void startMiniappId() {
        android.widget.EditText input=new android.widget.EditText(this);
        input.setSingleLine(true);input.setHint("64 位十六进制 deviceID");
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setText(MiniappIdPreset.initial(prefs.getString("miniappDeviceId","")));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("设置小程序返回的 ID")
                .setView(input).setPositiveButton("开始 30 分钟",null).setNegativeButton("取消",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String target=input.getText().toString().trim();
            if(!MiniappDeviceIdProxy.valid(target)){input.setError("请输入完整的 64 位十六进制字符串");return;}
            if(beginMiniappId(target))dialog.dismiss();
        }));
        dialog.show();
    }
    private boolean beginMiniappId(String target) {
        if(!MiniappDeviceIdProxy.valid(target)){toast("小程序 ID 格式无效");return false;}
        try {
            Bundle b=getContentResolver().call(ControlProvider.URI,"status",null,null);
            updateSystemInfoCoverage(b);
            long age=b==null?-1:SystemClock.elapsedRealtime()-b.getLong("heartbeat",-100000);
            if(b==null||b.getInt("backendVersion")<12||age<0||age>=8000
                    ||!("OBSERVE".equals(b.getString("state"))||"ARMED".equals(b.getString("state")))) {
                toast("系统模块尚未就绪，请检查框架作用域并重启。");return false;
            }
            if(!prefs.edit().putString("miniappDeviceId",target).putBoolean("miniappIdEnabled",true)
                    .putLong("miniappIdWall",System.currentTimeMillis()).putLong("miniappIdElapsed",SystemClock.elapsedRealtime())
                    .putString("miniappIdRevision",java.util.UUID.randomUUID().toString()).commit()) {
                toast("ID 测试配置保存失败");return false;
            }
            toast("ID 测试设置已保存，等待飞书确认及新的 getDeviceID 回调。");updateStatus();return true;
        }catch(RuntimeException error){toast("无法读取模块状态，请检查连接后重试。");return false;}
    }
    private void updateMiniappStatus(Bundle b) {
        if(miniappStatus==null)return;
        boolean requested=prefs.getBoolean("miniappIdEnabled",false),active=false,processed=false,pending=false,old=false,fault=false;
        String revision=prefs.getString("miniappIdRevision","");
        int seen=0,hooks=0;long count=0,wrapped=0,callbacks=0,errors=0;String lastError="";
        String actualVersion=b==null?"UNKNOWN":b.getString("targetVersionName","UNKNOWN");
        long actualVersionCode=b==null?0:b.getLong("targetVersionCode");
        java.util.ArrayList<Bundle> all=b==null?null:b.getParcelableArrayList("deviceProcesses",Bundle.class);
        if(all!=null)for(Bundle p:all){
            long age=SystemClock.elapsedRealtime()-p.getLong("heartbeat");if(age<0||age>=8000)continue;
            seen++;hooks+=p.getInt("miniappIdHooks");count+=p.getLong("miniappIdReplaced");
            wrapped+=p.getLong("miniappIdWrapped");callbacks+=p.getLong("miniappIdCallbacks");errors+=p.getLong("miniappIdErrors");
            if(!p.getString("miniappIdLastError","").isEmpty())lastError=p.getString("miniappIdLastError");
            if(actualVersionCode==0){actualVersion=p.getString("installedVersion","UNKNOWN");actualVersionCode=p.getLong("installedVersionCode");}
            old|=p.getInt("deviceHookVersion")<20;fault|=p.getBoolean("fault");
            boolean same=revision.equals(p.getString("miniappIdRevision",""));
            if(!same||p.getBoolean("miniappIdActive"))pending=true;
            if(same&&p.getBoolean("miniappIdActive")&&p.getInt("miniappIdHooks")>0) {
                active=true;
                if("MATCHED_AND_FORWARDED".equals(ConnectionCheckPolicy.miniapp(true,true,revision,p.getString("miniappIdRevision",""),
                        p.getBoolean("miniappIdDeliveryObserved"),p.getString("miniappIdDeliveryRevision",""),p.getBoolean("miniappIdDeliveryTargetActive"),
                        p.getBoolean("miniappIdDeliveryMatched"),p.getBoolean("miniappIdDeliveryForwarded"))))processed=true;
            }
        }
        String text;
        if(!requested)text=seen>0&&pending?"正在等待飞书确认停止":"小程序 ID 模拟未开启";
        else if(fault)text="飞书端报告接口故障，请查看连接诊断";
        else if(old)text="请强行停止飞书后重新打开，加载新版模块";
        else if(errors>0&&!processed)text="已捕获返回值处理异常，请复制诊断："+lastError;
        else if(active)text=processed?"本次字段匹配且原回调已正常完成":"已确认开启，等待 getDeviceID 成功回调";
        else if(seen==0)text="尚未收到飞书进程回报，请检查作用域并重新打开飞书";
        else if(hooks==0)text="未找到 ID 回调接口，请复制诊断中的实际版本和 classStatus";
        else text="当前未确认启用；请检查连接、租期及接口状态";
        miniappStatus.setText(text+"\n不限制版本；实际飞书 "+actualVersion+"（"+actualVersionCode+"）"+"\n准备返回："+MiniappIdPreset.initial(prefs.getString("miniappDeviceId",""))+"\n接口 "+hooks+" · 累计返回值替换 "+count+" 次\n回调包装 "+wrapped+" · 收到响应 "+callbacks+" · 处理异常 "+errors);
    }
    private void enable() {
        try {
            DeviceProfile p = new DeviceProfile(prefs.getString(DeviceProfile.PREF, ""));
            if (!p.metadata().containsKey("device_model")) { toast("档案没有可用于模拟的原机型号"); return; }
            Bundle b = getContentResolver().call(ControlProvider.URI, "status", null, null);
            long age = b == null ? -1 : SystemClock.elapsedRealtime() - b.getLong("heartbeat", -100000);
            if (b == null || b.getInt("backendVersion") < 12 || age < 0 || age >= 8000
                    || !("OBSERVE".equals(b.getString("state")) || "ARMED".equals(b.getString("state")))) { toast("新版模块尚未连接，请重启并检查作用域"); return; }
            String revision=java.util.UUID.randomUUID().toString();
            if (prefs.edit().putLong("deviceWall",System.currentTimeMillis()).putLong("deviceElapsed",SystemClock.elapsedRealtime()).putBoolean("deviceEnabled",true).putString("deviceRevision",revision).commit()) { pendingRevision=revision;pendingAction="start";pendingAt=SystemClock.elapsedRealtime();toast("开启设置已保存。请打开飞书，等待进程确认。");updateStatus(); }
            else toast("配置保存失败");
        } catch (Exception e) { toast("需要先导入有效的设备档案"); }
    }
    private static String label(String key) {
        switch (key) {
            case "device_model": return "型号"; case "os_version": return "系统版本"; case "language": return "语言";
            case "timezone_raw_offset_hours": return "时区偏移"; case "density_dpi": return "显示 DPI";
            case "display_density": return "密度分组"; case "resolution": return "资源显示尺寸";
            case "feishu_internal_did": return "飞书 DID"; case "feishu_internal_iid": return "飞书 IID";
            case "feishu_android_id": return "飞书 Android ID"; case "oaid": return "OAID";
            case "feishu_miniapp_device_id": return "小程序 deviceID"; default: return key;
        }
    }
    private void toast(String text) { if(feedback!=null)feedback.setVisibility(android.view.View.VISIBLE); lastMessage=text;if(feedback!=null)ui.message(feedback,text.contains("失败")?"error":"info","操作结果",text); }
    private void updateSystemInfoCoverage(Bundle b){
        if(systemInfoCoverage==null)return;
        StringBuilder out=new StringBuilder("小程序系统信息分项\n");
        String revision=prefs.getString("deviceRevision","");
        java.util.ArrayList<Bundle> processes=b==null?null:b.getParcelableArrayList("deviceProcesses",Bundle.class);
        for(String prefix:new String[]{"systemLegacy","systemOpen"}){
            int hooks=0;long reads=0,writes=0,errors=0;boolean match=false;
            if(processes!=null)for(Bundle p:processes){
                long age=SystemClock.elapsedRealtime()-p.getLong("heartbeat");if(age<0||age>=8000)continue;
                hooks+=p.getInt(prefix+"Hooks");reads+=p.getLong(prefix+"Reads");writes+=p.getLong(prefix+"Writes");errors+=p.getLong(prefix+"Errors");
                if(prefs.getBoolean("deviceEnabled",false)&&p.getBoolean("active")&&!revision.isEmpty()
                        &&revision.equals(p.getString("appliedRevision",""))&&revision.equals(p.getString(prefix+"Revision",""))
                        &&p.getBoolean(prefix+"Matched"))match=true;
            }
            out.append("systemLegacy".equals(prefix)?"Legacy 同步/异步：":"OpenAPI 同步/异步：")
                    .append(MiniappSystemInfoPolicy.coverage(hooks,reads,match)).append("\n累计调用 ")
                    .append(reads).append(" · 返回替换 ").append(writes).append(" · 适配异常 ").append(errors).append("\n");
        }
        systemInfoCoverage.setText(out.toString());
    }
    private void updateStatus() {
        try {
            Bundle b=getContentResolver().call(ControlProvider.URI,"status",null,null);
            if(oneClickLocationStatus!=null){
                long now=SystemClock.elapsedRealtime(),age=b==null?-1:now-b.getLong("heartbeat",-100000);
                String rev=prefs.getString("locationRevision","");
                String lease=b==null?"UNKNOWN":ConnectionCheckPolicy.locationLease(prefs.getBoolean("enabled",false),prefs.getLong("wall",0),prefs.getLong("elapsed",0),prefs.getLong("duration",0),b.getLong("hookStartWall"),b.getLong("hookStart"),System.currentTimeMillis(),now);
                String location=!prefs.getBoolean("enabled",false)?"未开启":age<0||age>=8000?"模块离线，状态未知":!"VALID".equals(lease)?"已到期或需要重新开启":rev.isEmpty()||!rev.equals(b.getString("appliedRevision",""))?"设置已保存，等待确认":!"ARMED".equals(b.getString("state"))?"模块尚未开启":rev.equals(b.getString("lastRewriteRevision",""))?"本次已处理定位请求":"已确认开启，等待读取";
                oneClickLocationStatus.setText("定位："+location+"\n型号与小程序 ID：见下方独立状态");
            }
            updateMiniappStatus(b);
            updateAndroidIdStatus(b);
            if(b==null){stateTitle.setText("无法读取模块状态");stateNote.setText("请检查模块连接后重试。");timeoutPending();return;}
            ui.message(connectionSummary,"info","连接摘要",ConnectionReport.summary(b));
            long age=SystemClock.elapsedRealtime()-b.getLong("heartbeat",-100000);
            if(age<0||age>=8000||b.getInt("backendVersion")<12){stateTitle.setText("设备模块尚未就绪");stateNote.setText("升级后请重启手机，并在 Vector 勾选飞书作用域。");timeoutPending();return;}
            String revision=prefs.getString("deviceRevision","");
            boolean requested=prefs.getBoolean("deviceEnabled",false);
            boolean lease=DeviceProfilePolicy.lease(requested,prefs.getLong("deviceWall",0),prefs.getLong("deviceElapsed",0),b.getLong("hookStartWall"),b.getLong("hookStart"),System.currentTimeMillis(),SystemClock.elapsedRealtime());
            java.util.ArrayList<Bundle> processes=b.getParcelableArrayList("deviceProcesses",Bundle.class);
            boolean active=false,processed=false,fault=false,old=false,allOff=true;int seen=0,confirmed=0,totalHooks=0;String lastError="";
            if(processes!=null)for(Bundle p:processes){long a=SystemClock.elapsedRealtime()-p.getLong("heartbeat");if(a<0||a>=8000)continue;seen++;totalHooks+=p.getInt("hooks");
                for(String key:new String[]{"configError","heartbeatError"})if(!p.getString(key,"").isEmpty())lastError=p.getString(key);
                if(p.getInt("deviceHookVersion")<22){old=true;allOff=false;continue;}
                if(p.getBoolean("fault"))fault=true;
                boolean same=revision.equals(p.getString("appliedRevision",""));
                if(!same||p.getBoolean("active"))allOff=false;
                if(same&&p.getBoolean("active")&&p.getInt("hooks")>0){active=true;confirmed++;}
                if(same&&!revision.isEmpty()&&revision.equals(p.getString("lastRewriteRevision","")))processed=true;
            }
            String heading,note;
            if(!requested){heading=seen>0&&!allOff?"正在停止设备信息模拟":"设备信息模拟未开启";note=seen>0&&allOff?"飞书进程已确认关闭。已保存的设备缓存可能仍需刷新。":"定位模拟与这个开关互不影响。";}
            else if(!lease){heading="本次设备模拟已到期";note="重新按“开始设备信息模拟”可再使用 30 分钟。";}
            else if(fault){heading="设备接口异常";note="部分进程已停止改写，请查看技术详情。";}
            else if(old){heading="等待飞书加载新版模块";note="到飞书应用设置按“强行停止”，然后重新打开飞书。";}
            else if(!lastError.isEmpty()){heading="飞书连接或配置读取出错";note="错误类型："+lastError+"。请导出上方连接诊断。";}
            else if(seen>0&&totalHooks==0){heading="飞书已回报，但尚未找到设备接口";note="不需要再次打卡。请导出连接诊断，核对接口和加载阶段。";}
            else if(active){heading=processed?"部分设备接口已有匹配证据":"设备设置已下发，待逐项验证";note=confirmed+" 个飞书进程已接收本次设置。覆盖状态见下方；不能据此推断所有接口均已替换。";}
            else{heading=seen==0?"尚未收到飞书进程回报":"已收到回报，设置尚未启用";note="请导出上方连接诊断。此状态不能单独证明作用域未启用。";}
            stateTitle.setText(heading);stateNote.setText(note);runtime.setText(DeviceConnectionPolicy.details(b.getString("deviceStats","")));
            if(!pendingRevision.isEmpty()&&!pendingRevision.equals(revision)) pendingRevision="";
            if(!pendingRevision.isEmpty()){
                if(("start".equals(pendingAction)||"startAll".equals(pendingAction))&&active){boolean all="startAll".equals(pendingAction);pendingRevision="";lastMessage=all?"设备参数配置已确认；定位和小程序 ID 请看各自状态。":"飞书进程已确认本次设备信息设置。";ui.message(feedback,"success","设备配置已接收",lastMessage);}
                else if(("stop".equals(pendingAction)||"stopAll".equals(pendingAction))&&seen>0&&allOff){boolean all="stopAll".equals(pendingAction);pendingRevision="";lastMessage=all?"设备参数已确认停止；定位和 ID 请看各自停止状态。":"已确认停止后续设备参数改写。";ui.message(feedback,"success","设备参数已确认停止",lastMessage);}
                else if(SystemClock.elapsedRealtime()-pendingAt>10000){pendingRevision="";toast("尚未收到飞书进程确认。设置已保存，请检查连接后重试。");}
            }
        }catch(RuntimeException e){if(miniappStatus!=null)miniappStatus.setText("无法读取 ID 模拟状态，请检查连接后重试。");if(androidIdStatus!=null)androidIdStatus.setText("无法读取 Android ID 状态，请检查连接后重试。");stateTitle.setText("当前无法确认运行状态");stateNote.setText("请检查连接，不能仅凭开关判断已经生效。");}
    }
    private void exportReport(){
        pendingReport=ConnectionReport.build(this);
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/plain").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"locationlab-connection-"+System.currentTimeMillis()+".txt");
        try{startActivityForResult(intent,703);}catch(RuntimeException error){pendingReport=null;toast("无法打开文件选择器，请使用顶部的复制诊断内容。");}
    }
    private void timeoutPending(){if(!pendingRevision.isEmpty()&&SystemClock.elapsedRealtime()-pendingAt>10000){pendingRevision="";toast("未收到执行确认。设置已保存，但模块当前没有连接，请检查后重试。");}}
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if(request==703){
            if(result!=RESULT_OK||data==null||data.getData()==null){pendingReport=null;toast("已取消导出，没有改变模拟设置。");return;}
            String report=pendingReport;pendingReport=null;
            if(report==null){toast("诊断已过期，请重新导出。");return;}
            try(java.io.OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
                if(out==null)throw new java.io.IOException();out.write(report.getBytes(StandardCharsets.UTF_8));toast("连接诊断已保存，请把这个文本文件发来。");
            }catch(Exception error){toast("保存失败："+error.getClass().getSimpleName()+"。可以使用顶部的复制诊断内容。");}return;
        }
        if (request != 10 || result != RESULT_OK || data == null || data.getData() == null) return;
        android.net.Uri uri = data.getData(); toast("正在读取设备报告…");
        new Thread(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                if (in == null) throw new IllegalArgumentException("文件无法读取");
                byte[] buffer = new byte[4096]; int n;
                while ((n = in.read(buffer)) != -1) { if (out.size()+n > DeviceProfile.MAX_BYTES) throw new IllegalArgumentException("文件过大，最多 128 KB"); out.write(buffer,0,n); }
                DeviceProfile parsed = new DeviceProfile(new String(out.toByteArray(),StandardCharsets.UTF_8));
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    new AlertDialog.Builder(this).setTitle("导入 " + parsed.value("device_model") + "？")
                            .setMessage("将替换当前设备档案，并停止基础参数模拟。定位配置不变。")
                            .setPositiveButton("导入", (d,w) -> {
                                if (prefs.edit().putString(DeviceProfile.PREF,parsed.report.toString()).putBoolean("deviceEnabled",false).putString("deviceRevision",java.util.UUID.randomUUID().toString()).putBoolean("deviceProfileSeeded",true).commit()) { draw(); toast("已导入，尚未开启基础参数模拟"); }
                                else toast("保存失败，原档案保留");
                            }).setNegativeButton("取消", null).show();
                });
            } catch (Exception e) { runOnUiThread(() -> { if (!isFinishing() && !isDestroyed()) toast("导入失败：" + (e instanceof IllegalArgumentException ? e.getMessage() : e.getClass().getSimpleName())); }); }
        }, "device-report-import").start();
    }
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putString("lastMessage",lastMessage);b.putString("pendingRevision",pendingRevision);b.putString("pendingAction",pendingAction);b.putLong("pendingAt",pendingAt);b.putString("pendingReport",pendingReport);}
    @Override protected void onResume() { super.onResume(); draw(); handler.removeCallbacks(tick); handler.post(tick); }
    @Override protected void onPause() { handler.removeCallbacks(tick); super.onPause(); }
}
