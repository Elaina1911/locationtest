package dev.pengdeng.locationlab;

import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.Date;

/** Fixed labels and redacted aliases only, shared with in-host log analysis. */
final class LocalRiskReport {
    private static String time(long at){SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.CHINA);f.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Shanghai"));return f.format(new Date(at));}
    static String format(LocalRiskLogReader.Analysis a) {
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
        return out.append("\n时间按北京时间显示。设备/账号仅用导入批次别名；不含原始标识、姓名、坐标或令牌。\n正式风险仍以服务端规则与记录为准。").toString();
    }
}

