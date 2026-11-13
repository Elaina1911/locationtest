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
    private static final int OPEN_LOGS=410, OPEN_DIRECTORY=411;
    private Uri directory;
    private Thread worker;
    private final List<Button> directoryButtons=new ArrayList<>();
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
                +"以每条记录为基准检查前 24 小时，仅为本地提示规则；未发现线索不代表没有风险。目录读取会自动解析其中的 TXT；刷新会重新扫描，不实时预测下一次打卡。",14,LabUi.MUTED);
        ui.text(help,"Android 11 及以上通常禁止普通应用读取其他应用的 Android/data 目录。可尝试系统目录授权；部分系统不开放此目录时，先将日志复制到 Download 下再选择。读取失败不代表没有异常。",14,LabUi.MUTED);
        directoryButtons.add(ui.button(help,"检查并读取飞书外部日志目录",false,v->scanDirectory(1)));
        ui.text(help,"Root 设备可使用下方独立入口，点击后向 Root 管理器申请授权，只读扫描当前 Android 用户的飞书外部 TXT 日志。",14,LabUi.MUTED);
        directoryButtons.add(ui.button(help,"Root 读取飞书日志",true,v->scanDirectory(2)));
        directoryButtons.add(ui.button(help,"选择日志目录（系统授权）",true,v->{
            Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            intent.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                    android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents",
                            "primary:Android/data/com.ss.android.lark"));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            try{startActivityForResult(intent,OPEN_DIRECTORY);}catch(RuntimeException e){output.setText("系统目录选择器不可用。");}
        }));
        directoryButtons.add(ui.button(help,"刷新所选日志目录",false,v->scanDirectory(0)));
        String saved=getPreferences(MODE_PRIVATE).getString("logTree",null);
        if(saved!=null)directory=Uri.parse(saved);
        open=ui.button(help,"选择日志 TXT / ZIP",true,v->choose());
        ui.button(help,"清除分析结果",false,v->{generation.incrementAndGet();if(worker!=null)worker.interrupt();setBusy(false);report="";output.setText("尚未导入日志。");copy.setEnabled(false);});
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
        if(request==OPEN_DIRECTORY&&result==RESULT_OK&&data!=null&&data.getData()!=null){
            directory=data.getData();
            try{getContentResolver().takePersistableUriPermission(directory,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                getPreferences(MODE_PRIVATE).edit().putString("logTree",directory.toString()).apply();}
            catch(SecurityException e){getPreferences(MODE_PRIVATE).edit().remove("logTree").apply();}
            scanDirectory(0);return;
        }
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
    private void scanDirectory(int mode){
        if(mode==0&&directory==null){output.setText("请先选择日志目录（系统授权）。");return;}
        final Uri selected=directory;
        final int token=generation.incrementAndGet();
        report="";copy.setEnabled(false);setBusy(true);output.setText("正在只读扫描并解析日志…");
        worker=new Thread(()->{
            String value;
            try{
                LocalLogDirectory scanner=new LocalLogDirectory();
                value=format(mode==2?RootLogReader.read(this):mode==1?scanner.readFeishu():scanner.read(getContentResolver(),selected));
            }catch(IOException|RuntimeException e){
                value=mode==2?"Root 读取未完成，未生成分析结论。请检查 su 是否可用、是否已授权，以及飞书外部日志是否存在。授权等待/扫描最多 90 秒；日志变动、限额或权限错误也会中止读取。":mode==1?"无法完整读取飞书外部目录，未生成分析结论。普通权限通常不能访问 Android/data/com.ss.android.lark。请先将打卡日志复制到 Download 下的独立目录，再选择该目录。"
                    :"目录分析未完成，未生成完整结论。请检查目录授权是否仍有效，并仅选择打卡日志目录（最多 10000 项、32 层、64 MB，单个 TXT 8 MB）。";
            }
            final String done=value;
            runOnUiThread(()->{if(token!=generation.get()||isFinishing()||isDestroyed())return;
                report=done;output.setText(done);setBusy(false);copy.setEnabled(true);});
        },"local-log-directory");worker.start();
    }
    private static String safeError(IOException error) {
        String s=error.getMessage();
        if("文件条目过多，请仅导出日志目录".equals(s)||"解压数据超过 64 MB，请仅选择打卡日志".equals(s)
                ||"单个日志超过 8 MB，请拆分导出".equals(s)||"日志超过 10000 条，请缩小时间范围".equals(s)
                ||"无法打开所选文件".equals(s))return s;
        return "文件读取失败或压缩格式不受支持";
    }
    private void setBusy(boolean busy){open.setEnabled(!busy);for(Button b:directoryButtons)b.setEnabled(!busy);}
    private static String time(long at){return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.CHINA).format(new Date(at));}
    private static String format(LocalRiskLogReader.Analysis a) {
        StringBuilder out=new StringBuilder("本地风险分析\n");
        out.append("日志文件：").append(a.files).append("；有效记录：").append(a.records)
                .append("\n去重：").append(a.duplicates).append("；格式不符：").append(a.malformed)
                .append("；未关联或无法解释：").append(a.unassociated).append("\n\n");
        if(a.records==0)return out.append("数据不足：没有可分析的打卡日志。请选择日志目录的导出文件。\n没有数据不代表没有风险。").toString();
        int starts=0,successes=0,failures=0;
        for(LocalRiskLogReader.PunchEvent p:a.punches){if("punch_start".equals(p.event))starts++;else if("punch_success".equals(p.event))successes++;else failures++;}
        out.append("打卡事件：开始 ").append(starts).append("；成功 ").append(successes).append("；失败 ").append(failures)
                .append("\n按去重后的事件计数，不等同于独立打卡次数；缺少后续记录不能推断最终结果。\n\n最近打卡状态\n");
        for(int i=a.punches.size()-1, count=0;i>=0&&count<30;i--,count++){
            LocalRiskLogReader.PunchEvent p=a.punches.get(i);
            out.append(time(p.at)).append(" · ").append("punch_start".equals(p.event)?"开始打卡（结果待后续记录）":"punch_success".equals(p.event)?"打卡成功":"打卡失败");
            if("punch_fail".equals(p.event)){
                String stage="field_check".equals(p.stage)?"外勤检查":"punch_status_check".equals(p.stage)?"打卡状态检查":"server_clock_in".equals(p.stage)?"服务端打卡阶段":"未识别阶段";
                out.append(" · ").append(stage);
                if(p.code!=null)out.append(" · 日志代码 ").append(p.code);
            }
            out.append("\n");
        }
        if(a.punches.isEmpty())out.append("未见明确打卡开始/成功/失败事件。\n");
        out.append("代码 20006 可能由客户端风险分支写入，不能单独当作服务端原始错误码。\n\n");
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
    @Override protected void onDestroy(){generation.incrementAndGet();if(worker!=null)worker.interrupt();super.onDestroy();}
}
