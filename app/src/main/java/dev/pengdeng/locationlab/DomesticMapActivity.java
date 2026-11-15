package dev.pengdeng.locationlab;

import android.app.Activity;
import android.content.Intent;
import android.content.ClipboardManager;
import android.content.ClipData;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Locale;

/** Official domestic picker in the browser; explicit clipboard import, no remote JS bridge. */
public final class DomesticMapActivity extends Activity {
    private LabUi ui;
    private EditText input;
    private TextView preview;
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        ui=new LabUi(this);LinearLayout page=ui.page();
        ui.header(page,"地图选点","高德坐标拾取 · 填回位置配置");
        ui.button(page,"返回",false,v->finish());
        LinearLayout body=ui.card(page);ui.section(body,"选择位置");
        ui.text(body,"打开地图选点并复制坐标，返回后粘贴。",14,LabUi.MUTED);
        button(body, "打开高德官网坐标拾取", () -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.amap.com/ssr/coordinate-picker"))); }
            catch (RuntimeException e) { preview.setText("未能打开浏览器，请手动访问 https://www.amap.com/ssr/coordinate-picker"); }
        });
        text(body, "高德原始坐标（GCJ-02）：经度,纬度", 17);
        input = new EditText(this); input.setHint("例如 113.944851,22.557937"); input.setSingleLine(true); body.addView(input);
        button(body, "粘贴坐标", () -> {
            ClipboardManager clipboard = getSystemService(ClipboardManager.class);
            ClipData clip = clipboard == null ? null : clipboard.getPrimaryClip();
            if (clip == null || clip.getItemCount()==0) { preview.setText("剪贴板没有坐标，请先在网页复制。"); return; }
            CharSequence value = clip.getItemAt(0).getText();
            if (value == null || value.length()>200) { preview.setText("请复制纯文本经纬度。"); return; }
            input.setText(value); convert(false);
        });
        preview = text(body, "尚未导入。此入口不会读取真实定位。", 16);
        button(body, "预览转换结果", () -> convert(false));
        button(body, "转换并填回主界面", () -> convert(true));
        LinearLayout help=ui.fold(page,"坐标与使用说明");
        text(help, "高德网页使用其自身服务，不需要给本 App 配置 API Key。网页是否要求登录或调整功能由高德决定。这里需要手动复制粘贴，不是内置 SDK 地图。", 14);
        text(help, "本入口按 GCJ-02 近似转换为 WGS84，仅适用于中国大陆选点。不要粘贴百度 BD-09、已转换的 WGS84，或交换经纬度。建议保留至少 5～6 位小数。转换误差和地图点位误差仍需实测。", 14);

    }
    private TextView text(LinearLayout body, String value, int size) {
        return ui.text(body,value,size,LabUi.INK);
    }
    private void button(LinearLayout body, String label, Runnable action) {
        ui.button(body,label,label.equals("转换并填回主界面"),v->action.run());
    }
    private void convert(boolean confirm) {
        try {
            double[] source = CoordinateTransform.parseLongitudeLatitude(input.getText().toString());
            if (!CoordinateTransform.inMainlandBounds(source[0], source[1])) {
                preview.setText("该坐标超出本入口大陆转换范围，请在主界面直接填写正确的 WGS84。未填回。"); return;
            }
            double[] wgs = CoordinateTransform.toWgs(source[0], source[1]);
            preview.setText(String.format(Locale.US, "原始 GCJ-02（经度,纬度）：\n%.7f, %.7f\n\n近似 WGS84（纬度,经度）：\n%.7f, %.7f", source[1], source[0], wgs[0], wgs[1]));
            if (confirm) { setResult(RESULT_OK,new Intent().putExtra("lat",wgs[0]).putExtra("lon",wgs[1])); finish(); }
        } catch (IllegalArgumentException error) { preview.setText("导入失败：请粘贴完整的经度,纬度，不能带地点名称。"); }
    }
}
