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
    private volatile String vectorJob="";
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
        directoryButtons.add(ui.button(help,"Vector 读取飞书日志",true,v->readViaVector()));
        ui.text(help,"Vector 入口需要模块已勾选飞书并重启飞书；请让飞书主进程保持运行。由飞书进程读取自身日志，只返回脱敏分析报告。",14,LabUi.MUTED);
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
        ui.button(help,"清除分析结果",false,v->{generation.incrementAndGet();cancelVector();if(worker!=null)worker.interrupt();setBusy(false);report="";output.setText("尚未导入日志。");copy.setEnabled(false);});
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
                value=LocalRiskReport.format(reader.analyze());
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
                value=LocalRiskReport.format(mode==2?RootLogReader.read(this):mode==1?scanner.readFeishu():scanner.read(getContentResolver(),selected));
            }catch(IOException|RuntimeException e){
                value=mode==2?"Root 读取未完成，未生成分析结论。请检查 su 是否可用、是否已授权，以及飞书外部日志是否存在。授权等待/扫描最多 90 秒；日志变动、限额或权限错误也会中止读取。":mode==1?"无法完整读取飞书外部目录，未生成分析结论。普通权限通常不能访问 Android/data/com.ss.android.lark。请先将打卡日志复制到 Download 下的独立目录，再选择该目录。"
                    :"目录分析未完成，未生成完整结论。请检查目录授权是否仍有效，并仅选择打卡日志目录（最多 10000 项、32 层、64 MB，单个 TXT 8 MB）。";
            }
            final String done=value;
            runOnUiThread(()->{if(token!=generation.get()||isFinishing()||isDestroyed())return;
                report=done;output.setText(done);setBusy(false);copy.setEnabled(true);});
        },"local-log-directory");worker.start();
    }
    private void cancelVector(){
        String job=vectorJob;vectorJob="";
        if(!job.isEmpty())try{getContentResolver().call(ControlProvider.URI,"logCancel",job,null);}catch(RuntimeException ignored){}
    }
    private void readViaVector(){
        final int token=generation.incrementAndGet();report="";copy.setEnabled(false);setBusy(true);
        output.setText("等待 Vector 飞书进程读取日志…请保持飞书已运行。");
        worker=new Thread(()->{
            String value;
            String job="";
            try{
                Bundle request=getContentResolver().call(ControlProvider.URI,"logStart",null,null);
                if(request==null)throw new IOException();job=request.getString("job","");vectorJob=job;
                if(job.isEmpty())throw new IOException();
                for(;;){
                    if(token!=generation.get()||Thread.currentThread().isInterrupted())throw new InterruptedException();
                    Bundle status=getContentResolver().call(ControlProvider.URI,"logStatus",job,null);
                    if(status==null)throw new IOException();
                    String state=status.getString("state","");
                    if("DONE".equals(state)){value="读取方式：Vector 飞书进程内分析\n\n"+status.getString("report","");break;}
                    if("FAILED".equals(state))throw new IOException();
                    if("EXPIRED".equals(state)||"MISSING".equals(state)){
                        value="Vector 读取超时或任务失效，未生成结论。请确认 Vector 中已启用模块并勾选飞书，更新模块后重启飞书，再重试。";break;
                    }
                    Thread.sleep(500);
                }
            }catch(InterruptedException e){Thread.currentThread().interrupt();return;}
            catch(IOException|RuntimeException e){value="Vector 读取未完成，未生成完整结论。请确认模块已加载到飞书主进程、跨进程通信正常且外部 TXT 日志存在。";}
            finally{if(!job.isEmpty())try{getContentResolver().call(ControlProvider.URI,"logCancel",job,null);}catch(RuntimeException ignored){}if(job.equals(vectorJob))vectorJob="";}
            final String done=value;
            runOnUiThread(()->{if(token!=generation.get()||isFinishing()||isDestroyed())return;
                report=done;output.setText(done);setBusy(false);copy.setEnabled(true);});
        },"vector-log-result");worker.start();
    }
    private static String safeError(IOException error) {
        String s=error.getMessage();
        if("文件条目过多，请仅导出日志目录".equals(s)||"解压数据超过 64 MB，请仅选择打卡日志".equals(s)
                ||"单个日志超过 8 MB，请拆分导出".equals(s)||"日志超过 10000 条，请缩小时间范围".equals(s)
                ||"无法打开所选文件".equals(s))return s;
        return "文件读取失败或压缩格式不受支持";
    }
    private void setBusy(boolean busy){open.setEnabled(!busy);for(Button b:directoryButtons)b.setEnabled(!busy);}
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putString("report",report);}
    @Override protected void onDestroy(){generation.incrementAndGet();cancelVector();if(worker!=null)worker.interrupt();super.onDestroy();}
}
