import dev.pengdeng.locationlab.SessionPolicy;

public final class SessionPolicyTest {
    private static int count;
    private static void check(boolean condition, String label) {
        count++;
        if (!condition) throw new AssertionError(label);
    }
    private static boolean active(boolean enabled, long wall, long elapsed, long duration,
            long startWall, long startElapsed, long nowWall, long nowElapsed) {
        return SessionPolicy.active(enabled, 22.5, 113.9, 10, wall, elapsed, duration,
                startWall, startElapsed, nowWall, nowElapsed);
    }
    public static void main(String[] args) {
        check(SessionPolicy.coordinatesValid(-90, 180, 1), "valid boundaries");
        check(!SessionPolicy.coordinatesValid(90.1, 0, 10), "latitude overflow");
        check(!SessionPolicy.coordinatesValid(0, -180.1, 10), "longitude overflow");
        check(!SessionPolicy.coordinatesValid(Double.NaN, 0, 10), "reject NaN");
        check(!SessionPolicy.coordinatesValid(0, Double.POSITIVE_INFINITY, 10), "reject infinity");
        check(!SessionPolicy.coordinatesValid(0, 0, Float.NaN), "reject NaN accuracy");
        check(!SessionPolicy.coordinatesValid(0, 0, 0), "reject zero accuracy");
        check(active(true, 20000, 2000, 10000, 10000, 1000, 21000, 3000), "fresh enabled session");
        check(!active(false, 20000, 2000, 10000, 10000, 1000, 21000, 3000), "default off");
        check(!active(true, 20000, 2000, 10000, 10000, 1000, 30000, 12000), "lease boundary expires");
        check(!active(true, 20000, 2000, 10000, 22000, 4000, 23000, 5000), "system server restart");
        check(!active(true, 20000, 2000, 10000, 30000, 100, 31000, 3000), "reboot persisted session");
        check(!active(true, 20000, 2000, 10000, 10000, 1000, 19000, 3000), "wall clock rollback");
        check(!active(true, 20000, 2000, 10000, 10000, 1000, 28000, 3000), "wall clock jump");
        check(!active(true, 20000, 2000, Long.MAX_VALUE, 10000, 1000, 21000, 3000), "bounded lease");
        System.out.println("SessionPolicy: " + count + " checks passed");
    }
}
