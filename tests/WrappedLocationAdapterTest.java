import dev.pengdeng.locationlab.WrappedLocationAdapter;

public final class WrappedLocationAdapterTest {
    public static class Base {
        double lat=22,lon=113;float accuracy=30;long timestamp=123;
        public Base() {}
        public Base(Base b) {lat=b.lat;lon=b.lon;accuracy=b.accuracy;timestamp=b.timestamp;}
        public void setLatitude(double v){lat=v;}
        public void setLongitude(double v){lon=v;}
        public void setAccuracy(float v){accuracy=v;}
    }
    public static class Wrapper extends Base {
        private String crs="GCJ";
        private int errorCode=0;
        private boolean permissionFlag=true;
        private String address="unchanged";
        public Wrapper(){super();}
        public Wrapper(Base b){super(b);crs="WGS";errorCode=-1;permissionFlag=false;address="default";}
    }
    private static int count;
    private static void check(boolean value,String label){count++;if(!value)throw new AssertionError(label);}
    public static void main(String[] args)throws Exception{
        Wrapper src=new Wrapper();
        Wrapper copy=(Wrapper)WrappedLocationAdapter.copy(src,Base.class,21.002,110.003,10);
        check(copy!=src&&src.lat==22&&src.lon==113,"source wrapper untouched");
        check(copy.lat==21.002&&copy.lon==110.003&&copy.accuracy==10,"only target coordinate and accuracy changed");
        check(copy.crs.equals("GCJ"),"preserve CRS instead of constructor default WGS");
        check(copy.errorCode==0&&copy.permissionFlag,"preserve subclass status flags");
        check(copy.address.equals("unchanged")&&copy.timestamp==123,"preserve metadata and time");
        src.errorCode=40400;src.crs="WGS";
        copy=(Wrapper)WrappedLocationAdapter.copy(src,Base.class,21,110,10);
        check(copy.errorCode==40400&&copy.crs.equals("WGS"),"copy adapter never clears error or CRS flags");
        boolean rejected=false;
        try{WrappedLocationAdapter.copy(new Object(),Base.class,21,110,10);}catch(IllegalArgumentException e){rejected=true;}
        check(rejected,"incompatible type rejected");
        rejected=false;
        try{WrappedLocationAdapter.copy(src,Base.class,Double.NaN,110,10);}catch(IllegalArgumentException e){rejected=true;}
        check(rejected,"invalid target rejected");
        System.out.println("WrappedLocationAdapter: "+count+" checks passed (authored fixtures, not live Feishu execution)");
    }
}
