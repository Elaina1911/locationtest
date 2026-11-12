package dev.pengdeng.locationlab;

/** Avoid treating cached coordinates or a callback with an old fix as fresh evidence. */
public final class DiagnosticPolicy {
    private DiagnosticPolicy() {}
    public static String freshness(boolean callback, long fixMs, long startMs, long nowMs) {
        if (!callback) return "缓存读取（是否更新需比较前后快照）";
        if (fixMs <= 0 || fixMs > nowMs + 1000) return "回调（定位时间异常）";
        if (fixMs < startMs) return "回调（坐标产生于自检开始前）";
        return "本次新定位回调";
    }
    public static String counter(long before, long after) {
        return after >= before ? Long.toString(after - before) : "计数已重置，不能直接比较";
    }
}
