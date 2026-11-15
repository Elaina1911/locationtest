package dev.pengdeng.locationlab;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceError;
import android.webkit.SslErrorHandler;
import android.net.http.SslError;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayInputStream;
import java.io.IOException;

/** Local-only HTML/JS; the sole remote resource is the HTTPS OSM tile server. */
public final class MapActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private WebView web;
    private TextView networkStatus;
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        web = new WebView(this);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setUserAgentString(settings.getUserAgentString() + " K70LocationLab/0.3.0");
        web.addJavascriptInterface(new PickerBridge(), "LocationPicker");
        web.setWebViewClient(new WebViewClient() {
            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                showNetworkError("WebView " + error.getErrorCode() + " · " + error.getDescription()
                        + "\n资源: " + request.getUrl().getHost());
            }
            @Override public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse response) {
                showNetworkError("HTTP " + response.getStatusCode() + " · " + request.getUrl().getHost());
            }
            @Override public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel();
                showNetworkError("TLS 证书错误 " + error.getPrimaryError() + "，已取消请求");
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if ("https".equals(uri.getScheme()) && ("www.openstreetmap.org".equals(uri.getHost()) || "openstreetmap.de".equals(uri.getHost()))) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, uri)); } catch (RuntimeException ignored) {}
                }
                return true; // Never navigate the bridge-bearing WebView to remote content.
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if ("https".equals(uri.getScheme()) && HOST.equals(uri.getHost())) {
                    String path = uri.getPath();
                    if (path == null || !path.startsWith("/assets/") || path.contains("..")) return denied();
                    String asset = path.substring(8);
                    String mime = asset.endsWith(".js") ? "application/javascript"
                            : asset.endsWith(".css") ? "text/css" : "text/html";
                    try { return new WebResourceResponse(mime, "UTF-8", getAssets().open(asset)); }
                    catch (IOException error) { return denied(); }
                }
                if ("https".equals(uri.getScheme()) && ("tile.openstreetmap.org".equals(uri.getHost()) || "tile.openstreetmap.de".equals(uri.getHost()))
                        && uri.getPath() != null && uri.getPath().matches("/\\d+/\\d+/\\d+\\.png")) return null;
                return denied();
            }
        });
        LinearLayout layout = new LinearLayout(this); layout.setOrientation(LinearLayout.VERTICAL);
        layout.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        networkStatus = new TextView(this); networkStatus.setTextSize(12); networkStatus.setTextIsSelectable(true);
        networkStatus.setTextColor(LabUi.MUTED);networkStatus.setMaxLines(2);networkStatus.setOnClickListener(v->networkStatus.setMaxLines(networkStatus.getMaxLines()==2?12:2));networkStatus.setContentDescription("网络状态，点击展开或收起详情");
        networkStatus.setPadding(16, 8, 16, 8); networkStatus.setText(networkSummary() + "\n若底图失败，此处会显示具体错误。");
        layout.addView(networkStatus); setContentView(layout);
        layout.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom); return insets;
        });
        double lat = getIntent().getDoubleExtra("lat", 22.543096);
        double lon = getIntent().getDoubleExtra("lon", 114.057865);
        if (!SessionPolicy.coordinatesValid(lat, lon, 10)) { lat = 22.543096; lon = 114.057865; }
        if (saved != null) {
            double a = saved.getDouble("lat", lat), o = saved.getDouble("lon", lon);
            if (SessionPolicy.coordinatesValid(a, o, 10)) { lat = a; lon = o; }
        }
        chosenLat = lat; chosenLon = lon;
        web.loadUrl("https://" + HOST + "/assets/map.html?lat=" + lat + "&lon=" + lon);
    }
    private volatile double chosenLat, chosenLon;
    private String networkSummary() {
        try {
            ConnectivityManager cm = getSystemService(ConnectivityManager.class);
            NetworkCapabilities caps = cm == null ? null : cm.getNetworkCapabilities(cm.getActiveNetwork());
            if (caps == null) return "系统未报告可用网络（不代表硬件无连接）";
            return "网络能力: INTERNET=" + caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    + "，VALIDATED=" + caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    + "（不保证底图域名可达）";
        } catch (RuntimeException error) { return "网络状态读取失败: " + error.getClass().getSimpleName(); }
    }
    private void showNetworkError(String detail) {
        String safe = detail.length() > 200 ? detail.substring(0, 200) : detail;
        runOnUiThread(() -> { if (networkStatus != null) networkStatus.setText(networkSummary() + "\n" + safe); });
    }
    private static WebResourceResponse denied() {
        return new WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", null, new ByteArrayInputStream(new byte[0]));
    }
    private final class PickerBridge {
        @JavascriptInterface public void select(double lat, double lon) {
            if (!SessionPolicy.coordinatesValid(lat, lon, 10)) return;
            chosenLat = lat; chosenLon = lon;
            runOnUiThread(() -> {
                setResult(RESULT_OK, new Intent().putExtra("lat", lat).putExtra("lon", lon));
                finish();
            });
        }
        @JavascriptInterface public void moved(double lat, double lon) {
            if (SessionPolicy.coordinatesValid(lat, lon, 10)) { chosenLat = lat; chosenLon = lon; }
        }
        @JavascriptInterface public void cancel() { runOnUiThread(() -> finish()); }
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        out.putDouble("lat", chosenLat); out.putDouble("lon", chosenLon); super.onSaveInstanceState(out);
    }
    @Override protected void onDestroy() {
        if (web != null) { web.removeJavascriptInterface("LocationPicker"); web.destroy(); }
        super.onDestroy();
    }
}
