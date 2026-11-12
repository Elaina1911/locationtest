package dev.pengdeng.locationlab;

/** Android-independent session policy, also exercised by the JVM test. */
public final class SessionPolicy {
    public static final long MAX_LEASE_MS = 30 * 60 * 1000L;
    private SessionPolicy() {}
    public static boolean coordinatesValid(double lat, double lon, float accuracy) {
        return Double.isFinite(lat) && Double.isFinite(lon) && Float.isFinite(accuracy)
                && lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180
                && accuracy >= 1 && accuracy <= 10000;
    }
    public static boolean active(boolean enabled, double lat, double lon, float accuracy,
            long issuedWall, long issuedElapsed, long duration, long hookStartWall,
            long hookStartElapsed, long nowWall, long nowElapsed) {
        if (!enabled || !coordinatesValid(lat, lon, accuracy)
                || duration <= 0 || duration > MAX_LEASE_MS) return false;
        // A system_server restart/reboot must require a fresh manual activation.
        if (issuedWall <= hookStartWall || issuedElapsed <= hookStartElapsed) return false;
        long wallAge = nowWall - issuedWall;
        long elapsedAge = nowElapsed - issuedElapsed;
        return wallAge >= 0 && elapsedAge >= 0 && wallAge < duration && elapsedAge < duration
                && Math.abs(wallAge - elapsedAge) < 5000;
    }
}
