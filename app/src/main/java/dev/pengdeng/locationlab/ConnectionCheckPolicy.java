package dev.pengdeng.locationlab;

/** Diagnostic decisions use current revisions and fresh evidence, not lifetime counters. */
public final class ConnectionCheckPolicy {
    private ConnectionCheckPolicy() {}
    public static String miniapp(boolean requested,boolean fresh,String current,String acknowledged,
            boolean observed,String sampled,boolean active,boolean matched,boolean forwarded) {
        if(!requested)return "SWITCH_OFF";
        if(!fresh)return "STALE_PROCESS";
        if(current==null||current.isEmpty()||!current.equals(acknowledged))return "WAIT_CONFIG";
        if(!observed||!current.equals(sampled))return "WAIT_CURRENT_RESPONSE";
        if(!active)return "INACTIVE_AT_RESPONSE";
        if(!matched)return "RESPONSE_NOT_MATCHED";
        if(!forwarded)return "DELIVERY_FAILED";
        return "MATCHED_AND_FORWARDED";
    }
    public static String miniappText(String code) {
        if("SWITCH_OFF".equals(code))return "小程序 ID 模拟关闭";
        if("STALE_PROCESS".equals(code))return "进程回报过期，本次状态未知";
        if("WAIT_CONFIG".equals(code))return "尚未确认收到本次 ID 设置";
        if("WAIT_CURRENT_RESPONSE".equals(code))return "尚无本次设置的交付记录；累计计数不能代替确认";
        if("INACTIVE_AT_RESPONSE".equals(code))return "该次响应没有有效目标配置（检查租期与连接）";
        if("RESPONSE_NOT_MATCHED".equals(code))return "交付前字段未确认匹配目标，查看交付原因";
        if("DELIVERY_FAILED".equals(code))return "字段已匹配，但原回调未正常完成";
        if("MATCHED_AND_FORWARDED".equals(code))return "本次字段匹配目标且原回调正常完成；尚非业务请求或服务端结果证明";
        return "无可用交付结论";
    }
    public static String locationLease(boolean requested,long wall,long elapsed,long duration,long hookWall,
            long hookElapsed,long nowWall,long nowElapsed) {
        if(!requested)return "SWITCH_OFF";
        if(duration<=0||duration>SessionPolicy.MAX_LEASE_MS)return "DURATION_INVALID";
        if(wall<=hookWall||elapsed<=hookElapsed)return "RESTART_REENABLE_REQUIRED";
        long wallAge=nowWall-wall,elapsedAge=nowElapsed-elapsed;
        if(wallAge<0||elapsedAge<0)return "CLOCK_INVALID";
        if(wallAge>=duration||elapsedAge>=duration)return "LEASE_EXPIRED";
        if(Math.abs(wallAge-elapsedAge)>=5000)return "CLOCK_CHANGED";
        return "VALID";
    }
}
