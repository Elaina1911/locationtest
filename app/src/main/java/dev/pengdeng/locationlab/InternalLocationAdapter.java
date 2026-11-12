package dev.pengdeng.locationlab;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

/** Copy adapter for the internal raw record shape verified in official AMap 17.03.0.2008. */
public final class InternalLocationAdapter {
    private InternalLocationAdapter() {}
    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> c=type; c!=null; c=c.getSuperclass()) {
            try { Field f=c.getDeclaredField(name); f.setAccessible(true); return f; }
            catch (NoSuchFieldException ignored) {}
        }
        throw new NoSuchFieldException(name);
    }
    public static Object copyRaw(Object source, double lat, double lon, double gcjLat, double gcjLon, float accuracy) throws ReflectiveOperationException {
        if (!SessionPolicy.coordinatesValid(lat,lon,accuracy) || !SessionPolicy.coordinatesValid(gcjLat,gcjLon,accuracy))
            throw new IllegalArgumentException("Invalid target coordinate");
        Class<?> type=source.getClass();
        double sourceLat=field(type,"latitude").getDouble(source), sourceLon=field(type,"longitude").getDouble(source);
        if (!Double.isFinite(sourceLat)||!Double.isFinite(sourceLon)||Math.abs(sourceLat)>90||Math.abs(sourceLon)>180) return null;
        float sourceAccuracy=field(type,"accuracy").getFloat(source);
        if (!Float.isFinite(sourceAccuracy)||sourceAccuracy<=0) return null;
        // Require the exact type's copy constructor: never slice off subclass data.
        Constructor<?> constructor=type.getDeclaredConstructor(type); constructor.setAccessible(true);
        Object copy=constructor.newInstance(source);
        boolean mapReady=field(type,"coorCanUseInMap").getBoolean(copy);
        field(type,"latitude").setDouble(copy,mapReady?gcjLat:lat);
        field(type,"longitude").setDouble(copy,mapReady?gcjLon:lon);
        field(type,"gcjLatitude").setDouble(copy,gcjLat);
        field(type,"gcjLongitude").setDouble(copy,gcjLon);
        field(type,"accuracy").setFloat(copy,accuracy);
        return copy;
    }
}
