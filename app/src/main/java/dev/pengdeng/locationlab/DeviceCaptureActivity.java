package dev.pengdeng.locationlab;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;

public final class DeviceCaptureActivity extends Activity {
    private static final int SAVE = 41;
    private LinearLayout body;
    private LabUi ui;
    private TextView preview, actionResult;
    private EditText did, iid, miniapp;
    private String pendingExport;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ui = new LabUi(this); body = ui.page();
        ui.button(body,"返回设备档案",false,v -> finish());
        label("采集本机信息", 27, Color.rgb(17, 48, 59));
        label("0.11 · 内置采集 · 本地导出", 14, Color.DKGRAY);
        actionResult=ui.notice(body);ui.message(actionResult,"info","本机信息采集","用于保存或导出手机参数，不会自动开启任何模拟功能。");
        label("用于对比两台手机的公开设备参数。采集过程不发出网络请求，也不读取飞书私有文件。", 16, Color.DKGRAY);
        label("采集边界", 20, Color.rgb(17, 88, 93));
        label("Android ID 仅属于本采集 App，不代表飞书看到的值。飞书 DID、IID、OAID 等未获取的字段会明确标记。导出的 JSON 不是已验证的设备克隆配置。", 15, Color.DKGRAY);
        label("可选：手动记录原机标识", 20, Color.rgb(17, 88, 93));
        label("只粘贴已确认的单个设备标识。不要粘贴 Token、Cookie、验证码、完整配置或数据库。手动值仅作记录，无法验证来源或是否用于考勤。", 14, Color.DKGRAY);
        did = input("飞书内部 DID（不知道就留空）");
        iid = input("飞书内部 IID（不知道就留空）");
        miniapp = input("小程序 deviceID（与内部 DID 不同，可留空）");
        if (state != null) {
            did.setText(state.getString("did", ""));
            iid.setText(state.getString("iid", ""));
            miniapp.setText(state.getString("miniapp", ""));
            pendingExport = state.getString("pendingExport");
        }
        button("保存为本机的设备档案", v -> {
            String json = makeReport(); if (json == null) return;
            try {
                DeviceProfile profile = new DeviceProfile(json);
                new android.app.AlertDialog.Builder(this).setTitle("替换当前设备档案？")
                    .setMessage("将使用本次采集结果，并停止基础参数模拟。若此手机是目标机，请不要用它覆盖原机档案。")
                    .setPositiveButton("保存", (d,w) -> {
                        if (getSharedPreferences(ControlProvider.PREFS,0).edit().putString(DeviceProfile.PREF,profile.report.toString())
                                .putBoolean("deviceEnabled",false).putString("deviceRevision",java.util.UUID.randomUUID().toString()).putBoolean("deviceProfileSeeded",true).commit()) toast("已保存设备档案，未开启模拟");
                        else toast("保存失败");
                    }).setNegativeButton("取消",null).show();
            } catch (Exception e) { toast("报告格式校验失败：" + e.getMessage()); }
        });
        button("重新读取本机信息", v -> { updatePreview(); toast("本机信息已刷新，报告预览已更新。"); });
        button("复制 JSON", v -> {
            String json = makeReport();
            if (json == null) return;
            ((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("设备参数报告", json));
            toast("已复制，请只分享给需要接收的人");
        });
        button("导出 JSON 文件", v -> {
            pendingExport = makeReport();
            if (pendingExport == null) return;
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            intent.putExtra(Intent.EXTRA_TITLE, "device-info-" + System.currentTimeMillis() + ".json");
            try { startActivityForResult(intent, SAVE); }
            catch (RuntimeException e) { pendingExport = null; toast("无法打开文件选择器，可使用复制 JSON"); }
        });
        label("报告预览", 20, Color.rgb(17, 88, 93));
        preview = label("", 12, Color.DKGRAY);
        preview.setTypeface(android.graphics.Typeface.MONOSPACE);
        preview.setTextIsSelectable(true);
        updatePreview();
    }

    private TextView label(String text, int size, int color) {
        return ui.text(body,text,size,color);
    }
    private EditText input(String hint) {
        EditText view = new EditText(this); view.setHint(hint); view.setTextSize(14);
        view.setSingleLine(true);
        view.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        view.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        view.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(256)});
        body.addView(view); return view;
    }
    private void button(String title, View.OnClickListener listener) {
        ui.button(body,title,false,listener);
    }
    private void toast(String message) { ui.message(actionResult,message.contains("失败")?"error":"info","操作结果",message); }
    private void updatePreview() { String json = makeReport(); if (json != null) preview.setText(json); }

    private void field(JSONObject target, String name, Object value, String scope) throws Exception {
        JSONObject field = new JSONObject();
        field.put("status", "collected"); field.put("value", value); field.put("scope", scope);
        target.put(name, field);
    }
    private void missing(JSONObject target, String name, String reason) throws Exception {
        JSONObject field = new JSONObject(); field.put("status", "not_collected");
        field.put("value", JSONObject.NULL); field.put("reason", reason); target.put(name, field);
    }
    private void manual(JSONObject target, String name, EditText input) throws Exception {
        String value = input.getText().toString().trim();
        if (value.isEmpty()) { missing(target, name, "未提供；普通独立 App 无法直接读取飞书私有存储"); return; }
        if (!value.matches("[A-Za-z0-9_-]{1,256}")) throw new IllegalArgumentException("手动字段只接受单个字母、数字、下划线或短横线标识，不接受完整文件");
        JSONObject field = new JSONObject(); field.put("status", "manual_unverified");
        field.put("value", value); field.put("scope", "用户手动提供；来源与考勤用途均未验证");
        target.put(name, field);
    }

    private String makeReport() {
        try {
            JSONObject report = new JSONObject(); report.put("schema", "device-info-collector/1");
            report.put("generated_at_unix_ms", System.currentTimeMillis());
            report.put("purpose", "public_device_parameter_comparison");
            report.put("identity_clone_verified", false);
            JSONObject fields = new JSONObject(); report.put("fields", fields);
            String global = "设备公开参数；未证明参与飞书考勤设备绑定";
            field(fields, "manufacturer", Build.MANUFACTURER, global);
            field(fields, "brand", Build.BRAND, global);
            field(fields, "device_model", Build.MODEL, global);
            field(fields, "device", Build.DEVICE, global);
            field(fields, "product", Build.PRODUCT, global);
            field(fields, "board", Build.BOARD, global);
            field(fields, "hardware", Build.HARDWARE, global);
            field(fields, "build_fingerprint", Build.FINGERPRINT, global);
            field(fields, "build_id", Build.ID, global);
            field(fields, "build_tags", Build.TAGS, global);
            field(fields, "build_type", Build.TYPE, global);
            field(fields, "os_version", Build.VERSION.RELEASE, global);
            field(fields, "sdk_int", Build.VERSION.SDK_INT, global);
            field(fields, "security_patch", Build.VERSION.SECURITY_PATCH, global);
            field(fields, "build_incremental", Build.VERSION.INCREMENTAL, global);
            field(fields, "supported_abis", new JSONArray(Build.SUPPORTED_ABIS), global);
            Locale locale = getResources().getConfiguration().getLocales().get(0);
            field(fields, "language", locale.getLanguage(), "采集 App 当前语言；飞书可另设应用语言");
            field(fields, "locale", locale.toLanguageTag(), "采集 App 当前区域设置");
            TimeZone zone = TimeZone.getDefault();
            field(fields, "timezone_id", zone.getID(), global);
            field(fields, "timezone_raw_offset_hours", zone.getRawOffset() / 3600000.0, "系统原始时区偏移；不含夏令时");
            DisplayMetrics metrics = getResources().getDisplayMetrics();
            field(fields, "density_dpi", metrics.densityDpi, "采集 App 逻辑显示密度");
            field(fields, "display_density", densityBucket(metrics.densityDpi), "按已分析的飞书设备信息函数映射");
            field(fields, "resolution", metrics.heightPixels + "x" + metrics.widthPixels, "采集 App 资源显示尺寸；分屏、兼容模式可能与飞书不同");
            field(fields, "font_scale", getResources().getConfiguration().fontScale, global);
            try {
                String id = Settings.Secure.getString(getContentResolver(), Settings.Secure.ANDROID_ID);
                if (id == null || id.isEmpty()) missing(fields, "collector_android_id", "系统未返回有效值");
                else field(fields, "collector_android_id", id, "仅本采集 App 签名＋用户＋设备作用域，不是已确认的飞书 Android ID");
            } catch (RuntimeException e) { missing(fields, "collector_android_id", "系统拒绝读取：" + e.getClass().getSimpleName()); }
            try {
                ConnectivityManager cm = (ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
                Network network = cm.getActiveNetwork();
                NetworkCapabilities caps = network == null ? null : cm.getNetworkCapabilities(network);
                JSONArray transports = new JSONArray();
                if (caps != null) {
                    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) transports.put("wifi");
                    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) transports.put("cellular");
                    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) transports.put("ethernet");
                    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) transports.put("vpn");
                    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) transports.put("bluetooth");
                }
                field(fields, "active_network_transports", transports, "当前网络传输类型；未发出网络请求，也未验证是否能联网");
            } catch (RuntimeException e) { missing(fields, "active_network_transports", e.getClass().getSimpleName()); }
            try {
                PackageInfo info = getPackageManager().getPackageInfo("com.ss.android.lark", 0);
                field(fields, "feishu_version_name", info.versionName == null ? "" : info.versionName, "本机已安装飞书包信息");
                field(fields, "feishu_version_code", info.getLongVersionCode(), "本机已安装飞书包信息");
            } catch (android.content.pm.PackageManager.NameNotFoundException e) {
                missing(fields, "feishu_version_name", "未发现 com.ss.android.lark；其他地区版或克隆包不在查询范围内");
                missing(fields, "feishu_version_code", "未发现 com.ss.android.lark");
            }
            missing(fields, "feishu_android_id", "受签名隔离，不能将采集 App 的 Android ID 视作飞书的值");
            missing(fields, "oaid", "未集成厂商标识 SDK；没有生成替代值");
            missing(fields, "imei_and_serial", "现代 Android 对普通 App 限制读取；未申请特权权限");
            missing(fields, "wifi_identifiers", "本版本未采集 SSID/BSSID 或网卡地址");
            missing(fields, "rom", "只有 build_incremental；未复现飞书 RomUtils 的完整厂商识别逻辑");
            manual(fields, "feishu_internal_did", did);
            manual(fields, "feishu_internal_iid", iid);
            manual(fields, "feishu_miniapp_device_id", miniapp);
            report.put("limitations", new JSONArray().put("字段存在于宿主设备信息组装函数，不代表考勤必然使用它")
                .put("无法读取或验证飞书私有身份、服务端绑定和设备证明")
                .put("本报告可保存为设备档案；基础参数覆盖不等于设备身份复制"));
            return report.toString(2);
        } catch (IllegalArgumentException e) { toast(e.getMessage()); return null; }
        catch (Exception e) { toast("采集失败：" + e.getClass().getSimpleName()); return null; }
    }

    private static String densityBucket(int density) {
        switch (density) {
            case 120: return "ldpi"; case 240: return "hdpi"; case 320: return "xhdpi";
            case 480: return "xxhdpi"; case 640: return "xxxhdpi"; default: return "mdpi";
        }
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("did", did.getText().toString()); state.putString("iid", iid.getText().toString());
        state.putString("miniapp", miniapp.getText().toString()); state.putString("pendingExport", pendingExport);
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != SAVE) return;
        String contents = pendingExport; pendingExport = null;
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (contents == null) { toast("报告已过期，请重新导出"); return; }
        try (OutputStream output = getContentResolver().openOutputStream(uri, "wt")) {
            if (output == null) throw new java.io.IOException("no stream");
            output.write(contents.getBytes(StandardCharsets.UTF_8)); toast("JSON 已导出");
        } catch (Exception e) { toast("保存失败，请重新选择文件位置：" + e.getClass().getSimpleName()); }
    }
}
