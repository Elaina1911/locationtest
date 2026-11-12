package dev.pengdeng.locationlab;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/** Copy a Location-derived wrapper while retaining its subclass status/CRS metadata. */
public final class WrappedLocationAdapter {
    private WrappedLocationAdapter() {}
    public static Object copy(Object source, Class<?> base, double lat, double lon, float accuracy) throws ReflectiveOperationException {
        if (!base.isInstance(source)||!SessionPolicy.coordinatesValid(lat,lon,accuracy)) throw new IllegalArgumentException("Invalid wrapper");
        Class<?> type=source.getClass();
        Constructor<?> constructor=type.getDeclaredConstructor(base);constructor.setAccessible(true);
        Object result=constructor.newInstance(source);
        for (Class<?> c=type;c!=null&&c!=base;c=c.getSuperclass()) {
            for (Field f:c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                f.setAccessible(true); f.set(result,f.get(source));
            }
        }
        base.getMethod("setLatitude",double.class).invoke(result,lat);
        base.getMethod("setLongitude",double.class).invoke(result,lon);
        base.getMethod("setAccuracy",float.class).invoke(result,accuracy);
        return result;
    }
}
