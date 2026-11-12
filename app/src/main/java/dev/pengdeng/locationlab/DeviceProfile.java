package dev.pengdeng.locationlab;

import android.os.Bundle;
import org.json.JSONArray;
import org.json.JSONObject;

/** Import only the known report schema; never accept credential files as profiles. */
final class DeviceProfile {
    static final int MAX_BYTES = 128 * 1024;
    static final String PREF = "deviceProfile";
    static final String[] KEYS = {"manufacturer", "brand", "device_model", "device", "product", "board", "hardware",
        "build_fingerprint", "build_id", "build_tags", "build_type", "os_version", "sdk_int", "security_patch", "build_incremental",
        "supported_abis", "language", "locale", "timezone_id", "timezone_raw_offset_hours", "density_dpi", "display_density",
        "resolution", "font_scale", "collector_android_id", "active_network_transports", "feishu_version_name", "feishu_version_code",
        "feishu_android_id", "oaid", "imei_and_serial", "wifi_identifiers", "rom", "feishu_internal_did", "feishu_internal_iid", "feishu_miniapp_device_id"};
    final JSONObject report;
    final JSONObject fields;
    DeviceProfile(String json) throws Exception {
        if (json == null || json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_BYTES) throw new IllegalArgumentException("文件过大，最多 128 KB");
        JSONObject input = new JSONObject(json);
        if (!"device-info-collector/1".equals(input.optString("schema"))) throw new IllegalArgumentException("请选择设备采集 App 导出的 JSON");
        JSONObject raw = input.optJSONObject("fields");
        if (raw == null || raw.length() > 64) throw new IllegalArgumentException("设备字段缺失或过多");
        fields = new JSONObject();
        for (String key : KEYS) {
            JSONObject f = raw.optJSONObject(key); if (f == null) continue;
            String status = f.optString("status");
            if (!"collected".equals(status) && !"not_collected".equals(status) && !"manual_unverified".equals(status)) throw new IllegalArgumentException("字段状态无效：" + key);
            Object value = f.opt("value");
            if ("not_collected".equals(status)) value = JSONObject.NULL;
            else {
                if (value == null || value == JSONObject.NULL) throw new IllegalArgumentException("字段没有值：" + key);
                if (value instanceof String) {
                    String text = (String)value;
                    if (text.isEmpty() || text.length() > 512 || text.matches("(?s).*\\p{Cntrl}.*")) throw new IllegalArgumentException("字段文本无效：" + key);
                } else if (value instanceof Number) {
                    if (!Double.isFinite(((Number)value).doubleValue())) throw new IllegalArgumentException("字段数值无效：" + key);
                } else if (value instanceof JSONArray && ("supported_abis".equals(key) || "active_network_transports".equals(key))) {
                    JSONArray a = (JSONArray)value;
                    if (a.length() > 16) throw new IllegalArgumentException("字段列表过长");
                    for (int i = 0; i < a.length(); i++) if (!(a.get(i) instanceof String) || a.getString(i).length() > 64) throw new IllegalArgumentException("字段列表无效");
                } else throw new IllegalArgumentException("字段类型无效：" + key);
                for (String eligible : DeviceProfilePolicy.SIMULATED) if (eligible.equals(key) && !DeviceProfilePolicy.validValue(key, value)) throw new IllegalArgumentException("基础参数格式无效：" + key);
            }
            JSONObject clean = new JSONObject(); clean.put("status", status); clean.put("value", value);
            String note = f.optString("scope", f.optString("reason", f.optString("note", "")));
            clean.put("note", note.length() > 300 ? note.substring(0, 300) : note);
            fields.put(key, clean);
        }
        if (fields.length() == 0) throw new IllegalArgumentException("没有可识别的设备字段");
        report = new JSONObject(); report.put("schema", "device-info-collector/1");
        report.put("identity_clone_verified", false);
        report.put("generated_at_unix_ms", input.optLong("generated_at_unix_ms", 0)); report.put("fields", fields);
    }
    static void seed(android.content.Context context) {
        android.content.SharedPreferences prefs = context.getSharedPreferences(ControlProvider.PREFS, 0);
        if (prefs.getBoolean("deviceProfileSeeded", false) || prefs.contains(PREF)) return;
        try (java.io.InputStream in = context.getAssets().open("default-device-profile.json");
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            byte[] buffer = new byte[2048]; int n;
            while ((n = in.read(buffer)) != -1) { if (out.size() + n > MAX_BYTES) return; out.write(buffer, 0, n); }
            DeviceProfile profile = new DeviceProfile(new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8));
            prefs.edit().putString(PREF, profile.report.toString()).putBoolean("deviceEnabled", false).putBoolean("deviceProfileSeeded", true).commit();
        } catch (Exception ignored) {}
    }
    String value(String key) { JSONObject f = fields.optJSONObject(key); return f == null || f.isNull("value") ? "未获取" : String.valueOf(f.opt("value")); }
    String status(String key) { JSONObject f = fields.optJSONObject(key); return f == null ? "not_collected" : f.optString("status"); }
    int available() { int n = 0; for (String k : KEYS) if (!"not_collected".equals(status(k))) n++; return n; }
    Bundle metadata() {
        Bundle bundle = new Bundle();
        JSONObject brand = fields.optJSONObject("brand");
        if (brand != null && "collected".equals(brand.optString("status")) && DeviceRegistrationPolicy.brandValid(brand.opt("value"))) {
            bundle.putString("device_brand", brand.optString("value"));
        }
        for (String key : DeviceProfilePolicy.SIMULATED) {
            JSONObject f = fields.optJSONObject(key);
            if (f == null || !"collected".equals(f.optString("status"))) continue;
            Object value = f.opt("value"); if (!DeviceProfilePolicy.validValue(key, value)) continue;
            if (value instanceof Number) bundle.putInt(key, ((Number)value).intValue()); else bundle.putString(key, (String)value);
        }
        return bundle;
    }
}
