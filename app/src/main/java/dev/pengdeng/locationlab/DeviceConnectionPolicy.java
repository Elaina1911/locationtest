package dev.pengdeng.locationlab;

/** Diagnostic wording must not infer missing injection solely from a missing heartbeat. */
public final class DeviceConnectionPolicy {
    private DeviceConnectionPolicy() {}
    public static String details(String text) {
        return text==null||text.trim().isEmpty()?"尚未收到任何飞书设备进程回报。\n可能尚未启动回报、通信失败或模块未加载；仅凭这里不能确定是哪一种。":text;
    }
    public static String reason(String code) {
        if("ACTIVE".equals(code))return "配置有效，控制端允许设备模拟";
        if("SWITCH_OFF".equals(code))return "设备模拟开关关闭";
        if("BACKEND_NOT_READY".equals(code))return "系统模块未连接或状态异常";
        if("LEASE_EXPIRED".equals(code))return "设备模拟已到期或需要重启后重新开启";
        if("PROFILE_INVALID".equals(code))return "设备档案无法解析";
        if("MODEL_MISSING".equals(code))return "档案缺少有效型号";
        return "尚无配置检查结果";
    }
    public static String stage(int fresh,int probes,int hooks,String error) {
        if(error!=null&&!error.trim().isEmpty())return "已收到通信或配置错误："+error;
        if(fresh==0)return probes>0?"收到启动阶段记录，但没有周期回报":"尚未收到飞书端消息，不能据此断定未注入";
        if(hooks==0)return "飞书端已有回报，但尚未找到设备接口";
        return "飞书端已回报，已找到 "+hooks+" 个设备接口";
    }
}
