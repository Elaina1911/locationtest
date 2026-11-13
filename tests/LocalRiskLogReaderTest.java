import dev.pengdeng.locationlab.LocalRiskLogReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.json.JSONObject;

public final class LocalRiskLogReaderTest {
    private static int checks;
    private static void check(boolean condition){checks++;if(!condition)throw new AssertionError("check "+checks);}
    private static String row(String event,long t,String id,JSONObject data){return new JSONObject().put("event",event).put("timestamp",t).put("logId",id).put("sessionId","session-a").put("data",data).toString();}
    private static JSONObject task(String user){return new JSONObject().put("tenant_id","private-tenant").put("user_id",user);}
    private static String identity(String user,long t,String id){return row("punch_start",t,id,new JSONObject().put("task",task(user)));}
    private static String request(String device,long t,String id){return row("request_start",t,id,new JSONObject().put("data",new JSONObject().put("day",20261112).put("risk",new JSONObject().put("device_id",device)).put("detail",new JSONObject().put("device_id",device))));}
    private static void add(LocalRiskLogReader r,String text)throws Exception{r.add(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)),false);}
    public static void main(String[] args)throws Exception{
        LocalRiskLogReader r=new LocalRiskLogReader();
        String a=identity("secret-user-a",1,"a")+"_%line%_"+request("secret-device",2,"b");
        add(r,a);add(r,a);add(r,identity("secret-user-b",3,"c")+"_%line%_"+request("secret-device",4,"d"));
        LocalRiskLogReader.Analysis result=r.analyze();
        check(result.records==4);check(result.duplicates==2);check(result.report.findings.size()==1);
        check(result.report.findings.get(0).distinct==2);check(!result.report.findings.get(0).label.contains("secret"));
        check(result.report.observations==2);check(result.report.risks.isEmpty());
        r=new LocalRiskLogReader();add(r,request("secret-device",1,"unknown"));check(r.analyze().unassociated==1);check(r.analyze().report.findings.isEmpty());
        r=new LocalRiskLogReader();add(r,identity("u",1,"a"));
        add(r,row("request_success",2,"b",new JSONObject().put("apiName","getUserInfo").put("data",new JSONObject())));
        add(r,request("d",3,"c"));check(r.analyze().report.observations==0);
        JSONObject risk=new JSONObject().put("check_result",2).put("fail_reason",4).put("device_bind_user_name","private-name");
        String response=row("request_success",10,"risk",new JSONObject().put("apiName","clockIn").put("data",new JSONObject().put("risk_check_result",risk).put("risk_check_token","private-token")));
        r=new LocalRiskLogReader();add(r,response);check(r.analyze().report.risks.size()==1);check(r.analyze().report.risks.get(0).reason==4);check(r.analyze().report.observations==0);
        r=new LocalRiskLogReader();add(r,"not-json_%line%_"+response);check(r.analyze().malformed==1);check(r.analyze().records==1);
        JSONObject unknown=new JSONObject().put("check_result",99).put("fail_reason",4);
        r=new LocalRiskLogReader();add(r,row("request_success",10,"unknown-enum",new JSONObject().put("apiName","clockIn").put("data",new JSONObject().put("risk_check_result",unknown))));
        check(r.analyze().report.risks.isEmpty());check(r.analyze().unassociated==1);
        r=new LocalRiskLogReader();add(r,new String(new char[100]).replace('\0','[')+new String(new char[100]).replace('\0',']'));
        check(r.analyze().malformed==1);
        r=new LocalRiskLogReader();add(r,identity("u",1,"a"));
        JSONObject body=new JSONObject().put("day",20261112).put("risk",new JSONObject().put("device_id","d1")).put("detail",new JSONObject().put("device_id","d2"));
        add(r,row("request_start",2,"b",new JSONObject().put("data",body)));check(r.analyze().unassociated==1);check(r.analyze().report.observations==0);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(ZipOutputStream zip=new ZipOutputStream(bytes)){
            zip.putNextEntry(new ZipEntry("user-a/mjolnir_logs_cn/1.txt"));zip.write((identity("u1",1,"a")+"_%line%_"+request("d",2,"b")).getBytes(StandardCharsets.UTF_8));zip.closeEntry();
            zip.putNextEntry(new ZipEntry("user-b/mjolnir_logs_cn/2.txt"));zip.write(request("d",3,"c").getBytes(StandardCharsets.UTF_8));zip.closeEntry();
        }
        r=new LocalRiskLogReader();r.add(new ByteArrayInputStream(bytes.toByteArray()),true);check(r.analyze().report.observations==1);check(r.analyze().unassociated==1);
        r=new LocalRiskLogReader();boolean bounded=false;try{add(r,new String(new char[8*1024*1024+1]).replace('\0','x'));}catch(java.io.IOException expected){bounded=true;}check(bounded);
        r=new LocalRiskLogReader();
        r.addText(new ByteArrayInputStream((identity("u1",1,"dir-a")+"_%line%_"+request("d",2,"dir-b")).getBytes(StandardCharsets.UTF_8)),"account-a");
        r.addText(new ByteArrayInputStream(request("d",3,"dir-c").getBytes(StandardCharsets.UTF_8)),"account-b");
        check(r.analyze().report.observations==1);check(r.analyze().unassociated==1);
        if(args.length==2){
            r=new LocalRiskLogReader();try(FileInputStream in=new FileInputStream(args[0])){r.add(in,true);}result=r.analyze();
            check(result.punches.size()==22);
            long starts=result.punches.stream().filter(p->p.event.equals("punch_start")).count();
            long success=result.punches.stream().filter(p->p.event.equals("punch_success")).count();
            long failures=result.punches.stream().filter(p->p.event.equals("punch_fail")).count();
            check(starts==11&&success==3&&failures==8);
            check(result.punches.stream().filter(p->"field_check".equals(p.stage)&&p.event.equals("punch_fail")).count()==5);
            check(result.punches.stream().filter(p->"server_clock_in".equals(p.stage)&&Long.valueOf(20006).equals(p.code)).count()==1);
            check(result.records==465);check(result.malformed==0);check(result.report.risks.size()==2);check(result.report.findings.isEmpty());
            check(result.report.risks.get(0).result==2&&result.report.risks.get(0).reason==4);
            System.out.println("Real archive A: records="+result.records+", risk responses="+result.report.risks.size()+", linked observations="+result.report.observations);
            r=new LocalRiskLogReader();try(FileInputStream in=new FileInputStream(args[1])){r.add(in,true);}result=r.analyze();
            check(result.records==14);check(result.report.risks.isEmpty());check(result.report.observations==0);
            System.out.println("Real archive B: records="+result.records+", risk responses=0, linked observations=0");
        }
        System.out.println("LocalRiskLogReaderTest: "+checks+" checks passed");
    }
}
