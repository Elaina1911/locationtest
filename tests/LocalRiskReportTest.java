package dev.pengdeng.locationlab;

import java.io.FileInputStream;

public final class LocalRiskReportTest {
    public static void main(String[] args)throws Exception{
        LocalRiskLogReader reader=new LocalRiskLogReader();
        String empty=LocalRiskReport.format(reader.analyze());
        if(!empty.contains("数据不足")||!empty.contains("没有数据不代表没有风险"))throw new AssertionError();
        int checks=1;
        if(args.length==1){
            try(FileInputStream in=new FileInputStream(args[0])){reader.add(in,true);}
            String report=LocalRiskReport.format(reader.analyze());
            if(!report.contains("开始 11；成功 3；失败 8"))throw new AssertionError();checks++;
            if(!report.contains("外勤检查")||!report.contains("打卡状态检查")||!report.contains("服务端打卡阶段"))throw new AssertionError();checks++;
            if(!report.contains("20006")||report.length()>48000)throw new AssertionError();checks++;
            if(report.contains("risk_check_token")||report.contains("tenant_id")||report.contains("device_id"))throw new AssertionError();checks++;
        }
        System.out.println("LocalRiskReportTest: "+checks+" checks passed");
    }
}
