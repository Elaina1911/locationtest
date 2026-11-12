package de.robv.android.xposed;
import java.util.HashMap;
public abstract class XC_MethodHook {
protected void beforeHookedMethod(MethodHookParam p)throws Throwable{}protected void afterHookedMethod(MethodHookParam p)throws Throwable{}
public static class MethodHookParam {public Object thisObject;public Object[] args;Object result;Throwable throwable;private final HashMap<String,Object> extras=new HashMap<>();
public boolean hasThrowable(){return throwable!=null;}public Object getResult(){return result;}public Object getObjectExtra(String k){return extras.get(k);}public void setObjectExtra(String k,Object v){extras.put(k,v);}
public void setResult(Object value){XposedBridge.hostMutations++;result=value;throwable=null;}public void setThrowable(Throwable value){XposedBridge.hostMutations++;throwable=value;}}
public class Unhook{}}
