package dev.pengdeng.locationlab;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.SystemClock;
import android.telephony.CellInfo;
import android.telephony.TelephonyManager;
import org.json.JSONArray;
import org.json.JSONObject;

/** Public, permission-checked observations only; never scans, connects or changes radio state. */
final class NetworkSnapshot {
    static JSONObject network(Context context) {
        JSONObject result = new JSONObject();
        try {
            result.put("observed_at_ms",System.currentTimeMillis());
            ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
            Network network = cm == null ? null : cm.getActiveNetwork();
            NetworkCapabilities caps = network == null ? null : cm.getNetworkCapabilities(network);
            JSONArray transports = new JSONArray();
            if (caps != null) {
                int[] types = {NetworkCapabilities.TRANSPORT_WIFI,NetworkCapabilities.TRANSPORT_CELLULAR,NetworkCapabilities.TRANSPORT_ETHERNET,NetworkCapabilities.TRANSPORT_VPN};
                String[] names = {"wifi","cellular","ethernet","vpn"};
                for (int i=0;i<types.length;i++) if (caps.hasTransport(types[i])) transports.put(names[i]);
            }
            result.put("transports",transports); result.put("validated",caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED));
            JSONObject wifi = new JSONObject();
            try {
                WifiManager wm = context.getApplicationContext().getSystemService(WifiManager.class);
                WifiInfo info = wm == null ? null : wm.getConnectionInfo();
                if (info == null || info.getNetworkId() == -1) wifi.put("status","unavailable_or_not_connected");
                else {
                    String ssid = info.getSSID(), bssid = info.getBSSID();
                    wifi.put("status","observed_connection_info");
                    wifi.put("ssid",ssid == null || WifiManager.UNKNOWN_SSID.equals(ssid) ? JSONObject.NULL : ssid);
                    wifi.put("bssid",bssid == null || "02:00:00:00:00:00".equals(bssid) ? JSONObject.NULL : bssid);
                    wifi.put("rssi_dbm",info.getRssi()); wifi.put("frequency_mhz",info.getFrequency());
                }
            } catch (RuntimeException e) { wifi.put("status","permission_or_system_restriction"); }
            result.put("wifi",wifi);
            result.put("public_ip_status","not_collected"); result.put("replay_support","coordinates_and_accuracy_only");
        } catch (Exception ignored) {}
        return result;
    }
    static JSONObject radio(Context context, java.util.List<CellInfo> list, String source) {
        JSONObject result = new JSONObject();
        try {
            result.put("observed_at_ms",System.currentTimeMillis()); result.put("source",source);
            result.put("replay_support","record_only");
            TelephonyManager tm = context.getSystemService(TelephonyManager.class);
            if (tm != null) {
                try { result.put("network_operator",tm.getNetworkOperator()); } catch (RuntimeException ignored) {}
                try { result.put("data_network_type",tm.getDataNetworkType()); } catch (RuntimeException ignored) {}
            }
            JSONArray cells = new JSONArray();
            if (list != null) for (CellInfo cell:list) {
                if (cell == null || cells.length() >= 32) continue;
                JSONObject entry = new JSONObject(); entry.put("type",cell.getClass().getSimpleName()); entry.put("registered",cell.isRegistered());
                long stamp = cell.getTimestampMillis(), now = SystemClock.elapsedRealtime();
                entry.put("timestamp_elapsed_ms",stamp);
                entry.put("age_ms_at_observation",stamp >= 0 && stamp <= now ? now-stamp : JSONObject.NULL);
                Object identity = invoke(cell,"getCellIdentity"), signal = invoke(cell,"getCellSignalStrength");
                JSONObject id = new JSONObject();
                for (String getter:new String[]{"getMccString","getMncString","getCi","getNci","getTac","getPci","getEarfcn","getNrarfcn","getLac","getCid","getPsc","getUarfcn","getArfcn","getBsic","getNetworkId","getSystemId","getBasestationId","getOperatorAlphaLong","getOperatorAlphaShort","getBands"}) {
                    Object value = invoke(identity,getter);
                    if (value == null) continue;
                    if (value instanceof Number && (((Number)value).longValue() == Integer.MAX_VALUE || ((Number)value).longValue() == Long.MAX_VALUE)) value = JSONObject.NULL;
                    if (value instanceof int[]) { JSONArray bands = new JSONArray(); for (int b:(int[])value) bands.put(b); value = bands; }
                    if (value instanceof CharSequence) value = value.toString();
                    if (value == JSONObject.NULL || value instanceof Number || value instanceof String || value instanceof JSONArray) id.put(getter.substring(3),value);
                }
                JSONObject strength = new JSONObject();
                for (String getter:new String[]{"getDbm","getAsuLevel","getLevel","getRsrp","getRsrq","getRssnr","getSsRsrp","getSsRsrq","getSsSinr","getCsiRsrp","getCsiRsrq","getCsiSinr"}) {
                    Object value = invoke(signal,getter);
                    if (value instanceof Number) strength.put(getter.substring(3),((Number)value).longValue() == Integer.MAX_VALUE ? JSONObject.NULL : value);
                }
                entry.put("identity",id); entry.put("signal",strength); cells.put(entry);
            }
            result.put("cells",cells);
            result.put("status",cells.length() == 0 ? "no_cells_reported" : "observed_not_guaranteed_fresh");
        } catch (Exception ignored) {}
        return result;
    }
    private static Object invoke(Object target,String name) {
        try { return target == null ? null : target.getClass().getMethod(name).invoke(target); } catch (Exception ignored) { return null; }
    }
}
