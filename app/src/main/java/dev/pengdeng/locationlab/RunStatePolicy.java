package dev.pengdeng.locationlab;

/** UI state must correspond to the exact command, never a previous ARMED heartbeat. */
public final class RunStatePolicy {
    private RunStatePolicy() {}
    public static boolean appStopPending(boolean active,long heartbeatAgeMs) {
        return active&&heartbeatAgeMs>=0&&heartbeatAgeMs<6000;
    }
    public static String location(boolean fresh,int backend,boolean requested,boolean lease,
            String wanted,String applied,String state,String processed) {
        if (!fresh) return "DISCONNECTED";
        if (backend<12) return "UPGRADE";
        if (!"ARMED".equals(state)&&!"OBSERVE".equals(state)) return "FAULT";
        boolean same=wanted!=null&&wanted.equals(applied);
        if (!requested) return same&&"OBSERVE".equals(state)?"STOPPED":"STOPPING";
        if (!same) return "STARTING";
        if (!lease) return "OBSERVE".equals(state)?"EXPIRED":"STOPPING";
        if (!"ARMED".equals(state)) return "STARTING";
        return wanted!=null&&!wanted.isEmpty()&&wanted.equals(processed)?"PROCESSED":"RUNNING";
    }
}
