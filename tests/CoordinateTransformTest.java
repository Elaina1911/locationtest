import dev.pengdeng.locationlab.CoordinateTransform;

public final class CoordinateTransformTest {
    private static int count;
    private static void check(boolean value, String name) { count++; if (!value) throw new AssertionError(name); }
    private static void rejects(String text) {
        boolean rejected = false;
        try { CoordinateTransform.parseLongitudeLatitude(text); } catch (IllegalArgumentException expected) { rejected = true; }
        check(rejected, "invalid input: " + text);
    }
    public static void main(String[] args) {
        double[] p = CoordinateTransform.parseLongitudeLatitude(" 113.944851，22.557937 ");
        check(p[0] == 22.557937 && p[1] == 113.944851, "explicit longitude latitude order");
        rejects("NaN,22"); rejects("Infinity,22"); rejects("113,91"); rejects("113,22,10"); rejects("113,"); rejects("地点113,22");
        double[] bj = CoordinateTransform.toGcj(39.908823, 116.397470);
        check(Math.abs(bj[0]-39.91022649807321)<1e-8 && Math.abs(bj[1]-116.4037135824225)<1e-8, "forward numeric reference");
        for (double[] point : new double[][]{{22.557937,113.944851},{39.908823,116.397470},{31.2304,121.4737},{30.5728,104.0668}}) {
            double[] gcj = CoordinateTransform.toGcj(point[0],point[1]);
            double[] back = CoordinateTransform.toWgs(gcj[0],gcj[1]);
            check(Math.abs(back[0]-point[0])<1e-7 && Math.abs(back[1]-point[1])<1e-7, "numerical inverse convergence");
        }
        double[] outside = CoordinateTransform.toWgs(51.5,-0.1);
        check(outside[0]==51.5 && outside[1]==-0.1, "outside conversion bounds unchanged");
        System.out.println("CoordinateTransform: " + count + " checks passed (numerical consistency, not survey accuracy)");
    }
}
