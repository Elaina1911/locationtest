package de.robv.android.xposed;
import java.lang.reflect.*;import java.util.*;
public final class XposedBridge {
private static final Map<Method,List<XC_MethodHook>> hooks=new HashMap<>();public static int hostMutations;
public static XC_MethodHook.Unhook hookMethod(java.lang.reflect.Member member,XC_MethodHook hook){hooks.computeIfAbsent((Method)member,k->new ArrayList<>()).add(hook);return hook.new Unhook();}
public static Object invoke(Method method,Object host,Object...args)throws Throwable{XC_MethodHook.MethodHookParam p=new XC_MethodHook.MethodHookParam();p.thisObject=host;p.args=args;
List<XC_MethodHook> active=hooks.getOrDefault(method,Collections.emptyList());for(XC_MethodHook h:active)h.beforeHookedMethod(p);
try{p.result=method.invoke(host,p.args);}catch(InvocationTargetException e){p.throwable=e.getCause();}
for(int i=active.size()-1;i>=0;i--)active.get(i).afterHookedMethod(p);if(p.throwable!=null)throw p.throwable;return p.result;}}
