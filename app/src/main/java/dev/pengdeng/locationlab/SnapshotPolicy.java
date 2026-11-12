package dev.pengdeng.locationlab;

public final class SnapshotPolicy {
    private SnapshotPolicy() {}
    public static boolean fresh(long fixNanos, long startNanos, long nowNanos, boolean mock) {
        return !mock && startNanos > 0 && fixNanos >= startNanos && fixNanos <= nowNanos
                && nowNanos - fixNanos <= 15_000_000_000L;
    }
    public static boolean usable(double lat, double lon, double accuracy) {
        return Double.isFinite(accuracy) && accuracy > 0 && accuracy <= 10000
                && SessionPolicy.coordinatesValid(lat, lon, (float)Math.max(1, accuracy));
    }
    public static boolean prefer(double accuracy,long time,double bestAccuracy,long bestTime) {
        return accuracy<bestAccuracy || (accuracy==bestAccuracy&&time>bestTime);
    }
}
