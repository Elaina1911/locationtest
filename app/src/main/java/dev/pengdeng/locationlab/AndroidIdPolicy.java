package dev.pengdeng.locationlab;

/** Feishu-process test input; never convert an absent/invalid platform result into an identifier. */
public final class AndroidIdPolicy {
    private AndroidIdPolicy() {}
    public static boolean valid(String value) { return value != null && value.matches("[0-9a-fA-F]{16}"); }
    public static String returned(boolean active, String key, String original, String target) {
        return active && "android_id".equals(key) && valid(original) && valid(target) ? target : original;
    }
    public static boolean active(boolean supported, boolean fault, boolean enabled, String target,
            long readAt, long nowElapsed, long wall, long elapsed, long hookWall, long hookElapsed, long nowWall) {
        return supported && !fault && valid(target) && nowElapsed >= readAt && nowElapsed-readAt < 6000
                && DeviceProfilePolicy.lease(enabled,wall,elapsed,hookWall,hookElapsed,nowWall,nowElapsed);
    }
}
