package dev.pengdeng.locationlab;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONArray;
import org.json.JSONObject;

/** User-initiated log reads, shown as inspectable attendance records. */
public final class LocalRiskActivity extends Activity {
    private static final int OPEN_LOGS=410,OPEN_DIRECTORY=411;
    private final AtomicInteger generation=new AtomicInteger();
    private final List<Button> controls=new ArrayList<>();
    private LabUi ui;
    private LinearLayout rows,filters;
    private TextView notice,summary,source;
    private ProgressBar progress;
    private Button cancel,retry,more,copy;
    private Uri directory;
    private Thread worker;
    private volatile String vectorJob="";
    private JSONObject payload;
    private String filter="ALL",sourceName="",report="";
    private int visible=30;
    private Runnable lastRead;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);ui=new LabUi(this);LinearLayout page=ui.page();
        ui.header(page,"打卡记录","读取日志 · 查看状态与异常详情");
        ui.button(page,"返回",false,v->finish());
        LinearLayout actions=ui.card(page);ui.section(actions,"读取日志");
        controls.add(ui.action(actions,"通过 Vector 读取","先启动飞书；读取外部日志和私有APM日志",true,v->vector()));
        LinearLayout tools=ui.row(actions);
        controls.add(ui.compact(tools,"其他读取方式",v->sources()));
        controls.add(ui.compact(tools,"刷新",v->{if(lastRead!=null)lastRead.run();else sources();}));
        source=ui.text(actions,"支持 Vector、Root、目录授权和 TXT / LOG / ZIP 文件。",12,LabUi.MUTED);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);actions.addView(progress);progress.setVisibility(View.GONE);
        notice=ui.notice(actions);ui.message(notice,"info","还没有读取记录","选择一种读取方式开始。");
        LinearLayout ongoing=ui.row(actions);
        cancel=ui.compact(ongoing,"取消读取",v->{stop();busy(false);summary.setText("本次读取已取消");ui.message(notice,"info","已取消","本次结果已丢弃，可重新读取。");});cancel.setVisibility(View.GONE);
        retry=ui.compact(ongoing,"重试",v->{if(lastRead!=null)lastRead.run();else sources();});retry.setVisibility(View.GONE);
        LinearLayout records=ui.card(page);ui.section(records,"证据记录概览");
        summary=ui.text(records,"正常 0   异常 0   待确认 0",16,LabUi.INK);
        ui.text(records,"绿色：有成功或查询证据；红色：失败或有异常证据；黄色：仅缓存或结果待确认。打卡结果与环境风险分别查看。",12,LabUi.MUTED);
        filters=ui.row(records);filterButtons();
        rows=ui.column();page.addView(rows);
        more=ui.button(page,"显示更多记录",false,v->{visible+=30;renderRows();});more.setVisibility(View.GONE);
        LinearLayout footer=ui.card(page);
        copy=ui.button(footer,"查看 / 复制汇总",false,v->textDialog("日志汇总",report));copy.setEnabled(false);
        ui.button(footer,"清除本次记录",false,v->{stop();busy(false);payload=null;report="";rows.removeAllViews();summary.setText("正常 0   异常 0   待确认 0");more.setVisibility(View.GONE);copy.setEnabled(false);ui.message(notice,"info","已清除","未删除手机中的日志文件。");});
        String saved=getPreferences(MODE_PRIVATE).getString("logTree",null);if(saved!=null)directory=Uri.parse(saved);
        if(state!=null)ui.message(notice,"info","请重新读取日志","页面重建后不保留账号和设备记录。");
    }
    private void filterButtons(){
        filters.removeAllViews();String[] labels={"全部","正常","异常","待确认"},keys={"ALL","NORMAL","ISSUE","PENDING"};
        for(int i=0;i<keys.length;i++){final String key=keys[i];Button b=ui.compact(filters,labels[i],v->{filter=key;visible=30;filterButtons();renderRows();});
            if(key.equals(filter)){b.setBackground(ui.background(LabUi.ACCENT,10));b.setTextColor(Color.WHITE);}}
    }
    private void sources(){
        new AlertDialog.Builder(this).setTitle("选择读取方式")
            .setItems(new String[]{"Root 读取外部＋私有APM日志","系统目录授权","导入 TXT / LOG / ZIP","普通权限检查飞书目录"},(d,which)->{
                if(which==0)scan(2);else if(which==1)chooseDirectory();else if(which==2)chooseFiles();else scan(1);
            }).setNegativeButton("取消",null).show();
    }
    private void chooseDirectory(){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents","primary:Android/data/com.ss.android.lark"));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{startActivityForResult(intent,OPEN_DIRECTORY);}catch(RuntimeException e){failure("系统目录选择器不可用，请换一种读取方式。");}
    }
    private void chooseFiles(){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        try{startActivityForResult(intent,OPEN_LOGS);}catch(RuntimeException e){failure("系统文件选择器不可用。");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null)return;
        if(request==OPEN_DIRECTORY&&data.getData()!=null){
            directory=data.getData();try{getContentResolver().takePersistableUriPermission(directory,Intent.FLAG_GRANT_READ_URI_PERMISSION);getPreferences(MODE_PRIVATE).edit().putString("logTree",directory.toString()).apply();}
            catch(SecurityException e){getPreferences(MODE_PRIVATE).edit().remove("logTree").apply();}
            scan(0);return;
        }
        if(request!=OPEN_LOGS)return;
        List<Uri> uris=new ArrayList<>();ClipData selected=data.getClipData();
        if(selected!=null){for(int i=0;i<selected.getItemCount();i++)uris.add(selected.getItemAt(i).getUri());}else if(data.getData()!=null)uris.add(data.getData());
        if(uris.isEmpty())return;if(uris.size()>8){failure("每次最多选择 8 个文件，也可以将同批日志打成 ZIP。");return;}
        final List<Uri> files=new ArrayList<>(uris);lastRead=()->importFiles(files);importFiles(files);
    }
    private interface Read {String run()throws Exception;}
    private void execute(String name,String hint,Read read){
        stop();int token=generation.get();sourceName=name;source.setText("本次来源："+name);busy(true);retry.setVisibility(View.GONE);
        payload=null;report="";copy.setEnabled(false);rows.removeAllViews();more.setVisibility(View.GONE);summary.setText("正在读取…");
        ui.message(notice,"info","正在读取日志",hint);
        worker=new Thread(()->{
            try{String result=read.run();if(Thread.currentThread().isInterrupted())return;JSONObject parsed=new JSONObject(result);
                if(parsed.optInt("schema")!=3||parsed.optJSONArray("rows")==null)throw new IOException("模块版本不一致，请更新后重启飞书。");
                runOnUiThread(()->{if(token!=generation.get()||isFinishing()||isDestroyed())return;payload=parsed;report=parsed.optString("summary");visible=30;filter="ALL";busy(false);copy.setEnabled(true);filterButtons();
                    summary.setText("正常 "+parsed.optInt("normal")+"   异常 "+parsed.optInt("issue")+"   待确认 "+parsed.optInt("pending"));
                    int total=parsed.optInt("total");ui.message(notice,total==0?"warning":"success",total==0?"没有识别到打卡记录":"读取完成 · "+total+" 条记录",total==0?"读取到 "+parsed.optInt("events")+" 条日志事件，但缺少打卡记录；不表示没有异常。":"点击查看过程、查询及更新证据；独立证据条目不等于打卡次数。最多展示最近100条，其余计入汇总。账号字段按日志原值显示。");renderRows();});
            }catch(InterruptedException e){Thread.currentThread().interrupt();}
            catch(Exception e){String message=e instanceof org.json.JSONException&&name.equals("Vector")?"模块返回格式不匹配，请更新模块后彻底重启飞书再试。":e instanceof IOException&&e.getMessage()!=null?e.getMessage():"文件无法处理或模块通信失败，请检查读取方式后重试。";
                runOnUiThread(()->{if(token==generation.get()&&!isFinishing()&&!isDestroyed())failure(message);});}
        },"attendance-read");worker.start();
    }
    private void importFiles(List<Uri> files){
        execute("文件导入","正在解析所选 TXT / LOG / ZIP…",()->{
            LocalRiskLogReader reader=new LocalRiskLogReader();
            for(Uri uri:files){if(Thread.currentThread().isInterrupted())throw new InterruptedException();java.io.InputStream raw=getContentResolver().openInputStream(uri);
                if(raw==null)throw new IOException("所选文件无法打开，请重新选择。");
                try(BufferedInputStream in=new BufferedInputStream(raw)){in.mark(4);int a=in.read(),b=in.read();in.reset();reader.add(in,a=='P'&&b=='K');}}
            return AttendancePayload.encode(reader.analyze());
        });
    }
    private void scan(int mode){
        if(mode==0&&directory==null){chooseDirectory();return;}
        final Uri selected=directory;lastRead=()->scan(mode);
        execute(mode==2?"Root":mode==1?"普通权限":"系统目录授权",mode==2?"请在 Root 管理器授权，最多等待 90 秒。":"正在扫描 TXT / LOG 日志…",()->{
            try{LocalLogDirectory scanner=new LocalLogDirectory();return AttendancePayload.encode(mode==2?RootLogReader.read(this):mode==1?scanner.readFeishu():scanner.read(getContentResolver(),selected));}
            catch(IOException|RuntimeException e){throw new IOException(mode==2?"Root 读取未完成。请检查 su 授权与日志目录；超时、日志变动或数据超限也会中止读取。":mode==1?"普通权限无法读取飞书目录，请改用 Vector、Root 或系统目录授权。":"目录读取未完成。请重新授权，并只选择打卡日志目录（总量 64 MB、单文件 8 MB）。");}
        });
    }
    private void vector(){
        lastRead=()->vector();execute("Vector","请先启动飞书并确认模块已加载，最多等待 90 秒。",()->{
            String job="";
            try{Bundle request=getContentResolver().call(ControlProvider.URI,"logStart",null,null);if(request==null)throw new IOException();job=request.getString("job","");vectorJob=job;if(job.isEmpty())throw new IOException();
                for(;;){if(Thread.currentThread().isInterrupted())throw new InterruptedException();Bundle b=getContentResolver().call(ControlProvider.URI,"logStatus",job,null);if(b==null)throw new IOException();
                    String state=b.getString("state","");if(state.equals("DONE"))return b.getString("report","");
                    if(state.equals("FAILED"))throw new IOException("飞书进程读取失败，请确认外部或私有APM日志存在，或缩小日志范围后重试。");
                    if(state.equals("EXPIRED")||state.equals("MISSING"))throw new IOException("Vector 未在时限内返回。请确认模块已启用且勾选飞书，更新后重启飞书再试。");Thread.sleep(500);}
            }finally{if(!job.isEmpty())try{getContentResolver().call(ControlProvider.URI,"logCancel",job,null);}catch(RuntimeException ignored){}if(job.equals(vectorJob))vectorJob="";}
        });
    }
    private void renderRows(){
        rows.removeAllViews();if(payload==null)return;JSONArray list=payload.optJSONArray("rows");int matches=0,shown=0;
        for(int i=0;i<list.length();i++){JSONObject r=list.optJSONObject(i);if(r==null||(!filter.equals("ALL")&&!filter.equals(r.optString("status"))))continue;matches++;if(shown>=visible)continue;shown++;
            boolean issue=r.optString("status").equals("ISSUE"),normal=r.optString("status").equals("NORMAL");
            int color=issue?LabUi.RED:normal?LabUi.GREEN:LabUi.AMBER;
            LinearLayout row=ui.card(rows);row.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x18245BD8),ui.background(issue?0xFFFFF1F0:normal?0xFFEDF8F1:0xFFFFF8E8,14),ui.background(Color.WHITE,14)));
            TextView title=ui.section(row,(issue?"异常":normal?"正常":"待确认")+"  ·  "+AttendancePayload.time(r.optLong("at")));title.setTextSize(15);title.setTextColor(color);
            ui.text(row,AttendancePayload.title(r),15,LabUi.INK);
            ui.text(row,(r.optString("day").isEmpty()?"考勤日未提供":r.optString("day"))+" · "+(r.optInt("clockType")==1?"上班":r.optInt("clockType")==2?"下班":"类型未提供")+" · "+r.optString("clockText"),13,LabUi.INK);
            String user=r.optString("user");ui.text(row,(user.isEmpty()?"账号未记录":"账号 "+user)+"   ·   查看详情 ›",12,LabUi.MUTED);
            row.setClickable(true);row.setFocusable(true);row.setContentDescription(title.getText()+"，"+AttendancePayload.title(r)+"，点击查看详情");row.setOnClickListener(v->textDialog("打卡详情",AttendancePayload.detail(r)));
        }
        if(matches==0)ui.text(rows,"此分类暂时没有记录。",14,LabUi.MUTED);
        more.setVisibility(matches>shown?View.VISIBLE:View.GONE);
        if(payload.optInt("total")>list.length())ui.text(rows,"当前展示最近 "+list.length()+" 条；概览统计包含全部记录。筛选仅针对展示范围。",12,LabUi.MUTED);
        if(payload.optInt("malformed")>0)ui.text(rows,payload.optInt("malformed")+" 条日志格式无法识别，结果可能不完整。",12,LabUi.AMBER);
    }
    private void textDialog(String title,String content){
        TextView text=new TextView(this);text.setText(content);text.setTextColor(LabUi.INK);text.setTextSize(14);text.setTextIsSelectable(true);text.setPadding(ui.dp(20),ui.dp(16),ui.dp(20),ui.dp(16));ScrollView scroll=new ScrollView(this);scroll.addView(text);
        new AlertDialog.Builder(this).setTitle(title).setView(scroll).setPositiveButton("关闭",null).setNeutralButton("复制内容",(d,w)->{getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(title,content));android.widget.Toast.makeText(this,"已复制",android.widget.Toast.LENGTH_SHORT).show();}).show();
    }
    private void busy(boolean value){for(Button b:controls){b.setEnabled(!value);b.setAlpha(value?0.45f:1f);}progress.setVisibility(value?View.VISIBLE:View.GONE);cancel.setVisibility(value?View.VISIBLE:View.GONE);}
    private void failure(String text){busy(false);payload=null;report="";rows.removeAllViews();more.setVisibility(View.GONE);copy.setEnabled(false);summary.setText("未生成完整结论");retry.setVisibility(View.VISIBLE);ui.message(notice,"error","读取未完成",text);}
    private void stop(){generation.incrementAndGet();String job=vectorJob;vectorJob="";if(!job.isEmpty())try{getContentResolver().call(ControlProvider.URI,"logCancel",job,null);}catch(RuntimeException ignored){}if(worker!=null)worker.interrupt();}
    @Override protected void onDestroy(){stop();super.onDestroy();}
}

