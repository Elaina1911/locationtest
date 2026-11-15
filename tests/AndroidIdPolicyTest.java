import dev.pengdeng.locationlab.AndroidIdPolicy;

public final class AndroidIdPolicyTest {
    private static int checks;
    private static final String ORIGINAL="0123456789abcdef",TARGET="FEDCBA9876543210";
    private static void check(boolean condition){checks++;if(!condition)throw new AssertionError("check "+checks);}
    private static boolean active(boolean supported,boolean fault,boolean enabled,String target,long readAt,long nowElapsed,long wall,long elapsed,long hookWall,long hookElapsed,long nowWall){
        return AndroidIdPolicy.active(supported,fault,enabled,target,readAt,nowElapsed,wall,elapsed,hookWall,hookElapsed,nowWall);
    }
    public static void main(String[] args) {
        check(AndroidIdPolicy.valid(ORIGINAL));check(AndroidIdPolicy.valid(TARGET));
        for(String s:new String[]{null,"","a".repeat(15),"a".repeat(17),"a".repeat(64),"g".repeat(16)," "+ORIGINAL,ORIGINAL+"\n"})check(!AndroidIdPolicy.valid(s));
        check(AndroidIdPolicy.returned(true,"android_id",ORIGINAL,TARGET).equals(TARGET));
        check(AndroidIdPolicy.returned(false,"android_id",ORIGINAL,TARGET).equals(ORIGINAL));
        check(AndroidIdPolicy.returned(true,"other_setting",ORIGINAL,TARGET).equals(ORIGINAL));
        check(AndroidIdPolicy.returned(true,null,ORIGINAL,TARGET).equals(ORIGINAL));
        check(AndroidIdPolicy.returned(true,"android_id",null,TARGET)==null);
        check(AndroidIdPolicy.returned(true,"android_id","",TARGET).isEmpty());
        check(AndroidIdPolicy.returned(true,"android_id","unexpected",TARGET).equals("unexpected"));
        check(AndroidIdPolicy.returned(true,"android_id",ORIGINAL,"a".repeat(64)).equals(ORIGINAL));
        check(AndroidIdPolicy.returned(true,"android_id",ORIGINAL,null).equals(ORIGINAL));
        check(AndroidIdPolicy.returned(true,"android_id",ORIGINAL,ORIGINAL).equals(ORIGINAL));
        check(active(true,false,true,TARGET,1999,2000,1000,1000,900,900,2000));
        check(!active(false,false,true,TARGET,1999,2000,1000,1000,900,900,2000));
        check(!active(true,true,true,TARGET,1999,2000,1000,1000,900,900,2000));
        check(!active(true,false,false,TARGET,1999,2000,1000,1000,900,900,2000));
        check(!active(true,false,true,"invalid",1999,2000,1000,1000,900,900,2000));
        check(!active(true,false,true,TARGET,2001,2000,1000,1000,900,900,2000));
        check(active(true,false,true,TARGET,1,6000,1000,1000,900,900,6000));
        check(!active(true,false,true,TARGET,1,6001,1000,1000,900,900,6001));
        check(!active(true,false,true,TARGET,1999,2000,1000,1000,1500,1500,2000));
        check(!active(true,false,true,TARGET,1999999,2000000,1000,1000,900,900,2000000));
        check(!active(true,false,true,TARGET,1999,2000,1000,1000,900,900,8000));
        System.out.println("AndroidIdPolicyTest: "+checks+" checks passed (policy and lease; no ART execution)");
    }
}
