import dev.pengdeng.locationlab.LocalRiskPolicy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class LocalRiskPolicyTest {
    private static int checks;
    private static void check(boolean condition) { checks++; if(!condition)throw new AssertionError("check "+checks); }
    private static LocalRiskPolicy.Observation o(long t,String tenant,String user,String device){return new LocalRiskPolicy.Observation(t,tenant,user,device);}
    private static LocalRiskPolicy.Report report(LocalRiskPolicy.Observation... records){return LocalRiskPolicy.analyze(Arrays.asList(records),Collections.emptyList(),1000);}
    private static void rejected(Runnable action){boolean rejected=false;try{action.run();}catch(IllegalArgumentException e){rejected=true;}check(rejected);}
    public static void main(String[] args){
        check(report().findings.isEmpty());
        check(report(o(1,"t","u","d"),o(2,"t","u","d")).findings.isEmpty());
        LocalRiskPolicy.Report shared=report(o(1,"t","u1","d"),o(2,"t","u2","d"));
        check(shared.findings.size()==1);check(shared.findings.get(0).kind.equals("SHARED_DEVICE"));check(shared.findings.get(0).distinct==2);
        check(!shared.summary().contains("u1")&&shared.summary().contains("不代表无风险"));
        LocalRiskPolicy.Report devices=report(o(1,"t","u","d1"),o(2,"t","u","d2"));
        check(devices.findings.size()==1);check(devices.findings.get(0).kind.equals("MULTIPLE_DEVICES"));
        check(report(o(1,"t1","u1","d"),o(2,"t2","u2","d")).findings.isEmpty());
        check(report(o(1,"t","u1","a:b"),o(2,"t:a","u2","b")).findings.isEmpty());
        check(report(o(1,"t","u1","d"),o(1001,"t","u2","d")).findings.size()==1);
        check(report(o(1,"t","u1","d"),o(1002,"t","u2","d")).findings.isEmpty());
        check(report(o(1002,"t","u2","d"),o(1,"t","u1","d")).findings.isEmpty());
        check(report(o(1,"t","u1","d"),o(2,"t","u2","d"),o(2000,"t","u3","d")).findings.size()==1);
        check(report(o(1,"t","u1","d"),o(2,"t","u2","d"),o(3,"t","u3","d")).findings.get(0).distinct==3);
        List<LocalRiskPolicy.ServerRisk> risks=new ArrayList<>();risks.add(new LocalRiskPolicy.ServerRisk(5,2,4));
        LocalRiskPolicy.Report server=LocalRiskPolicy.analyze(Collections.emptyList(),risks,1000);risks.clear();
        check(server.risks.size()==1);check(server.findings.isEmpty());check(server.summary().contains("服务端风险回包：1 条"));
        check(LocalRiskPolicy.resultName(2).equals("需要人脸处理"));check(LocalRiskPolicy.reasonName(4).contains("多账号"));
        check(!LocalRiskPolicy.reasonName(3).equals(LocalRiskPolicy.reasonName(4)));
        check(LocalRiskPolicy.reasonName(99).equals("未提供原因"));
        rejected(()->new LocalRiskPolicy.Observation(0,"t","u","d"));
        rejected(()->new LocalRiskPolicy.Observation(1,"t",null,"d"));
        rejected(()->new LocalRiskPolicy.ServerRisk(1,2,99));
        rejected(()->LocalRiskPolicy.analyze(Collections.emptyList(),Collections.emptyList(),0));
        rejected(()->LocalRiskPolicy.analyze(Arrays.asList((LocalRiskPolicy.Observation)null),Collections.emptyList(),1));
        System.out.println("LocalRiskPolicyTest: "+checks+" checks passed");
    }
}
