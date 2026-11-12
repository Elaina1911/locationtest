package dev.pengdeng.locationlab;

/** Numerical approximation of GCJ-02 inversion; not an official survey conversion. */
public final class CoordinateTransform {
    private static final double A = 6378245.0, EE = 0.00669342162296594323;
    private CoordinateTransform() {}
    public static boolean inMainlandBounds(double lat, double lon) {
        return lon >= 72.004 && lon <= 137.8347 && lat >= 0.8293 && lat <= 55.8271;
    }
    /** Returns latitude, longitude; expects exactly longitude,latitude in the input. */
    public static double[] parseLongitudeLatitude(String text) {
        String[] parts = text.trim().replace('，', ',').split(",", -1);
        if (parts.length != 2) throw new IllegalArgumentException("请只粘贴经度,纬度，例如 113.944851,22.557937");
        double lon = Double.parseDouble(parts[0].trim()), lat = Double.parseDouble(parts[1].trim());
        if (!SessionPolicy.coordinatesValid(lat, lon, 10)) throw new IllegalArgumentException("坐标越界或无效，请确认顺序为经度,纬度");
        return new double[]{lat, lon};
    }
    public static double[] toGcj(double lat, double lon) {
        if (!inMainlandBounds(lat, lon)) return new double[]{lat, lon};
        double x = lon - 105, y = lat - 35;
        double dlat = -100 + 2*x + 3*y + 0.2*y*y + 0.1*x*y + 0.2*Math.sqrt(Math.abs(x));
        dlat += (20*Math.sin(6*x*Math.PI) + 20*Math.sin(2*x*Math.PI))*2/3;
        dlat += (20*Math.sin(y*Math.PI) + 40*Math.sin(y/3*Math.PI))*2/3;
        dlat += (160*Math.sin(y/12*Math.PI) + 320*Math.sin(y*Math.PI/30))*2/3;
        double dlon = 300 + x + 2*y + 0.1*x*x + 0.1*x*y + 0.1*Math.sqrt(Math.abs(x));
        dlon += (20*Math.sin(6*x*Math.PI) + 20*Math.sin(2*x*Math.PI))*2/3;
        dlon += (20*Math.sin(x*Math.PI) + 40*Math.sin(x/3*Math.PI))*2/3;
        dlon += (150*Math.sin(x/12*Math.PI) + 300*Math.sin(x/30*Math.PI))*2/3;
        double rad = lat*Math.PI/180, sin = Math.sin(rad), magic = 1-EE*sin*sin, sqrt = Math.sqrt(magic);
        dlat = dlat*180/((A*(1-EE))/(magic*sqrt)*Math.PI);
        dlon = dlon*180/(A/sqrt*Math.cos(rad)*Math.PI);
        return new double[]{lat+dlat, lon+dlon};
    }
    public static double[] toWgs(double lat, double lon) {
        if (!inMainlandBounds(lat, lon)) return new double[]{lat, lon};
        double a = lat, o = lon;
        for (int i=0; i<12; i++) {
            double[] forward = toGcj(a, o);
            double eLat = forward[0]-lat, eLon = forward[1]-lon;
            a -= eLat; o -= eLon;
            if (Math.abs(eLat)<1e-8 && Math.abs(eLon)<1e-8) break;
        }
        return new double[]{a, o};
    }
}
