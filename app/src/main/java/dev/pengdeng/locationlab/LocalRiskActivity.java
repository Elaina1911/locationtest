package dev.pengdeng.locationlab;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/** Explicitly selected local log analysis; no hooks, business requests or automatic uploads. */
public final class LocalRiskActivity extends Activity {
    private static final int OPEN_LOGS=410;
    private final AtomicInteger generation=new AtomicInteger();
    private LabUi ui;
    private TextView output;
    private Button open, copy;
    private String report="";
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ui=new LabUi(this); LinearLayout page=ui.page();
        ui.header(page,"本地风险分析","离线日志 · 不代表正式服务端预测");
        ui.button(page,"返回",false,v->finish());
        LinearLayout help=ui.card(page); ui.section(help,"分析范围");
        ui.text(help,"选择打卡日志 TXT 或日志 ZIP，可多选。区分服务端已返回的风险与本地观察到的账号/设备关联线索。\n"
                +"以每条记录为基准检查前 24 小时，仅为本地提示规则；未发现线索不代表没有风险。当前不自动读取飞书私有数据，也不实时预测下一次打卡。",14,LabUi.MUTED);
        open=ui.button(help,"选择日志 TXT / ZIP",true,v->choose());
        ui.button(help,"清除分析结果",false,v->{generation.incrementAndGet();setBusy(false);report="";output.setText("尚未导入日志。");copy.setEnabled(false);});
        LinearLayout coverage=ui.card(page); ui.section(coverage,"型号读取覆盖");
        ui.text(coverage,"设备信息采集页的型号来自 getSystemInfoSync()，并可能被 JS 缓存。本版新增 Legacy/OpenAPI 两套同步与异步入口的共同返回点适配，实际命中请看设备页的分项状态。重开采集页复测缓存；服务端绑定设备名称是另一来源。",14,LabUi.MUTED);
        LinearLayout result=ui.card(page); ui.section(result,"分析结果");
        output=ui.text(result,"尚未导入日志。",14,LabUi.INK);output.setTextIsSelectable(true);
        copy=ui.button(result,"复制脱敏报告",false,v->{
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("本地风险分析",report));
        });copy.setEnabled(false);
        if(state!=null){report=state.getString("report","");if(!report.isEmpty()){output.setText(report);copy.setEnabled(true);}}
    }
    private void choose() {
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        try {startActivityForResult(intent,OPEN_LOGS);}catch(RuntimeException unavailable){output.setText("系统文件选择器不可用。");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request!=OPEN_LOGS||result!=RESULT_OK||data==null)return;
        List<Uri> uris=new ArrayList<>();ClipData selected=data.getClipData();
        if(selected!=null){for(int i=0;i<selected.getItemCount();i++)uris.add(selected.getItemAt(i).getUri());}
        else if(data.getData()!=null)uris.add(data.getData());
        if(uris.isEmpty())return;
        if(uris.size()>8){output.setText("每次最多选择 8 个文件；可将同批日志打成 ZIP。");return;}
        int token=generation.incrementAndGet();report="";copy.setEnabled(false);setBusy(true);output.setText("正在本地分析…");
        new Thread(()->{
            String value;
            try {
                LocalRiskLogReader reader=new LocalRiskLogReader();
                for(Uri uri:uris){
                    if(token!=generation.get())return;
                    java.io.InputStream source=getContentResolver().openInputStream(uri);
                    if(source==null)throw new IOException("无法打开所选文件");
                    try(BufferedInputStream in=new BufferedInputStream(source)){
                        in.mark(4);int a=in.read(),b=in.read();in.reset();
                        reader.add(in,a=='P'&&b=='K');
                    }
                }
                value=format(reader.analyze());
            } catch(IOException error){value="分析未完成："+safeError(error)+"\n没有生成完整结论，请重新选择日志。";}
              catch(RuntimeException error){value="分析未完成：文件内容无法处理。没有生成完整结论。";}
            final String done=value;
            runOnUiThread(()->{if(token!=generation.get()||isFinishing()||isDestroyed())return;report=done;output.setText(done);setBusy(false);copy.setEnabled(true);});
        },"local-risk-import").start();
    }
    private static String safeError(IOException error) {
        String s=error.getMessage();
        if("文件条目过多，请仅导出日志目录".equals(s)||"解压数据超过 64 MB，请仅选择打卡日志".equals(s)
                ||"单个日志超过 8 MB，请拆分导出".equals(s)||"日志超过 10000 条，请缩小时间范围".equals(s)
                ||"无法打开所选文件".equals(s))return s;
        return "文件读取失败或压缩格式不受支持";
    }
    private void setBusy(boolean busy){open.setEnabled(!busy);}
    private static String time(long at){return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.CHINA).format(new Date(at));}
    private static String format(LocalRiskLogReader.Analysis a) {
        StringBuilder out=new StringBuilder("本地风险分析\n");
        out.append("日志文件：").append(a.files).append("；有效记录：").append(a.records)
                .append("\n去重：").append(a.duplicates).append("；格式不符：").append(a.malformed)
                .append("；未关联或无法解释：").append(a.unassociated).append("\n\n");
        if(a.records==0)return out.append("数据不足：没有可分析的打卡日志。请选择日志目录的导出文件。\n没有数据不代表没有风险。").toString();
        out.append(a.report.summary()).append("\n\n服务端风险回包（按已核对的枚举解释）\n");
        int shown=0;
        for(int i=a.report.risks.size()-1;i>=0;i--){
            LocalRiskPolicy.ServerRisk r=a.report.risks.get(i);if(r.result==0)continue;
            if(shown++==30){out.append("其余回包未展开。\n");break;}
            out.append(time(r.at)).append(" · ").append(LocalRiskPolicy.reasonName(r.reason))
                    .append(" · ").append(LocalRiskPolicy.resultName(r.result)).append("\n");
        }
        if(shown==0)out.append("导入范围内未见明确风险回包。\n");
        out.append("\n本地关联线索（24 小时窗口）\n");shown=0;
        for(LocalRiskPolicy.Finding f:a.report.findings){
            if(shown++==30){out.append("其余线索未展开。\n");break;}
            out.append(time(f.at)).append(" · ").append(f.label).append("：");
            if("SHARED_DEVICE".equals(f.kind))out.append("观察到 ").append(f.distinct).append(" 个账号的提交/成功记录");
            else out.append("观察到 ").append(f.distinct).append(" 个设备；未核对允许绑定上限");
            out.append("\n");
        }
        if(shown==0)out.append("导入范围内未发现关联线索，也可能是身份或历史记录不足。\n");
        return out.append("\n时间按设备本地时区显示。设备/账号仅用导入批次别名；不含原始标识、姓名、坐标或令牌。\n正式风险仍以服务端规则与记录为准。").toString();
    }
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putString("report",report);}
    @Override protected void onDestroy(){generation.incrementAndGet();super.onDestroy();}
}
