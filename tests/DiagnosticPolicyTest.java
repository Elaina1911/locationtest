import dev.pengdeng.locationlab.DiagnosticPolicy;

public final class DiagnosticPolicyTest {
    private static int count;
    private static void check(boolean value, String name) { count++; if (!value) throw new AssertionError(name); }
    public static void main(String[] args) {
        check(DiagnosticPolicy.freshness(false, 2000, 1000, 3000).startsWith("缓存"), "cached samples stay cached");
        check(DiagnosticPolicy.freshness(true, 500, 1000, 3000).contains("开始前"), "old fix in new callback is not fresh");
        check(DiagnosticPolicy.freshness(true, 2000, 1000, 3000).equals("本次新定位回调"), "fresh fix");
        check(DiagnosticPolicy.freshness(true, 0, 1000, 3000).contains("异常"), "zero timestamp");
        check(DiagnosticPolicy.freshness(true, 5000, 1000, 3000).contains("异常"), "future timestamp");
        check(DiagnosticPolicy.counter(10, 13).equals("3"), "counter delta");
        check(DiagnosticPolicy.counter(13, 10).contains("重置"), "counter reset");
        System.out.println("DiagnosticPolicy: " + count + " checks passed");
    }
}
