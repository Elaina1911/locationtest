package dev.pengdeng.locationlab;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.graphics.Typeface;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Locale;

/** Foreground-only receiver of real public LocationManager API callbacks. No hooks here. */
public final class DiagnosticActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, Probe> probes = new LinkedHashMap<>();
    private LocationManager manager;
    private TextView report, quickStatus;
    private LabUi ui;
    private boolean running;
    private long startMs, deadlineMs, beforeCount;
    private boolean beforeKnown;
    private long beforeCacheCount;
    private String phase = "尚未开始。先在主界面开启替换并等待约 3 秒，再点开始。";
    private Bundle initialConfig;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            if (SystemClock.elapsedRealtime() >= deadlineMs) {
                stop("30 秒自检结束；未收到回调的通路暂时没有新证据。");
            } else { readCaches(false); render(); handler.postDelayed(this, 1000); }
        }
    };
    private final class Probe implements LocationListener {
        final String requested;
        String state = "等待";
        Location cached, currentCache, endCache, latest;
        boolean available, endRead;
        long currentReadMs, endReadMs;
        String cacheError = "", endError = "";
        int callbacks;
        Probe(String requested) { this.requested = requested; }
        @Override public void onLocationChanged(Location location) {
            if (!running) return;
            latest = new Location(location); callbacks++; state = "已收到回调"; render();
        }
        @Override public void onProviderEnabled(String provider) { state = "来源已开启，等待回调"; render(); }
        @Override public void onProviderDisabled(String provider) { state = "来源已关闭"; render(); }
    }
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        manager = getSystemService(LocationManager.class);
        ui = new LabUi(this); LinearLayout body = ui.page();
        ui.header(body,"定位诊断","实时回调与缓存检查");
        ui.nav(body,"诊断",()->finish(),()->startActivity(new android.content.Intent(this,DeviceProfileActivity.class)),()->{});
        LinearLayout actions=ui.card(body);ui.section(actions,"定位自检");
        ui.text(actions,"仅在本页前台运行，最多 30 秒。",13,LabUi.MUTED);
        quickStatus=ui.notice(actions);
        ui.action(actions,"开始自检","分别检查 GPS、网络与系统融合定位",true,v->requestStart());
        LinearLayout row=ui.row(actions);
        ui.compact(row,"停止自检",v->stop("已手动停止自检。"));
        ui.compact(row,"刷新缓存",v->{readCaches(false);render();});
        ui.help(actions,"权限与检查说明","首次开始请选择精确位置 / 仅在使用时允许。自检不会更改模拟设置；系统融合定位与应用 SDK 定位分别检查。报告可能包含真实坐标。");
        LinearLayout detail=ui.fold(body,"完整诊断报告");
        addButton(detail,"复制报告",()->{
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("定位自检",report.getText()));
            Toast.makeText(this,"已复制诊断报告",Toast.LENGTH_SHORT).show();
        });
        report=ui.text(detail,"",13,LabUi.INK);report.setTypeface(Typeface.MONOSPACE);report.setTextIsSelectable(true);
        render();
    }
    private void addButton(LinearLayout body, String label, Runnable action) {
        ui.button(body,label,false,v -> action.run());
    }
    private boolean fine() { return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED; }
    private boolean coarse() { return checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED; }
    private void requestStart() {
        if (!fine() && !coarse()) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 200);
        } else start();
    }
    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] granted) {
        super.onRequestPermissionsResult(request, permissions, granted);
        if (request != 200) return;
        if (fine() || coarse()) start(); else { phase = "定位权限未授权，未开始自检。"; render(); }
    }
    private Bundle call(String method) {
        try { return getContentResolver().call(ControlProvider.URI, method, null, null); }
        catch (RuntimeException ignored) { return null; }
    }
    private void start() {
        stopRequests(); probes.clear();
        if (manager == null) { phase = "系统 LocationManager 不可用。"; render(); return; }
        initialConfig = call("config");
        Bundle status = call("status");
        beforeKnown = heartbeatFresh(status);
        beforeCount = beforeKnown ? status.getLong("replaced") : 0;
        beforeCacheCount = beforeKnown ? status.getLong("cacheReplaced") : 0;
        startMs = SystemClock.elapsedRealtime(); deadlineMs = startMs + 30000; running = true;
        phase = "正在获取新坐标；请保持此页面前台，GPS 建议在靠窗或室外测试。";
        for (String name : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.FUSED_PROVIDER}) {
            Probe probe = new Probe(name); probes.put(name, probe);
            try {
                if (!manager.getAllProviders().contains(name)) { probe.state = "设备未提供此来源"; continue; }
                probe.available = true;
                Location initial = manager.getLastKnownLocation(name);
                probe.cached = initial == null ? null : new Location(initial);
                if (!manager.isProviderEnabled(name)) { probe.state = "来源已关闭"; continue; }
                manager.requestLocationUpdates(name, 1000L, 0f, probe, Looper.getMainLooper());
                probe.state = "已订阅，等待新回调";
            } catch (RuntimeException error) {
                probe.state = error.getClass().getSimpleName() + ": " + error.getMessage();
            }
        }
        render(); handler.post(tick);
    }
    private boolean heartbeatFresh(Bundle b) {
        if (b == null || !b.containsKey("heartbeat")) return false;
        long age = SystemClock.elapsedRealtime() - b.getLong("heartbeat"); return age >= 0 && age < 8000;
    }
    private void stopRequests() {
        running = false; handler.removeCallbacks(tick);
        if (manager != null) for (Probe p : probes.values()) {
            try { manager.removeUpdates(p); } catch (RuntimeException ignored) {}
        }
    }
    private void readCaches(boolean ending) {
        if (manager == null) return;
        for (Probe p : probes.values()) {
            if (!p.available) continue;
            long now = SystemClock.elapsedRealtime();
            try {
                Location result = manager.getLastKnownLocation(p.requested);
                Location copy = result == null ? null : new Location(result);
                if (ending) { p.endCache = copy; p.endReadMs = now; p.endRead = true; p.endError = ""; }
                else { p.currentCache = copy; p.currentReadMs = now; p.cacheError = ""; }
            } catch (RuntimeException error) {
                String message = error.getClass().getSimpleName() + ": " + error.getMessage();
                if (ending) { p.endCache = null; p.endReadMs = now; p.endRead = true; p.endError = message; }
                else { p.currentCache = null; p.currentReadMs = now; p.cacheError = message; }
            }
        }
    }
    private void stop(String reason) { readCaches(true); stopRequests(); phase = reason; render(); }
    private void appendLocation(StringBuilder out, String heading, Location fix, boolean callback) {
        out.append(heading).append(": ");
        if (fix == null) { out.append("无\n"); return; }
        long fixMs = fix.getElapsedRealtimeNanos() / 1000000L, nowMs = SystemClock.elapsedRealtime();
        out.append(DiagnosticPolicy.freshness(callback, fixMs, startMs, nowMs)).append('\n');
        out.append(String.format(Locale.US, "  WGS84: %.7f, %.7f\n", fix.getLatitude(), fix.getLongitude()));
        out.append("  provider=").append(fix.getProvider()).append(" mock=").append(fix.isMock()).append('\n');
        out.append("  精度=").append(fix.hasAccuracy() ? fix.getAccuracy() + " m" : "未知");
        out.append("，坐标年龄=").append(fixMs > 0 && fixMs <= nowMs ? (nowMs - fixMs) / 1000 + " 秒" : "异常").append('\n');
        Bundle expected=ReplayBundle.point(initialConfig,fix.getProvider());
        if (expected != null && initialConfig.getBoolean("enabled")
                && SessionPolicy.coordinatesValid(expected.getDouble("lat"), expected.getDouble("lon"), expected.getFloat("accuracy"))) {
            float[] distance = new float[1];
            Location.distanceBetween(fix.getLatitude(), fix.getLongitude(), expected.getDouble("lat"), expected.getDouble("lon"), distance);
            out.append(String.format(Locale.US, "  距自检开始时设定点: %.1f m\n", distance[0]));
        }
    }
    private void render() {
        if (report == null) return;
        StringBuilder out = new StringBuilder("定位实验室 · 定位诊断\n");
        out.append(phase).append('\n');
        if (running) out.append("剩余约 ").append(Math.max(0, (deadlineMs - SystemClock.elapsedRealtime()) / 1000)).append(" 秒\n");
        out.append("权限: ").append(fine() ? "精确位置" : coarse() ? "仅大致位置（系统可能模糊坐标，不能精确判断）" : "未授权").append('\n');
        if (manager != null) { try { out.append("系统位置开关: ").append(manager.isLocationEnabled()).append('\n'); } catch (RuntimeException ignored) {} }
        Bundle status = call("status");
        if (heartbeatFresh(status)) {
            out.append("模块状态: ").append(status.getString("state")).append("，累计替换 ").append(status.getLong("replaced")).append('\n');
            out.append("后端版本: ").append(status.getInt("backendVersion")).append("，缓存接口数: ").append(status.getInt("cacheHooks"))
                    .append("，缓存读取替换: ").append(status.getLong("cacheReplaced")).append('\n');
            if (status.getInt("backendVersion") < 12) out.append("新版后端尚未加载，请重启手机后重新开启替换。\n");
            out.append("回调分发接口: ").append(status.getInt("deliveryHooks")).append("，覆盖点数: ").append(status.getLong("deliveryReplaced")).append('\n');
            out.append("应用侧: ").append(status.getString("appStats", "暂无心跳")).append('\n');
            if (beforeKnown) out.append("自检期间缓存读取替换增量: ").append(DiagnosticPolicy.counter(beforeCacheCount, status.getLong("cacheReplaced")))
                    .append("（包含本次自检每秒重读缓存的调用）\n");
            if (beforeKnown) out.append("自检期间计数增量: ").append(DiagnosticPolicy.counter(beforeCount, status.getLong("replaced")))
                    .append("（全系统计数，非本 App 独占）\n");
        } else out.append("模块心跳不可用或已过期；不能确认替换状态\n");
        if (initialConfig != null) {
            out.append("开始时配置开关: ").append(initialConfig.getBoolean("enabled")).append("（不等于当前租约有效）\n");
            if (initialConfig.getBoolean("enabled")) out.append(String.format(Locale.US, "设定 WGS84: %.7f, %.7f\n", initialConfig.getDouble("lat"), initialConfig.getDouble("lon")));
        }
        for (Probe p : probes.values()) {
            out.append("\n[").append(p.requested).append("] ").append(p.state).append("，回调 ").append(p.callbacks).append(" 次\n");
            appendLocation(out, "开始时缓存快照（不再刷新）", p.cached, false);
            if (p.currentReadMs > 0) {
                out.append("最近缓存重读：开始后 ").append((p.currentReadMs-startMs)/1000).append(" 秒\n");
                if (p.cacheError.isEmpty()) appendLocation(out, "重新读取的当前缓存", p.currentCache, false);
                else out.append("缓存读取失败：").append(p.cacheError).append('\n');
            }
            if (p.endRead) {
                out.append("结束时缓存重读：开始后 ").append((p.endReadMs-startMs)/1000).append(" 秒\n");
                if (p.endError.isEmpty()) appendLocation(out, "结束时缓存", p.endCache, false);
                else out.append("结束缓存读取失败：").append(p.endError).append('\n');
            }
            appendLocation(out, "最新回调", p.latest, true);
        }
        out.append("\n判断依据：比较开始快照、当前/结束时重读缓存及本次新回调，不能把开始快照当成一直未更新的缓存。缓存变化不代表所有 App 的独立缓存都会更新。此自检不覆盖高德内部网络定位。\n");
        report.setText(out.toString());
        StringBuilder overview=new StringBuilder(phase);
        for(Probe probe:probes.values())overview.append("\n").append(probe.requested).append(" · ").append(probe.state);
        ui.message(quickStatus,"info",running?"自检进行中":"自检状态",overview.toString());
    }
    @Override protected void onStop() {
        super.onStop();
        if (running) stop("页面离开前台，已停止自检并释放定位监听。");
    }
}
