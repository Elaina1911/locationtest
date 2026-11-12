import dev.pengdeng.locationlab.InternalLocationAdapter;

public final class InternalLocationAdapterTest {
    // Independently authored fixtures for the field/copy contract, not vendor implementation code.
    public static class Raw {
        protected double latitude=22,longitude=113,gcjLatitude=22.1,gcjLongitude=113.1;
        protected float accuracy=30;
        protected boolean coorCanUseInMap;
        protected long timestamp=123456;
        public Raw() {}
        public Raw(Raw s) { latitude=s.latitude;longitude=s.longitude;gcjLatitude=s.gcjLatitude;gcjLongitude=s.gcjLongitude;accuracy=s.accuracy;coorCanUseInMap=s.coorCanUseInMap;timestamp=s.timestamp; }
    }
    public static class Matched extends Raw {
        private int roadMetadata=42;
        public Matched() {}
        public Matched(Matched s) { super(s);roadMetadata=s.roadMetadata; }
    }
    private static int count;
    private static void check(boolean value,String label) {count++;if(!value)throw new AssertionError(label);}
    public static void main(String[] args) throws Exception {
        Raw src=new Raw();Raw copy=(Raw)InternalLocationAdapter.copyRaw(src,21,110,21.002,110.003,10);
        check(copy!=src && src.latitude==22 && src.accuracy==30,"source record untouched");
        check(copy.latitude==21 && copy.longitude==110,"raw pair remains WGS84 when map-ready is false");
        check(copy.gcjLatitude==21.002 && copy.gcjLongitude==110.003,"separate GCJ pair updated consistently");
        check(copy.timestamp==123456 && !copy.coorCanUseInMap && copy.accuracy==10,"timestamp and coordinate flag retained");
        src.coorCanUseInMap=true;
        Raw map=(Raw)InternalLocationAdapter.copyRaw(src,21,110,21.002,110.003,10);
        check(map.latitude==21.002 && map.longitude==110.003,"map-ready primary pair uses GCJ");
        Matched matched=new Matched();Matched matchCopy=(Matched)InternalLocationAdapter.copyRaw(matched,21,110,21.002,110.003,10);
        check(matchCopy.roadMetadata==42 && matchCopy.timestamp==123456,"exact subclass copy retains metadata");
        src.latitude=-9999999;
        check(InternalLocationAdapter.copyRaw(src,21,110,21.002,110.003,10)==null,"invalid source is not turned into a fix");
        Raw invalidAccuracy=new Raw(); invalidAccuracy.accuracy=0;
        check(InternalLocationAdapter.copyRaw(invalidAccuracy,21,110,21.002,110.003,10)==null,"zero-accuracy source is not upgraded to a valid network fix");
        boolean rejected=false;
        try {InternalLocationAdapter.copyRaw(new Raw(),Double.NaN,110,21,110,10);}catch(IllegalArgumentException expected){rejected=true;}
        check(rejected,"invalid target rejected");
        rejected=false;
        try {InternalLocationAdapter.copyRaw(new Object(),21,110,21,110,10);}catch(ReflectiveOperationException expected){rejected=true;}
        check(rejected,"unrecognized data shape fails closed");
        System.out.println("InternalLocationAdapter: "+count+" checks passed (authored fixtures, not live APK execution)");
    }
}
