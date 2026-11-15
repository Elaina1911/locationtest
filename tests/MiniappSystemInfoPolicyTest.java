import dev.pengdeng.locationlab.MiniappSystemInfoPolicy;
import java.lang.reflect.Method;
import com.larksuite.framework.lark.open.plugin.device.GetSystemInfoPlugin;
import com.larksuite.framework.lark.open.plugin.device.GetSystemInfoResponse;

public final class MiniappSystemInfoPolicyTest {
    static int checks;
    static void check(boolean b){checks++;if(!b)throw new AssertionError("check "+checks);}
    public static void main(String[] args)throws Exception{
        check(MiniappSystemInfoPolicy.candidate(GetSystemInfoPlugin.class.getName()));
        check(!MiniappSystemInfoPolicy.candidate("other.GetSystemInfoPlugin"));
        check(MiniappSystemInfoPolicy.route(GetSystemInfoPlugin.class.getMethod("getSystemInfoSync"))==0);
        check(MiniappSystemInfoPolicy.route(GetSystemInfoPlugin.class.getMethod("getSystemInfoSync",int.class))==-1);
        check(MiniappSystemInfoPolicy.route(GetSystemInfoPlugin.class.getMethod("wrong"))==-1);
        Class<?> open=com.ss.android.lark.openplatform.openapi.api.plugin.infra.GetSystemInfoPlugin.class;
        check(MiniappSystemInfoPolicy.route(open.getMethod("getSystemInfoSyncHandlerAsync",Object.class))==1);
        check(MiniappSystemInfoPolicy.route(open.getMethod("getSystemInfoSyncHandlerAsync",int.class))==-1);
        MiniappSystemInfoPolicy.Values values=new MiniappSystemInfoPolicy.Values("TEST_MODEL","TEST_BRAND","15","zh");
        GetSystemInfoResponse original=new GetSystemInfoResponse();original.errorCode=17;original.errorMessage="keep";
        GetSystemInfoResponse copy=(GetSystemInfoResponse)MiniappSystemInfoPolicy.copy(original,values);
        check(copy!=original);check(copy.model.equals("TEST_MODEL"));check(copy.brand.equals("TEST_BRAND"));check(copy.system.equals("Android 15"));check(copy.language.equals("zh"));
        check(original.model.equals("REAL_MODEL"));check(original.brand.equals("REAL_BRAND"));check(original.system.equals("Android 16"));
        check(copy.errorCode==17&&copy.errorMessage.equals("keep"));check(copy.internal()==original.internal());check(copy.safeArea==original.safeArea);check(copy.screenWidth==original.screenWidth&&copy.pixelRatio==original.pixelRatio);
        check(MiniappSystemInfoPolicy.matches(copy,values));check(!MiniappSystemInfoPolicy.matches(original,values));
        check(MiniappSystemInfoPolicy.copy(original,new MiniappSystemInfoPolicy.Values(null,"BRAND","15","zh"))==original);
        GetSystemInfoResponse partial=(GetSystemInfoResponse)MiniappSystemInfoPolicy.copy(original,new MiniappSystemInfoPolicy.Values("TARGET",null,"bad","bad_language"));
        check(partial.model.equals("TARGET"));check(partial.system.equals(original.system)&&partial.language.equals(original.language)&&partial.brand.equals(original.brand));
        check(MiniappSystemInfoPolicy.copy(null,values)==null);Object unknown=new Object();check(MiniappSystemInfoPolicy.copy(unknown,values)==unknown);check(!MiniappSystemInfoPolicy.matches(unknown,values));
        original.model="";check(MiniappSystemInfoPolicy.copy(original,values)==original);
        Object openOriginal=open.getMethod("getSystemInfoSyncHandlerAsync",Object.class).invoke(open.newInstance(),new Object());
        Object openCopy=MiniappSystemInfoPolicy.copy(openOriginal,values);check(openCopy!=openOriginal);check(MiniappSystemInfoPolicy.matches(openCopy,values));
        check(MiniappSystemInfoPolicy.coverage(0,0,false).contains("尚未找到"));check(MiniappSystemInfoPolicy.coverage(1,0,false).contains("尚未观察"));
        check(MiniappSystemInfoPolicy.coverage(1,5,false).contains("尚无本次"));check(MiniappSystemInfoPolicy.coverage(1,5,true).contains("已匹配"));
        System.out.println("MiniappSystemInfoPolicyTest: "+checks+" checks passed");
    }
}
