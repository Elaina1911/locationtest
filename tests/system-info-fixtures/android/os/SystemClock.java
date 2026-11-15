package android.os; public final class SystemClock {private static long time=100;public static synchronized long elapsedRealtime(){return ++time;}}
