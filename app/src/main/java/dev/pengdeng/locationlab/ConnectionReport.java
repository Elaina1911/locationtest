package dev.pengdeng.locationlab;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import java.util.ArrayList;

/** Locally exported diagnostic whitelist: no coordinates, device IDs or credentials. */
final class ConnectionReport {
    private ConnectionReport() {}
    static String summary(Bundle status){
        if(status==null)return "无法读取控制端状态";
        long age=SystemClock.elapsedRealtime()-status.getLong("heartbeat",-100000);
        StringBuilder out=new StringBuilder("系统模块：").append(age>=0&&age<8000?"已连接":"暂无有效回报");
        out.append("\n本机飞书：").append(status.getString("targetVersionName","UNKNOWN")).append("（").append(status.getLong("targetVersionCode")).append("）");
        out.append("\n配置检查：").append(DeviceConnectionPolicy.reason(status.getString("deviceConfigReason","")));
        ArrayList<Bundle> all=status.getParcelableArrayList("deviceProcesses",Bundle.class),probes=status.getParcelableArrayList("deviceProbes",Bundle.class);
        int fresh=0,hooks=0;String error="";
        if(all!=null)for(Bundle p:all){long a=SystemClock.elapsedRealtime()-p.getLong("heartbeat");if(a<0||a>=8000)continue;fresh++;hooks+=p.getInt("hooks");for(String key:new String[]{"configError","heartbeatError","versionError"})if(!p.getString(key,"").isEmpty())error=p.getString(key);}
        out.append("\n飞书进程回报：").append(fresh).append(" 条有效记录");
        out.append("\n").append(DeviceConnectionPolicy.stage(fresh,probes==null?0:probes.size(),hooks,error));
        if(!status.getString("deviceDenied","").isEmpty())out.append("\n最近拒绝原因：").append(status.getString("deviceDenied"));
        return out.toString();
    }
    static String build(Context context){
        StringBuilder out=new StringBuilder("定位实验室 0.12.3 连接诊断\n");
        out.append("生成时间(ms)：").append(System.currentTimeMillis()).append("\n");
        out.append("说明：仅报告观测状态；没有回报不能证明未注入。未包含设备ID、坐标或登录凭证。\n");
        SharedPreferences prefs=context.getSharedPreferences(ControlProvider.PREFS,0);
        out.append("设备开关：").append(prefs.getBoolean("deviceEnabled",false)).append("\n");
        out.append("设备设置年龄(ms)：").append(prefs.contains("deviceElapsed")?SystemClock.elapsedRealtime()-prefs.getLong("deviceElapsed",0):-1).append("\n");
        out.append("Android ID 测试开关：").append(prefs.getBoolean("androidIdEnabled",false)).append("\n");
        out.append("定位开关：").append(prefs.getBoolean("enabled",false)).append("\n");
        out.append("小程序 ID 测试开关：").append(prefs.getBoolean("miniappIdEnabled",false)).append("\n");
        out.append("小程序 ID 返回值覆盖：已加入 8.5.4 回调适配，运行结果以进程计数为准\n");
        try{
            Bundle b=context.getContentResolver().call(ControlProvider.URI,"status",null,null);
            out.append(summary(b)).append("\n");if(b==null)return out.toString();
            out.append("系统后端版本：").append(b.getInt("backendVersion")).append("\n系统状态：").append(b.getString("state","UNKNOWN")).append("\n");
            out.append("最近拒绝记录年龄(ms)：").append(b.getLong("deviceDeniedAt",0)>0?SystemClock.elapsedRealtime()-b.getLong("deviceDeniedAt"): -1).append("\n");
            ArrayList<Bundle> probes=b.getParcelableArrayList("deviceProbes",Bundle.class);
            if(probes!=null)for(Bundle p:probes){out.append("\n启动阶段记录\n");append(out,p,new String[]{"process","phase","error"});out.append("年龄(ms)：").append(SystemClock.elapsedRealtime()-p.getLong("heartbeat")).append("\n");}
            ArrayList<Bundle> all=b.getParcelableArrayList("deviceProcesses",Bundle.class);
            if(all==null||all.isEmpty())out.append("\n没有收到飞书设备周期回报。若 Vector 模块日志包含 LocationLab device v17，可用于区分加载与通信问题。\n");
            if(all!=null)for(Bundle p:all){out.append("\n飞书进程\n");append(out,p,new String[]{"process","phase","installedVersion","idCompatibilityMode","miniappIdLastError","configReason","configError","heartbeatError","versionError","classStatus"});
                out.append("年龄(ms)：").append(SystemClock.elapsedRealtime()-p.getLong("heartbeat")).append("\n版本：").append(p.getInt("deviceHookVersion")).append("\n接口数：").append(p.getInt("hooks"));
                out.append("\n实际飞书版本码：").append(p.getLong("installedVersionCode"));
                out.append("\n支持版本：").append(p.getBoolean("supportedVersion")).append("\n启用：").append(p.getBoolean("active")).append("\n故障：").append(p.getBoolean("fault"));
                out.append("\n收到本次设置：").append(!prefs.getString("deviceRevision","").isEmpty()&&prefs.getString("deviceRevision","").equals(p.getString("appliedRevision",""))).append("\n");
                out.append("Android ID 接口数：").append(p.getInt("androidIdHooks")).append("\nAndroid ID 读取次数：").append(p.getLong("androidIdReads"));
                out.append("\nAndroid ID 替换次数：").append(p.getLong("androidIdWrites")).append("\nAndroid ID 启用：").append(p.getBoolean("androidIdActive")).append("\n");
                out.append("小程序回调包装：").append(p.getLong("miniappIdWrapped")).append(" / 响应：").append(p.getLong("miniappIdCallbacks")).append(" / 异常：").append(p.getLong("miniappIdErrors")).append("\n");
                out.append("ID 接口数：").append(p.getInt("miniappIdHooks")).append("\nID 替换计数：").append(p.getLong("miniappIdReplaced"));
                out.append("\nID 已启用：").append(p.getBoolean("miniappIdActive")).append("\n");
                out.append("改写计数：").append(p.getLong("replaced")).append(" / ").append(p.getLong("registrationWrites")).append(" / ").append(p.getLong("nameReads")).append("\n");
            }
        }catch(RuntimeException e){out.append("控制端读取异常：").append(e.getClass().getSimpleName()).append("\n");}
        return out.toString();
    }
    private static void append(StringBuilder out,Bundle b,String[] keys){for(String key:keys)out.append(key).append(": ").append(b.getString(key,"")).append("\n");}
}

